package com.plankreplay;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import java.io.ByteArrayOutputStream;
import java.time.LocalDateTime;
import net.runelite.api.Client;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.util.Filepath;
import org.junit.Test;

public class ClipSaverTest
{
	@Test
	public void pluginDescriptorSetsInternalNameMatchingHubManifest()
	{
		PluginDescriptor descriptor = PlankReplayPlugin.class.getAnnotation(PluginDescriptor.class);
		assertNotNull(descriptor);
		assertEquals("plank-replay", descriptor.internalName());
	}

	@Test
	public void sanitizesPlayerNamesIntoSafeMp4FileNames()
	{
		LocalDateTime at = LocalDateTime.of(2026, 12, 31, 11, 30, 0);
		assertEquals("Zezima-2026-12-31_11-30-00.mp4", ClipSaver.fileNameFor("Zezima", at));
		assertEquals("Iron_Man-2026-12-31_11-30-00.mp4", ClipSaver.fileNameFor("Iron\u00A0Man", at));
		assertEquals("player-2026-12-31_11-30-00.mp4", ClipSaver.fileNameFor("   ", at));
		assertEquals("CON-2026-12-31_11-30-00.mp4", ClipSaver.fileNameFor("CON", at));
	}

	@Test
	public void encodesAndSavesClipThroughFilepath() throws Exception
	{
		Filepath directory = mock(Filepath.class);
		Filepath output = mock(Filepath.class);
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		when(directory.joinSegment("clip.mp4")).thenReturn(output);
		when(output.openOutputStream()).thenReturn(bytes);

		ClipSaver saver = new ClipSaver("Plank Replay", mock(Client.class), mock(ClientThread.class),
			() -> directory, () -> true);
		VideoSource source = new VideoSource()
		{
			@Override
			public int count()
			{
				return 1;
			}

			@Override
			public int width()
			{
				return 64;
			}

			@Override
			public int height()
			{
				return 64;
			}

			@Override
			public void read(int index, int[] argb)
			{
			}
		};

		saver.save("clip.mp4", source, 10, 20);

		verify(directory).createDirectories();
		verify(directory).joinSegment("clip.mp4");
		assertTrue(bytes.size() > 16);
		assertEquals("ftyp", new String(bytes.toByteArray(), 4, 4));
	}
}
