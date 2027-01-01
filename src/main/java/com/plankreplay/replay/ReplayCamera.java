package com.plankreplay.replay;

import static com.plankreplay.replay.ReplayMotion.angle;
import static com.plankreplay.replay.ReplayMotion.mix;

import lombok.AllArgsConstructor;
import net.runelite.api.Client;
import net.runelite.api.Perspective;
import net.runelite.api.Player;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;

/** Where the player was looking from, and how far they were zoomed in. */
@AllArgsConstructor
final class ReplayCamera {
  /** The view is centred on the player, this far above their feet. */
  static final int FOCUS_HEIGHT = 95;
  private static final int STEADY_PITCH = 320, STEADY_DISTANCE = 1600;
  /** Zoom for when the game has no usable viewport. */
  private static final float DEFAULT_FOCAL = 828;
  private static final int NEAREST = 200, FURTHEST = 8000;
  /** Angles are JAU11, like actor headings. */
  final float yaw, pitch;
  /** Depth of the player from the camera, in local units. */
  final float distance;
  /** Pixels in the video that one local unit covers at a depth of one. */
  final float focal;

  static ReplayCamera capture(Client client, Player player) {
    return new ReplayCamera(replayAngle(client.getCameraYaw()), replayAngle(client.getCameraPitch()),
        distance(client, player), focal(client));
  }

  /** A fixed view facing north, at the zoom the player was using. */
  static ReplayCamera steady(ReplayCamera player) {
    return new ReplayCamera(0, STEADY_PITCH, STEADY_DISTANCE, player.focal);
  }

  ReplayCamera towards(ReplayCamera next, float t) {
    return new ReplayCamera(angle(yaw, next.yaw, t), angle(pitch, next.pitch, t),
        mix(distance, next.distance, t), mix(focal, next.focal, t));
  }

  // RuneLite exposes camera angles in JAU14. Actor headings and the replay format use JAU11.
  private static int replayAngle(int angle14) {
    return (angle14 & 16383) >>> 3;
  }

  /** Fits everything in the player's viewport into the video, whatever its shape. */
  private static float focal(Client client) {
    int scale = client.getScale(), width = client.getViewportWidth(), height = client.getViewportHeight();
    if (scale <= 0 || width <= 0 || height <= 0) return DEFAULT_FOCAL;
    return scale * Math.min((float) ReplayRaster.WIDTH / width, (float) ReplayRaster.HEIGHT / height);
  }

  // The game moves its camera back as the pitch rises and the window grows, so measure it.
  private static float distance(Client client, Player player) {
    LocalPoint at = player.getLocalLocation();
    // A detached camera says nothing about the player, and a boat has coordinates of its own.
    WorldView world = player.getWorldView();
    if (at == null || client.getCameraMode() != 0 || world == null || !world.isTopLevel()) return STEADY_DISTANCE;
    double yaw = client.getCameraYaw() * Perspective.UNIT / 8, pitch = client.getCameraPitch() * Perspective.UNIT / 8;
    double x = at.getX() - client.getCameraX(), y = at.getY() - client.getCameraY();
    double z = Perspective.getTileHeight(client, at, world.getPlane()) - FOCUS_HEIGHT
        - client.getCameraZ();
    double depth = (y * Math.cos(yaw) - x * Math.sin(yaw)) * Math.cos(pitch) + z * Math.sin(pitch);
    return depth >= NEAREST && depth <= FURTHEST ? (float) depth : STEADY_DISTANCE;
  }
}
