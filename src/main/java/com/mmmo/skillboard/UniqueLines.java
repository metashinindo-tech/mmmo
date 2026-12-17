package com.mmmo.skillboard;

import com.mmmo.playerclass.PlayerRpg;
import com.mmmo.playerclass.Progression;
import com.mmmo.skill.SkillDef;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.world.entity.player.Player;

/**
 * 固有の筋(依頼者 2026-12-07「専用アクティブスキルと専用パッシブの今の効果を分解してスキルボードで強化していく形」)。
 * 職ごとに区画の中を外へ伸びる線のマス(kind = unique、value = 職|スキル|部品)。取ると、その職のスキルの部品が強くなる。
 * 取れるのは誰でも、効くのはその職(基本職は classId、上級職は job)の人だけ(依頼者「取れるけど効果はない」)。値段は魂石(内 10・中 15・外 25。依頼者)。
 * 部品(STEP。数は私の判断の初期値): scale 威力 +15%、mana マナ −15%、cooldown 待ち時間 −15%、spell 魔法の段 +1、status 状態異常の長さ +50%、duration 持続 +40%、
 * count 数 +1、radius 範囲 +30%。部品はスキルの形から tools/gen_skill_board.py の part_of が選ぶ。
 * 固有パッシブ(ClassTraits・JobTraits)の分解はまだ(次の段)。
 * 部品の追加(依頼者 2026-12-08「別の部品案」→ 案のまま。同じ技に同じ部品が重なっていた所を替えた): effect 効き目 +15%(回復・蘇生・強化の量。scale と同じく定義に掛ける。
 * 魔装化と永続化は定数に掛ける)、hp_cost 払う体力 −1/3、mana_cost 魔装の盾でマナで受ける量 −15%、blade_time 刃の残る時間 +30%、evade 刃渡りの後 2 秒 回避率 +20%、
 * mark 投げ槍の印 +50%、guard_after 精霊の盾の後 5 秒 受ける傷 −15%、weak 精霊の弱点 +5%(130% → 135%)、puppet_hp 傀儡の体力 +15%、puppet_power 傀儡の傷 +15%、
 * crit 狙撃のクリティカル率 +10%。死霊の爆ぜの範囲・呼び出しの持続・亡骸起こしの数は、前からある部品(radius・duration・count)を読む所を足した。
 */
public final class UniqueLines {

    public static final double SCALE = 0.15, MANA = 0.15, COOLDOWN = 0.15, STATUS = 0.5, DURATION = 0.4, RADIUS = 0.3;
    public static final int SPELL = 1, COUNT = 1;
    public static final double EFFECT = 0.15, HP_COST = 1.0 / 3, MANA_COST = 0.15, BLADE_TIME = 0.3, EVADE = 0.2, MARK = 0.5, GUARD_AFTER = 0.15, WEAK = 0.05,
            PUPPET_HP = 0.15, PUPPET_POWER = 0.15, CRIT = 0.10;
    public static final int EVADE_TICKS = 40, GUARD_TICKS = 100;

    /** 1 + per × 部品の数(部品を読む所の倍率)。 */
    public static double step(Player p, String skill, String part, double per) {
        return 1 + per * count(p, skill, part);
    }

    private UniqueLines() {}

    /** マスの値を分ける(職, スキル, 部品)。形が違えば null。 */
    @Nullable
    public static String[] parse(String value) {
        String[] s = value.split("\\|");
        return s.length == 3 ? s : null;
    }

    /** その人に効く筋か(基本職か上級職が合う)。 */
    public static boolean ownedBy(Player p, String job) {
        PlayerRpg r = Progression.get(p);
        return job.equals(r.classId()) || job.equals(r.job());
    }

    /** 取ったマスのうち、このスキルの部品 part の数(効く物だけ)。 */
    public static int count(Player p, String skill, String part) {
        BoardLog l = SkillBoard.log(p);
        if (l.taken().size() < 2) return 0;
        BoardDef b = SkillBoard.board();
        int n = 0;
        for (String id : l.taken()) {
            BoardDef.Node node = b.node(id);
            if (node == null || !BoardDef.UNIQUE.equals(node.kind())) continue;
            String[] v = parse(node.value());
            if (v != null && v[1].equals(skill) && v[2].equals(part) && ownedBy(p, v[0])) n++;
        }
        return n;
    }

    /** スキルの定義に、取った部品を掛けた写し(何も無ければそのまま)。 */
    @Nullable
    public static SkillDef apply(Player p, String skill, @Nullable SkillDef d) {
        if (d == null || skill.isEmpty() || SkillBoard.log(p).taken().size() < 2) return d;
        int sc = count(p, skill, "scale"), mn = count(p, skill, "mana"), cd = count(p, skill, "cooldown"), sp = count(p, skill, "spell"),
                st = count(p, skill, "status"), du = count(p, skill, "duration"), cn = count(p, skill, "count"), ra = count(p, skill, "radius"),
                ef = count(p, skill, "effect"), hc = count(p, skill, "hp_cost");
        if (sc + mn + cd + sp + st + du + cn + ra + ef + hc == 0) return d;
        Optional<SkillDef.Status> status = d.status().map(s -> new SkillDef.Status(s.effect(), (int) Math.min(20 * 60, Math.round(s.ticks() * (1 + STATUS * st)))));
        SkillDef.Extra x = d.extra();
        SkillDef.Extra extra = new SkillDef.Extra(x.backScale(), x.count() + COUNT * cn, x.spread(), x.pierce(), (int) Math.round(x.duration() * (1 + DURATION * du)),
                x.requires(), x.school(), x.needSchool(), x.needCount(), (float) (x.hpCost() * Math.max(0, 1 - HP_COST * hc)), x.only());
        return new SkillDef(d.motion(), d.effect(), d.ultimate(), (float) (d.mana() * Math.max(0.1, 1 - MANA * mn)), (int) Math.round(d.cooldown() * Math.max(0.1, 1 - COOLDOWN * cd)),
                (float) (d.scale() * (1 + SCALE * sc) * (1 + EFFECT * ef)), (float) (d.radius() * (1 + RADIUS * ra)), d.angle(), d.forward(), d.lunge(), d.launch(), d.knockback(), d.color(),
                d.spell(), d.spellLevel() + SPELL * sp, status, extra);
    }
}
