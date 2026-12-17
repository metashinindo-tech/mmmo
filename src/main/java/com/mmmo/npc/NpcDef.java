package com.mmmo.npc;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * NPC の定義(data/mmmo/rpg/npcs/&lt;名前&gt;.json)。本作の世界のその場所に1人だけ立つ(NpcKeeper)。
 * 名前は npc.mmmo.&lt;名前&gt;、絵は textures/entity/npc/&lt;skin&gt;.png、会話は data/mmmo/rpg/dialogues/&lt;名前&gt;.json。
 */
public record NpcDef(String skin, int x, int y, int z, float yaw, String role) {

    /** 役目(全体地図の印に使う。"" = 印を出さない): guild・merchant・smith・bank・quest。 */
    public static final java.util.Set<String> ROLES = java.util.Set.of("guild", "merchant", "smith", "bank", "quest", "inn", "exchange", "identifier", "market", "casino", "estate");   // estate = 不動産屋(地図の専用の印: 2026-11-23)

    public static final Codec<NpcDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("skin").forGetter(NpcDef::skin),
            Codec.INT.fieldOf("x").forGetter(NpcDef::x),
            Codec.INT.fieldOf("y").forGetter(NpcDef::y),
            Codec.INT.fieldOf("z").forGetter(NpcDef::z),
            Codec.FLOAT.optionalFieldOf("yaw", 0F).forGetter(NpcDef::yaw),
            Codec.STRING.optionalFieldOf("role", "").forGetter(NpcDef::role)
    ).apply(i, NpcDef::new));

    public static String nameKey(String id) {
        return "npc.mmmo." + id;
    }
}
