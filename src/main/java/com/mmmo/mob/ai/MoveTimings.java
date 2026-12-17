package com.mmmo.mob.ai;

import com.mmmo.Mmmo;
import com.mmmo.core.data.RpgJsonLoader;
import com.mojang.serialization.Codec;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/**
 * 敵の技の時刻の表(data/mmmo/rpg/mob_moves/&lt;モブ&gt;.json = 技の名前 → 時刻)。動きのファイルと同時に tools/gen_mobs.py が書く。
 * 表に無い技は、技を書いた所の既定値を使い、ログに出す(動きの長さとずれる)。
 */
public final class MoveTimings {

    public static final RpgJsonLoader<Map<String, MoveTiming>> LOADER =
            new RpgJsonLoader<>("mob_moves", Codec.unboundedMap(Codec.STRING, MoveTiming.CODEC), Map.of());

    private MoveTimings() {}

    public static MoveTiming of(String mob, String move, MoveTiming fallback) {
        Map<String, MoveTiming> m = LOADER.get(Mmmo.id(mob));
        MoveTiming t = m != null ? m.get(move) : null;
        if (t == null) {
            if (LOADER.filesFound() >= 0) Mmmo.LOGGER.error("技の時刻の表に {}/{} が無い(既定値 {} を使う)", mob, move, fallback);
            return fallback;
        }
        return t;
    }

    public static ResourceLocation key(String mob) {
        return Mmmo.id(mob);
    }
}
