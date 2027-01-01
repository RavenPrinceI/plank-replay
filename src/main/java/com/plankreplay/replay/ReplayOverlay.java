package com.plankreplay.replay;

import com.plankreplay.combat.CombatRecord;
import com.plankreplay.combat.CombatStyles;
import com.plankreplay.combat.CombatSummary;
import com.plankreplay.combat.OverlayOptions;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import lombok.Value;
import net.runelite.api.HeadIcon;

/**
 * Draws configurable post-death video overlays onto encoded replay frames:
 * bottom HUD bar, rolling HP sparkline, prayer flick/overhead badges,
 * top-left scrolling combat feed, and an end-of-clip Death Recap Card.
 */
public final class ReplayOverlay
{
	private static final Color HUD_BG = new Color(13, 17, 25, 224);
	private static final Color HUD_BORDER = new Color(255, 255, 255, 34);
	private static final Color PANEL_BG = new Color(17, 22, 33, 240);
	private static final Color TILE_BG = new Color(24, 31, 46, 245);
	private static final Color CARD_BORDER = new Color(255, 255, 255, 28);
	private static final Color GRAPH_BG = new Color(8, 11, 18, 225);

	private static final Color TEXT_PRIMARY = new Color(243, 246, 252);
	private static final Color TEXT_SECONDARY = new Color(165, 177, 198);
	private static final Color TEXT_MUTED = new Color(115, 128, 152);

	private static final Color RED = new Color(239, 68, 68);
	private static final Color RED_SOFT = new Color(248, 113, 113);
	private static final Color GREEN = new Color(34, 197, 94);
	private static final Color AMBER = new Color(245, 158, 11);
	private static final Color CYAN = new Color(56, 189, 248);
	private static final Color INDIGO = new Color(129, 140, 248);
	private static final Color GOLD = new Color(234, 179, 8);
	private static final Color LIME = new Color(163, 230, 53);

	private static final Font FONT_TITLE = new Font(Font.SANS_SERIF, Font.BOLD, 21);
	private static final Font FONT_BIG_NUM = new Font(Font.SANS_SERIF, Font.BOLD, 24);
	private static final Font FONT_HUD_VAL = new Font(Font.SANS_SERIF, Font.BOLD, 16);
	private static final Font FONT_HEADING = new Font(Font.SANS_SERIF, Font.BOLD, 13);
	private static final Font FONT_BODY = new Font(Font.SANS_SERIF, Font.BOLD, 12);
	private static final Font FONT_BODY_REG = new Font(Font.SANS_SERIF, Font.PLAIN, 12);
	private static final Font FONT_SMALL = new Font(Font.SANS_SERIF, Font.BOLD, 11);
	private static final Font FONT_TINY = new Font(Font.SANS_SERIF, Font.BOLD, 10);

	private static final int HUD_HEIGHT = 56;
	private static final int FEED_WINDOW_MS = 3_800;
	private static final int FEED_FADE_MS = 750;
	private static final int FEED_MAX_ROWS = 4;
	private static final int SWITCH_PULSE_MS = 950;
	private static final int LATE_PULSE_MS = 1_300;
	private static final int RECAP_FADE_MS = 280;

	@Value
	public static class HpPoint
	{
		int timeMs;
		int hp;
		int maxHp;
	}

	private ReplayOverlay()
	{
	}

	/** Renders all enabled overlays onto a 3D video frame. */
	static void draw(BufferedImage image, ReplayClip clip, CombatRecord.Snapshot snapshot,
		CombatSummary summary, OverlayOptions options, int time, int hold)
	{
		if (options == null)
		{
			return;
		}
		int sceneTime = Math.min(hold, time);
		ReplayCapture.State state = clip.frames.get(clip.frameAt(sceneTime)).state;
		List<HpPoint> series = buildSeries(clip, hold);

		Graphics2D g = image.createGraphics();
		try
		{
			drawCanvas(g, image.getWidth(), image.getHeight(),
				state.hp, state.max_hp, state.prayer,
				series, clip.availableFrom, clip.eventTime(), hold,
				snapshot, summary, options, time);
		}
		finally
		{
			g.dispose();
		}
	}

	private static List<HpPoint> buildSeries(ReplayClip clip, int hold)
	{
		List<HpPoint> pts = new ArrayList<>(clip.frames.size());
		int lastT = -1;
		for (ReplayClip.Frame f : clip.frames)
		{
			if (f.time > hold)
			{
				break;
			}
			if (f.time == lastT && !pts.isEmpty())
			{
				pts.set(pts.size() - 1, new HpPoint(f.time, f.state.hp, f.state.max_hp));
			}
			else
			{
				pts.add(new HpPoint(f.time, f.state.hp, f.state.max_hp));
				lastT = f.time;
			}
		}
		return pts;
	}

	/** Direct drawing entry point used by both video encoding and unit/visual tests. */
	public static void drawCanvas(Graphics2D g, int w, int h,
		int currentHp, int maxHp, int currentPrayer,
		List<HpPoint> hpSeries, int startMs, int eventTimeMs, int holdMs,
		CombatRecord.Snapshot snapshot, CombatSummary summary,
		OverlayOptions options, int timeMs)
	{
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);

		boolean inRecap = options.isShowRecapCard() && summary != null && timeMs > holdMs;

		if (!inRecap)
		{
			if (options.isShowCombatFeed() && snapshot != null)
			{
				drawCombatFeed(g, snapshot, options.isShowPrayerTelemetry(), timeMs);
				if (options.isShowPrayerTelemetry())
				{
					drawLiveAccuracyPill(g, w, snapshot, timeMs);
				}
			}
			if (options.isShowHudBar())
			{
				drawHudBar(g, w, h, currentHp, maxHp, currentPrayer, hpSeries,
					startMs, eventTimeMs, holdMs, snapshot, options, timeMs);
			}
		}
		else
		{
			float alpha = Math.min(1f, Math.max(0.05f, (timeMs - holdMs) / (float) RECAP_FADE_MS));
			drawRecapCard(g, w, h, hpSeries, startMs, eventTimeMs, holdMs, snapshot, summary, options, alpha);
		}
	}

	private static void drawHudBar(Graphics2D g, int w, int h,
		int hp, int maxHp, int prayer,
		List<HpPoint> hpSeries, int startMs, int eventTimeMs, int holdMs,
		CombatRecord.Snapshot snapshot, OverlayOptions options, int timeMs)
	{
		int y = h - HUD_HEIGHT;
		g.setColor(HUD_BG);
		g.fillRect(0, y, w, HUD_HEIGHT);
		g.setColor(HUD_BORDER);
		g.fillRect(0, y, w, 1);

		int safeMaxHp = Math.max(1, maxHp);
		float hpFrac = Math.max(0f, Math.min(1f, hp / (float) safeMaxHp));
		Color hpColor = hp <= 0 ? RED : (hpFrac < 0.30f ? RED_SOFT : (hpFrac < 0.55f ? AMBER : GREEN));

		// HP block
		int x = 16;
		g.setFont(FONT_TINY);
		g.setColor(TEXT_MUTED);
		g.drawString("HITPOINTS", x, y + 15);
		g.setFont(FONT_HUD_VAL);
		g.setColor(hpColor);
		g.drawString(hp + "/" + maxHp, x, y + 34);
		drawMeter(g, x, y + 41, 92, 6, hpFrac, hpColor);

		// Prayer block
		x = 122;
		g.setFont(FONT_TINY);
		g.setColor(TEXT_MUTED);
		g.drawString("PRAYER", x, y + 15);
		g.setFont(FONT_HUD_VAL);
		Color prayColor = prayer == 0 ? RED : (prayer <= 15 ? AMBER : CYAN);
		g.setColor(prayColor);
		g.drawString(String.valueOf(prayer), x, y + 34);
		drawMeter(g, x, y + 41, 74, 6, Math.min(1f, prayer / 99f), prayColor);

		// Prayer telemetry block (overhead pill + offensive prayer + recent switch/late pulse)
		int graphLeft = 214;
		if (options.isShowPrayerTelemetry())
		{
			CombatRecord.TickSample tick = latestTick(snapshot, timeMs);
			HeadIcon overhead = tick != null ? tick.getOverhead() : null;
			String offensive = tick != null ? tick.getOffensivePrayer() : "";

			int px = 214;
			g.setFont(FONT_TINY);
			g.setColor(TEXT_MUTED);
			g.drawString("OVERHEAD", px, y + 15);

			String ovText = CombatStyles.overheadLabel(overhead);
			Color ovColor = overheadColor(overhead);
			int pillW = drawBadge(g, px, y + 21, ovText, ovColor, FONT_BODY, 10, 24);
			int nextX = px + pillW + 8;

			if (offensive != null && !offensive.isEmpty())
			{
				int offW = drawBadge(g, nextX, y + 23, offensive.toUpperCase(Locale.ROOT), GOLD, FONT_TINY, 7, 20);
				nextX += offW + 8;
			}

			// Pulse badge for recent 1T LATE hit, 0 PRAY drop, or clean flick/switch
			String pulseText = null;
			Color pulseColor = null;
			if (snapshot != null)
			{
				List<CombatRecord.CombatEvent> events = snapshot.getEvents();
				for (int i = events.size() - 1; i >= 0; i--)
				{
					CombatRecord.CombatEvent e = events.get(i);
					if (e.getTimeMs() > timeMs)
					{
						continue;
					}
					int age = timeMs - e.getTimeMs();
					if (age > LATE_PULSE_MS)
					{
						break;
					}
					if (e.getKind() == CombatRecord.EventKind.DAMAGE && e.isLateSwitch())
					{
						pulseText = "1T LATE!";
						pulseColor = RED;
						break;
					}
					if (e.getKind() == CombatRecord.EventKind.PRAYER_DROP && age <= SWITCH_PULSE_MS)
					{
						pulseText = "0 PRAY!";
						pulseColor = RED;
						break;
					}
					if (e.getKind() == CombatRecord.EventKind.PRAYER_SWITCH && age <= SWITCH_PULSE_MS)
					{
						pulseText = (tick != null && tick.isFlicked() ? "FLICK " : "SW ")
							+ CombatStyles.overheadLabel(e.getOverheadAtImpact());
						pulseColor = INDIGO;
						break;
					}
				}
			}
			if (pulseText != null && nextX < 460)
			{
				drawBadge(g, nextX, y + 23, pulseText, pulseColor, FONT_TINY, 7, 20);
			}
			graphLeft = 516;
		}

		// Right-aligned clock
		double sec = (timeMs - eventTimeMs) / 1000.0;
		String clock = String.format(Locale.ROOT, "%+.1fs", sec);
		g.setFont(FONT_HUD_VAL);
		FontMetrics cfm = g.getFontMetrics();
		int clockW = cfm.stringWidth(clock);
		int clockX = w - 16 - clockW;
		g.setColor(sec >= 0 ? RED_SOFT : TEXT_PRIMARY);
		g.drawString(clock, clockX, y + 34);
		g.setFont(FONT_TINY);
		g.setColor(TEXT_MUTED);
		String lbl = sec >= 0 ? "DEATH" : "TIME";
		g.drawString(lbl, w - 16 - g.getFontMetrics().stringWidth(lbl), y + 15);

		// Rolling HP Sparkline
		if (options.isShowHpGraph())
		{
			int graphRight = clockX - 18;
			int graphW = graphRight - graphLeft;
			if (graphW >= 120)
			{
				drawHpSparkline(g, graphLeft, y + 8, graphW, HUD_HEIGHT - 16,
					hpSeries, snapshot, startMs, holdMs, timeMs, eventTimeMs, false);
			}
		}
	}

	private static void drawHpSparkline(Graphics2D g, int x, int y, int w, int h,
		List<HpPoint> series, CombatRecord.Snapshot snapshot,
		int startMs, int endMs, int currentTimeMs, int eventTimeMs, boolean showAxisLabels)
	{
		g.setColor(GRAPH_BG);
		g.fillRoundRect(x, y, w, h, 8, 8);
		g.setColor(CARD_BORDER);
		g.drawRoundRect(x, y, w, h, 8, 8);

		int padL = showAxisLabels ? 28 : 6;
		int padR = 6;
		int padT = showAxisLabels ? 10 : 5;
		int padB = showAxisLabels ? 18 : 5;
		int plotX = x + padL;
		int plotY = y + padT;
		int plotW = Math.max(10, w - padL - padR);
		int plotH = Math.max(10, h - padT - padB);
		int span = Math.max(1, endMs - startMs);

		// Faint 50% gridline
		int midY = plotY + plotH / 2;
		g.setColor(new Color(255, 255, 255, 20));
		g.drawLine(plotX, midY, plotX + plotW, midY);

		// Death line marker (eventTimeMs)
		if (eventTimeMs >= startMs && eventTimeMs <= endMs)
		{
			int dx = plotX + (int) ((eventTimeMs - startMs) * (long) plotW / span);
			g.setColor(new Color(239, 68, 68, 70));
			g.drawLine(dx, plotY, dx, plotY + plotH);
		}

		if (series != null && !series.isEmpty())
		{
			int maxHp = 99;
			for (HpPoint p : series)
			{
				maxHp = Math.max(maxHp, p.getMaxHp());
			}
			Path2D line = new Path2D.Float();
			Path2D fill = new Path2D.Float();
			boolean started = false;
			float lastPx = plotX;
			float lastPy = plotY + plotH;

			for (HpPoint p : series)
			{
				if (p.getTimeMs() > currentTimeMs)
				{
					break;
				}
				float px = plotX + Math.max(0f, Math.min(1f, (p.getTimeMs() - startMs) / (float) span)) * plotW;
				float py = plotY + plotH - Math.max(0f, Math.min(1f, p.getHp() / (float) maxHp)) * plotH;
				if (!started)
				{
					line.moveTo(px, py);
					fill.moveTo(px, plotY + plotH);
					fill.lineTo(px, py);
					started = true;
				}
				else
				{
					line.lineTo(px, py);
					fill.lineTo(px, py);
				}
				lastPx = px;
				lastPy = py;
			}

			if (started)
			{
				fill.lineTo(lastPx, plotY + plotH);
				fill.closePath();
				g.setPaint(new GradientPaint(0, plotY, new Color(34, 197, 94, 65),
					0, plotY + plotH, new Color(239, 68, 68, 18)));
				g.fill(fill);

				g.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
				g.setColor(new Color(134, 239, 172));
				g.draw(line);
				g.setStroke(new BasicStroke(1f));

				// Playhead dot
				g.setColor(Color.WHITE);
				g.fillOval((int) lastPx - 2, (int) lastPy - 2, 5, 5);
			}

			// Event markers along the sparkline
			if (snapshot != null)
			{
				for (CombatRecord.CombatEvent e : snapshot.getEvents())
				{
					if (e.getTimeMs() < startMs || e.getTimeMs() > currentTimeMs)
					{
						continue;
					}
					if (e.getKind() != CombatRecord.EventKind.DAMAGE && e.getKind() != CombatRecord.EventKind.HEAL)
					{
						continue;
					}
					if (e.getKind() == CombatRecord.EventKind.DAMAGE && e.getAmount() <= 0)
					{
						continue;
					}
					float ex = plotX + Math.max(0f, Math.min(1f, (e.getTimeMs() - startMs) / (float) span)) * plotW;
					int hpAt = hpAtTime(series, e.getTimeMs());
					float ey = plotY + plotH - Math.max(0f, Math.min(1f, hpAt / (float) maxHp)) * plotH;
					Color dotColor = e.getKind() == CombatRecord.EventKind.HEAL ? CYAN : verdictColor(e.getVerdict());
					g.setColor(dotColor);
					int r = e.isFatal() ? 4 : 3;
					g.fillOval((int) ex - r, (int) ey - r, r * 2, r * 2);
				}
			}

			if (showAxisLabels)
			{
				g.setFont(FONT_TINY);
				g.setColor(TEXT_MUTED);
				g.drawString(String.valueOf(maxHp), x + 5, plotY + 8);
				g.drawString("0", x + 14, plotY + plotH);
				g.drawString("-10s", plotX, y + h - 4);
				String endLbl = "Death";
				int dx = plotX + (int) Math.max(0, Math.min(plotW - 28, (eventTimeMs - startMs) * (long) plotW / span));
				g.drawString(endLbl, Math.max(plotX + 34, dx - 14), y + h - 4);
			}
		}

		if (!showAxisLabels)
		{
			g.setFont(FONT_TINY);
			g.setColor(new Color(200, 212, 232, 145));
			g.drawString("HP", x + 6, y + h - 4);
		}
	}

	private static void drawCombatFeed(Graphics2D g, CombatRecord.Snapshot snapshot, boolean showPrayer, int timeMs)
	{
		List<CombatRecord.CombatEvent> visible = new ArrayList<>();
		for (CombatRecord.CombatEvent e : snapshot.getEvents())
		{
			if (e.getTimeMs() > timeMs || timeMs - e.getTimeMs() > FEED_WINDOW_MS)
			{
				continue;
			}
			if (!showPrayer && (e.getKind() == CombatRecord.EventKind.PRAYER_SWITCH
				|| e.getKind() == CombatRecord.EventKind.PRAYER_DROP))
			{
				continue;
			}
			if (!showPrayer && e.getKind() == CombatRecord.EventKind.DAMAGE && e.getAmount() == 0)
			{
				continue;
			}
			visible.add(e);
		}
		if (visible.isEmpty())
		{
			return;
		}
		int startIdx = Math.max(0, visible.size() - FEED_MAX_ROWS);
		int x = 16;
		int y = 16;
		int rowH = 28;
		int gap = 5;
		Composite origComp = g.getComposite();

		for (int i = startIdx; i < visible.size(); i++)
		{
			CombatRecord.CombatEvent e = visible.get(i);
			int age = timeMs - e.getTimeMs();
			float alpha = age > FEED_WINDOW_MS - FEED_FADE_MS
				? Math.max(0.1f, (FEED_WINDOW_MS - age) / (float) FEED_FADE_MS)
				: 1f;
			g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));

			Color accent = eventAccent(e, showPrayer);
			String amtText;
			String mainText;
			String tagText = null;
			Color tagColor = accent;

			if (e.getKind() == CombatRecord.EventKind.HEAL)
			{
				amtText = "+" + e.getAmount();
				mainText = e.getSource();
				tagText = "HEAL";
				tagColor = CYAN;
			}
			else if (e.getKind() == CombatRecord.EventKind.PRAYER_SWITCH)
			{
				amtText = "SW";
				mainText = e.getDetail();
				tagText = "PRAYER";
				tagColor = INDIGO;
			}
			else if (e.getKind() == CombatRecord.EventKind.PRAYER_DROP)
			{
				amtText = "0P";
				mainText = "Out of prayer";
				tagText = "DROP";
				tagColor = RED;
			}
			else
			{
				amtText = e.getAmount() > 0 ? ("-" + e.getAmount()) : "0";
				mainText = truncate(e.getSource(), 20);
				if (showPrayer)
				{
					tagText = compactVerdictTag(e);
					tagColor = verdictColor(e.getVerdict());
				}
				else if (e.getStyle() != null && !e.getStyle().label().isEmpty())
				{
					tagText = e.getStyle().label().toUpperCase(Locale.ROOT);
					tagColor = TEXT_SECONDARY;
				}
			}

			g.setFont(FONT_BODY);
			FontMetrics bfm = g.getFontMetrics();
			g.setFont(FONT_TINY);
			FontMetrics tfm = g.getFontMetrics();

			int amtW = 36;
			int mainW = bfm.stringWidth(mainText);
			int tagW = tagText != null ? (tfm.stringWidth(tagText) + 12) : 0;
			int fatalW = e.isFatal() ? (tfm.stringWidth("FATAL") + 12) : 0;
			int rowW = 14 + amtW + mainW + (tagW > 0 ? tagW + 10 : 0) + (fatalW > 0 ? fatalW + 6 : 0) + 10;
			rowW = Math.min(430, Math.max(160, rowW));

			g.setColor(HUD_BG);
			g.fillRoundRect(x, y, rowW, rowH, 7, 7);
			g.setColor(accent);
			g.fillRoundRect(x, y + 3, 4, rowH - 6, 3, 3);
			g.setColor(CARD_BORDER);
			g.drawRoundRect(x, y, rowW, rowH, 7, 7);

			int textY = y + 18;
			g.setFont(FONT_BODY);
			g.setColor(accent);
			g.drawString(amtText, x + 12, textY);

			g.setColor(TEXT_PRIMARY);
			g.drawString(mainText, x + 12 + amtW, textY);

			int cursorX = x + 12 + amtW + mainW + 10;
			if (tagText != null)
			{
				int drawnW = drawBadge(g, cursorX, y + 5, tagText, tagColor, FONT_TINY, 6, 18);
				cursorX += drawnW + 6;
			}
			if (e.isFatal())
			{
				drawBadge(g, cursorX, y + 5, "FATAL", RED, FONT_TINY, 6, 18);
			}

			y += rowH + gap;
		}
		g.setComposite(origComp);
	}

	private static void drawLiveAccuracyPill(Graphics2D g, int w, CombatRecord.Snapshot snapshot, int timeMs)
	{
		int on = 0;
		int total = 0;
		for (CombatRecord.CombatEvent e : snapshot.getEvents())
		{
			if (e.getTimeMs() > timeMs)
			{
				break;
			}
			if (e.getKind() == CombatRecord.EventKind.DAMAGE)
			{
				if (e.getVerdict() == CombatRecord.PrayerVerdict.ON_PRAY)
				{
					on++;
					total++;
				}
				else if (e.getVerdict() == CombatRecord.PrayerVerdict.OFF_PRAY)
				{
					total++;
				}
			}
		}
		if (total == 0)
		{
			return;
		}
		int pct = Math.round(on * 100f / total);
		Color c = pct >= 80 ? GREEN : (pct >= 50 ? AMBER : RED_SOFT);
		String text = "ON-PRAY " + on + "/" + total + " (" + pct + "%)";
		g.setFont(FONT_SMALL);
		int tw = g.getFontMetrics().stringWidth(text);
		int boxW = tw + 22;
		int boxH = 26;
		int x = w - 16 - boxW;
		int y = 16;

		g.setColor(HUD_BG);
		g.fillRoundRect(x, y, boxW, boxH, 7, 7);
		g.setColor(c);
		g.drawRoundRect(x, y, boxW, boxH, 7, 7);
		g.drawString(text, x + 11, y + 17);
	}

	private static void drawRecapCard(Graphics2D g, int w, int h,
		List<HpPoint> hpSeries, int startMs, int eventTimeMs, int holdMs,
		CombatRecord.Snapshot snapshot, CombatSummary summary,
		OverlayOptions options, float alpha)
	{
		Composite origComp = g.getComposite();
		g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));

		// Subtle scrim over frozen fallen-character scene
		g.setColor(new Color(6, 9, 15, 195));
		g.fillRect(0, 0, w, h);

		int cardX = 48;
		int cardY = 28;
		int cardW = w - cardX * 2;
		int cardH = h - cardY * 2;

		g.setColor(PANEL_BG);
		g.fillRoundRect(cardX, cardY, cardW, cardH, 16, 16);
		g.setColor(new Color(239, 68, 68, 85));
		g.drawRoundRect(cardX, cardY, cardW, cardH, 16, 16);

		// Top crimson accent bar
		g.setColor(RED);
		g.fillRoundRect(cardX + 20, cardY, cardW - 40, 3, 3, 3);

		int innerX = cardX + 24;
		int innerW = cardW - 48;

		// Header row
		int headerY = cardY + 20;
		String badgeLbl = summary.isTest() ? "TEST RECAP" : "DEATH RECAP";
		int bw = drawBadge(g, innerX, headerY, badgeLbl, RED, FONT_TINY, 8, 22);

		String title = summary.isTest()
			? "COMBAT TELEMETRY PREVIEW"
			: "KILLED BY " + truncate(summary.getKillerName(), 28).toUpperCase(Locale.ROOT);
		g.setFont(FONT_TITLE);
		g.setColor(TEXT_PRIMARY);
		g.drawString(title, innerX + bw + 12, headerY + 18);

		// Right-aligned fatal pill
		CombatRecord.CombatEvent fatal = summary.getKillingBlow();
		String rightPill;
		Color rightColor;
		if (fatal != null && fatal.getAmount() > 0)
		{
			String tag = options.isShowPrayerTelemetry() ? compactVerdictTag(fatal) : fatal.getStyle().label().toUpperCase(Locale.ROOT);
			rightPill = "FATAL -" + fatal.getAmount() + (tag != null && !tag.isEmpty() ? "  " + tag : "");
			rightColor = fatal.getVerdict() == CombatRecord.PrayerVerdict.ON_PRAY ? AMBER : RED;
		}
		else
		{
			rightPill = "TOTAL -" + summary.getTotalDamage() + " DMG";
			rightColor = RED_SOFT;
		}
		g.setFont(FONT_SMALL);
		int rpw = g.getFontMetrics().stringWidth(rightPill) + 18;
		drawBadge(g, innerX + innerW - rpw, headerY, rightPill, rightColor, FONT_SMALL, 9, 24);

		// 3 Stat Tiles
		int tileY = cardY + 60;
		int tileH = 92;
		int tileGap = 14;
		int tileW = (innerW - tileGap * 2) / 3;

		// Tile 1: Prayer Accuracy (or Off-Pray / Tracking summary)
		if (options.isShowPrayerTelemetry())
		{
			int pct = summary.onPrayPercent();
			String big = pct >= 0 ? (pct + "%") : (summary.getTicksWithoutOverhead() > 0 ? "NO PRAY" : "N/A");
			Color bigColor = pct >= 80 ? GREEN : (pct >= 50 ? AMBER : (pct >= 0 ? RED_SOFT : TEXT_SECONDARY));
			String sub1 = summary.getKnownStyleHits() > 0
				? summary.getOnPrayHits() + "/" + summary.getKnownStyleHits() + " tracked hits on-pray"
				: summary.getUnprotectedHits() + " hits with no overhead";
			String sub2 = summary.isRanOutOfPrayer()
				? "Ran out of prayer points!"
				: summary.getPrayerSwitches() + (summary.getPrayerSwitches() == 1 ? " switch · " : " switches · ")
					+ summary.getLateSwitches() + " late";
			drawStatTile(g, innerX, tileY, tileW, tileH, "PRAYER ACCURACY", big, bigColor, sub1, sub2);
		}
		else
		{
			String big = summary.getTotalDamage() + " DMG";
			String sub1 = summary.getBySource().size() + " damage source" + (summary.getBySource().size() == 1 ? "" : "s");
			String sub2 = summary.getBiggestHit() != null
				? "Max hit: " + summary.getBiggestHit().getAmount() + " (" + truncate(summary.getBiggestHit().getSource(), 16) + ")"
				: "No incoming damage recorded";
			drawStatTile(g, innerX, tileY, tileW, tileH, "DAMAGE TAKEN", big, RED_SOFT, sub1, sub2);
		}

		// Tile 2: Damage & Burst
		int t2X = innerX + tileW + tileGap;
		String burstBig = summary.getBurstDamage() > 0 ? (summary.getBurstDamage() + " DMG") : "0 DMG";
		String burstSub1 = summary.getBurstHitCount() >= 2
			? String.format(Locale.ROOT, "Peak burst in %.1fs (%d hits)",
				Math.max(0.6, summary.getBurstWindowMs() / 1000.0), summary.getBurstHitCount())
			: "Total taken: " + summary.getTotalDamage() + " dmg";
		String burstSub2 = summary.getBiggestHit() != null
			? "Max hit: " + summary.getBiggestHit().getAmount() + " · Total: " + summary.getTotalDamage()
			: "No damage events in window";
		drawStatTile(g, t2X, tileY, tileW, tileH, "PEAK BURST (1.8S)", burstBig, AMBER, burstSub1, burstSub2);

		// Tile 3: Supplies & Healing
		int t3X = innerX + (tileW + tileGap) * 2;
		String foodBig = summary.getFoodLeftAtDeath() + " FOOD";
		Color foodColor = summary.getFoodLeftAtDeath() > 0 ? CYAN : TEXT_SECONDARY;
		String foodSub1 = "Healed: +" + summary.getTotalHealed() + " HP (" + summary.getEatCount()
			+ (summary.getEatCount() == 1 ? " eat)" : " eats)");
		String foodSub2 = summary.getMsSinceLastEat() >= 0
			? String.format(Locale.ROOT, "Last eat: %.1fs before death", summary.getMsSinceLastEat() / 1000.0)
			: "No food eaten in last 10s";
		drawStatTile(g, t3X, tileY, tileW, tileH, "SUPPLIES AT DEATH", foodBig, foodColor, foodSub1, foodSub2);

		// Middle section: Left = Damage by Source, Right = HP Timeline
		int midY = tileY + tileH + 14;
		int midH = 194;
		int leftW = options.isShowHpGraph() ? (int) (innerW * 0.56) : innerW;
		drawDamageBreakdown(g, innerX, midY, leftW, midH, summary, options.isShowPrayerTelemetry());

		if (options.isShowHpGraph())
		{
			int rightX = innerX + leftW + 14;
			int rightW = innerW - leftW - 14;
			g.setColor(TILE_BG);
			g.fillRoundRect(rightX, midY, rightW, midH, 10, 10);
			g.setColor(CARD_BORDER);
			g.drawRoundRect(rightX, midY, rightW, midH, 10, 10);

			g.setFont(FONT_HEADING);
			g.setColor(TEXT_PRIMARY);
			g.drawString("HP TIMELINE", rightX + 14, midY + 22);

			drawHpSparkline(g, rightX + 12, midY + 32, rightW - 24, midH - 64,
				hpSeries, snapshot, startMs, holdMs, holdMs, eventTimeMs, true);

			// Compact dot legend
			int legY = midY + midH - 12;
			int lx = rightX + 14;
			lx = drawLegendDot(g, lx, legY, RED, "Off-pray");
			lx = drawLegendDot(g, lx + 12, legY, GREEN, "On-pray");
			lx = drawLegendDot(g, lx + 12, legY, AMBER, "Hazard");
			drawLegendDot(g, lx + 12, legY, CYAN, "Heal");
		}

		// Bottom Callouts Strip
		int callY = midY + midH + 14;
		int callH = cardY + cardH - callY - 16;
		drawCallouts(g, innerX, callY, innerW, Math.max(60, callH), summary);

		g.setComposite(origComp);
	}

	private static void drawStatTile(Graphics2D g, int x, int y, int w, int h,
		String label, String big, Color bigColor, String sub1, String sub2)
	{
		g.setColor(TILE_BG);
		g.fillRoundRect(x, y, w, h, 10, 10);
		g.setColor(CARD_BORDER);
		g.drawRoundRect(x, y, w, h, 10, 10);

		g.setFont(FONT_TINY);
		g.setColor(TEXT_MUTED);
		g.drawString(label, x + 14, y + 19);

		g.setFont(FONT_BIG_NUM);
		g.setColor(bigColor);
		g.drawString(big, x + 14, y + 48);

		g.setFont(FONT_SMALL);
		g.setColor(TEXT_PRIMARY);
		g.drawString(truncate(sub1, 36), x + 14, y + 67);

		g.setFont(FONT_BODY_REG);
		g.setColor(TEXT_SECONDARY);
		g.drawString(truncate(sub2, 36), x + 14, y + 83);
	}

	private static void drawDamageBreakdown(Graphics2D g, int x, int y, int w, int h,
		CombatSummary summary, boolean showPrayer)
	{
		g.setColor(TILE_BG);
		g.fillRoundRect(x, y, w, h, 10, 10);
		g.setColor(CARD_BORDER);
		g.drawRoundRect(x, y, w, h, 10, 10);

		g.setFont(FONT_HEADING);
		g.setColor(TEXT_PRIMARY);
		g.drawString("DAMAGE BY SOURCE", x + 14, y + 22);

		List<CombatSummary.SourceBreakdown> sources = summary.getBySource();
		if (sources.isEmpty())
		{
			g.setFont(FONT_BODY_REG);
			g.setColor(TEXT_MUTED);
			g.drawString("No incoming damage recorded in this clip.", x + 14, y + 54);
			return;
		}

		int totalDmg = Math.max(1, summary.getTotalDamage());
		int maxRows = Math.min(4, sources.size());
		int rowY = y + 36;
		int rowStep = 38;
		int barW = w - 28;

		for (int i = 0; i < maxRows; i++)
		{
			CombatSummary.SourceBreakdown s = sources.get(i);
			int pct = Math.round(s.getTotalDamage() * 100f / totalDmg);

			String left = truncate(s.getSource(), 24) + " (" + s.getHits()
				+ (s.getHits() == 1 ? " hit)" : " hits)");
			String right = s.getTotalDamage() + " dmg (" + pct + "%)";
			if (showPrayer && s.getOffPrayHits() > 0)
			{
				right = s.getOffPrayHits() + " off-pray · " + right;
			}

			g.setFont(FONT_BODY);
			g.setColor(TEXT_PRIMARY);
			g.drawString(left, x + 14, rowY + 12);

			g.setFont(FONT_SMALL);
			FontMetrics rfm = g.getFontMetrics();
			g.setColor(s.getOffPrayHits() > 0 && showPrayer ? RED_SOFT : TEXT_SECONDARY);
			g.drawString(right, x + w - 14 - rfm.stringWidth(right), rowY + 12);

			Color barColor = s.getPrimaryStyle() == CombatRecord.AttackStyle.HAZARD ? AMBER
				: s.getPrimaryStyle() == CombatRecord.AttackStyle.DOT ? LIME
				: (showPrayer && s.getOffPrayHits() > 0 ? RED : (showPrayer && s.getOnPrayHits() > 0 ? GREEN : CYAN));
			drawMeter(g, x + 14, rowY + 19, barW, 8, s.getTotalDamage() / (float) totalDmg, barColor);
			rowY += rowStep;
		}
	}

	private static void drawCallouts(Graphics2D g, int x, int y, int w, int h, CombatSummary summary)
	{
		g.setColor(TILE_BG);
		g.fillRoundRect(x, y, w, h, 10, 10);
		g.setColor(CARD_BORDER);
		g.drawRoundRect(x, y, w, h, 10, 10);

		g.setFont(FONT_TINY);
		g.setColor(TEXT_MUTED);
		g.drawString("KEY FINDINGS", x + 14, y + 17);

		List<String> callouts = summary.getCallouts();
		if (callouts.isEmpty())
		{
			g.setFont(FONT_BODY_REG);
			g.setColor(TEXT_SECONDARY);
			g.drawString("Clean replay — no major prayer or supply issues flagged.", x + 14, y + 40);
			return;
		}

		int rowY = y + 36;
		int maxLines = Math.min(3, callouts.size());
		for (int i = 0; i < maxLines; i++)
		{
			String line = callouts.get(i);
			Color dot = line.contains("Fatal") || line.contains("prayer") || line.contains("late") ? RED_SOFT
				: line.contains("food") ? CYAN : AMBER;
			g.setColor(dot);
			g.fillOval(x + 14, rowY - 8, 6, 6);
			g.setFont(FONT_BODY);
			g.setColor(TEXT_PRIMARY);
			g.drawString(truncate(line, 92), x + 26, rowY - 1);
			rowY += 18;
		}
	}

	private static int drawLegendDot(Graphics2D g, int x, int y, Color color, String label)
	{
		g.setColor(color);
		g.fillOval(x, y - 7, 6, 6);
		g.setFont(FONT_TINY);
		g.setColor(TEXT_SECONDARY);
		g.drawString(label, x + 9, y);
		return x + 9 + g.getFontMetrics().stringWidth(label);
	}

	private static void drawMeter(Graphics2D g, int x, int y, int w, int h, float frac, Color fill)
	{
		g.setColor(new Color(255, 255, 255, 22));
		g.fillRoundRect(x, y, w, h, h, h);
		int fw = Math.round(Math.max(0f, Math.min(1f, frac)) * w);
		if (fw > 0)
		{
			g.setColor(fill);
			g.fillRoundRect(x, y, Math.max(h, fw), h, h, h);
		}
	}

	private static int drawBadge(Graphics2D g, int x, int y, String text, Color color, Font font, int padX, int h)
	{
		g.setFont(font);
		FontMetrics fm = g.getFontMetrics();
		int w = fm.stringWidth(text) + padX * 2;
		g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), 42));
		g.fillRoundRect(x, y, w, h, 6, 6);
		g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), 165));
		g.drawRoundRect(x, y, w, h, 6, 6);
		g.setColor(color);
		int textY = y + (h + fm.getAscent() - fm.getDescent()) / 2;
		g.drawString(text, x + padX, textY);
		return w;
	}

	private static CombatRecord.TickSample latestTick(CombatRecord.Snapshot snapshot, int timeMs)
	{
		if (snapshot == null || snapshot.getTicks().isEmpty())
		{
			return null;
		}
		List<CombatRecord.TickSample> ticks = snapshot.getTicks();
		CombatRecord.TickSample best = ticks.get(0);
		for (CombatRecord.TickSample t : ticks)
		{
			if (t.getTimeMs() <= timeMs)
			{
				best = t;
			}
			else
			{
				break;
			}
		}
		return best;
	}

	private static int hpAtTime(List<HpPoint> series, int timeMs)
	{
		if (series == null || series.isEmpty())
		{
			return 0;
		}
		int hp = series.get(0).getHp();
		for (HpPoint p : series)
		{
			if (p.getTimeMs() <= timeMs)
			{
				hp = p.getHp();
			}
			else
			{
				break;
			}
		}
		return hp;
	}

	private static Color overheadColor(HeadIcon overhead)
	{
		if (overhead == null)
		{
			return RED_SOFT;
		}
		switch (overhead)
		{
			case MELEE:
			case DEFLECT_MELEE:
				return AMBER;
			case RANGED:
			case DEFLECT_RANGE:
				return GREEN;
			case MAGIC:
			case DEFLECT_MAGE:
				return CYAN;
			default:
				return INDIGO;
		}
	}

	private static Color verdictColor(CombatRecord.PrayerVerdict verdict)
	{
		if (verdict == null)
		{
			return TEXT_SECONDARY;
		}
		switch (verdict)
		{
			case ON_PRAY:
				return GREEN;
			case OFF_PRAY:
			case UNPROTECTED:
				return RED_SOFT;
			case HAZARD:
				return AMBER;
			case DOT:
				return LIME;
			default:
				return TEXT_SECONDARY;
		}
	}

	private static Color eventAccent(CombatRecord.CombatEvent e, boolean showPrayer)
	{
		if (e.getKind() == CombatRecord.EventKind.HEAL)
		{
			return CYAN;
		}
		if (e.getKind() == CombatRecord.EventKind.PRAYER_SWITCH)
		{
			return INDIGO;
		}
		if (e.getKind() == CombatRecord.EventKind.PRAYER_DROP)
		{
			return RED;
		}
		return showPrayer ? verdictColor(e.getVerdict()) : RED_SOFT;
	}

	private static String compactVerdictTag(CombatRecord.CombatEvent e)
	{
		String style = e.getStyle() != null && !e.getStyle().label().isEmpty()
			? e.getStyle().label().toUpperCase(Locale.ROOT) : "";
		switch (e.getVerdict())
		{
			case ON_PRAY:
				return style.isEmpty() ? "ON-PRAY" : style + " · ON-PRAY";
			case OFF_PRAY:
				if (e.isLateSwitch())
				{
					return style + " · 1T LATE";
				}
				if (e.isEarlyDrop())
				{
					return style + " · DROPPED";
				}
				return style + " · OFF-PRAY";
			case UNPROTECTED:
				return "NO PRAY";
			case HAZARD:
				return "HAZARD";
			case DOT:
				return "DOT";
			default:
				return style;
		}
	}

	private static String truncate(String s, int max)
	{
		if (s == null)
		{
			return "";
		}
		return s.length() <= max ? s : s.substring(0, max - 1) + "...";
	}
}
