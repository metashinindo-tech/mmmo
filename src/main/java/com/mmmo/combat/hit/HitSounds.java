package com.mmmo.combat.hit;

import com.mmmo.combat.weapon.WeaponItem;
import com.mmmo.core.registry.ModSounds;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.ItemStack;

/**
 * 手本の動画に似せた音(依頼者の決定 2026-11-26)。
 * - 当たり: プレイヤーの攻撃(通常攻撃・スキル・必殺技・武器を問わない)がモンスター(プレイヤー以外)に当たった音は、
 *   2 本目の動画の当たり 8 種(`hit.blade_normal`)。段階・武器・材質の 3 つ重ねの音の代わりに鳴らす(音量は段階のまま)。
 *   プレイヤー同士の通常攻撃は武器ごと(剣・短剣・槍 = `hit.blade_normal`)。それ以外と敵の攻撃は 3 つ重ねのまま。
 * - 通常攻撃の振り: 剣・短剣 = 2 本目の振り(`swing.blade_normal`)、槍 = 1 本目の当たりの音 8 種(`swing.spear_normal`)。弓・杖・素手は今の振り。
 * 置き換え: 2026-11-25 のマイクラの音 2 つ、2026-11-26 の全武器で 1 本目の音、槍の当たり = 1 本目の音。
 */
public final class HitSounds {

    private HitSounds() {}

    /** 音の高さ(1 = 元のまま)と、その揺れの幅(8 種で変化があるので揺らさない)。 */
    public static final float NORMAL_PITCH = 1.0F, NORMAL_PITCH_JITTER = 0F;
    /** 手本の当たりの音の音量(段階によらず最大。依頼者の指示 2026-11-26「音を大きくして」。マイクラは 1 より上げても大きくならない)。 */
    public static final float VOLUME = 1.0F;

    /** 通常攻撃の当たりの音(プレイヤー同士など、モンスター以外に当てた時)。手本の音を使わない武器は null(3 つ重ねの音)。 */
    public static SoundEvent normalHit(ItemStack weapon) {
        WeaponItem.Kind kind = WeaponItem.kindOf(weapon);
        if (kind == null) return null;
        return switch (kind) {
            case SWORD, DAGGER, SPEAR -> ModSounds.HIT_BLADE_NORMAL.get();
            default -> null;
        };
    }

    /** プレイヤーの攻撃がモンスター(プレイヤー以外)に当たった音。当てはまらない時は null。 */
    public static SoundEvent onMonster(net.minecraft.world.entity.Entity attacker, net.minecraft.world.entity.Entity target) {
        return attacker instanceof net.minecraft.world.entity.player.Player && target != null && !(target instanceof net.minecraft.world.entity.player.Player)
                ? ModSounds.HIT_BLADE_NORMAL.get() : null;
    }

    /** 投刃士の投げた刃(通常攻撃。色は ThrownBlades.COLOR、会心で Crit.COLOR)が刺さった音(依頼者が選んだ 2 番: 2026-12-10)。当てはまらない時は null。 */
    public static SoundEvent bladeHit(net.minecraft.world.entity.Entity attacker, int color) {
        return attacker instanceof net.minecraft.world.entity.LivingEntity la && com.mmmo.combat.weapon.WeaponTypes.throwing(la)
                && (color == com.mmmo.skill.ThrownBlades.COLOR || color == com.mmmo.combat.hit.Crit.COLOR) ? ModSounds.BLADE_HIT.get() : null;
    }

    /** 通常攻撃の振りの音。手本の音を使わない武器は null(今の振りの音)。 */
    public static SoundEvent normalSwing(ItemStack weapon) {
        WeaponItem.Kind kind = WeaponItem.kindOf(weapon);
        if (kind == null) return null;
        return switch (kind) {
            case SWORD, DAGGER -> ModSounds.SWING_BLADE_NORMAL.get();
            case SPEAR -> ModSounds.SWING_SPEAR_NORMAL.get();
            default -> null;
        };
    }
}
