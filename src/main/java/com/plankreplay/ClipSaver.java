package com.plankreplay;

import java.io.IOException;
import java.io.OutputStream;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.function.BooleanSupplier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.util.Filepath;

/** Encodes a 3D death replay to MP4 and saves it locally inside RuneLite's plugin data folder. */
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
	void save(String fileName, VideoSource source, int fps, int maxMegabytes)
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

		if (write(fileName, video))
		{
			tell("saved clip " + fileName + " in your RuneLite plugin data folder.");
		}
		else
		{
			tell("couldn't save the death clip locally.");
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
