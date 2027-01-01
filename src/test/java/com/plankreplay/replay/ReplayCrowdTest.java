package com.plankreplay.replay;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

public class ReplayCrowdTest {
  private static final int PLAYER_X = 3200, ATTACKER = 1, BYSTANDER = 2;

  private static ReplayCapture.ActorData actor(int x, int frame) {
    ReplayCapture.ActorData actor = new ReplayCapture.ActorData();
    actor.x = x;
    actor.y = 3200;
    actor.seq = 100;
    actor.frame = frame;
    return actor;
  }

  /** One attacker beside the player and a crowd of bystanders, each in a new pose at every sample. */
  private static ReplayClip clip(int bystanders) {
    ReplayClip clip = new ReplayClip();
    clip.origin = new ReplayClip.Location(0, 0, PLAYER_X, 3200, null);
    clip.looks.add(new CacheRequest.Look());
    for (int time = 0; time <= ReplayClip.LENGTH; time += 100) {
      ReplayCapture.State state = new ReplayCapture.State();
      state.actor = actor(PLAYER_X, 0);
      state.hp = time < ReplayClip.BEFORE ? 50 : 0;
      clip.frames.add(new ReplayClip.Frame(time, 0, state));
      ReplayCrowd.Member[] members = new ReplayCrowd.Member[bystanders + 1];
      for (int i = 0; i < bystanders; i++)
        members[i] = new ReplayCrowd.Member(i + 2, BYSTANDER, actor(PLAYER_X + 18, time * 100 + i));
      members[bystanders] = new ReplayCrowd.Member(1, ATTACKER, actor(PLAYER_X + 2, time));
      clip.crowd.frames.add(new ReplayCrowd.Frame(time, members));
    }
    return clip;
  }

  private static List<CacheRequest.Pose> crowdPoses(ReplayClip clip) {
    List<CacheRequest.Pose> result = new ArrayList<>();
    for (CacheRequest.Pose pose : new ReplayScene(clip).assets().poses)
      if (pose.id >= ReplayScene.CROWD_MESH_START && pose.id < ReplayMeshId.FLOOR.key(0)) result.add(pose);
    return result;
  }

  private static void assertFightComesFirst(ReplayClip clip) {
    List<CacheRequest.Pose> poses = crowdPoses(clip);
    int samples = clip.crowd.frames.size();
    assertTrue(poses.subList(0, 2).stream().anyMatch(pose -> pose.npc == ATTACKER));
    assertTrue(poses.subList(0, 2).stream().anyMatch(pose -> pose.npc == BYSTANDER));
    assertEquals(samples, poses.stream().filter(pose -> pose.npc == ATTACKER).count());
    // Everyone has one pose, then comes the whole fight, starting from the death.
    assertTrue(poses.subList(2, samples + 1).stream().allMatch(pose -> pose.npc == ATTACKER));
    assertEquals(ReplayClip.BEFORE, poses.get(2).frame);
  }

  @Test public void aDistantCrowdNeverFreezesTheFight() {
    ReplayClip clip = clip(40);
    assertFightComesFirst(clip);
    assertEquals(ReplayScene.MAX_DENSE_POSES, crowdPoses(clip).size());
  }

  @Test public void aSmallCrowdKeepsEveryPose() {
    ReplayClip clip = clip(5);
    assertFightComesFirst(clip);
    assertEquals(6 * clip.crowd.frames.size(), crowdPoses(clip).size());
  }

  @Test public void onlyBystandersAreHiddenPastTheEdgeOfTheMap() {
    float[] centre = {20.5f, 20.5f}, chased = {-10, 20.5f};
    assertFalse(ReplayScene.stranded(40.5f, 0, centre));
    assertTrue(ReplayScene.stranded(41, 20, centre));
    assertTrue(ReplayScene.stranded(20, -.1f, centre));
    assertFalse(ReplayScene.stranded(-15, 20.5f, chased));
    assertTrue(ReplayScene.stranded(-25, 20.5f, chased));
  }
}
