package com.mmmo.world.cave;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;

/**
 * 洞窟とダンジョンの部屋の仕掛け(rpg/dungeons の stages の trick と、rpg/caves/&lt;洞窟&gt;.json の trick。依頼者の決定 2026-12-24「全部」)。
 *
 * @param kind  種類(KINDS のどれか)
 * @param block 仕掛けの物の見た目(弁・灯り台・落ちる岩・水晶・巣・栓)
 * @param prize 持ち出す物の見た目(collapse・plunder だけ)
 * @param color 水の色・火の色・噴き出しの色
 * @param fx    噴き出しの種類(vent: gust・flame・spores)か、灯りの種類(flame: soul)
 */
public record TrickDef(String kind, Block block, Block prize, int color, String fx) {

    /** 満ちる水・運ぶ灯り・崩れる洞・取り戻す荷・水晶の調べ・巣ふさぎ・噴き出しの栓。 */
    public static final String FLOOD = "flood", FLAME = "flame", COLLAPSE = "collapse", PLUNDER = "plunder", ECHO = "echo", NEST = "nest", VENT = "vent";
    /** ダンジョンの部屋だけ(2026-12-24): 魂の壺・回る光。 */
    public static final String SOULS = "souls", BEAM = "beam";
    public static final List<String> KINDS = List.of(FLOOD, FLAME, COLLAPSE, PLUNDER, ECHO, NEST, VENT, SOULS, BEAM);

    public static final Codec<TrickDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.validate(k -> KINDS.contains(k) ? com.mojang.serialization.DataResult.success(k) : com.mojang.serialization.DataResult.error(() -> "知らない仕掛け " + k))
                    .fieldOf("kind").forGetter(TrickDef::kind),
            BuiltInRegistries.BLOCK.byNameCodec().fieldOf("block").forGetter(TrickDef::block),
            BuiltInRegistries.BLOCK.byNameCodec().optionalFieldOf("prize", net.minecraft.world.level.block.Blocks.BARREL).forGetter(TrickDef::prize),
            Codec.INT.optionalFieldOf("color", 0x3F76E4).forGetter(TrickDef::color),
            Codec.STRING.optionalFieldOf("fx", "").forGetter(TrickDef::fx)
    ).apply(i, TrickDef::new));
}
