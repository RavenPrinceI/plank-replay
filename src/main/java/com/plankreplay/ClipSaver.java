package com.plankreplay;

import java.io.IOException;
import java.io.OutputStream;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.function.BooleanSupplier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.util.Filepath;
import okhttp3.HttpUrl;

/** Encodes a 3D death replay to MP4, saves it locally, and optionally posts it to Discord webhooks. */
@Slf4j
@RequiredArgsConstructor
class ClipSaver
{
	interface Folder
	{
		Filepath get() throws IOException;
	}

	private static final long MEGABYTE = 1024 * 1024;
	private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");

	private final String plugin;
	private final Client client;
	private final ClientThread clientThread;
	private final WebhookSender sender;
	private final Folder folder;
	private final BooleanSupplier running;

	static String fileNameFor(String playerName, LocalDateTime at)
	{
		String safe = (playerName == null ? "" : playerName).replaceAll("[^A-Za-z0-9-]", "_").replaceAll("^_+|_+$", "");
		if (safe.isEmpty())
		{
			safe = "player";
		}
		return safe + "-" + FILE_TIME.format(at) + ".mp4";
	}

	/** Slow; call on a background thread. */
	void deliver(String fileName, String message, List<HttpUrl> webhookUrls, boolean saveLocally,
		VideoSource source, int fps, int maxMegabytes)
	{
		byte[] video;
		long started = System.nanoTime();
		try
		{
			video = ClipEncoder.encode(source, fps, maxMegabytes * MEGABYTE, () -> !running.getAsBoolean());
		}
		catch (IOException | RuntimeException e)
		{
			log.warn("Unable to encode death clip", e);
			video = null;
		}
		if (!running.getAsBoolean())
		{
			return;
		}
		if (video == null)
		{
			tell("couldn't encode a video of that death.");
			return;
		}
		log.debug("{}: {} bytes in {} ms", plugin, video.length, (System.nanoTime() - started) / 1_000_000);

		boolean saved = saveLocally && write(fileName, video);
		if (saveLocally)
		{
			tell(saved
				? "saved clip " + fileName + " in your RuneLite plugin data folder."
				: "couldn't save the death clip locally.");
		}
		if (webhookUrls.isEmpty())
		{
			return;
		}

		byte[] clip = video;
		for (HttpUrl url : webhookUrls)
		{
			sender.send(url, message, fileName, clip, status ->
			{
				if (status == WebhookSender.OK)
				{
					tell("clip posted to Discord.");
					return;
				}
				boolean kept = saved || write(fileName, clip);
				tell("Discord upload failed (" + reason(status) + ")."
					+ (kept ? " The clip was saved in the plugin's data folder." : ""));
			});
		}
	}

	private static String reason(int status)
	{
		switch (status)
		{
			case WebhookSender.NETWORK_ERROR:
				return "couldn't reach Discord";
			case 401:
			case 404:
				return "the webhook URL is wrong or was deleted";
			case 413:
				return "too big, lower Max file size in the settings";
			default:
				return "HTTP " + status;
		}
	}

	private boolean write(String fileName, byte[] clip)
	{
		try
		{
			Filepath directory = folder.get();
			directory.createDirectories();
			try (OutputStream out = directory.joinSegment(fileName).openOutputStream())
			{
				out.write(clip);
			}
			return true;
		}
		catch (IOException | RuntimeException e)
		{
			log.warn("Unable to save death clip", e);
			return false;
		}
	}

	/** Shows a game message, from any thread. */
	void tell(String message)
	{
		clientThread.invokeLater(() ->
		{
			if (client.getGameState() == GameState.LOGGED_IN)
			{
				client.addChatMessage(ChatMessageType.GAMEMESSAGE, "", plugin + ": " + message, null);
			}
		});
	}
}
