package com.mmmo.quest;

import com.mmmo.Mmmo;
import com.mmmo.core.data.RpgJsonLoader;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * 依頼の場面(data/mmmo/rpg/quest_scenes/&lt;依頼&gt;.json。依頼者の選択 2026-12-24「2 は B」)。目標の種類が KINDS の依頼が 1 つずつ持つ。進めるのは Scenes。
 * 道具 tools/gen_quest_scenes.py が書く(点は地形から焼いた、立てる所)。
 *
 * @param spots   場所の並び。護衛 = 待つ所・待ち伏せ 2・着く所 / 守り = 真ん中 / 追跡 = 跡(最後は隠れ家)/ 調べ物 = 調べる所 / 誘い込み = 罠 / 時間 = 出る所と通る所 / 荷運び = 荷を受け取る所・待ち伏せ 2・着く所(荷の見た目は props の 1 つ目)
 * @param trail   追跡の足跡の道(2 ブロックごと)
 * @param spawns  敵が寄って来る所(守り・誘い込み)
 * @param mobs    出る敵(順に繰り返す)
 * @param pack    1 度に出る数(追跡は隠れ家の数、誘い込みは一緒に居る数)
 * @param who     連れて行く・守る相手: 人の見た目の名前か、動物(sheep・camel)
 * @param wards   守る相手の数
 * @param seconds 時間との勝負の長さ・守る長さ
 * @param foot    足跡の形(boot・bare・paw・drag)
 * @param props   場に置く飾り
 */
public record QuestScene(List<BlockPos> spots, List<BlockPos> trail, List<BlockPos> spawns, List<ResourceLocation> mobs, int pack, String who, int wards, int seconds,
                         String foot, List<Prop> props) {

    public static final String ESCORT = "escort", GUARD = "guard", TRACK = "track", INSPECT = "inspect", LURE = "lure", RUSH = "rush", HAUL = "haul";
    public static final List<String> KINDS = List.of(ESCORT, GUARD, TRACK, INSPECT, LURE, RUSH, HAUL);

    /** 飾りのブロック(当たりの無い見た目だけ)。yaw = 向き。 */
    public record Prop(ResourceLocation block, BlockPos at, float yaw) {
        public static final Codec<Prop> CODEC = RecordCodecBuilder.create(i -> i.group(ResourceLocation.CODEC.fieldOf("block").forGetter(Prop::block),
                BlockPos.CODEC.fieldOf("at").forGetter(Prop::at), Codec.FLOAT.optionalFieldOf("yaw", 0F).forGetter(Prop::yaw)).apply(i, Prop::new));
    }

    public static final Codec<QuestScene> CODEC = RecordCodecBuilder.create(i -> i.group(
            BlockPos.CODEC.listOf(1, 16).fieldOf("spots").forGetter(QuestScene::spots),
            BlockPos.CODEC.listOf().optionalFieldOf("trail", List.of()).forGetter(QuestScene::trail),
            BlockPos.CODEC.listOf().optionalFieldOf("spawns", List.of()).forGetter(QuestScene::spawns),
            ResourceLocation.CODEC.listOf(1, 8).fieldOf("mobs").forGetter(QuestScene::mobs),
            Codec.intRange(1, 8).optionalFieldOf("pack", 2).forGetter(QuestScene::pack),
            Codec.STRING.optionalFieldOf("who", "hugo").forGetter(QuestScene::who),
            Codec.intRange(1, 4).optionalFieldOf("wards", 1).forGetter(QuestScene::wards),
            Codec.intRange(0, 600).optionalFieldOf("seconds", 0).forGetter(QuestScene::seconds),
            Codec.STRING.optionalFieldOf("foot", "boot").forGetter(QuestScene::foot),
            Prop.CODEC.listOf().optionalFieldOf("props", List.of()).forGetter(QuestScene::props)
    ).apply(i, QuestScene::new));

    public static final RpgJsonLoader<QuestScene> LOADER = new RpgJsonLoader<>("quest_scenes", CODEC, Map.of());

    /** テスト用: 場面の差し替え(依頼 → 場面)。 */
    public static final Map<String, QuestScene> TEST = new java.util.concurrent.ConcurrentHashMap<>();

    @Nullable
    public static QuestScene of(String quest) {
        QuestScene test = TEST.get(quest);
        return test != null ? test : ResourceLocation.isValidPath(quest) ? LOADER.get(Mmmo.id(quest)) : null;
    }

    /** 依頼の、場面の目標の番号(無ければ −1)。 */
    public static int objective(QuestDef d) {
        for (int i = 0; i < d.objectives().size(); i++) if (KINDS.contains(d.objectives().get(i).type())) return i;
        return -1;
    }
}
