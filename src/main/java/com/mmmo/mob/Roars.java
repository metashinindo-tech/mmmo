package com.mmmo.mob;

import com.mmmo.core.registry.ModSounds;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundSource;

/**
 * ボスの咆哮の音(依頼者の決定 2026-12-09: 試し 46 個とも採用)。音は敵ごと(ModSounds.ROARS。無ければ共通の咆哮)。
 * 鳴る所: 咆哮の技(前から共通の咆哮を鳴らしていた所)と、ボスが初めてプレイヤーを狙った時(MmmoMob.setTarget。咆哮の技の無いボスも 1 回は吠える。私の判断)。
 * レイドは登場の帯(RaidIntroHud)がそのボスの咆哮を鳴らすので、初めて狙った時の分は鳴らさない(Raids が markRoared)。
 * 続けて 2 回鳴らさない: GAP tick 以内の 2 回目は鳴らさない(狙った直後に登場の咆哮の技が出るボスが居る)。高さは作った音のまま(1.0)。
 */
public final class Roars {

    /** この間隔(tick)より短い 2 回目は鳴らさない。 */
    public static final int GAP = 80;
    /** 初めて狙った時の音の大きさ(届く距離 = 16 × この値)。 */
    public static final float FIRST_VOLUME = 2F;

    private Roars() {}

    public static String id(MmmoMob m) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(m.getType()).getPath();
    }

    /** 咆哮を鳴らす(直前に鳴らしていれば鳴らさない)。鳴らしたら true。 */
    public static boolean play(MmmoMob m, float volume) {
        if (m.level().isClientSide || !m.roarNow(GAP)) return false;
        m.level().playSound(null, m.getX(), m.getY(), m.getZ(), ModSounds.roar(id(m)), SoundSource.HOSTILE, volume, 1F);
        return true;
    }
}
