package com.plankreplay;

import com.google.gson.Gson;
import com.google.inject.Provides;
import com.plankreplay.combat.CombatRecord;
import com.plankreplay.combat.CombatSummary;
import com.plankreplay.combat.CombatTracker;
import com.plankreplay.combat.OverlayOptions;
import com.plankreplay.replay.ReplayCapture;
import com.plankreplay.replay.ReplayClip;
import com.plankreplay.replay.ReplayVideo;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.function.BooleanSupplier;
import javax.inject.Inject;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Actor;
import net.runelite.api.Client;
import net.runelite.api.NPC;
import net.runelite.api.NPCComposition;
import net.runelite.api.Player;
import net.runelite.api.WorldType;
import net.runelite.api.WorldView;
import net.runelite.api.events.CommandExecuted;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.util.Text;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;

@Slf4j
@PluginDescriptor(
	name = PlankReplayPlugin.NAME,
	internalName = PlankReplayConfig.INTERNAL_NAME,
	description = "Saves a local 3D MP4 replay of your death (10 seconds before and up to 3 seconds after) with configurable combat/prayer recap overlays and optional Discord webhook upload",
	tags = {"death", "video", "clip", "replay", "3d", "local", "mp4", "discord", "webhook", "recap", "prayer"}
)
public class PlankReplayPlugin extends Plugin implements ReplayCapture.Listener
{
	static final String NAME = "Plank Replay";
	private static final long RETRY_MILLIS = 2_000;
	private static final int MAX_MESSAGE_LENGTH = 2000;

	@Inject
	private Client client;
	@Inject
	private ClientThread clientThread;
	@Inject
	private PlankReplayConfig config;
	@Inject
	private EventBus eventBus;
	@Inject
	private OkHttpClient httpClient;
	@Inject
	private Gson gson;
	@Inject
	private ScheduledExecutorService scheduler;

	private final FrameCost cost = new FrameCost();
	private ReplayCapture capture;
	private CombatTracker combatTracker;
	private ExecutorService renderer;
	private WebhookSender sender;
	private ClipSaver saver;
	/** One per start, so work left over from before a restart stays cancelled. */
	private Session session;
	private volatile boolean recordingEnabled;
	private volatile PendingClip pendingClip;

	private static final class Session
	{
		private volatile boolean running = true;
	}

	@Value
	private static class PendingClip
	{
		String fileName;
		String username;
		String killerName;
		int world;
		String messageTemplate;
		List<HttpUrl> webhookUrls;
		boolean saveLocally;
		int foodLeftAtDeath;
		boolean pvp;
		boolean test;
	}

	@Provides
	PlankReplayConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(PlankReplayConfig.class);
	}

	@Override
	protected void startUp()
	{
		Session started = new Session();
		session = started;
		refreshRecordingEnabled();
		renderer = Executors.newSingleThreadExecutor(r ->
		{
			Thread thread = new Thread(r, "plank-replay-render");
			thread.setDaemon(true);
			thread.setPriority(Thread.MIN_PRIORITY);
			return thread;
		});
		sender = new WebhookSender(httpClient, gson, scheduler, RETRY_MILLIS);
		saver = new ClipSaver(NAME, client, clientThread, sender, this::getPluginDirectory, () -> started.running);
		capture = new ReplayCapture(client, () -> started.running && recordingEnabled, cost, this);
		combatTracker = new CombatTracker(client, () -> started.running && recordingEnabled, () -> config.trackBossStyles());
		eventBus.register(capture);
		eventBus.register(combatTracker);
	}

	@Override
	protected void shutDown()
	{
		session.running = false;
		eventBus.unregister(capture);
		eventBus.unregister(combatTracker);
		capture.close();
		combatTracker.reset();
		sender.close();
		renderer.shutdownNow();
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (PlankReplayConfig.GROUP.equals(event.getGroup())
			&& ("saveLocally".equals(event.getKey()) || "webhookUrl".equals(event.getKey())))
		{
			refreshRecordingEnabled();
		}
	}

	private void refreshRecordingEnabled()
	{
		recordingEnabled = config.saveLocally() || !WebhookSender.parseUrls(config.webhookUrl()).isEmpty();
	}

	@Override
	public void marked(boolean test)
	{
		Player player = client.getLocalPlayer();
		String name = player == null || player.getName() == null ? "Unknown" : player.getName();
		boolean pvp = isPvp(client);
		String killerName = "unknown causes";
		if (!test && player != null)
		{
			Actor killer = killerOf(client, player);
			if (killer != null && killer.getName() != null)
			{
				killerName = Text.removeTags(killer.getName());
			}
		}
		int foodLeft = CombatTracker.countFood(client);
		String fileName = ClipSaver.fileNameFor(player == null ? null : player.getName(), LocalDateTime.now());
		pendingClip = new PendingClip(fileName, name, killerName, client.getWorld(),
			config.webhookMessage(), WebhookSender.parseUrls(config.webhookUrl()),
			config.saveLocally(), foodLeft, pvp, test);
	}

	static String formatMessage(String template, String username, String killer, int world)
	{
		return formatMessage(template, username, killer, world, null);
	}

	static String formatMessage(String template, String username, String killer, int world, CombatSummary summary)
	{
		String filled = (template == null ? "" : template)
			.replace("%USERNAME%", username)
			.replace("%KILLER%", killer)
			.replace("%WORLD%", String.valueOf(world))
			.replace("%ONPRAY%", summary != null ? summary.onPrayPlaceholder() : "N/A")
			.replace("%BURST%", summary != null ? summary.burstPlaceholder() : "0 dmg")
			.replace("%FOOD%", summary != null ? summary.foodPlaceholder() : "0 food left")
			.replace("%SUMMARY%", summary != null ? summary.summaryPlaceholder() : "")
			.trim();
		return filled.length() > MAX_MESSAGE_LENGTH ? filled.substring(0, MAX_MESSAGE_LENGTH) : filled;
	}

	private static boolean isPvp(Client client)
	{
		return client.getVarbitValue(VarbitID.INSIDE_WILDERNESS) > 0
			|| WorldType.isPvpWorld(client.getWorldType());
	}

	static Actor killerOf(Client client, Player player)
	{
		boolean pvp = isPvp(client);
		WorldView view = client.getTopLevelWorldView();
		if (view != null)
		{
			if (pvp)
			{
				Actor pker = view.players().stream()
					.filter(p -> p != player && p.getInteracting() == player && p.getName() != null)
					.min(Comparator.comparingInt(p -> p.getWorldLocation().distanceTo(player.getWorldLocation())))
					.orElse(null);
				if (pker != null)
				{
					return pker;
				}
			}
			Actor npc = view.npcs().stream()
				.filter(n -> isCombatNpc(n) && n.getInteracting() == player && n.getName() != null)
				.min(Comparator.comparingInt(n -> n.getWorldLocation().distanceTo(player.getWorldLocation())))
				.orElse(null);
			if (npc != null)
			{
				return npc;
			}
		}
		Actor target = player.getInteracting();
		return isValidKiller(target, player, pvp) ? target : null;
	}

	private static boolean isValidKiller(Actor actor, Player player, boolean pvp)
	{
		if (actor == null || actor == player || actor.getName() == null)
		{
			return false;
		}
		if (actor instanceof NPC)
		{
			return isCombatNpc((NPC) actor);
		}
		return pvp && actor instanceof Player;
	}

	private static boolean isCombatNpc(NPC npc)
	{
		NPCComposition comp = npc.getTransformedComposition();
		return comp != null && comp.isInteractible() && !comp.isFollower() && comp.getCombatLevel() > 0;
	}

	private OverlayOptions overlayOptions()
	{
		return new OverlayOptions(
			config.showHudBar(),
			config.showHpGraph(),
			config.showPrayerTelemetry(),
			config.showCombatFeed(),
			config.showRecapCard(),
			config.recapCardSeconds()
		);
	}

	@Override
	public void recorded(ReplayClip clip)
	{
		PendingClip pending = pendingClip;
		Session current = session;
		ClipSaver target = saver;
		int fps = config.fps();
		int maxMegabytes = config.maxMegabytes();
		OverlayOptions options = overlayOptions();
		if (pending == null || (!pending.isSaveLocally() && pending.getWebhookUrls().isEmpty()) || !current.running)
		{
			return;
		}
		CombatRecord.Snapshot combat = combatTracker.snapshot(
			clip.startTimeMs(), clip.endTimeMs(),
			pending.getFoodLeftAtDeath(), pending.getKillerName(),
			pending.isPvp(), pending.isTest());
		try
		{
			ReplayVideo.load(clip, config.followCamera(), fps, combat, options,
				client, clientThread, this::timed, renderer, () -> current.running, video ->
				{
					if (video == null)
					{
						target.tell("couldn't load the models for that death.");
						return;
					}
					String message = pending.isTest()
						? "Plank Replay test clip for " + pending.getUsername()
						: formatMessage(pending.getMessageTemplate(), pending.getUsername(),
							pending.getKillerName(), pending.getWorld(), video.summary());
					target.deliver(pending.getFileName(), message, pending.getWebhookUrls(),
						pending.isSaveLocally(), video, fps, maxMegabytes);
				});
		}
		catch (RejectedExecutionException e)
		{
			log.debug("Stopped before the clip was drawn");
		}
	}

	private boolean timed(BooleanSupplier step)
	{
		long started = System.nanoTime();
		boolean finished = step.getAsBoolean();
		cost.add(System.nanoTime() - started);
		return finished;
	}

	@Subscribe
	public void onCommandExecuted(CommandExecuted event)
	{
		if ("plankreplaytest".equalsIgnoreCase(event.getCommand()))
		{
			saver.tell(capture.test() ? "test clip started. It ends in 3 seconds."
				: "can't record right now. Enable local saving or set a Discord webhook URL.");
		}
		else if ("plankreplayperf".equalsIgnoreCase(event.getCommand()))
		{
			saver.tell(cost.report(client.getFPS()));
		}
	}
}
