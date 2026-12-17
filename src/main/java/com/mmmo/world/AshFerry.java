package com.mmmo.world;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.fx.Area;
import com.mmmo.mob.fx.MobFx;
import com.mmmo.mob.fx.Telegraphs;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

/**
 * 灰の湖を渡る舟(終章。依頼者の決定 2026-11-30: 渡し守の舟で灰呑みを避けるミニゲーム・舵と灯・失敗したら渡し場へ戻る・渡り切ると本島の転移地点)。
 * 中身(進み・舵・灯・輪・追跡)は FerryRun。ここは舟と灰呑みの実体を動かし、起きた事を演出(予兆の輪・粒・音・揺れ)に変える。
 * 依頼者の指示「ミニゲームの演出を凝って、ハラハラドキドキさせるように」:
 * 遠くで背が浮く → 舟の下を影が通る(舟が揺れる)→ 輪の下で泡が増え、影が濃くなる → 灰の柱と共に大口が突き上がる → 後ろから背の町が迫る(鼓動が速まる)→ 灯で退ける → 最後は舟が必死に漕ぎ、大口が舟の真後ろで閉じる。
 * 渡し守と話して乗る(会話の行い ashferry:ride)。乗っている間は傷を受けない・降りられない。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class AshFerry {

    /** 乗れるようになる依頼(灰呑みの嫌う灯)と、渡り切った時に数える目標(種類 ferry・名前 ash_lake)。 */
    public static final String NEED_QUEST = "maw_lantern", GOAL = "ash_lake";
    /** 舟の高さ(水面の上)、灰呑みの隠れる深さ、呑まれた後に戻すまで・着いた後に降ろすまで(tick)。 */
    public static final double BOAT_Y = WorldShape.SEA + 0.55, HIDE_Y = WorldShape.SEA - 46;
    public static final int FAIL_TICKS = 70, WIN_TICKS = 34;
    /** 突き上げの上がる・止まる・潜る tick、背が浮いて見える tick。 */
    public static final int RISE_T = 11, HOLD_T = 7, DIVE_T = 34, BREACH_T = 110;

    /** 灰呑みの動き。 */
    enum Maw { HIDE, BREACH, PASS, LURK, ERUPT, CHASE, DIVE, FINAL, SNAP, SWALLOW }

    static final class Session {
        final ServerPlayer player;
        final FerryRun run;
        FerryBoat boat;
        LakeMaw maw;
        double steer;
        boolean lantern;
        /** 確認用: 上手な漕ぎ手に任せる(/mmmo ashferry auto)。 */
        boolean auto;
        Maw mode = Maw.HIDE;
        int modeTick, end;
        /** 灰呑みの今の動きの的(輪の真ん中・潜る所など)。 */
        Vec3 aim = Vec3.ZERO;
        int heart;

        Session(ServerPlayer player, double length) {
            this.player = player;
            this.run = new FerryRun(length);
        }
    }

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();

    private AshFerry() {}

    /** 渡しの長さ(舟の出る所から着く所まで)。 */
    public static double length() {
        return AshFerryLayout.START_X - AshFerryLayout.ARRIVE_X;
    }

    /** 線の上の (along, side) を世界の座標へ(舟は西へ進む。side の正 = 舟の左 = 南)。 */
    public static Vec3 at(double along, double side, double y) {
        return new Vec3(AshFerryLayout.START_X - along, y, AshFerryLayout.Z + 0.5 + side);
    }

    public static boolean riding(ServerPlayer p) {
        return SESSIONS.containsKey(p.getUUID());
    }

    @Nullable
    static Session session(ServerPlayer p) {
        return SESSIONS.get(p.getUUID());
    }

    /** 乗れるか(灰呑みの嫌う灯の依頼を終えた人)。 */
    public static boolean allowed(ServerPlayer p) {
        return com.mmmo.quest.QuestRunner.log(p).state(NEED_QUEST) == com.mmmo.quest.QuestLog.DONE;
    }

    /** 会話の行い ashferry:<id>。ride = 舟に乗る。 */
    public static void act(ServerPlayer p, String id) {
        if ("ride".equals(id)) ride(p);
    }

    /** 舟を出す。乗れない・もう乗っている時は false。 */
    public static boolean ride(ServerPlayer p) {
        return start(p, true);
    }

    /** 舟を出す(mount = 人を舟に乗せる。テストの偽のプレイヤーは乗り物に乗れないので false で呼ぶ)。 */
    public static boolean start(ServerPlayer p, boolean mount) {
        if (riding(p) || !(p.level() instanceof ServerLevel sl)) return false;
        if (!allowed(p)) {
            p.sendSystemMessage(Component.translatable("mmmo.ashferry.not_yet"));
            return false;
        }
        FerryBoat boat = ModEntityTypes.FERRY_BOAT.get().create(sl);
        LakeMaw maw = ModEntityTypes.LAKE_MAW.get().create(sl);
        if (boat == null || maw == null) return false;
        Vec3 s = at(0, 0, BOAT_Y);
        boat.moveTo(s.x, s.y, s.z, 90F, 0F);
        sl.addFreshEntity(boat);
        maw.setPuppet(true);
        maw.moveTo(s.x - 40, HIDE_Y, s.z, 90F, 0F);
        sl.addFreshEntity(maw);
        p.stopRiding();
        p.teleportTo(s.x, s.y + 0.2, s.z);
        if (mount && !p.startRiding(boat, true)) {
            boat.discard();
            maw.discard();
            return false;
        }
        Session ss = new Session(p, length());
        ss.boat = boat;
        ss.maw = maw;
        SESSIONS.put(p.getUUID(), ss);
        sl.playSound(null, s.x, s.y, s.z, SoundEvents.BOAT_PADDLE_WATER, SoundSource.NEUTRAL, 1.5F, 0.8F);
        p.displayClientMessage(Component.translatable("mmmo.ashferry.start"), true);
        return true;
    }

    /** 舟の上の人の入力(client: AshFerryHud が送る)。steer = −1 右 〜 1 左。 */
    public static void input(ServerPlayer p, int steer, boolean lantern) {
        Session s = SESSIONS.get(p.getUUID());
        if (s == null) return;
        s.steer = Mth.clamp(steer, -1, 1);
        s.lantern = lantern;
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        if (SESSIONS.isEmpty()) return;
        List<UUID> done = new ArrayList<>();
        for (var en : SESSIONS.entrySet()) {
            Session s = en.getValue();
            ServerPlayer p = s.player;
            if (p.isRemoved() || p.hasDisconnected() || !p.isAlive() || s.boat == null || s.boat.isRemoved() || !(p.level() instanceof ServerLevel sl) || s.boat.level() != sl) {
                done.add(en.getKey());
                continue;
            }
            if (tick(sl, p, s)) done.add(en.getKey());
        }
        for (UUID id : done) {
            Session s = SESSIONS.remove(id);
            if (s != null) close(s.player.isAlive() && !s.player.isRemoved() ? s.player : null, s);
        }
    }

    /** 1 tick。終わったら true。 */
    static boolean tick(ServerLevel sl, ServerPlayer p, Session s) {
        FerryRun r = s.run;
        if (r.failed || r.arrived) {
            s.end++;
            if (r.failed) failTick(sl, p, s);
            else winTick(sl, p, s);
            mawTick(sl, s);
            return s.end >= (r.failed ? FAIL_TICKS : WIN_TICKS);
        }
        if (p.getVehicle() != s.boat && !(p instanceof net.neoforged.neoforge.common.util.FakePlayer)) p.startRiding(s.boat, true);
        if (s.auto) {
            double[] a = r.autopilot();
            s.steer = a[0];
            s.lantern = a[1] > 0;
        }
        List<FerryRun.Event> evs = r.step(s.steer, s.lantern);
        for (FerryRun.Event e : evs) event(sl, p, s, e);
        // 舟を線の上へ(上下に揺れ、傾く)
        double bob = Math.sin(r.tick * 0.21) * 0.06 + (s.mode == Maw.PASS && s.modeTick < 30 ? Math.sin(s.modeTick * 0.6) * 0.25 : 0);
        Vec3 b = at(r.along, r.side, BOAT_Y + bob);
        if (!r.failed) s.boat.setPos(b.x, b.y, b.z);
        s.boat.setYRot(90F);
        s.boat.sync(r, alert(r));
        effects(sl, p, s);
        mawTick(sl, s);
        return false;
    }

    /** HUD の知らせの種類。 */
    static int alert(FerryRun r) {
        if (r.last) return FerryBoat.FINAL;
        if (r.chaseDist >= 0) return FerryBoat.BEHIND;
        FerryRun.Warn w = null;
        for (FerryRun.Warn x : r.warns) if (w == null || x.fireAt() < w.fireAt()) w = x;
        if (w == null) return FerryBoat.CALM;
        return w.under() ? FerryBoat.UNDER : FerryBoat.RING;
    }

    // ---- 起きた事 → 演出

    private static void event(ServerLevel sl, ServerPlayer p, Session s, FerryRun.Event e) {
        FerryRun r = s.run;
        Vec3 c = at(e.along(), e.side(), WorldShape.SEA + 1.02);
        switch (e.kind()) {
            case BREACH -> {
                mode(s, Maw.BREACH, c);
                sound(sl, c, SoundEvents.ELDER_GUARDIAN_AMBIENT, 4F, 0.4F);
                p.displayClientMessage(Component.translatable("mmmo.ashferry.breach"), true);
            }
            case PASS -> {
                if (s.mode == Maw.HIDE || s.mode == Maw.BREACH) mode(s, Maw.PASS, c);
                sound(sl, c, SoundEvents.WARDEN_EMERGE, 1.2F, 0.5F);
                MobFx.play(sl, MobFx.Kind.MAW_SHADOW, c, 90F, 9, 0);
                p.displayClientMessage(Component.translatable("mmmo.ashferry.pass"), true);
            }
            case WARN -> {
                Telegraphs.show(s.boat, Area.circle(c, e.r()), e.ticks(), false);
                MobFx.play(sl, MobFx.Kind.MAW_SHADOW, c, (float) e.ticks(), e.r(), 0);
                sound(sl, c, SoundEvents.BUBBLE_COLUMN_UPWARDS_INSIDE, 2F, 0.6F);
                if (s.mode != Maw.CHASE && s.mode != Maw.ERUPT) mode(s, Maw.LURK, c);
                if (e.under()) sound(sl, c, SoundEvents.ELDER_GUARDIAN_CURSE, 2F, 0.6F);
            }
            case ERUPT -> {
                MobFx.play(sl, MobFx.Kind.MAW_ERUPT, c, 90F, e.r(), 0);
                sound(sl, c, SoundEvents.GENERIC_EXPLODE.value(), 1.6F, 0.6F);
                sound(sl, c, SoundEvents.RAVAGER_ROAR, 2.5F, 0.45F);
                sound(sl, c, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 3F, 0.6F);
                if (s.mode != Maw.CHASE) mode(s, Maw.ERUPT, c);
                // 近くを抜けた時(すれすれ)
                double miss = Math.hypot(r.along - e.along(), r.side - e.side()) - e.r();
                if (miss < 3) p.displayClientMessage(Component.translatable("mmmo.ashferry.close_call"), true);
            }
            case CHASE -> {
                mode(s, Maw.CHASE, c);
                sound(sl, c, SoundEvents.WARDEN_ROAR, 3F, 0.55F);
                MobFx.play(sl, MobFx.Kind.MAW_ERUPT, c, 90F, 3.0, 1);
            }
            case REPEL -> {
                mode(s, Maw.DIVE, c);
                sound(sl, c, SoundEvents.WARDEN_HURT, 3F, 0.5F);
                MobFx.play(sl, MobFx.Kind.FERRY_LANTERN, at(r.along, r.side, BOAT_Y + 1.6), 90F, 3.0, 1);
                p.displayClientMessage(Component.translatable("mmmo.ashferry.repel"), true);
            }
            case CHASE_END -> mode(s, Maw.DIVE, c);
            case FINAL -> {
                mode(s, Maw.FINAL, c);
                sound(sl, c, SoundEvents.ENDER_DRAGON_GROWL, 3F, 0.5F);
                MobFx.play(sl, MobFx.Kind.MAW_ERUPT, c, 90F, 5.0, 1);
                p.displayClientMessage(Component.translatable("mmmo.ashferry.final"), true);
            }
            case ARRIVE -> {
                mode(s, Maw.SNAP, c);
                s.boat.setPhase(FerryBoat.WIN);
                sound(sl, c, SoundEvents.IRON_DOOR_CLOSE, 3F, 0.45F);
                sound(sl, c, SoundEvents.GENERIC_EXPLODE.value(), 1.8F, 0.5F);
                MobFx.play(sl, MobFx.Kind.MAW_ERUPT, c, 90F, e.r(), 2);
            }
            case FAIL -> {
                Telegraphs.clear(s.boat);
                mode(s, Maw.SWALLOW, at(r.along, r.side, BOAT_Y));
                s.boat.setPhase(FerryBoat.FAIL);
                MobFx.play(sl, MobFx.Kind.MAW_ERUPT, at(r.along, r.side, WorldShape.SEA + 1.02), 90F, 5.0, 0);
                sound(sl, c, SoundEvents.GENERIC_EAT, 3F, 0.4F);
                sound(sl, c, SoundEvents.IRON_DOOR_CLOSE, 3F, 0.5F);
                p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, FAIL_TICKS + 10, 0, false, false));
            }
        }
    }

    /** 毎 tick の小さな演出: 輪の泡・追跡の航跡・灯・鼓動・舟の航跡。 */
    private static void effects(ServerLevel sl, ServerPlayer p, Session s) {
        FerryRun r = s.run;
        // 輪の中の泡(発動が近いほど多く、最後は水面が盛り上がる)
        for (FerryRun.Warn w : r.warns) {
            Vec3 c = at(w.along(), w.side(), WorldShape.SEA + 1.0);
            double k = 1 - Math.max(0, w.fireAt() - r.tick) / 40.0;
            int n = (int) (2 + k * k * 14);
            sl.sendParticles(ParticleTypes.BUBBLE_COLUMN_UP, c.x, c.y - 0.6, c.z, n, w.r() * 0.45, 0.2, w.r() * 0.45, 0.15);
            if (k > 0.6) sl.sendParticles(ParticleTypes.SPLASH, c.x, c.y + 0.1, c.z, n, w.r() * 0.5, 0.05, w.r() * 0.5, 0.15);
            if (w.fireAt() - r.tick == 8) sound(sl, c, SoundEvents.WARDEN_SONIC_CHARGE, 1.6F, 0.5F);
        }
        // 舟の航跡と、漕ぐ音
        Vec3 b = s.boat.position();
        if (r.tick % 2 == 0) sl.sendParticles(ParticleTypes.SPLASH, b.x + 1.4, WorldShape.SEA + 1.0, b.z, 3, 0.4, 0.02, 0.6, 0.05);
        if (r.tick % (r.last ? 9 : 16) == 0) sound(sl, b, SoundEvents.BOAT_PADDLE_WATER, 0.9F, r.last ? 1.1F : 0.9F);
        // 灯
        if (r.lit() && r.tick % 3 == 0) MobFx.play(sl, MobFx.Kind.FERRY_LANTERN, at(r.along, r.side, BOAT_Y + 1.6), 90F, 1.0, 0);
        // 鼓動(危ないほど速く)
        double d = r.danger();
        if (d > 0.05 && ++s.heart >= (int) Math.round(Mth.lerp(d, 30, 8))) {
            s.heart = 0;
            p.playNotifySound(SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, (float) (0.4 + d), 1F);
        }
    }

    // ---- 灰呑み(操る)

    private static void mode(Session s, Maw m, Vec3 aim) {
        if (s.maw != null && (m == Maw.ERUPT || m == Maw.SNAP || m == Maw.SWALLOW)) s.maw.pose(LakeMaw.State.CRUISE);   // 突き上げの動きを始めからやり直す
        s.mode = m;
        s.modeTick = 0;
        s.aim = aim;
    }

    private static void mawTick(ServerLevel sl, Session s) {
        LakeMaw m = s.maw;
        if (m == null || m.isRemoved()) return;
        FerryRun r = s.run;
        int t = ++s.modeTick;
        Vec3 boat = s.boat.position();
        switch (s.mode) {
            case HIDE -> place(m, boat.x - 30, HIDE_Y, boat.z, 90F, LakeMaw.State.CRUISE);
            case BREACH -> {
                // 遠くで背の焼けた町が水から上がり、舟と並んで泳いでから潜る
                double up = t < 20 ? t / 20.0 : t > BREACH_T - 25 ? Math.max(0, (BREACH_T - t) / 25.0) : 1;
                place(m, s.aim.x - t * 0.32, WorldShape.SEA + Mth.lerp(up, LakeMaw.SUBMERGED_DY - 8, LakeMaw.SURFACE_DY + 1), s.aim.z, 90F, LakeMaw.State.CRUISE);
                if (t >= BREACH_T) s.mode = Maw.HIDE;
            }
            case PASS -> {
                // 舟の真下を後ろから前へ、深い所を抜ける(影だけ見える)
                place(m, boat.x + 40 - t * 1.2, WorldShape.SEA + LakeMaw.SUBMERGED_DY - 1, boat.z, 90F, LakeMaw.State.CRUISE);
                if (t > 75) s.mode = Maw.HIDE;
            }
            case LURK -> {
                // 輪の下の深い所(舟の方を向いて待つ)
                m.setYRot(facing(s.aim, boat));
                Vec3 mo = m.mouthFrom(LakeMaw.LUNGE_PITCH);
                place(m, s.aim.x - mo.x, WorldShape.SEA + LakeMaw.HUNT_DY - 6, s.aim.z - mo.z, m.getYRot(), LakeMaw.State.CRUISE);
            }
            case ERUPT, SNAP -> {
                // 真下から口を開けて舟の方へ突き上げ(体は輪の向こう側へ。口が水面の上に出る)、止まって、頭から潜る
                if (t == 1) m.setYRot(facing(s.aim, boat));
                Vec3 mo = m.mouthFrom(LakeMaw.LUNGE_PITCH);
                double top = WorldShape.SEA + (s.mode == Maw.SNAP ? 7.5 : 6.0) - mo.y;
                if (t <= RISE_T + HOLD_T) {
                    m.pose(LakeMaw.State.LUNGE);
                    double k = Math.min(1, t / (double) RISE_T);
                    k = 1 - (1 - k) * (1 - k);
                    place(m, s.aim.x - mo.x, top - LakeMaw.RISE * 1.4 * (1 - k), s.aim.z - mo.z, m.getYRot(), null);
                    if (t == RISE_T) sl.sendParticles(ParticleTypes.EXPLOSION, s.aim.x, s.aim.y + 2, s.aim.z, 3, 1.5, 1, 1.5, 0);
                } else {
                    m.pose(LakeMaw.State.SWALLOW);
                    Vec3 fw = Vec3.directionFromRotation(0, m.getYRot());
                    place(m, m.getX() + fw.x * 0.2, m.getY() - 0.45, m.getZ() + fw.z * 0.2, m.getYRot(), null);
                    if (t > RISE_T + HOLD_T + DIVE_T) s.mode = Maw.HIDE;
                }
            }
            case CHASE, FINAL -> {
                // 後ろから背の町を水から出して迫る(口と舟の間 = 追跡の距離)
                double dist = Math.max(r.chaseDist, FerryRun.CAUGHT);
                double y = WorldShape.SEA + (s.mode == Maw.FINAL ? LakeMaw.SURFACE_DY + 2.2 : LakeMaw.SURFACE_DY + 0.8);
                double rise = Math.min(1, t / 25.0);
                place(m, boat.x + dist + LakeMaw.MOUTH_FWD, Mth.lerp(rise, WorldShape.SEA + LakeMaw.SUBMERGED_DY - 6, y) + Math.sin(t * 0.25) * 0.4, boat.z, 90F, LakeMaw.State.CRUISE);
                if (t % 4 == 0) MobFx.play(sl, MobFx.Kind.MAW_WAKE, new Vec3(boat.x + dist + 1.5, WorldShape.SEA + 1.02, boat.z), 90F, s.mode == Maw.FINAL ? 4.5 : 3.2, 0);
            }
            case DIVE -> {
                // 灯に焼かれて身をよじり、後ろへ下がりながら潜る
                m.pose(LakeMaw.State.SWALLOW);
                place(m, m.getX() + 0.35, m.getY() - 0.5, m.getZ(), 90F, null);
                if (t > 40) s.mode = Maw.HIDE;
            }
            case SWALLOW -> {
                // 舟を真下から呑む(舟と人は口と一緒に沈む)
                Vec3 mo = m.mouthFrom(LakeMaw.LUNGE_PITCH);
                if (t <= RISE_T) {
                    m.pose(LakeMaw.State.LUNGE);
                    double k = t / (double) RISE_T;
                    place(m, s.aim.x - mo.x, WorldShape.SEA + 5 - mo.y - LakeMaw.RISE * (1 - k), s.aim.z - mo.z, 90F, null);
                } else {
                    m.pose(LakeMaw.State.SWALLOW);
                    place(m, m.getX() - 0.15, m.getY() - 0.4, m.getZ(), 90F, null);
                }
            }
        }
    }

    /** from から to を向く向き(度)。同じ所なら舟の進む向き。 */
    private static float facing(Vec3 from, Vec3 to) {
        Vec3 d = to.subtract(from);
        return d.horizontalDistanceSqr() < 1e-4 ? 90F : (float) Math.toDegrees(Math.atan2(-d.x, d.z));
    }

    private static void place(LakeMaw m, double x, double y, double z, float yaw, @Nullable LakeMaw.State pose) {
        if (pose != null) m.pose(pose);
        m.setPos(x, y, z);
        m.setYRot(yaw);
    }

    // ---- 終わり

    private static void failTick(ServerLevel sl, ServerPlayer p, Session s) {
        // 舟は口と共に沈む(人は暗闇の中)
        if (s.end > 6) s.boat.setPos(s.boat.getX(), s.boat.getY() - 0.12, s.boat.getZ());
        p.setAirSupply(p.getMaxAirSupply());
        if (s.end == 20) p.displayClientMessage(Component.translatable("mmmo.ashferry.swallowed"), true);
    }

    private static void winTick(ServerLevel sl, ServerPlayer p, Session s) {
        if (s.end == 1) {
            com.mmmo.quest.QuestRunner.count(p, "ferry", GOAL, 1);
            p.displayClientMessage(Component.translatable("mmmo.ashferry.arrived"), true);
            sound(sl, s.boat.position(), SoundEvents.BELL_RESONATE, 1.5F, 0.8F);
        }
        if (s.end < 14) s.boat.setPos(s.boat.getX() - 0.12 * (14 - s.end) / 14.0, s.boat.getY(), s.boat.getZ());   // 浜へ滑り込む
    }

    /** 終える: 人を降ろし、着いたら本島の桟橋へ、呑まれたら渡し場へ。舟と灰呑みを消す。 */
    private static void close(@Nullable ServerPlayer p, @Nullable Session s) {
        if (s == null) return;
        boolean won = s.run.arrived && !s.run.failed;
        if (p != null) {
            p.stopRiding();
            if (won) {
                p.moveTo(AshFerryLayout.ISLE_END - 1.5, AshFerryLayout.D + 1, AshFerryLayout.Z + 0.5, 90F, 0F);   // サーバーの位置(moveTo)と画面への知らせ(teleportTo)
                p.teleportTo(AshFerryLayout.ISLE_END - 1.5, AshFerryLayout.D + 1, AshFerryLayout.Z + 0.5);
            } else {
                double[] f = AshFerryLayout.ferrymanSpot();
                p.moveTo(f[0] - 2, f[1], f[2] + 3, p.getYRot(), p.getXRot());
                p.teleportTo(f[0] - 2, f[1], f[2] + 3);
                if (s.run.failed) {
                    p.removeEffect(MobEffects.BLINDNESS);
                    p.sendSystemMessage(Component.translatable("mmmo.ashferry.pulled_back"));
                }
            }
            p.fallDistance = 0;
        }
        if (s.boat != null) {
            Telegraphs.clear(s.boat);
            s.boat.discard();
        }
        if (s.maw != null) s.maw.discard();
    }

    private static void sound(ServerLevel sl, Vec3 at, SoundEvent e, float vol, float pitch) {
        sl.playSound(null, at.x, at.y, at.z, e, SoundSource.HOSTILE, vol, pitch);
    }

    private static void sound(ServerLevel sl, Vec3 at, net.minecraft.core.Holder<SoundEvent> e, float vol, float pitch) {
        sl.playSound(null, at.x, at.y, at.z, e, SoundSource.HOSTILE, vol, pitch);
    }

    // ---- 乗っている間

    /** 舟の上では傷を受けない(呑まれても死なない。依頼者の決定: 失敗は渡し場へ戻るだけ)。 */
    @SubscribeEvent
    public static void onDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && riding(p)) event.setCanceled(true);
    }

    /** 舟から降りられない(終わるまで)。 */
    @SubscribeEvent
    public static void onDismount(EntityMountEvent event) {
        if (event.isDismounting() && event.getEntityMounting() instanceof ServerPlayer p && event.getEntityBeingMounted() instanceof FerryBoat b) {
            Session s = SESSIONS.get(p.getUUID());
            if (s != null && s.boat == b && !b.isRemoved() && s.end == 0 && !(s.run.failed || s.run.arrived)) event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        Session s = SESSIONS.remove(event.getEntity().getUUID());
        if (s == null) return;
        // 渡し場へ戻してから抜ける(湖の上で入り直すと呑まれる)。抜ける最中なので通信は送らず、場所だけ書き換える
        if (event.getEntity() instanceof ServerPlayer p) {
            p.stopRiding();
            double[] f = AshFerryLayout.ferrymanSpot();
            p.moveTo(f[0] - 2, f[1], f[2] + 3, p.getYRot(), p.getXRot());
        }
        close(null, s);
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        SESSIONS.clear();
    }

    // ---- テスト用

    /** 確認用: 舟を上手な漕ぎ手に任せる。 */
    public static void autopilot(ServerPlayer p) {
        Session s = SESSIONS.get(p.getUUID());
        if (s != null) s.auto = true;
    }

    /** その人の舟の中身(無ければ null)。 */
    @Nullable
    public static FerryRun run(ServerPlayer p) {
        Session s = SESSIONS.get(p.getUUID());
        return s == null ? null : s.run;
    }

    @Nullable
    public static FerryBoat boat(ServerPlayer p) {
        Session s = SESSIONS.get(p.getUUID());
        return s == null ? null : s.boat;
    }
}
