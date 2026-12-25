package com.mmmo.mob.ai;

import com.mmmo.mob.MmmoMob;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 群れの立ち位置(依頼者の決定 2026-12-24「全部」)。同じ種類が 2 体以上で同じ相手を狙うと、固まらずに分かれる:
 * 囲む(近くで打つ敵)= 相手のまわりへ均等に散り、横と後ろを取る / 扇(離れて撃つ敵)= 相手の前の扇に広がり、弾の筋を重ねない。
 * 立ち位置は ApproachGoal が使う(離れている間だけ、間合いより先に向かう)。技の最中は動かない。1 体だけの時は前と同じ。
 */
public final class Pack {

    /** 数える仲間の範囲・囲む時の相手との間・扇の広さ(度。端から端)。 */
    public static final double RANGE = 16;
    public static final double FAN = 110;

    private enum Form { SURROUND, FAN }

    private static final Map<String, Form> FORMS = Map.ofEntries(
            Map.entry("moss_wolf", Form.SURROUND), Map.entry("coin_jackal", Form.SURROUND), Map.entry("bandit", Form.SURROUND), Map.entry("hollow_man", Form.SURROUND),
            Map.entry("salt_scorpion", Form.SURROUND), Map.entry("thorn_spider", Form.SURROUND), Map.entry("meadow_slime", Form.SURROUND), Map.entry("spore_fungus", Form.SURROUND),
            Map.entry("peat_walker", Form.SURROUND), Map.entry("flower_bee", Form.SURROUND), Map.entry("mandragora", Form.SURROUND), Map.entry("rolling_stone", Form.SURROUND),
            Map.entry("wisp", Form.FAN), Map.entry("frost_sprite", Form.FAN), Map.entry("dust_wraith", Form.FAN), Map.entry("centaur_archer", Form.FAN), Map.entry("dryad", Form.FAN),
            Map.entry("rime_elemental", Form.FAN), Map.entry("flower_pixie", Form.FAN), Map.entry("lamp_djinn", Form.FAN));

    private Pack() {}

    /** 近くの、同じ種類の仲間(自分は除く)。 */
    public static List<MmmoMob> mates(MmmoMob m, double r) {
        return m.level().getEntitiesOfClass(MmmoMob.class, m.getBoundingBox().inflate(r, 6, r), a -> a != m && a.isAlive() && a.getClass() == m.getClass());
    }

    /** 近くの味方の敵(種類を問わない。自分も入る)。 */
    public static List<MmmoMob> friends(MmmoMob m, double r) {
        return m.level().getEntitiesOfClass(MmmoMob.class, m.getBoundingBox().inflate(r, 6, r), a -> a.isAlive() && (a == m || !Moves.foe(m, a)));
    }

    /** 群れの中の立ち位置。形の無い種類・1 体だけ・相手が居ない時は null。 */
    @Nullable
    public static Vec3 spot(MmmoMob m) {
        Form form = FORMS.get(m.kindId());
        LivingEntity t = m.getTarget();
        if (form == null || t == null || !t.isAlive()) return null;
        List<MmmoMob> all = new java.util.ArrayList<>(mates(m, RANGE));
        all.removeIf(a -> a.getTarget() != t);
        if (all.isEmpty()) return null;
        all.add(m);
        all.sort(Comparator.comparingInt(net.minecraft.world.entity.Entity::getId));
        int i = all.indexOf(m), n = Math.min(6, all.size());
        // 基準の向き: 一番若い番号の仲間が今居る方(相手が回っても、輪ごと振り回されない)
        Vec3 lead = Moves.flat(t.position(), all.getFirst().position());
        if (lead == Vec3.ZERO) return null;
        double a = form == Form.SURROUND ? Math.PI * 2 * (i % n) / n : Math.toRadians(FAN) * ((i + 1) / 2 * (i % 2 == 0 ? 1 : -1)) / Math.max(1, n - 1);
        double r = Math.max(m.preferredMin() + 0.3, m.preferredMax() - 0.4);
        Vec3 to = t.position().add(lead.yRot((float) a).scale(r));
        return to;
    }
}
