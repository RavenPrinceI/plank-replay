package com.plankreplay;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import java.io.ByteArrayOutputStream;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.function.IntConsumer;
import net.runelite.api.Client;
import net.runelite.api.IndexedObjectSet;
import net.runelite.api.NPC;
import net.runelite.api.NPCComposition;
import net.runelite.api.Player;
import net.runelite.api.WorldType;
import net.runelite.api.WorldView;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.util.Filepath;
import okhttp3.HttpUrl;
import org.junit.Test;

public class ClipSaverTest
{
	private static VideoSource stubVideo()
	{
		return new VideoSource()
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
	}

	private static NPC mockNpc(String name, WorldPoint loc, Player interacting, boolean follower, int combatLevel)
	{
		NPC npc = mock(NPC.class);
		NPCComposition comp = mock(NPCComposition.class);
		when(npc.getName()).thenReturn(name);
		when(npc.getWorldLocation()).thenReturn(loc);
		when(npc.getInteracting()).thenReturn(interacting);
		when(npc.getTransformedComposition()).thenReturn(comp);
		when(comp.isInteractible()).thenReturn(true);
		when(comp.isFollower()).thenReturn(follower);
		when(comp.getCombatLevel()).thenReturn(combatLevel);
		return npc;
	}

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
			mock(WebhookSender.class), () -> directory, () -> true);
		saver.deliver("clip.mp4", "msg", Collections.emptyList(), true, stubVideo(), 10, 19);

		verify(directory).createDirectories();
		verify(directory).joinSegment("clip.mp4");
		assertTrue(bytes.size() > 16);
		assertEquals("ftyp", new String(bytes.toByteArray(), 4, 4));
	}

	@Test
	public void uploadsEvenIfLocalSaveFails()
	{
		WebhookSender sender = mock(WebhookSender.class);
		ClipSaver saver = new ClipSaver("Plank Replay", mock(Client.class), mock(ClientThread.class), sender,
			() ->
			{
				throw new IllegalArgumentException("simulated failure");
			},
			() -> true);
		HttpUrl url = HttpUrl.get("https://discord.com/api/webhooks/123456/token_abc");

		saver.deliver("clip.mp4", "Zezima was killed by Obor", Collections.singletonList(url), true, stubVideo(), 10, 19);

		verify(sender).send(eq(url), eq("Zezima was killed by Obor"), eq("clip.mp4"), any(byte[].class), any());
	}

	@Test
	public void savesFallbackCopyLocallyWhenDiscordUploadFails() throws Exception
	{
		Filepath directory = mock(Filepath.class);
		Filepath output = mock(Filepath.class);
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		when(directory.joinSegment("clip.mp4")).thenReturn(output);
		when(output.openOutputStream()).thenReturn(bytes);

		WebhookSender sender = mock(WebhookSender.class);
		doAnswer(inv ->
		{
			IntConsumer done = inv.getArgument(4);
			done.accept(WebhookSender.NETWORK_ERROR);
			return null;
		}).when(sender).send(any(), any(), any(), any(), any());

		ClipSaver saver = new ClipSaver("Plank Replay", mock(Client.class), mock(ClientThread.class), sender,
			() -> directory, () -> true);
		HttpUrl url = HttpUrl.get("https://discord.com/api/webhooks/123456/token_abc");

		saver.deliver("clip.mp4", "msg", Collections.singletonList(url), false, stubVideo(), 10, 19);

		verify(directory).createDirectories();
		assertTrue(bytes.size() > 16);
	}

	@Test
	@SuppressWarnings("unchecked")
	public void killerOfIgnoresPetsAndNonPvpFollowersAndPicksCombatBoss()
	{
		Client client = mock(Client.class);
		WorldView view = mock(WorldView.class);
		Player self = mock(Player.class);
		Player friend = mock(Player.class);
		when(self.getWorldLocation()).thenReturn(new WorldPoint(3200, 3200, 0));
		when(friend.getName()).thenReturn("Friend");
		when(friend.getWorldLocation()).thenReturn(new WorldPoint(3201, 3200, 0));
		when(friend.getInteracting()).thenReturn(self);

		NPC pet = mockNpc("Vorki", new WorldPoint(3200, 3201, 0), self, true, 0);
		NPC boss = mockNpc("Corrupted Hunllef", new WorldPoint(3208, 3200, 0), self, false, 894);
		NPC banker = mockNpc("Banker", new WorldPoint(3200, 3201, 0), null, false, 0);
		when(self.getInteracting()).thenReturn(banker);

		IndexedObjectSet<NPC> npcs = mock(IndexedObjectSet.class);
		IndexedObjectSet<Player> players = mock(IndexedObjectSet.class);
		when(npcs.stream()).thenAnswer(inv -> Arrays.asList(pet, boss).stream());
		when(players.stream()).thenAnswer(inv -> Arrays.asList(self, friend).stream());
		doReturn(npcs).when(view).npcs();
		doReturn(players).when(view).players();
		when(client.getTopLevelWorldView()).thenReturn(view);
		when(client.getWorldType()).thenReturn(EnumSet.noneOf(WorldType.class));
		when(client.getVarbitValue(VarbitID.INSIDE_WILDERNESS)).thenReturn(0);

		assertEquals(boss, PlankReplayPlugin.killerOf(client, self));

		// Inside Wilderness, an attacking player is detected.
		when(client.getVarbitValue(VarbitID.INSIDE_WILDERNESS)).thenReturn(1);
		assertEquals(friend, PlankReplayPlugin.killerOf(client, self));

		// With no combat attackers, a non-combat interacting target (like a banker) is ignored.
		when(client.getVarbitValue(VarbitID.INSIDE_WILDERNESS)).thenReturn(0);
		when(npcs.stream()).thenAnswer(inv -> Collections.singletonList(pet).stream());
		assertNull(PlankReplayPlugin.killerOf(client, self));
	}

	@Test
	public void formatMessageReplacesPlaceholdersAndBoundsLength()
	{
		assertEquals("Zezima died to Obor on W302",
			PlankReplayPlugin.formatMessage("%USERNAME% died to %KILLER% on W%WORLD%", "Zezima", "Obor", 302));
		String longTemplate = "x".repeat(2500);
		assertEquals(2000, PlankReplayPlugin.formatMessage(longTemplate, "Zezima", "Obor", 302).length());
	}
}
