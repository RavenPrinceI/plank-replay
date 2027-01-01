package com.plankreplay.replay;

import com.plankreplay.VideoSource;
import com.plankreplay.combat.CombatRecord;
import com.plankreplay.combat.OverlayOptions;
import java.awt.Font;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.awt.image.Raster;
import java.util.concurrent.Executor;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.runelite.api.Client;
import net.runelite.client.callback.ClientThread;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Redraws a recorded clip in 3D, one video frame at a time. */
public final class ReplayVideo implements VideoSource {
  private static final Logger LOG = LoggerFactory.getLogger(ReplayVideo.class);
  private static final int[] RGB_MASKS = {0xff0000, 0xff00, 0xff};
  private final ReplayClip clip;
  private final int end;
  private final ReplayScene scene;
  private final ReplayRaster raster = new ReplayRaster();
  private final BufferedImage image;
  private final ReplayOverlay overlay;
  private final int fps;

  private ReplayVideo(ReplayClip clip, int fps, ReplayOverlay overlay) {
    this.clip = clip;
    this.end = clip.lastMoment();
    this.fps = fps;
    this.overlay = overlay;
    scene = new ReplayScene(clip);
    // Overlays are drawn straight onto the renderer's own pixels
    image = new BufferedImage(new java.awt.image.DirectColorModel(24, 0xff0000, 0xff00, 0xff),
        Raster.createPackedRaster(new DataBufferInt(raster.rgb, raster.rgb.length),
            ReplayRaster.WIDTH, ReplayRaster.HEIGHT, ReplayRaster.WIDTH, RGB_MASKS, null), false, null);
  }

  /**
   * Collects models from the game's cache, a couple of milliseconds per tick on the game thread, then hands over
   * the video on the worker. Gives null if the player's model could not be loaded.
   */
  public static void load(ReplayClip clip, boolean followCamera, int fps, CombatRecord.Snapshot combat,
      OverlayOptions options, Font bold, Font small, Client client, ClientThread game, FrameTimer cost,
      Executor worker, BooleanSupplier running, Consumer<ReplayVideo> done) {
    clip.followCamera = followCamera;
    worker.execute(() -> {
      ReplayVideo video;
      CacheRequest request;
      try {
        video = new ReplayVideo(clip, fps, new ReplayOverlay(options, combat, bold, small));
        request = video.scene.assets();
      } catch (RuntimeException e) {
        LOG.warn("Unable to prepare death replay", e);
        done.accept(null);
        return;
      }
      InventoryIcons items = new InventoryIcons(client, combat, running, System::nanoTime);
      video.overlay.items(items);
      game.invokeLater(() -> {
        if (options.isShowInventory() && !cost.time(items)) return false;
        AssetJob job = new AssetJob(client, new SceneAssets(video.scene, worker, running, () -> {
          try {
            video.scene.prepareFlights();
            done.accept(video.scene.hasPlayerModel() ? video : null);
          } catch (RuntimeException e) {
            LOG.warn("Unable to finalize death replay", e);
            done.accept(null);
          }
        }), request);
        game.invokeLater(() -> cost.time(job));
        return true;
      });
    });
  }

  /** Runs a step and records how long it held up the game. */
  public interface FrameTimer {
    boolean time(BooleanSupplier step);
  }

  @Override public int width() { return ReplayRaster.WIDTH; }

  @Override public int height() { return ReplayRaster.HEIGHT; }

  @Override public int count() { return Math.max(1, (end - clip.availableFrom) * fps / 1000); }

  @Override public void read(int index, int[] argb) {
    int time = (int) Math.min(end, clip.availableFrom + index * 1000L / fps);
    scene.renderPixels(raster, time);
    overlay.draw(image, clip, end, time);
    System.arraycopy(raster.rgb, 0, argb, 0, argb.length);
  }
}
