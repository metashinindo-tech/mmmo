package com.mmmo.casino;

import com.mmmo.economy.ShopDef;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;

/**
 * カジノの定義(data/mmmo/rpg/casino/&lt;名前&gt;.json。tools/gen_casino.py が書く)。
 *
 * @param coinPrice コイン 1 枚のヴェル(買うだけ。ヴェルには戻せない)
 * @param prizes    景品(品とコイン)
 */
public record CasinoDef(int coinPrice, List<Prize> prizes) {

    /** 景品。goods は店の売り物と同じ形(品・レベル・スキルブックのスキル)。 */
    public record Prize(ShopDef.Entry goods, int coins) {
        public static final Codec<Prize> CODEC = RecordCodecBuilder.create(i -> i.group(
                ShopDef.Entry.CODEC.fieldOf("goods").forGetter(Prize::goods),
                Codec.intRange(1, 10_000_000).fieldOf("coins").forGetter(Prize::coins)
        ).apply(i, Prize::new));
    }

    public static final CasinoDef FALLBACK = new CasinoDef(100, List.of());

    public static final Codec<CasinoDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(1, 1_000_000).optionalFieldOf("coin_price", FALLBACK.coinPrice()).forGetter(CasinoDef::coinPrice),
            Prize.CODEC.listOf().optionalFieldOf("prizes", List.of()).forGetter(CasinoDef::prizes)
    ).apply(i, CasinoDef::new));
}
