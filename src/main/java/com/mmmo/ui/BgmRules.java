package com.mmmo.ui;

import com.mmmo.world.WorldLayout;
import java.util.Map;
import org.jetbrains.annotations.Nullable;

/**
 * BGM の決まり(純関数。依頼者の指示 2026-11-17)。どこで何の曲を鳴らすかを決める。鳴らすのは client/audio/Bgm。
 * 優先: レイド → ボス戦 → ダンジョン → 大都市・町・村 → 地域。当てはまる曲が無い所はバニラの音楽のまま。
 * 大都市・町・村・ダンジョン・ボス戦の曲は全地域で共通(地域ごとに変える時は、下の関数に地域の条件を足す)。
 * 曲を足す手順: sounds/music/<名前>.ogg を置く → sounds.json(tools/gen_sounds.py の MUSIC)→ core/registry/ModSounds → ここ。
 */
public final class BgmRules {

    /** 音の名前(sounds.json のキー)。 */
    public static final String CITY = "music.city", TOWN = "music.town", VILLAGE = "music.village", DUNGEON = "music.dungeon", BOSS = "music.boss";
    /** 地域(world/Continent.Region の id)→ 音の名前。 */
    public static final Map<String, String> REGION_TRACKS = Map.of("riefe_plains", "music.riefe_plains", "elda_forest", "music.elda_forest",
            "calm_wastes", "music.calm_wastes", "glacie_mountains", "music.glacie_mountains", "nocte_marsh", "music.nocte_marsh");
    /** レイドの主(実体の種類の名前)→ 音の名前(2026-12-07。tools/gen_sa3.py の BGM から依頼者が選んだ曲)。無い主はボス戦の曲(BOSS。予備のレイドの曲は依頼者の指示で消した 2026-12-08)。 */
    public static final Map<String, String> RAID_TRACKS = Map.of("crater_dragon", "music.raid_crater_dragon", "star_ram", "music.raid_star_ram",
            "mask_owl", "music.raid_mask_owl", "frost_wyvern", "music.raid_frost_wyvern", "grudge_whale", "music.raid_grudge_whale",
            "vessel_colossus", "music.raid_vessel_colossus");
    /** ボス戦の曲を分ける主(実体の種類の名前)→ 音の名前。無い主は BOSS。灰に沈む王 = 願いの大器の巨像の試しの 23(依頼者 2026-12-07)。 */
    public static final Map<String, String> BOSS_TRACKS = Map.of("sunken_ash_king", "music.ash_king");
    /** 町と村の境(WorldLayout.SETTLEMENTS の整地の半径。これ以上は町、未満は村・野営地・庵など)。 */
    public static final int TOWN_RADIUS = 55;
    /** 曲の入りと消えにかける tick(曲が変わる時は、前の曲が消えながら次の曲が入る)。 */
    public static final int FADE_TICKS = 60;

    private BgmRules() {}

    /**
     * 今鳴らす曲の音の名前("" = 無し。バニラの音楽に任せる)。
     * world = 大陸のある次元に居るか、site = 今居る町(ui/TownEntry.townAt。無ければ null)、dungeon = ダンジョンの中か、boss = ボスの体力の帯が出ているか。
     */
    public static String track(boolean world, String regionId, @Nullable String site, boolean dungeon, boolean boss) {
        return track(world, regionId, site, dungeon, boss, false);
    }

    /** raid = レイドの最中か(レイドの始まりの合図を受けた主が生きている間。2026-11-26)。 */
    public static String track(boolean world, String regionId, @Nullable String site, boolean dungeon, boolean boss, boolean raid) {
        return track(world, regionId, site, dungeon, boss, raid, null);
    }

    /** kind = 戦っている主の実体の種類の名前(レイドの主、または近くに居る BOSS_TRACKS の主。分からなければ null)。 */
    public static String track(boolean world, String regionId, @Nullable String site, boolean dungeon, boolean boss, boolean raid, @Nullable String kind) {
        if (raid) return kind != null ? RAID_TRACKS.getOrDefault(kind, BOSS_TRACKS.getOrDefault(kind, BOSS)) : BOSS;   // 灰に沈む王はレイドでも王の曲(2026-12-08)   // レイドの場は別の次元(mmmo:raid)なので、次元を見る前(2026-11-26: 場で鳴っていなかった)
        if (!world) return "";
        if (boss) return kind != null ? BOSS_TRACKS.getOrDefault(kind, BOSS) : BOSS;
        if (dungeon) return DUNGEON;
        if (site != null && com.mmmo.world.FishPonds.byId(site) == null) return place(site);   // 主の池は町の曲にしない(地域の曲のまま。2026-12-13)
        return REGION_TRACKS.getOrDefault(regionId, "");
    }

    /** 町の曲: 大都市 = CITY、最初の町と町 = TOWN、それ以外(村・野営地など)= VILLAGE。 */
    public static String place(String site) {
        if (WorldLayout.city(site) != null) return CITY;
        if (WorldLayout.TOWN.id().equals(site)) return TOWN;
        WorldLayout.Site s = WorldLayout.settlement(site);
        return s != null && s.radius() >= TOWN_RADIUS ? TOWN : VILLAGE;
    }

    /** 音量を 1 tick 進める(rising = 入り。0〜1)。 */
    public static float fade(float volume, boolean rising) {
        float v = volume + (rising ? 1F : -1F) / FADE_TICKS;
        return Math.max(0F, Math.min(1F, v));
    }
}
