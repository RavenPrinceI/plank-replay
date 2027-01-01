package com.plankreplay.replay;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import net.runelite.api.Client;
import net.runelite.api.Constants;
import net.runelite.api.Perspective;
import net.runelite.api.Player;
import net.runelite.api.Point;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import org.junit.Before;
import org.junit.Test;

public class ReplayCameraTest {
  private static final int X = 50 * 128 + 64, Y = 48 * 128 + 64, GROUND = -240;
  private final Client client = mock(Client.class);
  private final Player player = mock(Player.class);
  private final WorldView world = mock(WorldView.class);

  @Before public void standOnFlatGround() {
    int[][][] heights = new int[4][Constants.SCENE_SIZE + 1][Constants.SCENE_SIZE + 1];
    for (int[][] plane : heights) for (int[] row : plane) java.util.Arrays.fill(row, GROUND);
    when(world.getId()).thenReturn(WorldView.TOPLEVEL);
    when(world.isTopLevel()).thenReturn(true);
    when(world.getTileHeights()).thenReturn(heights);
    when(world.getTileSettings()).thenReturn(new byte[4][Constants.SCENE_SIZE][Constants.SCENE_SIZE]);
    when(world.getSizeX()).thenReturn(Constants.SCENE_SIZE);
    when(world.getSizeY()).thenReturn(Constants.SCENE_SIZE);
    when(world.getTileHeight(anyInt(), anyInt(), anyInt())).thenReturn(GROUND);
    when(client.getTopLevelWorldView()).thenReturn(world);
    when(client.getWorldView(anyInt())).thenReturn(world);
    when(client.getTileHeights()).thenReturn(heights);
    when(client.getTileSettings()).thenReturn(new byte[4][Constants.SCENE_SIZE][Constants.SCENE_SIZE]);
    when(player.getWorldView()).thenReturn(world);
    when(player.getLocalLocation()).thenReturn(new LocalPoint(X, Y, WorldView.TOPLEVEL));
  }

  /** Puts the game's camera where it orbits the player. Angles are JAU14. */
  private void look(int yaw, int pitch, int distance, int scale, int width, int height) {
    double y = yaw * Math.PI / 8192, p = pitch * Math.PI / 8192;
    when(client.getCameraYaw()).thenReturn(yaw);
    when(client.getCameraPitch()).thenReturn(pitch);
    when(client.getCameraX()).thenReturn((int) Math.round(X + distance * Math.cos(p) * Math.sin(y)));
    when(client.getCameraY()).thenReturn((int) Math.round(Y - distance * Math.cos(p) * Math.cos(y)));
    when(client.getCameraZ()).thenReturn(
        (int) Math.round(GROUND - ReplayCamera.FOCUS_HEIGHT - distance * Math.sin(p)));
    when(client.getScale()).thenReturn(scale);
    when(client.getViewportWidth()).thenReturn(width);
    when(client.getViewportHeight()).thenReturn(height);
  }

  /** Everything must land where the game itself drew it, scaled to the size of the video. */
  private void assertMatchesTheGame() {
    ReplayCamera camera = ReplayCamera.capture(client, player);
    ReplayRaster raster = new ReplayRaster();
    raster.reset(X / 128f, Y / 128f, -GROUND + ReplayCamera.FOCUS_HEIGHT,
        camera.yaw, camera.pitch, camera.distance, camera.focal);
    int width = client.getViewportWidth(), height = client.getViewportHeight();
    float fit = Math.min(960f / width, 540f / height);
    int compared = 0;
    for (int dx = -12; dx <= 12; dx += 3) {
      for (int dy = -12; dy <= 12; dy += 3) {
        Point game = Perspective.localToCanvas(client, X + dx * 128, Y + dy * 128, GROUND);
        if (game == null || game.getX() < 0 || game.getX() >= width || game.getY() < 0 || game.getY() >= height)
          continue;
        float[] video = raster.project(X + dx * 128, Y + dy * 128, -GROUND);
        assertEquals((game.getX() - width / 2f) * fit, video[0] - 480, 3);
        assertEquals((game.getY() - height / 2f) * fit, video[1] - 270, 3);
        assertTrue(video[0] >= -3 && video[0] <= 963 && video[1] >= -3 && video[1] <= 543);
        compared++;
      }
    }
    assertTrue(compared >= 4);
  }

  @Test public void matchesAZoomedOutResizableClient() {
    look(1024, 2792, 1950, 550, 1775, 1089);
    assertMatchesTheGame();
  }

  @Test public void matchesAZoomedInClient() {
    look(9000, 1500, 1160, 1400, 1920, 1080);
    assertMatchesTheGame();
  }

  @Test public void matchesFixedMode() {
    look(5000, 2200, 1425, 512, 512, 334);
    assertMatchesTheGame();
  }

  @Test public void showsTheWholeWidthOfAnUltrawideClient() {
    look(12_000, 3064, 2400, 900, 3440, 1440);
    assertMatchesTheGame();
  }

  @Test public void matchesALookStraightDown() {
    look(0, 4096, 2136, 700, 1600, 900);
    assertMatchesTheGame();
  }

  @Test public void theSteadyViewKeepsThePlayersZoom() {
    look(1024, 2792, 1950, 550, 1775, 1089);
    ReplayCamera steady = ReplayCamera.steady(ReplayCamera.capture(client, player));
    assertEquals(0, steady.yaw, 0);
    assertEquals(550 * 540 / 1089f, steady.focal, .01f);
  }

  @Test public void zoomingIsSmoothBetweenSamples() {
    ReplayCamera halfway = new ReplayCamera(2040, 300, 1500, 400).towards(new ReplayCamera(8, 400, 1700, 600), .5f);
    assertEquals(0, halfway.yaw % 2048, .01f);
    assertEquals(350, halfway.pitch, .01f);
    assertEquals(1600, halfway.distance, .01f);
    assertEquals(500, halfway.focal, .01f);
  }

  @Test public void aDetachedCameraKeepsThePlayerAtANormalDistance() {
    look(1024, 2792, 7000, 550, 1775, 1089);
    when(client.getCameraMode()).thenReturn(1);
    assertEquals(1600, ReplayCamera.capture(client, player).distance, 0);
  }

  @Test public void survivesAClientWithoutAViewport() {
    look(0, 2792, 1950, 0, 0, 0);
    assertTrue(ReplayCamera.capture(client, player).focal > 0);
  }

  @Test public void nobodyStandsPastTheEdgeOfTheMap() {
    assertTrue(ReplayGround.contains(0, 40.9f));
    assertTrue(ReplayGround.contains(ReplayGround.RADIUS + .5f, ReplayGround.RADIUS + .5f));
    assertFalse(ReplayGround.contains(-.1f, 20));
    assertFalse(ReplayGround.contains(20, ReplayGround.SIDE));
  }
}
