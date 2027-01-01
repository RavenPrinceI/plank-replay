package com.plankreplay;

import com.google.inject.Provides;
import com.plankreplay.combat.CombatRecord;
import com.plankreplay.combat.CombatTracker;
import com.plankreplay.combat.OverlayOptions;
import com.plankreplay.replay.ReplayCapture;
import com.plankreplay.replay.ReplayClip;
import com.plankreplay.replay.ReplayVideo;
import java.time.LocalDateTime;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.BooleanSupplier;
import javax.inject.Inject;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.Player;
import net.runelite.api.events.CommandExecuted;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.FontManager;

@Slf4j
@PluginDescriptor(
	name = PlankReplayPlugin.NAME,
	internalName = PlankReplayConfig.INTERNAL_NAME,
	description = "Saves a local 3D MP4 replay of your death (10 seconds before and up to 3 seconds after) with optional combat and prayer overlays",
	tags = {"death", "video", "clip", "replay", "3d", "local", "mp4", "combat", "prayer"}
)
public class PlankReplayPlugin extends Plugin implements ReplayCapture.Listener
{
	static final String NAME = "Plank Replay";

	@Inject
	private Client client;
	@Inject
	private ClientThread clientThread;
	@Inject
	private PlankReplayConfig config;
	@Inject
	private EventBus eventBus;

	private final FrameCost cost = new FrameCost();
	private ReplayCapture capture;
	private CombatTracker combatTracker;
	private ExecutorService renderer;
	private ClipSaver saver;
	/** One per start, so work left over from before a restart stays cancelled. */
	private Session session;
	private volatile String pendingFileName;
	private volatile boolean pendingTest;

	private static final class Session
	{
		private volatile boolean running = true;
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
		renderer = Executors.newSingleThreadExecutor(r ->
		{
			Thread thread = new Thread(r, "plank-replay-render");
			thread.setDaemon(true);
			thread.setPriority(Thread.MIN_PRIORITY);
			return thread;
		});
		saver = new ClipSaver(NAME, client, clientThread, this::getPluginDirectory, () -> started.running);
		capture = new ReplayCapture(client, () -> started.running, cost, this);
		combatTracker = new CombatTracker(client, () -> started.running && overlayOptions().anyTelemetryNeeded(),
			config::trackBossStyles);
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
		renderer.shutdownNow();
	}

	@Override
	public void marked(boolean test)
	{
		Player player = client.getLocalPlayer();
		String name = player == null ? null : player.getName();
		pendingFileName = ClipSaver.fileNameFor(name, LocalDateTime.now());
		pendingTest = test;
	}

	private OverlayOptions overlayOptions()
	{
		return new OverlayOptions(config.showHudBar(), config.showHpGraph(), config.showPrayerTelemetry(),
			config.showCombatFeed(), config.showInventory());
	}

	@Override
	public void recorded(ReplayClip clip)
	{
		String fileName = pendingFileName;
		Session current = session;
		ClipSaver target = saver;
		int fps = config.fps();
		int maxMegabytes = config.maxMegabytes();
		if (fileName == null || !current.running)
		{
			return;
		}
		CombatRecord.Snapshot combat = combatTracker.snapshot(clip.startTimeMs(), clip.endTimeMs(), pendingTest);
		try
		{
			ReplayVideo.load(clip, config.followCamera(), fps, combat, overlayOptions(),
				FontManager.getRunescapeBoldFont(), FontManager.getRunescapeSmallFont(),
				client, clientThread, this::timed, renderer, () -> current.running, video ->
				{
					if (video == null)
					{
						target.tell("couldn't load the models for that death.");
						return;
					}
					target.save(fileName, video, fps, maxMegabytes);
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
				: "can't record right now.");
		}
		else if ("plankreplayperf".equalsIgnoreCase(event.getCommand()))
		{
			saver.tell(cost.report(client.getFPS()));
		}
	}
}
