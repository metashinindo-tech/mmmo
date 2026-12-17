package com.mmmo.guild;

import com.mmmo.economy.ShopDef;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.resources.ResourceLocation;

/**
 * ギルドの掲示板(data/mmmo/rpg/guild/&lt;名前&gt;.json。依頼者の決定 2026-11-14: 毎日入れ替え、ランクで上の依頼、貢献点はアイテムと交換)。
 *
 * @param requests 依頼の型(毎日この中から組む)
 * @param exchange 貢献点で交換できる品
 */
/** home = 掲示板のある町の広場(TravelPoints.plaza の名前。護衛の道のりの起点。2026-11-21)。 */
public record GuildBoardDef(List<Template> requests, List<Exchange> exchange, String home) {

    public static final String KILL = "kill", DELIVER = "deliver", ESCORT = "escort", GATHER = "gather", EXPLORE = "explore";
    /** 緊急の依頼(2026-12-08): その地域のボスの討伐(target = ボスの名前、数は 1)。掲示板の頭に毎日 1 件、全員に同じ物。 */
    public static final String URGENT = "urgent";

    /**
     * 依頼の型。
     *
     * @param type   kill(target = 敵の名前)・deliver(target = アイテムの名前)・escort(target = 行き先の転移地点 mmmo:<名前>、数は 1)・
     *               gather(target = 採集の場所のブロック、数 = 採る回数)・explore(target = 狩場 mmmo:<名前>、数は 1。2026-11-24)・
     *               urgent(target = 地域のボス、数は 1。2026-12-08)
     * @param level  強さの目安(報酬は Baseline の式から)
     * @param rank   受けるのに要るランク(0 = 木 … 6 = ネザライト)
     * @param mob    護衛で道中に襲ってくる敵(護衛だけ)
     */
    public record Template(String type, ResourceLocation target, int countMin, int countMax, int level, int rank, String mob) {
        public static final Codec<Template> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("type").forGetter(Template::type),
                ResourceLocation.CODEC.fieldOf("target").forGetter(Template::target),
                Codec.intRange(1, 64).fieldOf("count_min").forGetter(Template::countMin),
                Codec.intRange(1, 64).fieldOf("count_max").forGetter(Template::countMax),
                Codec.intRange(1, 100).fieldOf("level").forGetter(Template::level),
                Codec.intRange(0, GuildRank.MAX).fieldOf("rank").forGetter(Template::rank),
                Codec.STRING.optionalFieldOf("mob", "").forGetter(Template::mob)
        ).apply(i, Template::new));
    }

    /** 交換の品(品の形は店と同じ ShopDef.Entry)。points = 要る貢献点、rank = 要るランク。 */
    public record Exchange(ShopDef.Entry goods, int points, int rank) {
        public static final Codec<Exchange> CODEC = RecordCodecBuilder.create(i -> i.group(
                ShopDef.Entry.CODEC.fieldOf("goods").forGetter(Exchange::goods),
                Codec.intRange(1, 100000).fieldOf("points").forGetter(Exchange::points),
                Codec.intRange(0, GuildRank.MAX).optionalFieldOf("rank", 0).forGetter(Exchange::rank)
        ).apply(i, Exchange::new));
    }

    public static final Codec<GuildBoardDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Template.CODEC.listOf().optionalFieldOf("requests", List.of()).forGetter(GuildBoardDef::requests),
            Exchange.CODEC.listOf().optionalFieldOf("exchange", List.of()).forGetter(GuildBoardDef::exchange),
            Codec.STRING.optionalFieldOf("home", "").forGetter(GuildBoardDef::home)
    ).apply(i, GuildBoardDef::new));
}
