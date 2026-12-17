package com.mmmo.gametest;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.shot.MagicBolt;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.DeathAsh;
import com.mmmo.mob.Gaits;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.MobDef;
import com.mmmo.mob.MobDefs;
import com.mmmo.mob.PoiseTier;
import com.mmmo.mob.Stance;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.MoveTiming;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.ai.MoveTimings;
import com.mmmo.mob.kinds.Goblin;
import com.mmmo.mob.kinds.HornedBoar;
import com.mmmo.mob.kinds.MeadowSlime;
import com.mmmo.mob.kinds.PlainsWolf;
import com.mmmo.mob.status.StatusEffect;
import com.mmmo.mob.status.Statuses;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.Progression;
import com.mmmo.skill.SkillDefs;
import com.mmmo.skill.SkillEffects;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 敵の土台: 定義と技の時刻、基準表からの数値、強靱と怯み・ダウン、構え崩し、パリィ、状態異常、技の進行、経験値。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class MobGameTests {

    private static final List<EntityType<? extends MmmoMob>> KINDS() {
        return List.of(ModEntityTypes.MEADOW_SLIME.get(), ModEntityTypes.PLAINS_WOLF.get(), ModEntityTypes.HORNED_BOAR.get(), ModEntityTypes.GOBLIN.get(), ModEntityTypes.GALE_WARDEN.get(),
                ModEntityTypes.MOSS_WOLF.get(), ModEntityTypes.HORNED_DEER.get(), ModEntityTypes.THORN_SPIDER.get(), ModEntityTypes.SPORE_FUNGUS.get(),
                ModEntityTypes.WISP.get(), ModEntityTypes.HOLLOW_MAN.get(), ModEntityTypes.SAPLING_SENTINEL.get(), ModEntityTypes.QUEEN_SPIDER.get(), ModEntityTypes.BLIGHTED_SPIRIT.get());
    }

    /**
     * 崩れ方(依頼者の指定 2026-11-12): ダウン・崩れ・死亡で、体ごと横へ倒さない(root と hurt を大きく回さない。体つきごとの崩れ方は骨で作る)。
     * ダウンと崩れの長さは Java の時間と合う。死に際の灰は頭から順に足元まで下がり、実体が消える前に下がり切る。
     */
    @GameTest(template = "empty")
    public static void collapseKeepsBodyUpright(GameTestHelper helper) {
        for (EntityType<? extends MmmoMob> type : KINDS()) {
            String kind = type.create(helper.getLevel()).kindId();
            JsonObject anims = T.resourceJson("/assets/mmmo/animations/entity/" + kind + ".animation.json").getAsJsonObject().getAsJsonObject("animations");
            for (String name : List.of("down", "break", "death")) {
                String key = "animation." + kind + "." + name;
                T.check(anims.has(key), key + " が無い");
                JsonObject bones = anims.getAsJsonObject(key).getAsJsonObject("bones");
                for (String whole : List.of("root", "hurt")) {
                    if (!bones.has(whole) || !bones.getAsJsonObject(whole).has("rotation")) continue;
                    double tilt = maxTilt(bones.getAsJsonObject(whole).get("rotation"));
                    T.check(tilt < MAX_WHOLE_TILT, key + " が体ごと倒れている(" + whole + " の傾き " + tilt + " 度)");
                }
                T.check(bones.size() > 2, key + " が体の骨を動かしていない");
            }
            T.near(anims.getAsJsonObject("animation." + kind + ".down").get("animation_length").getAsDouble(), MmmoMob.DOWN_TICKS / 20.0, 1e-3, kind + " のダウンの長さ");
            T.near(anims.getAsJsonObject("animation." + kind + ".break").get("animation_length").getAsDouble(), MmmoMob.BREAK_TICKS / 20.0, 1e-3, kind + " の崩れの長さ");
        }
        T.check(!DeathAsh.active(DeathAsh.START - 1) && DeathAsh.active(DeathAsh.START), "灰の出始め");
        T.near(DeathAsh.top(10, 12, DeathAsh.START), 12, 1e-9, "灰は頭から");
        T.near(DeathAsh.top(10, 12, DeathAsh.START + DeathAsh.SPAN), 10, 1e-9, "灰は足元まで");
        T.check(DeathAsh.top(10, 12, DeathAsh.START + 5) > DeathAsh.top(10, 12, DeathAsh.START + 6), "灰は下がっていく");
        T.check(DeathAsh.START + DeathAsh.SPAN < VANILLA_DEATH_TICKS && DeathAsh.STAIN_AT < VANILLA_DEATH_TICKS, "実体が消える前に灰になり切る");
        T.check(DeathAsh.mix(0x102030, 0x304050, 0F) == 0x102030 && DeathAsh.mix(0x102030, 0x304050, 1F) == 0x304050, "色の混ぜ方");
        helper.succeed();
    }

    /** 体ごとの傾き(度)の上限(よろめきの揺れは通す)と、バニラが倒れた実体を消すまでの tick。 */
    private static final double MAX_WHOLE_TILT = 30.0;
    private static final int VANILLA_DEATH_TICKS = 20;

    /** 動きの json の回転(配列か、時刻 → 配列・post/pre の表)から、横(z)と前後(x)の傾きの最大。 */
    private static double maxTilt(JsonElement rotation) {
        if (rotation.isJsonArray()) {
            JsonArray a = rotation.getAsJsonArray();
            if (a.size() == 3 && a.get(0).isJsonPrimitive()) return Math.max(Math.abs(a.get(0).getAsDouble()), Math.abs(a.get(2).getAsDouble()));
            double m = 0;
            for (JsonElement e : a) m = Math.max(m, maxTilt(e));
            return m;
        }
        if (rotation.isJsonObject()) {
            double m = 0;
            for (var e : rotation.getAsJsonObject().entrySet()) m = Math.max(m, maxTilt(e.getValue()));
            return m;
        }
        return 0;
    }

    /**
     * 歩容の表(足が滑らないための対応): どの敵にも歩容があり、表の動きが動きのファイルにあって長さが合い、
     * 速さから選んだ歩容と再生の速さで「1 秒に進む距離 = 実際の速さ」になる(= 足が地面と同じ速さで動く)。境目では行き戻りしない。
     */
    @GameTest(template = "empty")
    public static void gaitsMatchSpeed(GameTestHelper helper) {
        for (EntityType<? extends MmmoMob> type : KINDS()) {
            MmmoMob probe = type.create(helper.getLevel());
            String kind = probe.kindId();
            double grow = probe.fxScale();  // 大きくしたボスは、ゆっくり歩く速さの目安も体の大きさの分だけ大きい
            List<Gaits.Gait> gaits = Gaits.of(kind);
            T.check(!gaits.isEmpty() && gaits.get(0).minSpeed() == 0 && gaits.get(0).anim().equals("walk"), kind + " の歩容の表: " + gaits);
            JsonObject anims = T.resourceJson("/assets/mmmo/animations/entity/" + kind + ".animation.json").getAsJsonObject().getAsJsonObject("animations");
            for (int i = 0; i < gaits.size(); i++) {
                Gaits.Gait g = gaits.get(i);
                String key = "animation." + kind + "." + g.anim();
                T.check(anims.has(key) && anims.getAsJsonObject(key).get("loop").getAsBoolean(), key + " が無い・繰り返しではない");
                T.near(anims.getAsJsonObject(key).get("animation_length").getAsDouble(), g.length(), 1e-3, key + " の長さ");
                if (i > 0) T.check(g.minSpeed() > gaits.get(i - 1).minSpeed() && g.designSpeed() > gaits.get(i - 1).designSpeed(), kind + " の歩容の並び(遅い順)");
                // 設計の速さは、その歩容の帯の中にある
                double hi = i + 1 < gaits.size() ? gaits.get(i + 1).minSpeed() : Double.MAX_VALUE;
                T.check(g.designSpeed() >= g.minSpeed() && g.designSpeed() < hi, kind + "/" + g.anim() + " の設計の速さ " + g.designSpeed() + " が帯の外");
            }
            // ふだんの移動(0.8 倍)と追う時(1.0 倍)の速さで: 再生の速さ × 歩幅 ÷ 周期 = 速さ
            double attr = MobDefs.of(kind).speed();
            for (double v : new double[] {Gaits.groundSpeed(attr * 0.8), Gaits.groundSpeed(attr), 0.8 * grow, 1.5 * grow}) {
                Gaits.Gait g = Gaits.pick(gaits, v, null);
                double rate = Gaits.rate(g, v);
                T.check(rate > Gaits.MIN_RATE && rate < Gaits.MAX_RATE, kind + " の速さ " + v + " で再生の速さが限界: " + rate + "(" + g.anim() + ")");
                T.near(rate * g.stride() / g.length(), v, 1e-6, kind + " の速さ " + v + " で進む距離");
            }
        }
        // 境目の行き戻り: 上がる時は境目の少し上まで、下がる時は少し下まで、今の歩容のまま
        List<Gaits.Gait> wolf = Gaits.of("plains_wolf");
        Gaits.Gait walk = wolf.get(0), trot = wolf.get(1);
        T.check(Gaits.pick(wolf, trot.minSpeed() * 1.02, walk) == walk && Gaits.pick(wolf, trot.minSpeed() * 1.2, walk) == trot, "上がる時の境目");
        T.check(Gaits.pick(wolf, trot.minSpeed() * 0.98, trot) == trot && Gaits.pick(wolf, trot.minSpeed() * 0.8, trot) == walk, "下がる時の境目");
        T.check(Gaits.pick(wolf, 9.0, walk).anim().equals("sprint") && Gaits.pick(List.of(), 3.0, null) == null, "遠い歩容・空の表");
        T.check(Gaits.parse(com.google.gson.JsonParser.parseString("{\"x\": [{\"anim\": \"walk\", \"length\": 0, \"stride\": 1, \"min_speed\": 0}, 3], \"y\": 5}")).isEmpty(), "崩れた表は読み飛ばす");
        helper.succeed();
    }

    /** 歩く速さの式(Gaits.groundSpeed)が、実際の移動と合う: スライムを歩かせ、落ち着いた速さを測る。歩容の設計の速さはこの式から出している。 */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void walkingSpeedMatchesFormula(GameTestHelper helper) {
        MeadowSlime slime = helper.spawnWithNoFreeWill(ModEntityTypes.MEADOW_SLIME.get(), 2.5F, 2F, 2.5F);
        Vec3 goal = helper.absoluteVec(new Vec3(2.5, 2, 12.5));
        double[] at = new double[2];
        helper.onEachTick(() -> {
            slime.getNavigation().moveTo(goal.x, goal.y, goal.z, 1.0);
            if (helper.getTick() == 25) at[0] = slime.getZ();
            if (helper.getTick() == 45) at[1] = slime.getZ();
        });
        helper.runAfterDelay(46, () -> {
            double measured = Math.abs(at[1] - at[0]);
            double want = Gaits.groundSpeed(slime.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED));
            T.between(measured, want * 0.88, want * 1.12, "スライムが 1 秒に進んだ距離(式: " + want + ")");
            helper.succeed();
        });
    }

    /** どの敵も定義が JSON から読め、どの技も時刻の表にあり、動きのファイルの長さが表(と反応の長さ)と合う。 */
    @GameTest(template = "empty")
    public static void defsTimingsAndAnimationsMatch(GameTestHelper helper) {
        T.check(MobDefs.LOADER.filesFound() >= 4 && MoveTimings.LOADER.filesFound() >= 4, "敵の JSON が読めていない");
        for (EntityType<? extends MmmoMob> type : KINDS()) {
            MmmoMob m = type.create(helper.getLevel());
            String kind = m.kindId();
            T.check(MobDefs.LOADER.get(Mmmo.id(kind)) != null, kind + " の定義が無い");
            JsonObject anims = T.resourceJson("/assets/mmmo/animations/entity/" + kind + ".animation.json").getAsJsonObject().getAsJsonObject("animations");
            for (String a : List.of("idle", "walk", "death")) T.check(anims.has("animation." + kind + "." + a), kind + " の動き " + a + " が無い");
            check(anims, kind, "flinch_front", MmmoMob.FLINCH_TICKS);
            check(anims, kind, "flinch_back", MmmoMob.FLINCH_TICKS);
            check(anims, kind, "down", MmmoMob.DOWN_TICKS);
            check(anims, kind, "break", MmmoMob.BREAK_TICKS);
            for (Move mv : m.moveGoal().moves()) {
                T.check(MoveTimings.LOADER.get(Mmmo.id(kind)).containsKey(mv.anim()), kind + "/" + mv.anim() + " が時刻の表に無い");
                check(anims, kind, mv.anim(), mv.timing(m).total());
            }
            m.discard();
        }
        helper.succeed();
    }

    private static void check(JsonObject anims, String kind, String anim, int ticks) {
        String key = "animation." + kind + "." + anim;
        T.check(anims.has(key), key + " が無い");
        T.near(anims.getAsJsonObject(key).get("animation_length").getAsDouble(), ticks / 20.0, 1e-3, key + " の長さ");
    }

    /** 体力と攻撃力は基準表(役割 × レベル)× 定義の倍率。レベルを変えると付け直し、満タンになる。 */
    @GameTest(template = "empty")
    public static void statsFromBaseline(GameTestHelper helper) {
        for (EntityType<? extends MmmoMob> type : KINDS()) {
            MmmoMob m = helper.spawnWithNoFreeWill(type, 3.5F, 2F, 3.5F);
            MobDef d = m.def();
            m.setMobLevel(6);
            T.near(m.getMaxHealth(), Baseline.mobHp(d.role(), 6) * d.hpScale(), 1e-3, m.kindId() + " の最大体力");
            T.near(m.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE), Baseline.mobAttack(d.role(), 6) * d.atkScale(), 1e-3, m.kindId() + " の攻撃力");
            T.near(m.getHealth(), m.getMaxHealth(), 1e-3, m.kindId() + " は満タン");
            T.near(m.poise(), d.tier().poise, 1e-6, m.kindId() + " の強靱");
            m.discard();
        }
        helper.succeed();
    }

    private static DamageSource light(GameTestHelper helper, ServerPlayer p) {
        return helper.getLevel().damageSources().playerAttack(p);
    }

    /** 兵士の強靱(3)は軽い攻撃 3 回で怯み、短い間に 3 回怯むとダウン。重装(8)は軽い攻撃 3 回では怯まない。 */
    @GameTest(template = "empty")
    public static void poiseFlinchAndChainDown(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "poise");
        MeadowSlime slime = helper.spawnWithNoFreeWill(ModEntityTypes.MEADOW_SLIME.get(), 3.5F, 2F, 3.5F);
        slime.setMobLevel(10);
        T.check(slime.def().tier() == PoiseTier.SOLDIER, "スライムが兵士ではない");
        for (int i = 0; i < 2; i++) hit(slime, light(helper, p));
        T.check(!slime.flinching(), "2 回で怯んだ");
        hit(slime, light(helper, p));
        T.check(slime.flinching(), "3 回で怯まない");
        for (int i = 0; i < 6; i++) hit(slime, light(helper, p));
        T.check(slime.isDown() && !slime.flinching(), "3 回怯んでダウンしない");
        HornedBoar boar = helper.spawnWithNoFreeWill(ModEntityTypes.HORNED_BOAR.get(), 7.5F, 2F, 3.5F);
        boar.setMobLevel(10);
        for (int i = 0; i < 3; i++) hit(boar, light(helper, p));
        T.check(!boar.flinching(), "重装が軽い攻撃 3 回で怯んだ");
        // 当たりの大きさ(依頼者の指示 2026-11-17): 大きさの倍率を掛けても、突き上げは体の先 2 ブロックほど・突進は体の幅ほど
        double width = ModEntityTypes.HORNED_BOAR.get().getWidth() * boar.sizeScale();
        T.check(HornedBoar.GORE_RANGE * boar.sizeScale() - width / 2 <= 2.2, "イノシシの突き上げが遠くまで届く: " + HornedBoar.GORE_RANGE * boar.sizeScale());
        T.check(HornedBoar.CHARGE_RADIUS * boar.sizeScale() <= width, "イノシシの突進の当たりが体より広い: " + HornedBoar.CHARGE_RADIUS * boar.sizeScale() + " / " + width);
        helper.succeed();
    }

    private static boolean hit(MmmoMob m, DamageSource s) {
        m.invulnerableTime = 0;
        return m.hurt(s, 1F);
    }

    /** 守りの構え: 正面の軽い攻撃は 1/4。重い弾では崩れず、スキルで崩れる(強攻撃の廃止: 依頼者の決定 2026-11-12)。崩れの間は 1.5 倍。 */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void guardStanceBrokenBySkill(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "guard");
        Progression.assignClass(p, ClassDefs.KNIGHT);
        Goblin g = helper.spawnWithNoFreeWill(ModEntityTypes.GOBLIN.get(), 3.5F, 2F, 3.5F);
        g.setMobLevel(20);
        Vec3 front = g.position().add(Vec3.directionFromRotation(0F, g.yBodyRot).scale(2));
        p.moveTo(front.x, front.y, front.z);
        g.setStance(Stance.GUARD);
        float before = g.getHealth();
        hitAmount(g, light(helper, p), 8F);
        T.near(before - g.getHealth(), 8F * MmmoMob.GUARD_FRONT_MULT * com.mmmo.playerclass.ClassTraits.KNIGHT_POWER, 1e-3, "守りの構えの正面の傷");   // 騎士 ×0.8(2026-12-08)
        T.check(g.stance() == Stance.GUARD && !g.isBroken(), "軽い攻撃で崩れた");
        MagicBolt bolt = MagicBolt.shoot(p, HitGrade.HEAVY, 1F);
        bolt.discard();
        hitAmount(g, helper.getLevel().damageSources().mobProjectile(bolt, p), 8F);
        T.check(!g.isBroken(), "スキルでない重い弾で崩れた");
        g.setStance(Stance.GUARD);
        T.check(SkillEffects.apply(p, SkillDefs.of("sword_whirl"), HitGrade.HEAVY) >= 1, "旋風斬が当たらない");
        T.check(g.isBroken() && g.stance() == Stance.NONE, "守りの構えがスキルで崩れない");
        before = g.getHealth();
        hitAmount(g, light(helper, p), 8F);
        T.near(before - g.getHealth(), 8F * MmmoMob.BREAK_DAMAGE_MULT * com.mmmo.playerclass.ClassTraits.KNIGHT_POWER, 1e-3, "崩れの傷");   // 騎士 ×0.8(2026-12-08)
        helper.succeed();
    }

    /** 敵の攻撃は敵に当たらない(範囲・扇・弾)。敵でない相手には当たる。 */
    @GameTest(template = "empty")
    public static void mobAttacksSpareOtherMobs(GameTestHelper helper) {
        // FakePlayer は世界の実体の一覧に入らないので、敵でない相手(村人)で範囲を確かめる
        net.minecraft.world.entity.npc.Villager p = helper.spawnWithNoFreeWill(EntityType.VILLAGER, 4.5F, 2F, 3.5F);
        Goblin g = helper.spawnWithNoFreeWill(ModEntityTypes.GOBLIN.get(), 3.5F, 2F, 3.5F);
        PlainsWolf w = helper.spawnWithNoFreeWill(ModEntityTypes.PLAINS_WOLF.get(), 3.5F, 2F, 4.5F);
        List<LivingEntity> hit = Moves.foes(g, g.position(), 3.0);
        T.check(hit.contains(p) && !hit.contains(w), "範囲の相手: " + hit);
        MagicBolt bolt = MagicBolt.shoot(g, HitGrade.LIGHT, 1F);
        T.check(bolt != null && bolt.canHit(p) && !bolt.canHit(w), "敵の弾が敵に当たる");
        bolt.discard();
        helper.succeed();
    }

    private static void hitAmount(MmmoMob m, DamageSource s, float amount) {
        m.invulnerableTime = 0;
        m.hurt(s, amount);
    }

    /** 溜めの構えはスキルで崩れる(スライムの押し潰し)。攻めの構えはパリィで崩れ、構えが無ければパリィで長く怯む。 */
    @GameTest(template = "empty")
    public static void chargeBrokenBySkillAndParry(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "charge");
        p.moveTo(helper.absoluteVec(new Vec3(3.5, 2, 3.5)));
        Progression.assignClass(p, ClassDefs.KNIGHT);
        MeadowSlime slime = helper.spawnWithNoFreeWill(ModEntityTypes.MEADOW_SLIME.get(), 4.5F, 2F, 4.5F);
        slime.setMobLevel(20);
        slime.setStance(Stance.CHARGE);
        T.check(SkillEffects.apply(p, SkillDefs.of("sword_whirl"), HitGrade.HEAVY) >= 1, "旋風斬が当たらない");
        T.check(slime.isBroken(), "溜めの構えがスキルで崩れない");

        PlainsWolf wolf = helper.spawnWithNoFreeWill(ModEntityTypes.PLAINS_WOLF.get(), 9.5F, 2F, 3.5F);
        Move lunge = wolf.moveGoal().moves().stream().filter(m -> m.anim().equals("lunge")).findFirst().orElseThrow();
        wolf.setStance(Stance.ATTACK);
        wolf.onParried(p, lunge);
        T.check(wolf.isBroken(), "攻めの構えがパリィで崩れない");
        PlainsWolf wolf2 = helper.spawnWithNoFreeWill(ModEntityTypes.PLAINS_WOLF.get(), 9.5F, 2F, 7.5F);
        wolf2.onParried(p, lunge);
        T.check(wolf2.flinching() && !wolf2.isBroken(), "構えが無いのにパリィで怯まない");
        helper.succeed();
    }

    /** 状態異常: 耐性で持続が縮み、1 で無効。毒は最大体力の割合で削る。凍結とスタンの間は技を出せない。 */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void statusResistAndTick(GameTestHelper helper) {
        MeadowSlime slime = helper.spawnWithNoFreeWill(ModEntityTypes.MEADOW_SLIME.get(), 3.5F, 2F, 3.5F);
        HornedBoar boar = helper.spawnWithNoFreeWill(ModEntityTypes.HORNED_BOAR.get(), 7.5F, 2F, 3.5F);
        PlainsWolf wolf = helper.spawnWithNoFreeWill(ModEntityTypes.PLAINS_WOLF.get(), 3.5F, 2F, 7.5F);
        T.check(!Statuses.apply(slime, ModEffects.POISON, 100), "毒が効かないスライムに毒が付いた");
        T.check(Statuses.apply(boar, ModEffects.STUN, 100) && boar.getEffect(ModEffects.STUN).getDuration() == 50, "猪のスタンの耐性 0.5");
        T.check(!boar.canAct(), "スタン中に技を出せる");
        T.check(Statuses.apply(wolf, ModEffects.FREEZE, 100) && !wolf.canAct(), "凍結中に技を出せる");
        IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 7.5F, 2F, 7.5F);
        float full = golem.getHealth();
        T.check(Statuses.apply(golem, ModEffects.POISON, 45), "毒が付かない");
        helper.runAfterDelay(StatusEffect.POISON_INTERVAL * 2 + 2, () -> {
            T.near(full - golem.getHealth(), golem.getMaxHealth() * StatusEffect.POISON_RATIO * 2, 0.05, "毒の 2 回ぶんの傷");
            helper.succeed();
        });
    }

    /** 技の進行: 狼に噛みつきをさせると、溜め(表の tick)の前には当たらず、溜めの終わりに当たり、溜めの間は予兆が出て、技の後は待ち時間。 */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void moveGoalRunsMoveAtTableTime(GameTestHelper helper) {
        PlainsWolf wolf = helper.spawn(ModEntityTypes.PLAINS_WOLF.get(), 3.5F, 2F, 3.5F);
        IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 3.5F, 2F, 5.3F);
        wolf.setMobLevel(10);
        Move bite = wolf.moveGoal().moves().stream().filter(m -> m.anim().equals("bite")).findFirst().orElseThrow();
        MoveTiming t = bite.timing(wolf);
        long[] started = {-1}, hitAt = {-1};
        helper.runAfterDelay(2, () -> {
            wolf.forceTarget(golem);
            wolf.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, golem.getEyePosition());
            T.check(wolf.moveGoal().force("bite"), "噛みつきが無い");
        });
        float full = golem.getMaxHealth();
        helper.onEachTick(() -> {
            if (started[0] < 0 && wolf.moveGoal().current() == bite) started[0] = helper.getTick();
            if (hitAt[0] < 0 && golem.getHealth() < full) hitAt[0] = helper.getTick();
        });
        helper.succeedWhen(() -> {
            if (started[0] < 0 || hitAt[0] < 0) throw new GameTestAssertException("まだ噛みついていない");
            T.between(hitAt[0] - started[0], t.windup() - 1, t.windup() + 1, "当たった tick(溜め " + t.windup() + ")");
            if (helper.getTick() < started[0] + t.total() + 2) throw new GameTestAssertException("技の終わりを待っている");
            T.check(wolf.moveGoal().current() != bite, "技が終わらない");
            T.check(golem.hasEffect(ModEffects.BLEED), "噛みつきで出血しない");
        });
    }

    /** 倒すと、倒したプレイヤーに経験値とヴェル(基準表 × レベル差の補正)。 */
    @GameTest(template = "empty")
    public static void killGivesExp(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "killer");
        Progression.setLevel(p, 1);
        Goblin g = helper.spawnWithNoFreeWill(ModEntityTypes.GOBLIN.get(), 3.5F, 2F, 3.5F);
        g.setMobLevel(1);
        long expect = Math.round(Baseline.mobExp(g.def().role(), 1) * Baseline.rewardFactor(1, 1));
        T.check(expect > 0 && expect < Baseline.expToNext(1), "期待する経験値: " + expect);
        long velBefore = com.mmmo.economy.Money.get(p);
        g.hurt(light(helper, p), 10000F);
        T.check(!g.isAlive(), "倒れない");
        long vel = Math.round(Baseline.mobVel(Baseline.data(), g.def().role(), 1));
        T.check(vel > 0 && com.mmmo.economy.Money.get(p) == velBefore + vel, "ヴェル: " + (com.mmmo.economy.Money.get(p) - velBefore) + " (期待 " + vel + ")");
        T.check(Progression.get(p).exp() == expect, "経験値: " + Progression.get(p).exp() + " (期待 " + expect + ")");
        helper.succeed();
    }

    /** 序盤の敵の投げは控えめ(依頼者の指示 2026-11-17): 間隔は近い技の 3 倍以上、選ばれやすさは最低。 */
    @GameTest(template = "empty")
    public static void earlyThrowsAreRare(GameTestHelper helper) {
        T.check(com.mmmo.mob.kinds.Goblin.THROW_COOLDOWN >= 160 && com.mmmo.mob.kinds.Goblin.THROW_WEIGHT == 1, "ゴブリンの投げ");
        T.check(com.mmmo.mob.kinds.Scarecrow.THROW_COOLDOWN >= 180 && com.mmmo.mob.kinds.Scarecrow.THROW_WEIGHT == 1, "かかしの投げ");
        T.check(com.mmmo.mob.kinds.GoblinWarlord.THROW_COOLDOWN >= 200 && com.mmmo.mob.kinds.GoblinWarlord.THROW_WEIGHT == 1, "ゴブリンの将の投げ");
        helper.succeed();
    }

    /** 敵の飛び道具は傷が MOB_SHOT_DAMAGE 倍(依頼者の指示 2026-11-17)。 */
    @GameTest(template = "empty")
    public static void mobShotsDealLess(GameTestHelper helper) {
        Goblin g = helper.spawnWithNoFreeWill(ModEntityTypes.GOBLIN.get(), 3.5F, 2F, 3.5F);
        g.setMobLevel(10);
        com.mmmo.combat.shot.MagicBolt b = com.mmmo.combat.shot.MagicBolt.shoot(g, HitGrade.LIGHT, 1.0F);
        T.check(b != null, "撃てない");
        double atk = g.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
        T.near(b.damage(), atk * com.mmmo.combat.shot.MagicBolt.MOB_SHOT_DAMAGE, 1e-3, "敵の飛び道具の傷");
        T.check(com.mmmo.combat.shot.MagicBolt.MOB_SHOT_DAMAGE < 1F, "下がっていない");
        b.discard();
        g.discard();
        helper.succeed();
    }
}
