package com.mmmo.skill.fx;

import com.mmmo.skill.SkillDef;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * スキルのエフェクト(依頼者の指示 2026-11-16: アクティブスキルのエフェクトを自作で作り込む)。サーバーは種類・場所・向き・大きさ・角度・色・重さだけを送り、
 * 組み立ては client/fx/SkillFxClient(絵は tools/gen_mob_fx.py の粒を使う)。どのスキルも SkillEffects.apply から自動で選ぶ(play)。
 */
public final class SkillFx {

    public enum Kind {
        /** 斬撃の弧(前の扇)。 */
        SLASH,
        /** 地を打つ衝撃(全周)。 */
        NOVA,
        /** 踏み込みの軌跡。 */
        DASH,
        /** 足元の紋(詠唱・場・召喚)。 */
        CIRCLE,
        /** 癒やし(立ちのぼる光)。 */
        HEAL,
        /** 強化の纏い(体を巻く光)。 */
        AURA,
        /** 挑発(赤い咆哮の輪)。 */
        TAUNT,
        /** 弾を放つ(口元の閃き)。 */
        MUZZLE,
        /** 弾が当たる(弾ける輪と火花)。 */
        IMPACT,
        /** 空から降る(矢の雨・星)。 */
        STARFALL,
        /** 落雷。 */
        LIGHTNING,
        /** 氷の棘。 */
        FROST,
        /** 炎のはじけ。 */
        FLAME,
        /** 蘇り(光の柱)。 */
        REVIVE,
        /** 多重障壁(size = 残りの枚数。heavy = 1 枚割れた時)。2026-11-17 */
        BARRIER,
        /** 歌(足元から広がる音の粒)。2026-11-17 */
        SONG,
        /** 爆発(火の玉が膨らみ、衝撃の輪が当たりの半径まで、煙・火の粉・焦げ跡。色で火・魂の火を選ぶ。heavy = 大技)。2026-11-23 */
        EXPLOSION,
        /** メテオ(空から火の玉が降る。size = 当たりの半径、angle = 着くまでの tick)。爆発は着いた時の EXPLOSION。2026-11-23 */
        METEOR,
        /** 炎の道(場所 → yaw の向きへ size ブロック)。2026-11-23 */
        FIRE_TRAIL,
        /** 組み合わせのエフェクトの弾け(場所に煙・火花・破片。相手ごとの場所はサーバーしか知らないので合図で送る。heavy = 閃光つきの強い弾け)。2026-11-25 */
        MIX;

        /** MIX の中身(angle の所に入れて送る。通信の形は同じ): 弾け(相手の所)、罠の目印(置いた所。続く間は送り直す)、罠が噛む、
         *  飛ぶ斬撃(向きは yaw)、纏う光(heavy = 解き放つ。size = 囲む半径)。後ろの 2 つは色をサーバーが決める技(魔剣士の属性)のため。 */
        public static final int MIX_BURST = 360, MIX_TRAP = 1, MIX_SNAP = 2, MIX_WAVE = 4, MIX_AURA = 5;
        /** 空振りの軌跡(2026-11-26): 斬る武器の弧、槍の突きの筋。heavy = 軽い攻撃でない、size = +1 で右手・-1 で左手。 */
        public static final int MIX_SWING = 6, MIX_THRUST = 7;
        /** 刃の筋(2026-11-27。投刃士の入れ替え・回収・霧切): 場所から yaw の向きへ size ブロックの細い筋。heavy = 両端に弾け。 */
        public static final int MIX_LINE = 8;
        /** 呪文の着弾(2026-12-08。SpellHits): 当たった所に色ごとの上乗せ(炎の舌・稲妻・氷の破片と棘・風の弧)。size = 相手の幅、heavy = 強い当たり。 */
        public static final int MIX_SPELL = 9;
        /** 魔装開放の光の奔流(2026-12-09): 場所(使った人の足元)から yaw の向きへ。size = 段 × TORRENT_STAGE + 半径(段が上がるほど太く長い)。 */
        public static final int MIX_TORRENT = 10;
        public static final int TORRENT_STAGE = 100;

        public static Kind byOrdinal(int i) {
            return values()[Math.max(0, Math.min(values().length - 1, i))];
        }
    }

    /** 届ける距離。 */
    public static final double RANGE = 64.0;

    private SkillFx() {}

    /** GameTest で送った物を見るための聞き手(普段は null)。 */
    public static java.util.function.Consumer<SkillFxPayload> spy;

    public static void send(ServerLevel level, Kind kind, Vec3 at, float yaw, float size, float angle, int color, boolean heavy) {
        send(level, kind, at, yaw, size, angle, color, heavy, null);
    }

    /** 使った人つき(他の人の演出は縮めて見せる)。 */
    public static void send(ServerLevel level, Kind kind, Vec3 at, float yaw, float size, float angle, int color, boolean heavy, @javax.annotation.Nullable net.minecraft.world.entity.Entity owner) {
        SkillFxPayload p = new SkillFxPayload(kind, at.x, at.y, at.z, yaw, size, angle, color, heavy, owner == null ? -1 : owner.getId());
        if (spy != null) spy.accept(p);
        PacketDistributor.sendToPlayersNear(level, null, at.x, at.y, at.z, RANGE, p);
    }

    /** GameTest で送ったスキルごとの演出を見るための聞き手(普段は null)。 */
    public static java.util.function.Consumer<SkillShowPayload> showSpy;

    /**
     * スキルを使った時(SkillEffects.apply)。2026-11-20: スキルごとの自作の演出(SkillShowPayload。組み立てはクライアントの client/fx/SkillShows)を送る。
     * ID の分からないスキル(デザリアの必殺など)は、前の通り効果の種類と形から選ぶ(playGeneric)。
     */
    public static void play(ServerLevel level, LivingEntity caster, SkillDef def) {
        String id = com.mmmo.skill.SkillDefs.idOf(def);
        if (id == null) {
            playGeneric(level, caster, def);
            return;
        }
        if (id.equals(PRELUDED.remove(caster.getId()))) return;   // 動きの始まりに送ってある
        show(level, caster, def, id, 0);
    }

    /** 動きの始まりに送った演出(使った人の番号 → スキル)。効果の時に二重に送らない。 */
    private static final java.util.Map<Integer, String> PRELUDED = new java.util.concurrent.ConcurrentHashMap<>();

    /** スキルの動きの始まり(SkillRunner.start)。lead = 効果が出るまでの tick。構えの光から演出を始める。 */
    public static void prelude(ServerLevel level, LivingEntity caster, SkillDef def, int lead) {
        String id = com.mmmo.skill.SkillDefs.idOf(def);
        if (id == null) return;
        PRELUDED.put(caster.getId(), id);
        show(level, caster, def, id, Math.max(0, lead));
    }

    private static void show(ServerLevel level, LivingEntity caster, SkillDef def, String id, int lead) {
        int[] hits = com.mmmo.combat.motion.MotionTiming.hitTicks(com.mmmo.combat.motion.MotionTiming.hits(def.motion()));
        Vec3 at = caster.position();
        SkillShowPayload p = new SkillShowPayload(id, def.effect(), caster.getId(), at.x, at.y, at.z, caster.getYRot(), caster.getXRot(),
                def.radius(), def.angle(), com.mmmo.skill.SkillEffects.skyForward(caster, def), def.lunge(), def.color(), def.ultimate(), lead, hits);
        if (showSpy != null) showSpy.accept(p);
        PacketDistributor.sendToPlayersNear(level, null, at.x, at.y, at.z, RANGE, p);
        if (com.mmmo.combat.shot.Arrows.SKY_SHOT.contains(id)) {   // 降る矢: 当たりの SKY_LEAD tick 前に、当たりと同じ中心へ(2026-12-23)
            Runnable rain = () -> {
                if (caster.isAlive()) send(level, Kind.EXPLOSION, com.mmmo.skill.SkillEffects.skyCenter(level, caster, def), caster.getYRot(), def.radius(), BookFx.angle(id, 0), def.color(), false, caster);
            };
            if (lead > SKY_LEAD) com.mmmo.core.Scheduler.later(level, lead - SKY_LEAD, rain);
            else rain.run();
        }
    }

    /** 降る矢の絵を、当たりの何 tick 前から見せるか。 */
    public static final int SKY_LEAD = 2;

    /** 前の形(効果の種類と形からエフェクトを選ぶ)。 */
    public static void playGeneric(ServerLevel level, LivingEntity caster, SkillDef def) {
        String motion = def.motion().substring(def.motion().lastIndexOf('/') + 1);
        boolean heavy = def.ultimate();
        float yaw = caster.getYRot();
        Vec3 look = Vec3.directionFromRotation(0F, yaw);
        Vec3 feet = caster.position();
        int color = def.color();
        switch (def.effect()) {
            case SkillDef.AREA -> {
                Vec3 center = feet.add(look.scale(def.forward()));
                if (def.lunge() > 0) send(level, Kind.DASH, feet, yaw, def.lunge() * 2.5F, 0, color, heavy);
                if (motion.equals("arrow_rain") || motion.equals("bow_step") || motion.equals("staff_ultimate")) {
                    send(level, Kind.STARFALL, center, yaw, def.radius(), 0, color, heavy);
                } else if (def.angle() >= 300F) {
                    send(level, Kind.NOVA, center, yaw, def.radius(), 360, color, heavy || def.radius() >= 4F);
                } else {
                    send(level, Kind.SLASH, feet, yaw, def.radius() + def.forward(), def.angle(), color, heavy);
                }
            }
            case SkillDef.PROJECTILE -> {
                if (!com.mmmo.combat.shot.MagicBolt.isBow(caster)) send(level, Kind.MUZZLE, caster.getEyePosition().add(0, -0.25, 0).add(caster.getLookAngle().scale(0.8)), yaw, 1F, 0, color, heavy);
            }
            case SkillDef.FIELD -> send(level, Kind.CIRCLE, feet, yaw, Math.max(2F, def.radius()), 0, color, true);
            case SkillDef.BUFF -> {
                send(level, Kind.CIRCLE, feet, yaw, Math.max(1.5F, def.radius() * 0.5F), 0, color, heavy);
                send(level, Kind.AURA, feet, yaw, 1F, 0, color, heavy);
            }
            case SkillDef.TAUNT -> send(level, Kind.TAUNT, feet, yaw, def.radius(), 0, 0xFF4030, heavy);
            case SkillDef.HEAL -> {
                send(level, Kind.CIRCLE, feet, yaw, Math.max(2F, def.radius() * 0.6F), 0, color, heavy);
                send(level, Kind.HEAL, feet, yaw, def.radius(), 0, color, heavy);
            }
            case SkillDef.SPELL -> {
                Kind k = def.spell().contains("lightning") ? Kind.LIGHTNING : def.spell().contains("icicle") ? Kind.FROST : def.spell().contains("fire") ? Kind.FLAME : Kind.CIRCLE;
                send(level, Kind.CIRCLE, feet, yaw, 1.6F, 0, color, false);
                if (k == Kind.LIGHTNING) send(level, k, lookTarget(caster, 18), yaw, 1.5F, 0, 0xB8D8FF, false);
                else if (k != Kind.CIRCLE) send(level, k, caster.getEyePosition().add(0, -0.25, 0).add(caster.getLookAngle().scale(0.8)), yaw, 1F, 0, color, false);
                else if (def.spell().contains("heal")) send(level, Kind.HEAL, feet, yaw, 2F, 0, 0x8FE0A0, false);
            }
            case SkillDef.REVIVE -> send(level, Kind.REVIVE, feet, yaw, 2F, 0, color, true);
            case SkillDef.SUMMON -> send(level, Kind.CIRCLE, feet, yaw, 3F, 0, color, true);
            default -> {
            }
        }
    }

    /** 弾が当たった所(MagicBolt のスキルの弾)。 */
    public static void impact(ServerLevel level, Vec3 at, int color, boolean heavy) {
        send(level, Kind.IMPACT, at, 0F, heavy ? 1.6F : 1F, 0, color, heavy);
    }

    /** 見ている先(届く距離まで、地面かブロックに当たった所)。 */
    private static Vec3 lookTarget(LivingEntity e, double reach) {
        Vec3 from = e.getEyePosition(), to = from.add(e.getLookAngle().scale(reach));
        var hit = e.level().clip(new net.minecraft.world.level.ClipContext(from, to, net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, e));
        return hit.getLocation();
    }
}
