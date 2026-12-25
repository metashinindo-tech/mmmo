package com.mmmo.mob.ai;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.Scheduler;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.Stance;
import com.mmmo.mob.fx.Area;
import com.mmmo.mob.fx.MobFx;
import com.mmmo.mob.fx.Telegraphs;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * 狩場の敵の 3 つ目の技の型(依頼者の決定 2026-12-24「全部」: 技が 2 つしか無い敵 32 種に 1 つずつ)。型は 13、どれも「見てから取る動き」が違う:
 * 二段(2 打目まで待つ)・走る印(横へ)・追う印(動き続ける)・溜まり(居場所を捨てる)・押し風(背を壁に向けない)・外輪(懐へ入る)・
 * 構え返し(手を止めるか、スキルで崩す)・呼び声(先に倒す)・癒やし(溜めを崩す)・消え身(後ろを向く)・三連突き(間で横へ)・引き斬り(追わない)・小跳ね(最後の着地を打つ)。
 * 動きは tools/gen_third_moves.py(時刻はその表と rpg/mob_moves が正)。数値は私の判断の初期値。
 */
public final class ThirdMoves {

    /** 追う印・小跳ねの、決めた場所(技の間だけ使う)。 */
    private static final Map<MmmoMob, List<Vec3>> SPOTS = new WeakHashMap<>();

    private ThirdMoves() {}

    private static List<Vec3> spots(MmmoMob m) {
        return SPOTS.computeIfAbsent(m, x -> new ArrayList<>());
    }

    private static void dust(MmmoMob m, Vec3 c, double r, int color) {
        if (!(m.level() instanceof ServerLevel level)) return;
        var d = new DustParticleOptions(new Vector3f((color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F, (color & 255) / 255F), 1.3F);
        int n = Math.max(10, (int) (r * 9));
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i / n;
            level.sendParticles(d, c.x + Math.cos(a) * r, c.y + 0.12, c.z + Math.sin(a) * r, 1, 0.05, 0.03, 0.05, 0);
        }
    }

    /** 溜まりの見た目: 地面に薄く敷いた板を、真ん中と縁に散らす(色の輪だけでは草や泥の上で見えなかった)。保存に残っても読み込まない(Scenes.TAG)。 */
    private static List<Display.BlockDisplay> tiles(ServerLevel level, Block block, Vec3 c, double r) {
        List<Display.BlockDisplay> out = new ArrayList<>();
        boolean thick = block == Blocks.COBWEB || block == Blocks.MANGROVE_ROOTS;
        for (int i = 0; i < 9; i++) {
            double a = Math.PI * 2 * i / 8 + level.random.nextDouble() * 0.4, d = i == 8 ? 0 : r * (i % 2 == 0 ? 0.78 : 0.5);
            float w = (float) (r * (i == 8 ? 0.95 : 0.55 + level.random.nextDouble() * 0.2)), h = thick ? 0.28F : 0.035F;
            double x = c.x + Math.cos(a) * d, z = c.z + Math.sin(a) * d, y = c.y;
            BlockPos p = BlockPos.containing(x, c.y + 0.2, z);
            for (int k = 1; k >= -2; k--) {
                double top = level.getBlockFloorHeight(p.above(k));
                if (Double.isFinite(top) && top > 0) {
                    y = p.getY() + k + top;
                    break;
                }
            }
            Display.BlockDisplay e = EntityType.BLOCK_DISPLAY.create(level);
            if (e == null) continue;
            CompoundTag tag = new CompoundTag(), tr = new CompoundTag();
            tag.put("block_state", NbtUtils.writeBlockState(block.defaultBlockState()));
            tr.put("translation", floats(-w / 2, 0, -w / 2));
            tr.put("scale", floats(w, h, w));
            tr.put("left_rotation", floats(0, 0, 0, 1));
            tr.put("right_rotation", floats(0, 0, 0, 1));
            tag.put("transformation", tr);
            e.load(tag);
            e.moveTo(x, y + i * 0.004, z, level.random.nextFloat() * 90F, 0F);
            e.addTag(com.mmmo.quest.Scenes.TAG);
            if (level.addFreshEntity(e)) out.add(e);
        }
        return out;
    }

    private static ListTag floats(float... v) {
        ListTag l = new ListTag();
        for (float f : v) l.add(FloatTag.valueOf(f));
        return l;
    }

    /** 二段: 続けて 2 回打つ。2 打目は遅れて、少し重い。どちらもパリィできる。 */
    public static Move twice(String name, double reach, double half, float mult, int windup, int gap, int recover, int cooldown, SoundEvent sound, @Nullable Holder<MobEffect> status, int statusTicks) {
        Move mv = Move.of(name).range(0, reach).cooldown(cooldown).weight(3).timing(windup, gap + 3, recover).grade(HitGrade.LIGHT);
        mv.onFire((m, t) -> {
            Moves.cone(m, Moves.facing(m), reach, half, e -> Moves.hit(m, mv, e, Moves.atk(m, mult), Moves.facing(m).scale(0.15), 0.05, status, statusTicks));
            Moves.sound(m, sound, 0.9F, 1.1F);
        }).active((m, t, k) -> {
            if (k != gap - 1) return;
            Moves.cone(m, Moves.facing(m), reach, half, e -> Moves.hit(m, mv, e, Moves.atk(m, mult * 1.35F), Moves.facing(m).scale(0.5), 0.12, status, statusTicks));
            Moves.sound(m, sound, 1.1F, 0.85F);
        });
        return mv;
    }

    /** 走る印: 自分の前から相手の方へ、印が順に走り、少し遅れて突き上がる。横へよける。 */
    public static Move line(String name, double min, double max, int n, double step, double r, float mult, int windup, int gap, int recover, int cooldown, int color, MobFx.Kind fx, SoundEvent sound,
                            @Nullable Holder<MobEffect> status, int statusTicks) {
        int lag = 9;
        Move mv = Move.of(name).range(min, max).cooldown(cooldown).weight(3).timing(windup, (n - 1) * gap + lag + 2, recover).grade(HitGrade.HEAVY).unparryable().noAim().stance(Stance.CHARGE).sign(color);
        mv.onStart((m, t) -> Moves.sound(m, sound, 0.9F, 0.7F)).onFire((m, t) -> {
            Vec3 d = Moves.flat(m.position(), t.position());
            m.setMoveVec(d == Vec3.ZERO ? Moves.facing(m) : d);
        }).active((m, t, k) -> {
            for (int i = 0; i < n; i++) {
                Vec3 c = m.position().add(m.moveVec().scale((i + 1) * step * m.sizeScale()));
                if (k == i * gap) Moves.marker(m, c, r, lag);
                if (k != i * gap + lag) continue;
                Moves.quake(m, mv, c, r, Moves.atk(m, mult), 0.25, 0.35, status, statusTicks);
                Moves.fx(m, fx, c, r, color);
                Moves.sound(m, sound, 0.8F, 1.1F + i * 0.05F);
            }
        });
        return mv;
    }

    /** 追う印: 相手の今の足元へ、間を空けて n 回落ちる。動き続ければ当たらない。 */
    public static Move rain(String name, double min, double max, int n, double r, float mult, int windup, int gap, int recover, int cooldown, int color, MobFx.Kind fx, SoundEvent sound,
                            @Nullable Holder<MobEffect> status, int statusTicks) {
        int lag = 15;
        Move mv = Move.of(name).range(min, max).cooldown(cooldown).weight(3).timing(windup, (n - 1) * gap + lag + 2, recover).grade(HitGrade.LIGHT).unparryable().stance(Stance.CHARGE).sign(color);
        mv.onStart((m, t) -> Moves.sound(m, sound, 0.9F, 0.8F)).onFire((m, t) -> spots(m).clear()).active((m, t, k) -> {
            List<Vec3> at = spots(m);
            if (k % gap == 0 && k / gap < n) {
                at.add(t.position());
                Moves.marker(m, t.position(), r, lag);
            }
            int i = (k - lag) / gap;
            if (k < lag || (k - lag) % gap != 0 || i >= at.size()) return;
            Moves.quake(m, mv, at.get(i), r, Moves.atk(m, mult), 0.2, 0.2, status, statusTicks);
            Moves.fx(m, fx, at.get(i), r, color);
            Moves.sound(m, sound, 0.9F, 1.2F);
        });
        return mv;
    }

    /** 溜まり: 投げた所に、しばらく残る溜まりを作る。中に居る間、小さく傷つき、状態異常が付く。 */
    public static Move puddle(String name, double min, double max, double r, int life, float mult, int windup, int recover, int cooldown, int color, Block block, MobFx.Kind fx, SoundEvent sound,
                              Holder<MobEffect> status, int statusTicks) {
        Move mv = Move.of(name).range(min, max).cooldown(cooldown).weight(3).timing(windup, 4, recover).grade(HitGrade.LIGHT).unparryable().marker(r, true).sign(color);
        mv.onStart((m, t) -> Moves.sound(m, sound, 0.9F, 0.8F)).onFire((m, t) -> {
            Vec3 c = t.position();
            Moves.fx(m, fx, c, r, color);
            Moves.sound(m, sound, 1F, 1.2F);
            if (!(m.level() instanceof ServerLevel level)) return;
            List<Display.BlockDisplay> tiles = tiles(level, block, c, r * m.sizeScale());
            Scheduler.later(level, 2 + life, () -> tiles.forEach(net.minecraft.world.entity.Entity::discard));
            for (int k = 0; k <= life; k += 10) {
                boolean show = k % 30 == 0;
                Scheduler.later(level, 2 + k, () -> {
                    if (!m.isAlive() || m.isRemoved()) {   // 主が倒れれば溜まりも消える
                        tiles.forEach(net.minecraft.world.entity.Entity::discard);
                        return;
                    }
                    dust(m, c, r * m.sizeScale(), color);
                    if (show) Moves.fx(m, fx, c, r * 0.8, color);
                    for (LivingEntity e : Moves.foes(m, c, r)) Moves.hit(m, mv, e, Moves.atk(m, mult), Vec3.ZERO, 0, status, statusTicks);
                });
            }
        });
        return mv;
    }

    /** 押し風: 前の扇を強く押す。傷は軽い。横か後ろへ回る。 */
    public static Move gust(String name, double len, double half, double push, float mult, int windup, int recover, int cooldown, int color, MobFx.Kind fx, SoundEvent sound,
                            @Nullable Holder<MobEffect> status, int statusTicks) {
        Move mv = Move.of(name).range(0, len).cooldown(cooldown).weight(3).timing(windup, 6, recover).grade(HitGrade.HEAVY).unparryable().noAim().stance(Stance.CHARGE).sign(color);
        mv.onStart((m, t) -> Telegraphs.show(m, Area.fan(m.position(), m.getYRot(), len, half), mv.timing(m).windup())).onFire((m, t) -> {
            for (LivingEntity e : Moves.foesIn(m, Area.fan(m.position(), m.getYRot(), len, half))) {
                Vec3 d = Moves.flat(m.position(), e.position());
                Moves.hit(m, mv, e, Moves.atk(m, mult), (d == Vec3.ZERO ? Moves.facing(m) : d).scale(push), 0.3, status, statusTicks);
            }
            for (int i = 1; i <= 2; i++) Moves.fx(m, fx, m.position().add(Moves.facing(m).scale(len * i / 3.0)), m.getYRot(), len * 0.4, color, true);
            Moves.sound(m, sound, 1.2F, 0.8F);
        });
        return mv;
    }

    /** 外輪: 離れた所だけが危ない。懐へ入ればよい。 */
    public static Move nova(String name, double inner, double outer, float mult, int windup, int recover, int cooldown, int color, MobFx.Kind fx, SoundEvent sound,
                            @Nullable Holder<MobEffect> status, int statusTicks) {
        Move mv = Move.of(name).range(0, outer).cooldown(cooldown).weight(3).timing(windup, 5, recover).grade(HitGrade.HEAVY).unparryable().stance(Stance.CHARGE).sign(color);
        mv.onStart((m, t) -> {
            Telegraphs.show(m, Area.ring(m.position(), inner, outer), mv.timing(m).windup());
            Moves.sound(m, sound, 0.8F, 0.6F);
        }).onFire((m, t) -> {
            Area ring = Area.ring(m.position(), inner, outer);
            for (LivingEntity e : Moves.foesIn(m, ring)) Moves.hit(m, mv, e, Moves.atk(m, mult), Moves.flat(m.position(), e.position()).scale(0.6), 0.25, status, statusTicks);
            for (int i = 0; i < 6; i++) {
                double a = Math.PI * 2 * i / 6, r = (inner + outer) / 2 * m.sizeScale();
                Moves.fx(m, fx, m.position().add(Math.cos(a) * r, 0, Math.sin(a) * r), (outer - inner) / 2, color);
            }
            Moves.sound(m, sound, 1.2F, 1.1F);
        });
        return mv;
    }

    /** 構え返し: 守りの構えで待ち、終わりに周りを打つ。構えている間に打たれているほど強い。スキルを当てれば崩れる。 */
    public static Move guard(String name, int hold, double r, float mult, int windup, int recover, int cooldown, int color, MobFx.Kind fx, SoundEvent sound,
                             @Nullable Holder<MobEffect> status, int statusTicks) {
        int warn = 14;
        Move mv = Move.of(name).range(0, r + 2).cooldown(cooldown).weight(3).timing(windup, hold, recover).grade(HitGrade.HEAVY).unparryable().stance(Stance.GUARD).armor(12F);
        mv.onStart((m, t) -> Moves.sound(m, SoundEvents.SHIELD_BLOCK, 1F, 0.6F)).onFire((m, t) -> m.setMoveVec(new Vec3(m.getHealth(), 0, 0))).active((m, t, k) -> {
            if (k == hold - warn - 1) Moves.marker(m, m.position(), r, warn);
            if (k != hold - 1) return;
            boolean struck = m.getHealth() < m.moveVec().x - 0.01;
            Moves.quake(m, mv, m.position(), r, Moves.atk(m, struck ? mult * 1.4F : mult * 0.7F), struck ? 0.9 : 0.4, 0.3, status, statusTicks);
            Moves.fx(m, fx, m.position(), r, color);
            Moves.sound(m, sound, 1.2F, struck ? 0.8F : 1.1F);
        });
        return mv;
    }

    /** 呼び声: 近くの同じ種類の仲間を同じ相手へ向かわせ、足を速め、次の技の待ちを無くす。声の主を先に崩すか倒す。 */
    public static Move cry(String name, double r, int windup, int recover, int cooldown, int color, SoundEvent sound) {
        Move mv = Move.of(name).range(3, 14).cooldown(cooldown).weight(3).timing(windup, 10, recover).grade(HitGrade.LIGHT).unparryable().stance(Stance.CHARGE).sign(color)
                .when((m, t) -> !Pack.mates(m, r).isEmpty());
        mv.onFire((m, t) -> {
            Moves.sound(m, sound, 1.6F, 1F);
            Moves.fx(m, MobFx.Kind.ROAR, m.position(), Math.min(6, r * 0.5), color);
            for (MmmoMob a : Pack.mates(m, r)) {
                if (a.getTarget() == null || !a.getTarget().isAlive()) a.setTarget(t);
                a.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 100, 1, false, true));
                a.moveGoal().hasten();
                Moves.fx(a, MobFx.Kind.SIGN, a.position().add(0, a.getBbHeight(), 0), 1.2, color);
            }
        });
        return mv;
    }

    /** 癒やし: 近くの傷ついた味方(種類を問わない)の体力を戻す。長い溜めの間に崩せる。 */
    public static Move mend(String name, double r, float share, int windup, int recover, int cooldown, int color, SoundEvent sound) {
        Move mv = Move.of(name).range(2, 16).cooldown(cooldown).weight(4).timing(windup, 6, recover).grade(HitGrade.LIGHT).unparryable().stance(Stance.CHARGE).sign(color)
                .when((m, t) -> Pack.friends(m, r).stream().anyMatch(a -> a.getHealth() < a.getMaxHealth() * 0.8F));
        mv.onStart((m, t) -> Moves.sound(m, sound, 0.8F, 0.8F)).onFire((m, t) -> {
            dust(m, m.position(), r, color);
            Moves.sound(m, sound, 1.2F, 1.3F);
            for (MmmoMob a : Pack.friends(m, r)) {
                if (a.getHealth() >= a.getMaxHealth()) continue;
                a.heal(a.getMaxHealth() * share);
                if (m.level() instanceof ServerLevel level) level.sendParticles(ParticleTypes.HAPPY_VILLAGER, a.getX(), a.getY() + a.getBbHeight() * 0.6, a.getZ(), 12, a.getBbWidth() / 2, a.getBbHeight() / 3, a.getBbWidth() / 2, 0);
            }
        });
        return mv;
    }

    /** 消え身: 体をすぼめて消え、相手の後ろへ出て、間を置いて打つ。出る所の印は相手のすぐ後ろ。 */
    public static Move vanish(String name, double min, double max, double r, float mult, int windup, int recover, int cooldown, int color, MobFx.Kind fx, SoundEvent sound,
                              @Nullable Holder<MobEffect> status, int statusTicks) {
        int active = 18;
        Move mv = Move.of(name).range(min, max).cooldown(cooldown).weight(3).timing(windup, active, recover).grade(HitGrade.HEAVY).unparryable().sign(color);
        mv.onStart((m, t) -> Moves.sound(m, sound, 0.9F, 0.7F)).onFire((m, t) -> {
            Moves.fx(m, MobFx.Kind.APPEAR, m.position(), 1.5, color);
            Vec3 back = Moves.facing(t).scale(-1.8 * Math.max(1, m.sizeScale() * 0.8));
            if (m.level() instanceof ServerLevel level) for (Vec3 d : List.of(back, back.yRot(1.2F), back.yRot(-1.2F))) {
                Vec3 to = t.position().add(d);
                if (!level.noCollision(m, m.getDimensions(m.getPose()).makeBoundingBox(to)) || level.noCollision(m, m.getDimensions(m.getPose()).makeBoundingBox(to).move(0, -1.2, 0))) continue;   // 壁の中と崖の外へは出ない
                m.teleportTo(to.x, to.y, to.z);
                break;
            }
            Moves.fx(m, MobFx.Kind.APPEAR, m.position(), 1.5, color);
            Moves.marker(m, m.position(), r, active - 2);
        }).active((m, t, k) -> {
            m.getNavigation().stop();
            if (k != active - 3) return;
            Moves.quake(m, mv, m.position(), r, Moves.atk(m, mult), 0.5, 0.25, status, statusTicks);
            Moves.fx(m, fx, m.position(), r, color);
            Moves.sound(m, sound, 1.1F, 1.2F);
        });
        return mv;
    }

    /** 三連突き: 細い帯を、相手の方へ向け直しながら n 回突く。帯が出るたびに横へ。 */
    public static Move lanes(String name, double len, double halfWidth, int n, float mult, int windup, int gap, int recover, int cooldown, SoundEvent sound, @Nullable Holder<MobEffect> status, int statusTicks) {
        Move mv = Move.of(name).range(0, len).cooldown(cooldown).weight(3).timing(windup, n * gap + 2, recover).grade(HitGrade.LIGHT).unparryable().stance(Stance.ATTACK);
        mv.active((m, t, k) -> {
            if (k % gap == 0 && k / gap < n) {
                Vec3 d = Moves.flat(m.position(), t.position());
                m.setMoveVec(d == Vec3.ZERO ? Moves.facing(m) : d);
                Telegraphs.show(m, Area.line(m.position(), Area.yawOf(m.moveVec()), len, halfWidth), gap - 1);
            }
            if (k % gap != gap - 1 || k / gap >= n) return;
            for (LivingEntity e : Moves.foesIn(m, Area.line(m.position(), Area.yawOf(m.moveVec()), len, halfWidth))) Moves.hit(m, mv, e, Moves.atk(m, mult), m.moveVec().scale(0.3), 0.08, status, statusTicks);
            Moves.fx(m, MobFx.Kind.SWEEP, m.position().add(m.moveVec().scale(len * 0.5)), Area.yawOf(m.moveVec()), len * 0.35, m.hitColor(), true);
            Moves.sound(m, sound, 1F, 1.1F + 0.1F * (k / gap));
        });
        return mv;
    }

    /** 引き斬り: 後ろへ跳んで誘い、追って来た所へ帯に沿って斬り込む。 */
    public static Move lure(String name, double max, double len, double halfWidth, float mult, int windup, int recover, int cooldown, SoundEvent sound, @Nullable Holder<MobEffect> status, int statusTicks) {
        int back = 7, warn = 9, dash = 8;
        Move mv = Move.of(name).range(0, max).cooldown(cooldown).weight(3).timing(windup, back + warn + dash, recover).grade(HitGrade.HEAVY).unparryable();
        mv.onFire((m, t) -> {
            Moves.leapAt(m, m.position().subtract(Moves.flat(m.position(), t.position())), 0.75, 0.3);
            Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 0.8F, 1.5F);
        }).active((m, t, k) -> {
            if (k == back) {
                m.setDeltaMovement(Vec3.ZERO);
                Vec3 d = Moves.flat(m.position(), t.position());
                m.setMoveVec(d == Vec3.ZERO ? Moves.facing(m) : d);
                Telegraphs.show(m, Area.line(m.position(), Area.yawOf(m.moveVec()), len, halfWidth), warn);
            }
            if (k < back + warn) return;
            Moves.dash(m, m.moveVec(), len / dash);
            if (k == back + warn) Moves.sound(m, sound, 1.1F, 0.9F);
            for (LivingEntity e : Moves.foes(m, m.position(), halfWidth + 0.5)) if (m.markOnce("hit")) Moves.hit(m, mv, e, Moves.atk(m, mult), m.moveVec().scale(0.6), 0.2, status, statusTicks);
        });
        return mv;
    }

    /** 小跳ね: 相手の足元へ n 回、小さく跳ねる。跳ねるごとに狙い直し、最後だけ少し大きい。 */
    public static Move hops(String name, double min, double max, int n, double r, float mult, int windup, int recover, int cooldown, int color, MobFx.Kind fx, SoundEvent sound, @Nullable Holder<MobEffect> status, int statusTicks) {
        int one = 9, land = 7;
        Move mv = Move.of(name).range(min, max).cooldown(cooldown).weight(3).timing(windup, n * one, recover).grade(HitGrade.LIGHT).unparryable().sign(color);
        mv.active((m, t, k) -> {
            int i = k / one, j = k % one;
            boolean last = i == n - 1;
            double rr = last ? r * 1.35 : r;
            if (j == 0) {
                m.setMoveVec(t.position());
                Moves.marker(m, m.moveVec(), rr, land);
                Moves.sound(m, sound, 0.9F, 1.1F - 0.1F * i);
            }
            if (j < land) Moves.arc(m, m.moveVec(), last ? 2.2 : 1.3, j, land);
            if (j != land) return;
            m.setDeltaMovement(Vec3.ZERO);
            Moves.quake(m, mv, m.position(), rr, Moves.atk(m, last ? mult * 1.4F : mult), 0.35, 0.2, status, statusTicks);
            Moves.fx(m, fx, m.position(), rr, color);
        });
        return mv;
    }
}
