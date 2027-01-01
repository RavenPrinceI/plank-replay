package com.plankreplay.replay;

import com.plankreplay.combat.CombatRecord;
import java.awt.image.BufferedImage;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;
import net.runelite.api.Client;
import net.runelite.api.Constants;
import net.runelite.api.SpritePixels;
import net.runelite.api.gameval.SpriteID;
import net.runelite.api.widgets.ItemQuantityMode;

/** Draws the clip's inventory icons with the game's own renderer, a little per tick on the game thread. */
final class InventoryIcons implements BooleanSupplier {
  private static final long SLICE_NANOS = 2_000_000L, PATIENCE_NANOS = 3_000_000_000L;
  /** A stack that counts down needs an icon per size, so keep a limit on them. */
  private static final int MAX_ICONS = 256;
  private final Client client;
  private final BooleanSupplier running;
  private final LongSupplier clock;
  private final long deadline;
  private final Deque<Long> wanted;
  private final Map<Long, BufferedImage> icons = new HashMap<>();
  private BufferedImage background;

  InventoryIcons(Client client, CombatRecord.Snapshot combat, BooleanSupplier running, LongSupplier clock) {
    this.client = client;
    this.running = running;
    this.clock = clock;
    deadline = clock.getAsLong() + PATIENCE_NANOS;
    Set<Long> keys = new LinkedHashSet<>();
    for (CombatRecord.TickSample tick : combat.getTicks()) {
      int[] items = tick.getItems();
      for (int i = 0; items != null && i < items.length && keys.size() < MAX_ICONS; i += 2)
        if (items[i] >= 0) keys.add(key(items[i], items[i + 1]));
    }
    wanted = new ArrayDeque<>(keys);
  }

  private static long key(int id, int quantity) { return (long) id << 32 | quantity; }

  /** Null if there is none. */
  BufferedImage icon(int id, int quantity) { return icons.get(key(id, quantity)); }

  /** The inventory's own backdrop, or null if it could not be loaded. */
  BufferedImage background() { return background; }

  /** True once everything is drawn, or there is no point in waiting for the rest. */
  @Override public boolean getAsBoolean() {
    long slice = clock.getAsLong() + SLICE_NANOS;
    if (!running.getAsBoolean() || clock.getAsLong() > deadline) return true;
    if (background == null) {
      SpritePixels[] sprites = client.getSprites(client.getIndexSprites(), SpriteID.SIDE_BACKGROUND, 0);
      if (sprites != null && sprites.length > 0 && sprites[0] != null) background = sprites[0].toBufferedImage();
    }
    for (int left = wanted.size(); left > 0 && clock.getAsLong() < slice; left--) {
      long key = wanted.removeFirst();
      SpritePixels sprite = client.createItemSprite((int) (key >> 32), (int) key, 1,
          SpritePixels.DEFAULT_SHADOW_COLOR, ItemQuantityMode.STACKABLE, false, Constants.CLIENT_DEFAULT_ZOOM);
      if (sprite == null) wanted.addLast(key); // Its model is not in memory yet
      else icons.put(key, sprite.toBufferedImage());
    }
    return wanted.isEmpty() && background != null;
  }
}
