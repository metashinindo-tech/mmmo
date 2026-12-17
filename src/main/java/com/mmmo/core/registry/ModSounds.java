package com.mmmo.core.registry;

import com.mmmo.Mmmo;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 効果音の登録簿。音と sounds.json は tools/gen_sounds.py が作る。名前は sounds.json のキーと同じにする。 */
public final class ModSounds {

    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, Mmmo.MOD_ID);

    /** 打撃の命中(段階ごと)。 */
    public static final DeferredHolder<SoundEvent, SoundEvent> HIT_LIGHT = sound("hit.light");
    public static final DeferredHolder<SoundEvent, SoundEvent> HIT_HEAVY = sound("hit.heavy");
    public static final DeferredHolder<SoundEvent, SoundEvent> HIT_ULTIMATE = sound("hit.ultimate");
    /** 2 本目の手本の動画に似せた当たり 8 種(プレイヤーがモンスターに当てた音すべて)と、剣・短剣の振り(tools/gen_hit_blade.py。依頼者の決定 2026-11-26)。 */
    public static final DeferredHolder<SoundEvent, SoundEvent> HIT_BLADE_NORMAL = sound("hit.blade_normal");
    public static final DeferredHolder<SoundEvent, SoundEvent> SWING_BLADE_NORMAL = sound("swing.blade_normal");
    /** 槍の通常攻撃の振り(1 本目の手本の当たりの音 8 種を、当たりと同じ音量 0.55 で。依頼者の決定 2026-11-26)。 */
    public static final DeferredHolder<SoundEvent, SoundEvent> SWING_SPEAR_NORMAL = sound("swing.spear_normal");
    /** 打撃に重ねる武器の音(刃の響き・魔力のはじけ)と、相手の材質の音。 */
    public static final DeferredHolder<SoundEvent, SoundEvent> HIT_BLADE = sound("hit.blade");
    public static final DeferredHolder<SoundEvent, SoundEvent> HIT_ARCANE = sound("hit.arcane");
    /** 槍の当たり(金属の打ち合う音。依頼者の指示 2026-11-17)。 */
    public static final DeferredHolder<SoundEvent, SoundEvent> HIT_SPEAR = sound("hit.spear");
    /** 杖で殴った当たりと、こぶしの当たり(依頼者の指示 2026-11-17)。 */
    public static final DeferredHolder<SoundEvent, SoundEvent> HIT_STAFF = sound("hit.staff");
    public static final DeferredHolder<SoundEvent, SoundEvent> HIT_FIST = sound("hit.fist");
    public static final DeferredHolder<SoundEvent, SoundEvent> MAT_FLESH = sound("mat.flesh");
    public static final DeferredHolder<SoundEvent, SoundEvent> MAT_SLIME = sound("mat.slime");
    public static final DeferredHolder<SoundEvent, SoundEvent> MAT_HARD = sound("mat.hard");
    /** 風切り。 */
    public static final DeferredHolder<SoundEvent, SoundEvent> SWING_LIGHT = sound("swing.light");
    public static final DeferredHolder<SoundEvent, SoundEvent> SWING_HEAVY = sound("swing.heavy");
    /** 詠唱(弾を撃つ瞬間)。 */
    public static final DeferredHolder<SoundEvent, SoundEvent> CAST_LIGHT = sound("cast.light");
    public static final DeferredHolder<SoundEvent, SoundEvent> CAST_HEAVY = sound("cast.heavy");
    /** 投刃士の刃を投げる音と、刺さる音(依頼者が試しから選んだ 5 番と 2 番: 2026-12-10。作り方は tools/gen_sfx.py の THROW_INSTALL)。 */
    public static final DeferredHolder<SoundEvent, SoundEvent> BLADE_THROW = sound("blade.throw");
    public static final DeferredHolder<SoundEvent, SoundEvent> BLADE_HIT = sound("blade.hit");
    /** 専用UIの開閉と決定。 */
    public static final DeferredHolder<SoundEvent, SoundEvent> UI_OPEN = sound("ui.open");
    public static final DeferredHolder<SoundEvent, SoundEvent> UI_CLOSE = sound("ui.close");
    public static final DeferredHolder<SoundEvent, SoundEvent> UI_CLICK = sound("ui.click");

    /** 巨き拳(召喚士): 叩きつけ・飛ぶ唸り・当たり・地面の割れ(手本の動画に似せて tools/gen_fist_sounds.py。依頼者の指示 2026-11-26)。 */
    public static final DeferredHolder<SoundEvent, SoundEvent> FIST_SLAM = sound("fist.slam");
    public static final DeferredHolder<SoundEvent, SoundEvent> FIST_RUSH = sound("fist.rush");
    public static final DeferredHolder<SoundEvent, SoundEvent> FIST_HIT = sound("fist.hit");
    public static final DeferredHolder<SoundEvent, SoundEvent> FIST_CRACK = sound("fist.crack");

    public static final DeferredHolder<SoundEvent, SoundEvent> MOB_TELEGRAPH = sound("mob.telegraph");
    public static final DeferredHolder<SoundEvent, SoundEvent> MOB_ROAR = sound("mob.roar");

    /**
     * ボスごとの咆哮(敵の名前 → 音。依頼者が試しを聞いて 46 個とも採用: 2026-12-09。作り方は tools/gen_sfx.py の ROARS)。
     * 鳴らすのは mob/Roars(その敵の音が無ければ共通の MOB_ROAR)。
     */
    public static final java.util.Map<String, DeferredHolder<SoundEvent, SoundEvent>> ROARS = java.util.Map.ofEntries(
            java.util.Map.entry("star_ram", sound("mob.roar.star_ram")),
            java.util.Map.entry("gale_warden", sound("mob.roar.gale_warden")),
            java.util.Map.entry("moss_wolf_king", sound("mob.roar.moss_wolf_king")),
            java.util.Map.entry("beetle_queen", sound("mob.roar.beetle_queen")),
            java.util.Map.entry("shadow_puppet", sound("mob.roar.shadow_puppet")),
            java.util.Map.entry("walking_ancient", sound("mob.roar.walking_ancient")),
            java.util.Map.entry("mask_owl", sound("mob.roar.mask_owl")),
            java.util.Map.entry("blighted_spirit", sound("mob.roar.blighted_spirit")),
            java.util.Map.entry("hollow_knight", sound("mob.roar.hollow_knight")),
            java.util.Map.entry("sand_serpent", sound("mob.roar.sand_serpent")),
            java.util.Map.entry("bandit_lord", sound("mob.roar.bandit_lord")),
            java.util.Map.entry("gold_lion", sound("mob.roar.gold_lion")),
            java.util.Map.entry("moth_swarm", sound("mob.roar.moth_swarm")),
            java.util.Map.entry("mirage_queen", sound("mob.roar.mirage_queen")),
            java.util.Map.entry("vessel_colossus", sound("mob.roar.vessel_colossus")),
            java.util.Map.entry("tax_collector", sound("mob.roar.tax_collector")),
            java.util.Map.entry("snow_leopard_queen", sound("mob.roar.snow_leopard_queen")),
            java.util.Map.entry("glacier_worm", sound("mob.roar.glacier_worm")),
            java.util.Map.entry("ice_ape_king", sound("mob.roar.ice_ape_king")),
            java.util.Map.entry("coin_agent", sound("mob.roar.coin_agent")),
            java.util.Map.entry("frost_wyvern", sound("mob.roar.frost_wyvern")),
            java.util.Map.entry("endless_procession", sound("mob.roar.endless_procession")),
            java.util.Map.entry("puppet_queen", sound("mob.roar.puppet_queen")),
            java.util.Map.entry("bell_hermit", sound("mob.roar.bell_hermit")),
            java.util.Map.entry("mist_rider", sound("mob.roar.mist_rider")),
            java.util.Map.entry("orchestra_conductor", sound("mob.roar.orchestra_conductor")),
            java.util.Map.entry("grudge_whale", sound("mob.roar.grudge_whale")),
            java.util.Map.entry("coin_serpent", sound("mob.roar.coin_serpent")),
            java.util.Map.entry("ash_phoenix", sound("mob.roar.ash_phoenix")),
            java.util.Map.entry("ash_lancer", sound("mob.roar.ash_lancer")),
            java.util.Map.entry("crater_dragon", sound("mob.roar.crater_dragon")),
            java.util.Map.entry("sunken_ash_king", sound("mob.roar.sunken_ash_king")),
            java.util.Map.entry("plains_wolf_lord", sound("mob.roar.plains_wolf_lord")),
            java.util.Map.entry("horned_boar_lord", sound("mob.roar.horned_boar_lord")),
            java.util.Map.entry("meadow_slime_lord", sound("mob.roar.meadow_slime_lord")),
            java.util.Map.entry("goblin_chief", sound("mob.roar.goblin_chief")),
            java.util.Map.entry("crystal_mole", sound("mob.roar.crystal_mole")),
            java.util.Map.entry("rootbound_bear", sound("mob.roar.rootbound_bear")),
            java.util.Map.entry("glacier_mammoth", sound("mob.roar.glacier_mammoth")),
            java.util.Map.entry("soul_crocodile", sound("mob.roar.soul_crocodile")),
            java.util.Map.entry("bronze_vulture", sound("mob.roar.bronze_vulture")),
            java.util.Map.entry("frost_koi", sound("mob.roar.frost_koi")),
            java.util.Map.entry("wisp_shroud", sound("mob.roar.wisp_shroud")),
            java.util.Map.entry("canopy_weaver", sound("mob.roar.canopy_weaver")),
            java.util.Map.entry("sky_warden", sound("mob.roar.sky_warden")),
            java.util.Map.entry("tile_pangolin", sound("mob.roar.tile_pangolin")));

    /** その敵の咆哮(無ければ共通の咆哮)。 */
    public static SoundEvent roar(String mobId) {
        DeferredHolder<SoundEvent, SoundEvent> h = ROARS.get(mobId);
        return (h != null ? h : MOB_ROAR).get();
    }
    /** 敵が倒れる(2026-12-02。予兆・咆哮と一緒に tools/gen_sfx.py で作った。依頼者「28,29,30いれて」)。 */
    public static final DeferredHolder<SoundEvent, SoundEvent> MOB_FALL = sound("mob.fall");
    /** 回復(2026-12-06。tools/gen_sa3.py で作った。依頼者「UI系とヒールはこれで」)。回復の光(SkillFx HEAL)と回復薬で鳴る。 */
    public static final DeferredHolder<SoundEvent, SoundEvent> HEAL = sound("skill.heal");
    /** スキルボードのマスを開く音(2026-12-07。tools/gen_sa3.py で作った。依頼者が選んだ物)。能力値・パッシブ・ゲームチェンジャー。 */
    public static final DeferredHolder<SoundEvent, SoundEvent> BOARD_STAT = sound("ui.board_stat");
    public static final DeferredHolder<SoundEvent, SoundEvent> BOARD_PASSIVE = sound("ui.board_passive");
    public static final DeferredHolder<SoundEvent, SoundEvent> BOARD_KEYSTONE = sound("ui.board_keystone");

    /** BGM(依頼者が用意した曲。sounds/music/<名前>.ogg。どこで鳴らすかは ui/BgmRules、鳴らすのは client/audio/Bgm)。 */
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_RIEFE_PLAINS = sound("music.riefe_plains");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_CITY = sound("music.city");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_TOWN = sound("music.town");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_VILLAGE = sound("music.village");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_DUNGEON = sound("music.dungeon");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_BOSS = sound("music.boss");
    /** 地域の曲(依頼者が用意した曲を tools/cut_bgm.py で切った物。2026-11-26)。予備のレイドの曲 music.raid は 2026-12-08 に消した。 */
    /** レイドの主ごとの曲と、灰に沈む王の曲(2026-12-07。tools/gen_sa3.py の BGM から依頼者が選んだ物。ui/BgmRules の RAID_TRACKS・BOSS_TRACKS)。 */
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_RAID_CRATER_DRAGON = sound("music.raid_crater_dragon");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_RAID_STAR_RAM = sound("music.raid_star_ram");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_RAID_MASK_OWL = sound("music.raid_mask_owl");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_RAID_FROST_WYVERN = sound("music.raid_frost_wyvern");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_RAID_GRUDGE_WHALE = sound("music.raid_grudge_whale");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_ASH_KING = sound("music.ash_king");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_RAID_VESSEL_COLOSSUS = sound("music.raid_vessel_colossus");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_ELDA_FOREST = sound("music.elda_forest");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_CALM_WASTES = sound("music.calm_wastes");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_GLACIE_MOUNTAINS = sound("music.glacie_mountains");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_NOCTE_MARSH = sound("music.nocte_marsh");

    private ModSounds() {}

    private static DeferredHolder<SoundEvent, SoundEvent> sound(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(Mmmo.id(name)));
    }
}
