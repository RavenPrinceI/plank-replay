package com.plankreplay.combat;

import java.util.HashMap;
import java.util.Map;
import net.runelite.api.HeadIcon;
import net.runelite.api.HitsplatID;

/**
 * Classifies OSRS attack styles from hitsplat types, PvP animations/projectiles, and major PvM boss attacks.
 * Used strictly post-death for replay recaps; never gives live combat hints.
 */
public final class CombatStyles
{
	private static final Map<Integer, CombatRecord.AttackStyle> PLAYER_ANIMS = new HashMap<>();
	private static final Map<Integer, CombatRecord.AttackStyle> PLAYER_PROJECTILES = new HashMap<>();
	private static final Map<Integer, CombatRecord.AttackStyle> NPC_PROJECTILES = new HashMap<>();
	private static final Map<Integer, CombatRecord.AttackStyle> NPC_ANIMS = new HashMap<>();
	private static final Map<Integer, String> HAZARD_NPCS = new HashMap<>();

	static
	{
		// PvP melee animations (whip, scim, fang, rapier, dds, claws, godswords, voidwaker, gmaul, mauls, dharok, scythe, etc.)
		putAll(PLAYER_ANIMS, CombatRecord.AttackStyle.MELEE,
			381, 386, 390, 393, 395, 400, 401, 406, 407, 412, 414, 419, 422, 423, 428, 440,
			1062, 1067, 1378, 1658, 1665, 1667, 2066, 2067, 2078, 245, 2890, 3297, 3298,
			5865, 6147, 7045, 7054, 7055, 7514, 7515, 7516, 7638, 7639, 7640, 7641, 7642, 7643, 7644, 7645,
			8056, 8145, 8288, 8289, 8290, 9471, 10172, 10173, 10427, 10501, 11124, 11138, 11275);

		// PvP ranged animations (bows, crossbows, ballista, blowpipe, knives/darts, atlatl, chins)
		putAll(PLAYER_ANIMS, CombatRecord.AttackStyle.RANGED,
			426, 1074, 2075, 4230, 5061, 7218, 7521, 7552, 7555, 7617, 7618, 8194, 8195,
			9166, 9168, 929, 9858, 10656, 11057);

		// PvP magic animations (standard, ancient barrage/blitz/burst, powered staves, god spells, entangle/tb, arceuus)
		putAll(PLAYER_ANIMS, CombatRecord.AttackStyle.MAGIC,
			711, 716, 718, 724, 727, 729, 811, 1162, 1167, 1978, 1979, 7855, 8532, 8972, 9493, 11423, 11430);

		// PvP projectiles (bolts, arrows, javelins, knives, darts, spells)
		putAll(PLAYER_PROJECTILES, CombatRecord.AttackStyle.RANGED,
			10, 11, 12, 13, 15, 16, 17, 27, 28, 212, 213, 214, 215, 216, 217, 218, 219,
			226, 227, 228, 229, 230, 231, 232, 233, 249, 250, 1043, 1099, 1101, 1102, 1103,
			1120, 1122, 1301, 1302, 1303, 1304, 1305, 1306, 1320, 1384, 1468, 1574, 1611, 1887, 1888, 2007, 2796);
		putAll(PLAYER_PROJECTILES, CombatRecord.AttackStyle.MAGIC,
			91, 94, 97, 100, 118, 121, 124, 127, 130, 133, 136, 139, 145, 148, 151, 156, 159, 162, 165,
			178, 180, 181, 360, 362, 366, 368, 374, 376, 380, 384, 386, 390, 1252, 1456, 1459, 1462, 1465,
			1539, 1540, 1591, 1596, 1764, 1765, 2126, 2331);

		// Major PvM boss projectiles
		// Corrupted & Crystalline Hunllef (magic, prayer-disable magic, range)
		putAll(NPC_PROJECTILES, CombatRecord.AttackStyle.MAGIC,
			1707, 1708, 1713, 1714, // Hunllef magic & prayer-off magic
			1046,                   // Zulrah magic
			1479, 1471, 393,        // Vorkath magic / pink / dragonfire
			1225, 1200,             // K'ril / Kree'arra magic
			1339, 1341, 1343, 1345, // CoX Olm magic & prayer orbs
			1580, 1604,             // ToB Verzik / Sotetseg magic
			2176, 2177, 2187,       // ToA Zebak / Wardens magic
			2489, 2445,             // DT2 Leviathan / Whisperer magic
			1662, 1242, 2640, 2329, // Hydra / Cerberus / Scurrius / Muspah magic
			1380, 448);             // Inferno Mager / Jad magic

		putAll(NPC_PROJECTILES, CombatRecord.AttackStyle.RANGED,
			1711, 1712,             // Hunllef range
			1044,                   // Zulrah range
			1477,                   // Vorkath range
			1202, 1199,             // Graardor / Kree'arra range
			1340,                   // CoX Olm range
			1583, 1607,             // ToB Verzik / Sotetseg range
			2178, 2179, 2181,       // ToA Zebak / Wardens range
			2487, 2444,             // DT2 Leviathan / Whisperer range
			1663, 1245, 2642, 2327, // Hydra / Cerberus / Scurrius / Muspah range
			1378, 451);             // Inferno Ranger / Jad range

		putAll(NPC_PROJECTILES, CombatRecord.AttackStyle.MELEE,
			2488,                   // Leviathan melee boulder
			1248);                  // Cerberus melee ghost

		putAll(NPC_PROJECTILES, CombatRecord.AttackStyle.HAZARD,
			1481, 1482, 1483,       // Vorkath fireball / acid / spawn
			1375);                  // Zuk ball

		// Major PvM boss attack animations
		putAll(NPC_ANIMS, CombatRecord.AttackStyle.MAGIC,
			2656, 7592,             // TzTok-Jad / JalTok-Jad magic
			6970,                   // Commander Zilyana magic
			8418);                  // Hunllef attack (disambiguated by projectile when present)
		putAll(NPC_ANIMS, CombatRecord.AttackStyle.RANGED,
			2652, 7593);            // TzTok-Jad / JalTok-Jad range
		putAll(NPC_ANIMS, CombatRecord.AttackStyle.MELEE,
			2655, 7590,             // Jad melee
			7018, 6948, 6967,       // Graardor / K'ril / Zilyana melee
			8420);                  // Hunllef trample/stomp

		// Known hazard NPCs (e.g. Gauntlet tornadoes)
		HAZARD_NPCS.put(9025, "Tornado");
		HAZARD_NPCS.put(9039, "Corrupted Tornado");
	}

	private CombatStyles()
	{
	}

	private static void putAll(Map<Integer, CombatRecord.AttackStyle> map, CombatRecord.AttackStyle style, int... ids)
	{
		for (int id : ids)
		{
			map.put(id, style);
		}
	}

	public static String dotLabel(int hitsplatType)
	{
		switch (hitsplatType)
		{
			case HitsplatID.POISON:
				return "Poison";
			case HitsplatID.VENOM:
				return "Venom";
			case HitsplatID.BURN:
				return "Burn";
			case HitsplatID.BLEED:
				return "Bleed";
			case HitsplatID.CORRUPTION:
				return "Corruption";
			case HitsplatID.DISEASE:
				return "Disease";
			case HitsplatID.DOOM:
				return "Doom";
			default:
				return null;
		}
	}

	public static boolean isHealHitsplat(int hitsplatType)
	{
		return hitsplatType == HitsplatID.HEAL;
	}

	public static boolean isBlockedHitsplat(int hitsplatType)
	{
		return hitsplatType == HitsplatID.BLOCK_ME || hitsplatType == HitsplatID.BLOCK_OTHER;
	}

	public static CombatRecord.AttackStyle fromPlayerAnimation(int animationId)
	{
		return PLAYER_ANIMS.getOrDefault(animationId, CombatRecord.AttackStyle.UNKNOWN);
	}

	public static CombatRecord.AttackStyle fromPlayerProjectile(int projectileId)
	{
		return PLAYER_PROJECTILES.getOrDefault(projectileId, CombatRecord.AttackStyle.UNKNOWN);
	}

	public static CombatRecord.AttackStyle fromNpcProjectile(int projectileId)
	{
		return NPC_PROJECTILES.getOrDefault(projectileId, CombatRecord.AttackStyle.UNKNOWN);
	}

	public static CombatRecord.AttackStyle fromNpcAnimation(int animationId)
	{
		return NPC_ANIMS.getOrDefault(animationId, CombatRecord.AttackStyle.UNKNOWN);
	}

	public static String hazardNpcName(int npcId)
	{
		return HAZARD_NPCS.get(npcId);
	}

	public static boolean isProtectionOverhead(HeadIcon overhead)
	{
		if (overhead == null)
		{
			return false;
		}
		switch (overhead)
		{
			case MELEE:
			case RANGED:
			case MAGIC:
			case DEFLECT_MELEE:
			case DEFLECT_RANGE:
			case DEFLECT_MAGE:
				return true;
			default:
				return false;
		}
	}

	public static boolean protectsAgainst(HeadIcon overhead, CombatRecord.AttackStyle style)
	{
		if (overhead == null || style == null)
		{
			return false;
		}
		switch (style)
		{
			case MELEE:
				return overhead == HeadIcon.MELEE || overhead == HeadIcon.DEFLECT_MELEE;
			case RANGED:
				return overhead == HeadIcon.RANGED || overhead == HeadIcon.DEFLECT_RANGE;
			case MAGIC:
				return overhead == HeadIcon.MAGIC || overhead == HeadIcon.DEFLECT_MAGE;
			default:
				return false;
		}
	}

	public static String overheadLabel(HeadIcon overhead)
	{
		if (overhead == null)
		{
			return "NO PRAY";
		}
		switch (overhead)
		{
			case MELEE:
			case DEFLECT_MELEE:
				return "MELEE";
			case RANGED:
			case DEFLECT_RANGE:
				return "RANGE";
			case MAGIC:
			case DEFLECT_MAGE:
				return "MAGE";
			case SMITE:
				return "SMITE";
			case REDEMPTION:
				return "REDEMP";
			case RETRIBUTION:
				return "RETRIB";
			default:
				return overhead.name();
		}
	}
}
