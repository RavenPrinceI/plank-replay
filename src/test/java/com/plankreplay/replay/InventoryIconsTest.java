package com.plankreplay.replay;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.plankreplay.combat.CombatRecord;
import com.plankreplay.combat.OverlayOptions;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicLong;
import net.runelite.api.Client;
import net.runelite.api.SpritePixels;
import org.junit.Test;

public class InventoryIconsTest {
  private static final int SHARK = 385, RUNES = 560, RED = 0xFFFF0000, BLUE = 0xFF0000FF;
  private final Client client = mock(Client.class);
  private final AtomicLong clock = new AtomicLong();

  private static SpritePixels sprite(int width, int height, int colour) {
    BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
    for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) image.setRGB(x, y, colour);
    SpritePixels sprite = mock(SpritePixels.class);
    when(sprite.toBufferedImage()).thenReturn(image);
    return sprite;
  }

  private void gameDraws(int id, SpritePixels first, SpritePixels... then) {
    when(client.createItemSprite(eq(id), anyInt(), anyInt(), anyInt(), anyInt(), anyBoolean(), anyInt()))
        .thenReturn(first, then);
  }

  private static CombatRecord.Snapshot carrying(int[]... perTick) {
    CombatRecord.TickSample[] ticks = new CombatRecord.TickSample[perTick.length];
    for (int i = 0; i < ticks.length; i++) ticks[i] = new CombatRecord.TickSample(i * 600, null, "", perTick[i]);
    return new CombatRecord.Snapshot(Arrays.asList(ticks), Collections.emptyList());
  }

  private InventoryIcons items(CombatRecord.Snapshot combat) {
    SpritePixels[] background = {sprite(190, 261, 0xFF3E3529)};
    when(client.getSprites(any(), anyInt(), anyInt())).thenReturn(background);
    return new InventoryIcons(client, combat, () -> true, clock::get);
  }

  @Test public void drawsEachDifferentIconOnceAndWaitsForModels() {
    SpritePixels shark = sprite(36, 32, RED), runes = sprite(36, 32, BLUE);
    gameDraws(SHARK, null, shark);
    gameDraws(RUNES, runes);
    InventoryIcons items = items(carrying(new int[] {SHARK, 1, SHARK, 1, RUNES, 50}, new int[] {SHARK, 1, -1, 0, RUNES, 48}));
    assertFalse("the shark is not in memory yet", items.getAsBoolean());
    assertTrue(items.getAsBoolean());
    assertNotNull(items.icon(SHARK, 1));
    assertNotNull(items.icon(RUNES, 48));
    assertNull(items.icon(RUNES, 49));
    verify(client, times(2)).createItemSprite(eq(SHARK), anyInt(), anyInt(), anyInt(), anyInt(), anyBoolean(), anyInt());
  }

  @Test public void givesUpOnAnItemThatNeverLoads() {
    InventoryIcons items = items(carrying(new int[] {SHARK, 1}));
    assertFalse(items.getAsBoolean());
    clock.addAndGet(4_000_000_000L);
    assertTrue(items.getAsBoolean());
  }

  @Test public void theVideoShowsTheInventoryAsItWas() {
    SpritePixels shark = sprite(36, 32, RED);
    gameDraws(SHARK, shark);
    CombatRecord.Snapshot combat = carrying(new int[] {SHARK, 1, SHARK, 1}, new int[] {SHARK, 1, -1, 0});
    InventoryIcons items = items(combat);
    assertTrue(items.getAsBoolean());
    BufferedImage before = draw(combat, items, true, 300), after = draw(combat, items, true, 700);
    int x = 960 - 10 - 190 + 16 + 18, y = 540 - 40 - 10 - 261 + 8 + 16;
    assertEquals(RED, before.getRGB(x, y));
    assertEquals(RED, before.getRGB(x + 42, y));
    assertEquals(RED, after.getRGB(x, y));
    int backdrop = after.getRGB(x + 42, y) >> 16 & 0xFF;
    assertTrue("the second shark was eaten, and the scene shows through", backdrop > 0 && backdrop < 0x3E);
    assertEquals("turned off", 0xFF000000, draw(combat, items, false, 300).getRGB(x, y));
  }

  private static BufferedImage draw(CombatRecord.Snapshot combat, InventoryIcons items, boolean on, int time) {
    BufferedImage image = new BufferedImage(960, 540, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = image.createGraphics();
    ReplayOverlay overlay = new ReplayOverlay(new OverlayOptions(false, false, false, false, on), combat, null, null);
    overlay.items(items);
    overlay.draw(g, 960, 540, t -> 50, 99, 50, 77, 0, 10000, 13000, time);
    g.dispose();
    return image;
  }
}
