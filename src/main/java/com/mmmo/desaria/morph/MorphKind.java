package com.mmmo.desaria.morph;

import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.world.entity.EntityType;

/**
 * 変身型デザリアの獣(依頼者の決定 2026-11-14: 孵化の時に選ぶ。通常攻撃とスキル 1〜4 が獣の技に置き換わる。マナを減らし続ける。見た目はバニラの姿 + 願いの色)。
 * 数値は私の判断の初期値。傷 = 本人の攻撃力 × 倍率 × 性能。
 *
 * @param look      見た目に借りるバニラの実体
 * @param size      見た目の大きさ(描画の倍率)
 * @param speed     速さの増し(移動速度 + 割合)
 * @param health    体力の増し(最大体力 + 割合)
 * @param attack    通常攻撃の倍率
 * @param interval  通常攻撃の間隔(tick)
 * @param reach     通常攻撃の届く距離
 * @param onHit     通常攻撃の追加効果
 */
public enum MorphKind {
    WOLF("wolf", EntityType.WOLF, 1.7F, 0.40, 0.0, 0.9, 8, 3.0, Effect.NONE, List.of(
            new Move("pounce", Move.Type.LUNGE, 2.0, 8, 100, Effect.NONE),
            new Move("maul", Move.Type.CONE, 2.4, 3.5, 120, Effect.NONE),
            new Move("howl", Move.Type.BUFF, 0, 0, 500, Effect.HASTE),
            new Move("pack", Move.Type.AOE, 2.6, 4.5, 300, Effect.NONE))),
    // 大猿(前の熊を置き換え。依頼者の指示 2026-11-24「熊と猛獣が被る」→ 腕で戦う獣)。数値は私の判断(狼と猛獣の間)
    APE("ape", EntityType.IRON_GOLEM, 1.0F, 0.15, 0.35, 1.3, 10, 3.5, Effect.NONE, List.of(
            new Move("grab", Move.Type.GRAB, 2.2, 3.5, 140, Effect.NONE),
            new Move("leap", Move.Type.LUNGE, 2.0, 8, 120, Effect.KNOCK),
            new Move("rock", Move.Type.SHOT, 2.4, 16, 160, Effect.SLOW),
            new Move("beat", Move.Type.BUFF, 0, 0, 500, Effect.TAUNT))),
    SPIDER("spider", EntityType.SPIDER, 1.2F, 0.25, 0.1, 1.0, 10, 3.0, Effect.POISON, List.of(
            new Move("leap", Move.Type.LUNGE, 1.6, 10, 80, Effect.NONE),
            new Move("web", Move.Type.CONE, 0.6, 7, 160, Effect.SLOW),
            new Move("fang", Move.Type.CONE, 1.8, 3, 120, Effect.POISON),
            new Move("miasma", Move.Type.AOE, 1.2, 5, 300, Effect.POISON))),
    RAVAGER("ravager", EntityType.RAVAGER, 0.8F, 0.10, 0.8, 1.6, 20, 3.5, Effect.KNOCK, List.of(
            new Move("charge", Move.Type.LUNGE, 2.6, 9, 160, Effect.KNOCK),
            new Move("gore", Move.Type.CONE, 2.2, 4, 100, Effect.KNOCK),
            new Move("bellow", Move.Type.AOE, 1.0, 6, 300, Effect.KNOCK),
            new Move("stomp", Move.Type.AOE, 3.0, 3.5, 300, Effect.NONE)));

    public final String id;
    public final EntityType<?> look;
    public final float size;
    public final double speed, health, attack, reach;
    public final int interval;
    public final Effect onHit;
    public final List<Move> moves;

    MorphKind(String id, EntityType<?> look, float size, double speed, double health, double attack, int interval, double reach, Effect onHit, List<Move> moves) {
        this.id = id;
        this.look = look;
        this.size = size;
        this.speed = speed;
        this.health = health;
        this.attack = attack;
        this.interval = interval;
        this.reach = reach;
        this.onHit = onHit;
        this.moves = moves;
    }

    public String id() {
        return id;
    }

    @Nullable
    public static MorphKind of(String id) {
        for (MorphKind k : values()) if (k.id.equals(id)) return k;
        return null;
    }

    /** 記録(Arms.variant)から。分からなければ狼。 */
    public static MorphKind parse(String variant) {
        String head = variant == null ? "" : variant.split("/", 2)[0];
        if (head.equals("bear")) return APE;   // 前の熊は大猿に置き換えた(2026-11-24)
        MorphKind k = of(head);
        return k == null ? WOLF : k;
    }

    /** 当たった相手に足す物(HASTE と GUARD は自分に掛ける強化)。 */
    public enum Effect { NONE, POISON, SLOW, KNOCK, HASTE, GUARD, TAUNT }   // TAUNT: 周りの敵の狙いを自分へ向け、受ける傷を減らす(2026-11-24)

    /**
     * 獣の技(スキルの枠 1〜4)。
     *
     * @param scale    傷の倍率
     * @param range    LUNGE = 跳ぶ距離、CONE = 前の届く距離、AOE = 周りの半径
     * @param cooldown 待ち(tick)
     */
    public record Move(String id, Type type, double scale, double range, int cooldown, Effect effect) {
        public enum Type { LUNGE, CONE, AOE, BUFF, GRAB, SHOT }   // GRAB: 前の 1 体を掴んで前へ投げる。SHOT: 見ている先へ岩を投げ、最初に当たった 1 体(2026-11-24)
    }
}
