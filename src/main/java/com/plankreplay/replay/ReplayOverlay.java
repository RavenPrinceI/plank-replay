package com.plankreplay.replay;

import com.plankreplay.combat.CombatRecord;
import com.plankreplay.combat.CombatStyles;
import com.plankreplay.combat.OverlayOptions;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.IntUnaryOperator;
import net.runelite.api.HeadIcon;

/** Draws the status bar, combat log and prayer tally onto frames of the saved video, never onto the game. */
public final class ReplayOverlay
{
	private static final Color STONE = new Color(0x2B, 0x23, 0x1B, 215);
	private static final Color BEVEL_LIGHT = new Color(0x5B5041);
	private static final Color BEVEL_DARK = new Color(0x14100C);
	private static final Color OUTLINE = new Color(0x0B0907);
	private static final Color BAR_EMPTY = new Color(0x5A1210);
	private static final Color GRAPH_FILL = new Color(0x1E4A18);

	private static final Color YELLOW = new Color(0xFFFF00);
	private static final Color ORANGE = new Color(0xFF981F);
	private static final Color GOLD = new Color(0xFFCF40);
	private static final Color HP_GREEN = new Color(0x00DF00);
	private static final Color HP_RED = new Color(0xFF3030);
	private static final Color PRAYER_CYAN = new Color(0x52D4E8);
	private static final Color HIT_RED = new Color(0xE03030);
	private static final Color ON_PRAY_GREEN = new Color(0x5CE65C);
	private static final Color VENOM_GREEN = new Color(0x66C247);

	private static final int MARGIN = 10;
	private static final int BAR_HEIGHT = 40;
	private static final int LOG_ROWS = 4;
	private static final int LOG_ROW_HEIGHT = 16;
	private static final int LOG_AMOUNT_WIDTH = 30;
	private static final int LOG_MS = 3_800;
	private static final int LOG_FADE_MS = 750;
	private static final int WARNING_MS = 1_300;
	// The game's own inventory layout
	private static final int INVENTORY_WIDTH = 190, INVENTORY_HEIGHT = 261, INVENTORY_COLUMNS = 4;
	private static final float INVENTORY_OPACITY = 0.4f;
	private static final int SLOT_X = 16, SLOT_Y = 8, SLOT_WIDTH = 42, SLOT_HEIGHT = 36;

	private final OverlayOptions options;
	private final CombatRecord.Snapshot combat;
	private final Font bold;
	private final Font small;
	private InventoryIcons icons;

	/** Falls back to plain fonts where RuneLite's are not given. */
	public ReplayOverlay(OverlayOptions options, CombatRecord.Snapshot combat, Font bold, Font small)
	{
		this.options = options;
		this.combat = combat;
		this.bold = bold != null ? bold : new Font(Font.SANS_SERIF, Font.BOLD, 13);
		this.small = small != null ? small : new Font(Font.SANS_SERIF, Font.PLAIN, 12);
	}

	/** Without these there is no inventory to show. */
	void items(InventoryIcons icons)
	{
		this.icons = icons;
	}

	void draw(BufferedImage image, ReplayClip clip, int end, int time)
	{
		ReplayCapture.State state = clip.frames.get(clip.frameAt(time)).state;
		Graphics2D g = image.createGraphics();
		draw(g, image.getWidth(), image.getHeight(), t -> clip.frames.get(clip.frameAt(t)).state.hp, state.max_hp,
			state.prayer, state.max_prayer, clip.availableFrom, clip.eventTime(), end, time);
		g.dispose();
	}

	/** Draws one frame. Times are milliseconds from the start of the clip, and hpAt gives the hitpoints at one. */
	public void draw(Graphics2D g, int width, int height, IntUnaryOperator hpAt, int maxHp, int prayer,
		int maxPrayer, int start, int death, int end, int time)
	{
		if (options.isShowCombatFeed())
		{
			drawLog(g, time);
			if (options.isShowPrayerTelemetry())
			{
				drawTally(g, width, time);
			}
		}
		if (options.isShowInventory() && icons != null)
		{
			drawInventory(g, width - MARGIN - INVENTORY_WIDTH, height - BAR_HEIGHT - MARGIN - INVENTORY_HEIGHT, time);
		}
		if (options.isShowHudBar())
		{
			drawStatusBar(g, width, height - BAR_HEIGHT, hpAt, Math.max(1, maxHp), prayer,
				Math.max(1, maxPrayer), start, death, end, time);
		}
	}

	private void drawStatusBar(Graphics2D g, int width, int y, IntUnaryOperator hpAt, int maxHp, int prayer,
		int maxPrayer, int start, int death, int end, int time)
	{
		panel(g, 0, y, width, BAR_HEIGHT);
		int baseline = y + 18;
		int hp = hpAt.applyAsInt(time);
		g.setFont(bold);
		text(g, "HP " + hp + "/" + maxHp, MARGIN, baseline,
			hp * 4 <= maxHp ? HP_RED : hp * 2 <= maxHp ? ORANGE : HP_GREEN);
		meter(g, MARGIN, y + 25, hp / (float) maxHp, HP_GREEN, HP_RED);
		text(g, "Prayer " + prayer, 110, baseline, prayer == 0 ? HP_RED : PRAYER_CYAN);
		meter(g, 110, y + 25, prayer / (float) maxPrayer, PRAYER_CYAN, BAR_EMPTY);

		int graphX = 210;
		if (options.isShowPrayerTelemetry())
		{
			drawPrayers(g, graphX, y, time);
			graphX = 370;
		}

		String clock = String.format(Locale.ROOT, "%+.1fs", (time - death) / 1000.0);
		g.setFont(bold);
		text(g, clock, width - MARGIN - g.getFontMetrics().stringWidth(clock), y + 25, time >= death ? HP_RED : Color.WHITE);

		if (options.isShowHpGraph())
		{
			drawGraph(g, graphX, y + 5, width - 70 - graphX, BAR_HEIGHT - 10, hpAt, start, end, time);
		}
	}

	/** The latest tick by then, or the first one before that. */
	private CombatRecord.TickSample tickAt(int time)
	{
		CombatRecord.TickSample now = null;
		for (CombatRecord.TickSample tick : combat.getTicks())
		{
			now = now == null || tick.getTimeMs() <= time ? tick : now;
		}
		return now;
	}

	private void drawInventory(Graphics2D g, int x, int y, int time)
	{
		CombatRecord.TickSample now = tickAt(time);
		if (now == null || now.getItems() == null)
		{
			return;
		}
		// Like the game's transparent side panel, so the fight shows behind the items
		g.setComposite(AlphaComposite.SrcOver.derive(INVENTORY_OPACITY));
		panel(g, x, y, INVENTORY_WIDTH, INVENTORY_HEIGHT);
		if (icons.background() != null)
		{
			g.drawImage(icons.background(), x + 2, y + 2, x + INVENTORY_WIDTH - 2, y + INVENTORY_HEIGHT - 2,
				2, 2, INVENTORY_WIDTH - 2, INVENTORY_HEIGHT - 2, null);
		}
		g.setComposite(AlphaComposite.SrcOver);
		int[] items = now.getItems();
		for (int slot = 0; slot * 2 < items.length; slot++)
		{
			BufferedImage icon = icons.icon(items[slot * 2], items[slot * 2 + 1]);
			if (icon != null)
			{
				g.drawImage(icon, x + SLOT_X + slot % INVENTORY_COLUMNS * SLOT_WIDTH,
					y + SLOT_Y + slot / INVENTORY_COLUMNS * SLOT_HEIGHT, null);
			}
		}
	}

	private void drawPrayers(Graphics2D g, int x, int y, int time)
	{
		CombatRecord.TickSample now = tickAt(time);
		if (now == null)
		{
			return;
		}
		HeadIcon overhead = now.getOverhead();
		String label = CombatStyles.overheadLabel(overhead);
		g.setFont(bold);
		int next = text(g, CombatStyles.isProtectionOverhead(overhead) ? "Protect " + label : label,
			x, y + 18, overheadColor(overhead));
		String warning = warningAt(time);
		if (warning != null)
		{
			text(g, warning, next + 8, y + 18, HP_RED);
		}
		g.setFont(small);
		text(g, now.getOffensivePrayer(), x, y + 33, GOLD);
	}

	/** The latest prayer mistake, for a moment after it happened. */
	private String warningAt(int time)
	{
		String warning = null;
		for (CombatRecord.CombatEvent e : combat.getEvents())
		{
			if (e.getTimeMs() > time || time - e.getTimeMs() > WARNING_MS)
			{
				continue;
			}
			if (e.getLateByTicks() > 0)
			{
				warning = e.getLateByTicks() + "t late";
			}
			else if (e.getKind() == CombatRecord.EventKind.PRAYER_DROP)
			{
				warning = "0 pray";
			}
		}
		return warning;
	}

	private void drawGraph(Graphics2D g, int x, int y, int w, int h, IntUnaryOperator hpAt,
		int start, int end, int time)
	{
		g.setColor(OUTLINE);
		g.fillRect(x, y, w, h);
		g.setColor(BEVEL_LIGHT);
		g.drawLine(x, y + h, x + w, y + h);
		g.drawLine(x + w, y, x + w, y + h);

		int left = x + 28, top = y + 4, plotW = w - 32, bottom = y + h - 3, span = Math.max(1, end - start);
		// Most deaths start from a few hitpoints, so the scale is the most seen in the clip, not the player's level
		int peak = 1;
		for (int i = 0; i < plotW; i++)
		{
			peak = Math.max(peak, hpAt.applyAsInt(start + (int) ((long) i * span / plotW)));
		}
		g.setFont(small);
		String scale = Integer.toString(peak);
		text(g, scale, left - 5 - g.getFontMetrics().stringWidth(scale), y + 13, GOLD);
		text(g, "0", left - 5 - g.getFontMetrics().stringWidth("0"), y + h - 2, GOLD);

		int last = -1;
		for (int i = 0; i < plotW; i++)
		{
			int t = start + (int) ((long) i * span / plotW);
			if (t > time)
			{
				break;
			}
			int level = graphY(hpAt.applyAsInt(t), peak, top, bottom);
			g.setColor(GRAPH_FILL);
			g.drawLine(left + i, level, left + i, bottom);
			g.setColor(HP_GREEN);
			g.drawLine(left + i, last < 0 ? level : last, left + i, level);
			last = level;
		}

		for (CombatRecord.CombatEvent e : combat.getEvents())
		{
			if (e.getAmount() > 0 && e.getTimeMs() >= start && e.getTimeMs() <= time)
			{
				int mx = left + (int) ((e.getTimeMs() - start) * plotW / span);
				int my = graphY(hpAt.applyAsInt((int) e.getTimeMs()), peak, top, bottom);
				g.setColor(Color.BLACK);
				g.fillRect(mx - 3, my - 3, 6, 6);
				g.setColor(e.getKind() == CombatRecord.EventKind.HEAL ? Color.WHITE : eventColor(e));
				g.fillRect(mx - 2, my - 2, 4, 4);
			}
		}
	}

	private static int graphY(int hp, int peak, int top, int bottom)
	{
		return bottom - Math.min(hp, peak) * (bottom - top) / peak;
	}

	private void drawLog(Graphics2D g, int time)
	{
		List<CombatRecord.CombatEvent> rows = new ArrayList<>();
		for (CombatRecord.CombatEvent e : combat.getEvents())
		{
			boolean shown = options.isShowPrayerTelemetry() || e.getAmount() > 0
				|| e.getKind() == CombatRecord.EventKind.HEAL;
			if (shown && e.getTimeMs() <= time && time - e.getTimeMs() < LOG_MS)
			{
				rows.add(e);
			}
		}
		if (rows.isEmpty())
		{
			return;
		}
		rows = rows.subList(Math.max(0, rows.size() - LOG_ROWS), rows.size());

		g.setFont(small);
		int textX = MARGIN + 8 + LOG_AMOUNT_WIDTH;
		int tagX = textX;
		for (CombatRecord.CombatEvent e : rows)
		{
			if (!tag(e).isEmpty())
			{
				tagX = Math.max(tagX, textX + g.getFontMetrics().stringWidth(e.getSource()) + 8);
			}
		}
		int right = tagX;
		for (CombatRecord.CombatEvent e : rows)
		{
			String tail = tag(e) + (e.isFatal() ? " FATAL" : "");
			right = Math.max(right, tail.isEmpty() ? nameX(e, textX) + g.getFontMetrics().stringWidth(name(e))
				: tagX + g.getFontMetrics().stringWidth(tail));
		}

		// The box goes with its newest line
		fade(g, rows.get(rows.size() - 1), time);
		panel(g, MARGIN, MARGIN, right + 8 - MARGIN, rows.size() * LOG_ROW_HEIGHT + 8);
		int baseline = MARGIN + 17;
		for (CombatRecord.CombatEvent e : rows)
		{
			fade(g, e, time);
			text(g, amount(e), MARGIN + 8, baseline, eventColor(e));
			text(g, name(e), nameX(e, textX), baseline, isPrayer(e) ? eventColor(e) : Color.WHITE);
			int next = text(g, tag(e), tagX, baseline, eventColor(e));
			if (e.isFatal())
			{
				text(g, " FATAL", next, baseline, HP_RED);
			}
			baseline += LOG_ROW_HEIGHT;
		}
		g.setComposite(AlphaComposite.SrcOver);
	}

	private static void fade(Graphics2D g, CombatRecord.CombatEvent e, int time)
	{
		float left = (LOG_MS - (time - e.getTimeMs())) / (float) LOG_FADE_MS;
		g.setComposite(AlphaComposite.SrcOver.derive(Math.min(1f, left)));
	}

	private static boolean isPrayer(CombatRecord.CombatEvent e)
	{
		return e.getKind() == CombatRecord.EventKind.PRAYER_SWITCH || e.getKind() == CombatRecord.EventKind.PRAYER_DROP;
	}

	private static String name(CombatRecord.CombatEvent e)
	{
		return e.getKind() == CombatRecord.EventKind.PRAYER_SWITCH ? "Prayer: " + e.getSource() : e.getSource();
	}

	/** Prayer lines have no amount, so they start at the edge. */
	private static int nameX(CombatRecord.CombatEvent e, int textX)
	{
		return isPrayer(e) ? MARGIN + 8 : textX;
	}

	private static String amount(CombatRecord.CombatEvent e)
	{
		switch (e.getKind())
		{
			case DAMAGE:
				return e.getAmount() > 0 ? "-" + e.getAmount() : "0";
			case HEAL:
				return e.getAmount() > 0 ? "+" + e.getAmount() : "";
			default:
				return "";
		}
	}

	private String tag(CombatRecord.CombatEvent e)
	{
		String tag = options.isShowPrayerTelemetry() ? e.getDetail() : e.getStyle().label();
		return tag.isEmpty() ? "" : "(" + tag + ")";
	}

	private void drawTally(Graphics2D g, int width, int time)
	{
		int on = 0, total = 0;
		for (CombatRecord.CombatEvent e : combat.getEvents())
		{
			if (e.getTimeMs() <= time && e.getStyle().isPrayable())
			{
				total++;
				on += e.getVerdict() == CombatRecord.PrayerVerdict.ON_PRAY ? 1 : 0;
			}
		}
		if (total == 0)
		{
			return;
		}
		String label = "On-pray: ";
		String value = on + "/" + total;
		g.setFont(small);
		int w = g.getFontMetrics().stringWidth(label + value) + 16;
		int x = width - MARGIN - w;
		panel(g, x, MARGIN, w, LOG_ROW_HEIGHT + 8);
		text(g, value, text(g, label, x + 8, MARGIN + 17, YELLOW), MARGIN + 17, Color.WHITE);
	}

	/** A hit's colour gives away whether it was prayed against, so without prayer labels it is plain damage. */
	private Color eventColor(CombatRecord.CombatEvent e)
	{
		switch (e.getKind())
		{
			case HEAL:
				return HP_GREEN;
			case PRAYER_SWITCH:
				return GOLD;
			case PRAYER_DROP:
				return HP_RED;
			default:
		}
		switch (e.getVerdict())
		{
			case HAZARD:
				return ORANGE;
			case DOT:
				return VENOM_GREEN;
			case ON_PRAY:
				return options.isShowPrayerTelemetry() ? ON_PRAY_GREEN : HIT_RED;
			default:
				return HIT_RED;
		}
	}

	private static Color overheadColor(HeadIcon overhead)
	{
		if (overhead == null)
		{
			return HP_RED;
		}
		return CombatStyles.protectsAgainst(overhead, CombatRecord.AttackStyle.MAGIC) ? PRAYER_CYAN
			: CombatStyles.protectsAgainst(overhead, CombatRecord.AttackStyle.RANGED) ? ON_PRAY_GREEN
			: CombatStyles.protectsAgainst(overhead, CombatRecord.AttackStyle.MELEE) ? ORANGE : Color.WHITE;
	}

	private static void panel(Graphics2D g, int x, int y, int w, int h)
	{
		g.setColor(STONE);
		g.fillRect(x, y, w, h);
		g.setColor(OUTLINE);
		g.drawRect(x, y, w - 1, h - 1);
		g.setColor(BEVEL_DARK);
		g.drawRect(x + 1, y + 1, w - 3, h - 3);
		g.setColor(BEVEL_LIGHT);
		g.drawLine(x + 1, y + 1, x + w - 2, y + 1);
		g.drawLine(x + 1, y + 1, x + 1, y + h - 2);
	}

	private static void meter(Graphics2D g, int x, int y, float fraction, Color full, Color empty)
	{
		g.setColor(Color.BLACK);
		g.fillRect(x, y, 84, 8);
		g.setColor(empty);
		g.fillRect(x + 1, y + 1, 82, 6);
		g.setColor(full);
		g.fillRect(x + 1, y + 1, Math.round(82 * Math.min(1f, fraction)), 6);
	}

	/** Draws text over the game's one pixel shadow, and gives the x where it ends. */
	private static int text(Graphics2D g, String text, int x, int baseline, Color color)
	{
		g.setColor(Color.BLACK);
		g.drawString(text, x + 1, baseline + 1);
		g.setColor(color);
		g.drawString(text, x, baseline);
		return x + g.getFontMetrics().stringWidth(text);
	}
}
