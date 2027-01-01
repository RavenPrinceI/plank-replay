package com.plankreplay.combat;

import java.util.HashMap;
import java.util.Map;
import net.runelite.api.HeadIcon;
import net.runelite.api.HitsplatID;
import net.runelite.api.gameval.AnimationID;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.SpotanimID;
import net.runelite.client.util.Text;

/**
 * Classifies OSRS attack styles for post-death replay labels.
 * Recorded and labelled in memory only; nothing is displayed during gameplay.
 */
public final class CombatStyles
{
	private static final Map<Integer, CombatRecord.AttackStyle> PLAYER_ANIMS = new HashMap<>();
	private static final Map<Integer, CombatRecord.AttackStyle> PLAYER_PROJECTILES = new HashMap<>();
	private static final Map<Integer, CombatRecord.AttackStyle> NPC_PROJECTILES = new HashMap<>();
	private static final Map<Integer, CombatRecord.AttackStyle> NPC_ANIMS = new HashMap<>();

	static
	{
		// Player melee animations
		putAll(PLAYER_ANIMS, CombatRecord.AttackStyle.MELEE,
			AnimationID.WILD_CAVE_CHAINMACE_CRUSH,
			AnimationID.HUMAN_DSPEAR_STAB,
			AnimationID.HUMAN_SWORD_STAB,
			AnimationID.HUMAN_SWORD_SLASH,
			AnimationID.HUMAN_AXE_CHOP,
			AnimationID.HUMAN_AXE_HACK,
			AnimationID.HUMAN_BLUNT_SPIKE,
			AnimationID.HUMAN_BLUNT_POUND,
			AnimationID.HUMAN_DHSWORD_CHOP,
			AnimationID.HUMAN_DHSWORD_SLASH,
			AnimationID.HUMAN_STAFF_SPIKE,
			AnimationID.HUMAN_STAFF_PUMMEL,
			AnimationID.HUMAN_STAFFORB_PUMMEL,
			AnimationID.HUMAN_UNARMEDPUNCH,
			AnimationID.HUMAN_UNARMEDKICK,
			AnimationID.HUMAN_SPEAR_SPIKE,
			AnimationID.HUMAN_SCYTHE_SWEEP,
			AnimationID.PUNCTURE,
			AnimationID.D_CLAWS_PUNCH,
			AnimationID.DRAGON_WARHAMMER_SA_PLAYER,
			AnimationID.SLAYER_ABYSSAL_WHIP_ATTACK,
			AnimationID.SLAYER_GRANITE_MAUL_ATTACK,
			AnimationID.SLAYER_GRANITE_MAUL_SPECIAL_ATTACK,
			AnimationID.BARROW_DHAROK_SLASH,
			AnimationID.BARROW_DHAROK_CRUSH,
			AnimationID.BARROWS_QUARTERSTAFF_ATTACK,
			AnimationID.DARK_SPEC_PLAYER,
			AnimationID.ABYSSAL_DAGGER_LUNGE,
			AnimationID.ABYSSAL_BLUDGEON_CRUSH,
			AnimationID.BRAIN_PLAYER_ANCHOR_ATTACK,
			AnimationID.SLICE_PLAYER_MACE_SPECIAL_ATTACK,
			AnimationID.DH_SWORD_UPDATE_SLASH,
			AnimationID.DH_SWORD_UPDATE_SMASH,
			AnimationID.HUMAN_DRAGON_CLAWS_SPEC,
			AnimationID.HUMAN_DRAGON_SWORD_SPEC,
			AnimationID.HUMAN_ELDER_MAUL_ATTACK,
			AnimationID.ZGS_SPECIAL_PLAYER,
			AnimationID.ZGS_SPECIAL_ORNATE_PLAYER,
			AnimationID.SGS_SPECIAL_PLAYER,
			AnimationID.SGS_SPECIAL_ORNATE_PLAYER,
			AnimationID.BGS_SPECIAL_PLAYER,
			AnimationID.BGS_SPECIAL_ORNATE_PLAYER,
			AnimationID.AGS_SPECIAL_PLAYER,
			AnimationID.AGS_SPECIAL_ORNATE_PLAYER,
			AnimationID.AGS_SPECIAL_BLIGHTED_PLAYER,
			AnimationID.SCYTHE_OF_VITUR_ATTACK,
			AnimationID.GHRAZI_RAPIER_ATTACK,
			AnimationID.HUMAN_DHUNTER_LANCE_ATTACK,
			AnimationID.HUMAN_DHUNTER_LANCE_SLASH,
			AnimationID.HUMAN_DHUNTER_LANCE_CRUSH,
			AnimationID.HUMAN_OSMUMTENS_FANG,
			AnimationID.ANCIENT_AXE_CRUSH,
			AnimationID.ANCIENT_AXE_SPECIAL,
			AnimationID.HUMAN_ELDER_MAUL_SPEC,
			AnimationID.HUMAN_WEAPON_EMBERLIGHT_01_SPEC,
			AnimationID.HUMAN_SPECIAL02_VOIDWAKER);

		// Player ranged animations
		putAll(PLAYER_ANIMS, CombatRecord.AttackStyle.RANGED,
			AnimationID.HUMAN_BOW,
			AnimationID.HUMAN_STAKE2,
			AnimationID.SNAPSHOT,
			AnimationID.BARROWS_REPEATING_CROSSBOW_FIRE,
			AnimationID.XBOWS_HUMAN_FIRE_AND_RELOAD,
			AnimationID.SNAKEBOSS_BLOWPIPE_ATTACK,
			AnimationID.SNAKEBOSS_BLOWPIPE_ATTACK_ORNAMENT,
			AnimationID.BALLISTA_ATTACK,
			AnimationID.HUMAN_DRAGON_TAXE_SPEC,
			AnimationID.XBOWS_HUMAN_FIRE_AND_RELOAD_PVN,
			AnimationID.BALLISTA_ATTACK_PVN,
			AnimationID.HUMAN_STAKE2_PVN,
			AnimationID.HUMAN_CHINCHOMPA_ATTACK_PVN,
			AnimationID.HUMAN_DRAGON_KNIFE,
			AnimationID.HUMAN_DRAGON_KNIFE_P,
			AnimationID.ZCB_ATTACK,
			AnimationID.ZCB_ATTACK_PVN,
			AnimationID.HUMAN_WEAPON_BOW_VENATOR01_SHOOT,
			AnimationID.HUMAN_ATLATL_ATTACK_RANGED_01);

		// Player magic animations
		putAll(PLAYER_ANIMS, CombatRecord.AttackStyle.MAGIC,
			AnimationID.HUMAN_CASTSTRIKE,
			AnimationID.HUMAN_CASTCONFUSE,
			AnimationID.HUMAN_CASTCURSE,
			AnimationID.HUMAN_CASTCRUMBLEUNDEAD,
			AnimationID.HUMAN_CASTWAVE,
			AnimationID.HUMAN_CASTSTUN,
			AnimationID.HUMAN_CASTING,
			AnimationID.HUMAN_CASTSTRIKE_STAFF,
			AnimationID.HUMAN_CASTWAVE_STAFF,
			AnimationID.ZAROS_CASTING,
			AnimationID.ZAROS_VERTICAL_CASTING,
			AnimationID.HUMAN_CAST_SURGE,
			AnimationID.NIGHTMARE_STAFF_SPECIAL,
			AnimationID.HUMAN_SPELLCAST_GRASP,
			AnimationID.TOA_SOT_CAST_B,
			AnimationID.POG_WARPED_SCEPTRE_ATTACK,
			AnimationID.HUMAN_CASTSTRIKE_STAFF_WALKMERGE,
			AnimationID.HUMAN_CASTWAVE_STAFF_WALKMERGE);

		// Player ranged travel projectiles
		putAll(PLAYER_PROJECTILES, CombatRecord.AttackStyle.RANGED,
			SpotanimID.BRONZE_ARROW_TRAVEL,
			SpotanimID.STEEL_ARROW_TRAVEL,
			SpotanimID.MITHRIL_ARROW_TRAVEL,
			SpotanimID.ADAMANT_ARROW_TRAVEL,
			SpotanimID.RUNE_ARROW_TRAVEL,
			SpotanimID.ICE_ARROW_TRAVEL,
			SpotanimID.FIRE_ARROW_TRAVEL,
			SpotanimID.AMETHYST_ARROW_TRAVEL,
			SpotanimID.CROSSBOWBOLT_TRAVEL,
			SpotanimID.DRAGON_CROSSBOWBOLT_TRAVEL,
			SpotanimID.DRAGON_TKNIFE_TRAVEL,
			SpotanimID.BRONZE_TKNIFE_TRAVEL,
			SpotanimID.IRON_TKNIFE_TRAVEL,
			SpotanimID.STEEL_TKNIFE_TRAVEL,
			SpotanimID.BLACK_TKNIFE_TRAVEL,
			SpotanimID.MITHRIL_TKNIFE_TRAVEL,
			SpotanimID.ADAMANT_TKNIFE_TRAVEL,
			SpotanimID.RUNE_TKNIFE_TRAVEL,
			SpotanimID.BRONZE_DART_TRAVEL,
			SpotanimID.IRON_DART_TRAVEL,
			SpotanimID.STEEL_DART_TRAVEL,
			SpotanimID.MITHRIL_DART_TRAVEL,
			SpotanimID.ADAMANT_DART_TRAVEL,
			SpotanimID.RUNE_DART_TRAVEL,
			SpotanimID.SP_ATTACK_GLOW_ARROW_TRAVEL,
			SpotanimID.TOXIC_BLOWPIPE_SPECIALATTACK,
			SpotanimID.DARKBOW_DRAGON_HEAD_FLYING_PROJANIM,
			SpotanimID.DARKBOW_GENERIC_SMOKE_ARROW_FLIGHT,
			SpotanimID.DARKBOW_BROADARROW_SMOKE_ARROW_FLIGHT,
			SpotanimID.II_DRAGON_ARROW_NORMAL_PROJANIM,
			SpotanimID.II_DRAGON_DART_PROJANIM,
			SpotanimID.DRAGON_JAVELIN_TRAVEL,
			SpotanimID.WILD_CAVE_BOW_ARROW_TRAVEL,
			SpotanimID.SP_ATTACK_ARROW_TRAVEL_FAERDHINEN);

		// Player magic travel projectiles
		putAll(PLAYER_PROJECTILES, CombatRecord.AttackStyle.MAGIC,
			SpotanimID.WINDSTRIKE_TRAVEL,
			SpotanimID.WATERSTRIKE_TRAVEL,
			SpotanimID.EARTHSTRIKE_TRAVEL,
			SpotanimID.FIRESTRIKE_TRAVEL,
			SpotanimID.WINDBOLT_TRAVEL,
			SpotanimID.WATERBOLT_TRAVEL,
			SpotanimID.EARTHBOLT_TRAVEL,
			SpotanimID.FIREBOLT_TRAVEL,
			SpotanimID.FIREBLAST_TRAVEL,
			SpotanimID.WINDBLAST_TRAVEL,
			SpotanimID.WATERBLAST_TRAVEL,
			SpotanimID.EARTHBLAST_TRAVEL,
			SpotanimID.FIREWAVE_TRAVEL,
			SpotanimID.WINDWAVE_TRAVEL,
			SpotanimID.WATERWAVE_TRAVEL,
			SpotanimID.EARTHWAVE_TRAVEL,
			SpotanimID.ENTANGLE_TRAVEL,
			SpotanimID.ICE_RUSH_TRAVEL,
			SpotanimID.ICE_BLITZ_TRAVEL,
			SpotanimID.ICE_BURST_TRAVEL,
			SpotanimID.ICE_BARRAGE_TRAVEL,
			SpotanimID.BLOOD_BLITZ_TRAVEL,
			SpotanimID.SHADOW_BLITZ_TRAVEL,
			SpotanimID.SMOKE_RUSH_TRAVEL,
			SpotanimID.SMOKE_BLITZ_TRAVEL,
			SpotanimID.SMOKE_BARRAGE_TRAVEL,
			SpotanimID.SLAYER_TOTS_PROJECTILE,
			SpotanimID.WINDSURGE_TRAVEL,
			SpotanimID.WATERSURGE_TRAVEL,
			SpotanimID.EARTHSURGE_TRAVEL,
			SpotanimID.FIRESURGE_TRAVEL,
			SpotanimID.SANGUINESTI_STAFF_TRAVEL,
			SpotanimID.NIGHTMARE_MAGIC_TRAVEL,
			SpotanimID.TUMEKENS_SHADOW_TRAVEL);

		// NPC magic projectiles
		putAll(NPC_PROJECTILES, CombatRecord.AttackStyle.MAGIC,
			SpotanimID.CRYSTAL_HUNLLEF_MAGIC_TRAVEL,
			SpotanimID.CRYSTAL_HUNLLEF_MAGIC_TRAVEL_HM,
			SpotanimID.CRYSTAL_HUNLLEF_PRAYER_TRAVEL,
			SpotanimID.CRYSTAL_HUNLLEF_PRAYER_TRAVEL_HM,
			SpotanimID.SNAKEBOSS_FIREBALL,
			SpotanimID.VORKATH_MAGIC_TRAVEL,
			SpotanimID.DRAGON_RANGED_CORRUPTING_ATTACK,
			SpotanimID.GODWARS_ZAMORAK_MAGIC_ATTACK_PROJ,
			SpotanimID.GODWARS_ARMADYL_AVATAR_MAGIC_ATTACK_SPOTANIM,
			SpotanimID.OLM_FIREBREATH_TRAVEL,
			SpotanimID.OLM_WEAK_MAGE_PROJ,
			SpotanimID.VERZIK_PHASE1_PROJECTILE,
			SpotanimID.VERZIK_PHASE3_MAGEPROJ,
			SpotanimID.TOB_SOTETSEG_MAGING,
			SpotanimID.ZEBAK_MAGE_PROJANIM_INITIAL,
			SpotanimID.ZEBAK_MAGE_PROJANIM_INITIAL_ENRAGED,
			SpotanimID.ZEBAK_MAGE_PROJANIM_SPLIT,
			SpotanimID.TOA_WARDENS_PRAYER_MAGIC_TRAVEL,
			SpotanimID.VFX_LEVIATHAN_01_PROJECTILE_MAGIC_01,
			SpotanimID.PROJ_WHISPERER_01_MAGIC_01,
			SpotanimID.HYDRABOSS_MAGIC_PROJ,
			SpotanimID.HH_HELLFIRE_BURST,
			SpotanimID.VFX_RAT_BOSS_PROJ_MAGIC_01,
			SpotanimID.PROJECTILE_MUSPAH_ATTACK_MAGIC_01,
			SpotanimID.INFERNO_ZEK_PROJECTILE,
			SpotanimID.INFERNO_SPLITTER_MAGE,
			SpotanimID.TZHAAR_FIRE_SPIT_TRAVEL);

		// NPC ranged projectiles
		putAll(NPC_PROJECTILES, CombatRecord.AttackStyle.RANGED,
			SpotanimID.CRYSTAL_HUNLLEF_RANGE_TRAVEL,
			SpotanimID.CRYSTAL_HUNLLEF_RANGE_TRAVEL_HM,
			SpotanimID.SNAKEBOSS_ORB,
			SpotanimID.VORKATH_RANGED_TRAVEL,
			SpotanimID.GODWARS_BANDOS_PROJ,
			SpotanimID.GODWARS_ARMADYL_AVATAR_WIND_ATTACK_SPOTANIM,
			SpotanimID.OLM_GENERIC_RANGE_PROJ,
			SpotanimID.OLM_WEAK_RANGE_PROJ,
			SpotanimID.VERZIK_PHASE2_RANGED,
			SpotanimID.VERZIK_PHASE3_RANGEPROJ,
			SpotanimID.TOB_SOTETSEG_RANGING,
			SpotanimID.ZEBAK_RANGE_PROJANIM_INITIAL,
			SpotanimID.ZEBAK_RANGE_PROJANIM_INITIAL_ENRAGED,
			SpotanimID.ZEBAK_RANGE_PROJANIM_SPLIT,
			SpotanimID.ZEBAK_RANGED_FRAGMENT01,
			SpotanimID.TOA_WARDENS_PRAYER_RANGED_TRAVEL,
			SpotanimID.PROJECTILE_WARDEN_RANGED01,
			SpotanimID.VFX_LEVIATHAN_01_PROJECTILE_RANGED_01,
			SpotanimID.PROJ_WHISPERER_01_RANGED_01,
			SpotanimID.HYDRABOSS_RANGED_PROJ,
			SpotanimID.HH_BONE_BALL_SPIN,
			SpotanimID.VFX_RAT_BOSS_PROJ_RANGED_01,
			SpotanimID.PROJECTILE_MUSPAH_ATTACK_RANGED_01,
			SpotanimID.INFERNO_XIL_PROJECTILE,
			SpotanimID.INFERNO_SPLITTER_RANGE,
			SpotanimID.TZHAAR_ROCK_SMASH);

		// NPC melee projectiles
		putAll(NPC_PROJECTILES, CombatRecord.AttackStyle.MELEE,
			SpotanimID.OLM_WEAK_MELEE_PROJ,
			SpotanimID.TOA_WARDENS_PRAYER_MELEE_TRAVEL,
			SpotanimID.VFX_LEVIATHAN_01_PROJECTILE_MELEE_01,
			SpotanimID.SPECTRE_MELEE_PROJ);

		// NPC area attacks that no protection prayer blocks
		putAll(NPC_PROJECTILES, CombatRecord.AttackStyle.HAZARD,
			SpotanimID.VORKATH_AREA_TRAVEL,
			SpotanimID.VORKATH_AREA_SMALL_TRAVEL,
			SpotanimID.VORKATH_ACID_TRAVEL,
			SpotanimID.INFERNO_ZUK_PROJECTILE);

		// Unambiguous NPC non-projectile attack animations (telegraph-delayed bosses use projectiles instead)
		putAll(NPC_ANIMS, CombatRecord.AttackStyle.MAGIC,
			AnimationID.GODWARS_SARADOMIN_MAGIC_ATTACK);
		putAll(NPC_ANIMS, CombatRecord.AttackStyle.MELEE,
			AnimationID.LORDMAGMUS_ATTACK,
			AnimationID.JALTOKJAD_ATTACK_MELEE,
			AnimationID.GODWARS_BANDOS_ATTACK,
			AnimationID.GODWARS_ZAMORAK_ATTACK,
			AnimationID.GODWARS_SARADOMIN_ATTACK,
			AnimationID.HUNLLEF_ATTACK_MELEE);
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
			default:
				return null;
		}
	}

	/** True only for hitsplats that represent HP damage or a blocked hit (excludes prayer/sanity/stat splats). */
	public static boolean isDamageOrBlockHitsplat(int hitsplatType)
	{
		switch (hitsplatType)
		{
			case HitsplatID.BLOCK_ME:
			case HitsplatID.BLOCK_OTHER:
			case HitsplatID.DAMAGE_ME:
			case HitsplatID.DAMAGE_OTHER:
			case HitsplatID.DAMAGE_ME_CYAN:
			case HitsplatID.DAMAGE_OTHER_CYAN:
			case HitsplatID.DAMAGE_ME_ORANGE:
			case HitsplatID.DAMAGE_OTHER_ORANGE:
			case HitsplatID.DAMAGE_ME_YELLOW:
			case HitsplatID.DAMAGE_OTHER_YELLOW:
			case HitsplatID.DAMAGE_ME_WHITE:
			case HitsplatID.DAMAGE_OTHER_WHITE:
			case HitsplatID.DAMAGE_MAX_ME:
			case HitsplatID.DAMAGE_MAX_ME_CYAN:
			case HitsplatID.DAMAGE_MAX_ME_ORANGE:
			case HitsplatID.DAMAGE_MAX_ME_YELLOW:
			case HitsplatID.DAMAGE_MAX_ME_WHITE:
			case HitsplatID.DAMAGE_ME_POISE:
			case HitsplatID.DAMAGE_OTHER_POISE:
			case HitsplatID.DAMAGE_MAX_ME_POISE:
				return true;
			default:
				return false;
		}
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

	/** The label for an environmental hazard, or null if the NPC is not one. */
	public static String hazardNpcName(int npcId)
	{
		switch (npcId)
		{
			case NpcID.CRYSTAL_HUNLLEF_CRYSTALS:
				return "Tornado";
			case NpcID.CRYSTAL_HUNLLEF_CRYSTALS_HM:
				return "Corrupted Tornado";
			default:
				return null;
		}
	}

	public static boolean isProtectionOverhead(HeadIcon overhead)
	{
		return protectsAgainst(overhead, CombatRecord.AttackStyle.MELEE)
			|| protectsAgainst(overhead, CombatRecord.AttackStyle.RANGED)
			|| protectsAgainst(overhead, CombatRecord.AttackStyle.MAGIC);
	}

	public static boolean protectsAgainst(HeadIcon overhead, CombatRecord.AttackStyle style)
	{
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
			return "No Pray";
		}
		switch (overhead)
		{
			case MELEE:
			case DEFLECT_MELEE:
				return "Melee";
			case RANGED:
			case DEFLECT_RANGE:
				return "Range";
			case MAGIC:
			case DEFLECT_MAGE:
				return "Mage";
			default:
				return Text.titleCase(overhead);
		}
	}
}
