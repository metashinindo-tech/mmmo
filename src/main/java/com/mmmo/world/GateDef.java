package com.mmmo.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * 関所の定義(data/mmmo/rpg/gates/&lt;名前&gt;.json。本作の世界)。P2b は仕組みだけ(リーフェ平原には地域の境が無いので、門は P3 で置く)。
 * 門の範囲(x1, z1)〜(x2, z2)に、通れないプレイヤーが入ると、手前の (backX, backZ) へ戻す。範囲は道幅より広く、厚みは 3 ブロック以上にする。
 *
 * @param chapter この章までのメインクエストを全部終えていれば通れる(序章 = 0)
 */
public record GateDef(int x1, int z1, int x2, int z2, int chapter, int backX, int backZ) {

    public static final Codec<GateDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("x1").forGetter(GateDef::x1),
            Codec.INT.fieldOf("z1").forGetter(GateDef::z1),
            Codec.INT.fieldOf("x2").forGetter(GateDef::x2),
            Codec.INT.fieldOf("z2").forGetter(GateDef::z2),
            Codec.intRange(0, 100).fieldOf("chapter").forGetter(GateDef::chapter),
            Codec.INT.fieldOf("back_x").forGetter(GateDef::backX),
            Codec.INT.fieldOf("back_z").forGetter(GateDef::backZ)
    ).apply(i, GateDef::new));

    /** ブロックの位置 (x, z) が門の範囲の中か(端を含む。x1 > x2 でもよい)。 */
    public boolean contains(int x, int z) {
        return x >= Math.min(x1, x2) && x <= Math.max(x1, x2) && z >= Math.min(z1, z2) && z <= Math.max(z1, z2);
    }
}
