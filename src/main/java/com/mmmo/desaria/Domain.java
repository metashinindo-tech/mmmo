package com.mmmo.desaria;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.Crit;
import com.mmmo.combat.hit.HitFeel;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.economy.Money;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.PoiseTier;
import com.mmmo.party.Parties;
import com.mmmo.playerclass.Progression;
import com.mmmo.skill.SkillRunner;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.jetbrains.annotations.Nullable;

/**
 * 領域型のデザリア(依頼者の決定 2026-11-14: 陣だけ + 圧縮、仕組みの違う決まり 8 つ、ひとりでも効く。中身は孵化の時に 8 つから選ぶ: Arms.variant)。
 * 資料のテリトリーの決まり「範囲が狭いほど強い」から、キー B を押した長さで広さと強さが決まる(短く = 半径 16・1 倍、
 * 0.6 秒 = 半径 11・1.6 倍、1.8 秒 = 半径 6・2.5 倍)。陣は FIELD_TICKS の間、張り直しは張った時から FIELD_COOLDOWN の後。
 * 実体が無いので、孵化している間はいつも顕現の扱い(補正・パッシブ・スキルが効く)。持ち主が倒れると陣も消える。
 * <p>願いごとの決まり(s = 強さ = (1 + 性能の点 × power_step) × 圧縮の倍率。「仲間」= 中に居る本人と同じパーティの仲間):
 * <ul>
 *   <li>一撃「処刑場」: 体力が最大の STRIKE_EXECUTE × s(上限 35%)以下になる仲間の一撃で敵が倒れる(ボスを除く)。クリティカルが裂け目を残し、
 *       RIFT_STACK 個で爆ぜる(攻撃力 × RIFT_SCALE × s)。代償: 持ち主は陣の中で回避できない。</li>
 *   <li>不屈: 仲間の攻撃力・呪文の強さ +40%、受ける傷の軽減 +15%(× s)。</li>
 *   <li>守護「聖域」: 敵の弾は陣の中で消える。仲間の倒れる一撃を陣ごとに 1 回だけ体力 1 で耐える。軽減 +8% × s。代償: 持ち主は陣から出られない。</li>
 *   <li>自由「無重力」: FREEDOM_PULSE ごとに中の敵が浮いてスタン(15 × s tick、上限 40。ボスは半分)。仲間は高く跳べ、落ちても傷なし。代償: 持ち主も浮く。</li>
 *   <li>絆: 仲間のマナの回復 +200% × s、スキルのクールタイムが (1 + s) 倍の速さで戻る。</li>
 *   <li>探究「時の遅滞」: 中の敵の技の溜めが 1 + 0.5 × s 倍(上限 2.5、ボスは 1 + 0.25 × s)に伸び、鈍る。代償: 持ち主のマナが毎秒 最大の 2% 減る。</li>
 *   <li>富「宝物庫」: 仲間の落とし物 +100% × s。中の敵を叩くとヴェルが落ちる。代償: 張る時にヴェルを払う。</li>
 *   <li>支配「月蝕結界」: 中の敵の与える傷を昼 1/2・夜 1/3 へ(s で強まり上限 8 割減。格上の敵ほど落ちる)、敵は鈍る。</li>
 * </ul>
 * 状態はメモリだけ(陣・待ち時間・裂け目・耐えた印。サーバーを止めると消える)。数値は私の判断の初期値。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Domain {

    /** 圧縮の段: 押した長さ(tick)の下限・半径・倍率。 */
    public static final int[] HOLD = {0, 12, 36};
    public static final double[] RADIUS = {16.0, 11.0, 6.0};
    public static final double[] SCALE = {1.0, 1.6, 2.5};
    public static final int FIELD_TICKS = 600, FIELD_COOLDOWN = 900;
    /** 守護の陣の持ち主が、陣の縁からこれ(ブロック)より遠くへ一度に移ったら、陣を消す(転移・渡し船・帰還。2026-11-26 の点検で直した)。 */
    public static final double GUARD_LEAVE = 8.0;
    /** 見直しの間隔と、仲間への効き目が残る長さ。 */
    public static final int TICK = 10, LINGER = 25;

    public static final double STRIKE_EXECUTE = 0.15, STRIKE_EXECUTE_MAX = 0.35, RIFT_SCALE = 2.0;
    public static final int RIFT_STACK = 3;
    public static final int FREEDOM_PULSE = 50, FREEDOM_STUN = 15, FREEDOM_STUN_MAX = 40;
    public static final double INQUIRY_SLOW = 0.5, INQUIRY_SLOW_MAX = 2.5, INQUIRY_MANA = 0.02;
    public static final double WEALTH_FEE = 0.05, WEALTH_HIT = 0.002;
    public static final int WEALTH_HIT_INTERVAL = 10;
    public static final double DOMINION_DAY = 0.5, DOMINION_NIGHT = 2.0 / 3.0, DOMINION_MAX = 0.8, DOMINION_LEVEL_STEP = 0.1, DOMINION_LEVEL_MIN = 0.3;

    /** 願いごとの仲間への能力値(強さ 1 の時)。仕組みの決まりは下の関数とイベント。 */
    public static final Map<Wish, Map<DesariaStat, Double>> ALLY = new EnumMap<>(Wish.class);
    static {
        ALLY.put(Wish.TENACITY, Map.of(DesariaStat.ATTACK, 0.40, DesariaStat.SPELL, 0.40, DesariaStat.REDUCTION, 0.15));
        ALLY.put(Wish.GUARD, Map.of(DesariaStat.REDUCTION, 0.08));
        ALLY.put(Wish.BOND, Map.of(DesariaStat.MANA_REGEN, 2.0));
        ALLY.put(Wish.WEALTH, Map.of(DesariaStat.DROP, 1.0));
    }

    /** 張った陣。 */
    /** rule = ハイエンドのルール(持ち主の体に付いて動く・持ち主にだけ効く)。 */
    public record Zone(ResourceKey<Level> dim, Vec3 center, double radius, double strength, Wish wish, UUID owner, long until, int serial, int color, boolean rule) {
        Zone at(Vec3 c) {
            return new Zone(dim, c, radius, strength, wish, owner, until, serial, color, rule);
        }

        public boolean contains(LivingEntity e) {
            return e.level().dimension() == dim && contains(e.position());
        }

        public boolean contains(Vec3 p) {
            double dx = p.x - center.x, dz = p.z - center.z;
            return dx * dx + dz * dz <= radius * radius && Math.abs(p.y - center.y) <= radius;
        }
    }

    public enum Result { OK, NOT_FIELD, NOT_HATCHED, BROKEN, COOLDOWN, NO_VEL }

    private static final Map<UUID, Zone> ZONES = new HashMap<>();
    private static final Map<UUID, Long> READY_AT = new HashMap<>();
    /** 一撃の裂け目(敵の ID → 数)。守護の耐えた印(陣の番号:プレイヤー)。富のヴェルの間隔。 */
    private static final Map<Integer, Integer> RIFTS = new HashMap<>();
    private static final Set<String> ENDURED = new HashSet<>();
    private static final Map<UUID, Long> WEALTH_LAST = new HashMap<>();
    /** 見た目を最後に送った時刻(陣の番号 → gameTime)。 */
    private static final Map<Integer, Long> FX_SENT = new HashMap<>();
    /** 見た目を送る距離と間隔。 */
    public static final double FX_RANGE = 96;
    public static final int FX_EVERY = 40;
    private static int serial;
    private static boolean exploding;

    private Domain() {}

    // ---- 決まり(純関数)

    /** 押した長さ(tick)から圧縮の段。 */
    public static int tier(int held) {
        int t = 0;
        for (int i = 0; i < HOLD.length; i++) if (held >= HOLD[i]) t = i;
        return t;
    }

    /** 強さ。 */
    public static double strength(int power, double powerStep, int tier) {
        return (1 + power * powerStep) * SCALE[tier];
    }

    /** 処刑の線(最大体力の割合)。 */
    public static double executeLine(double s) {
        return Math.min(STRIKE_EXECUTE_MAX, STRIKE_EXECUTE * s);
    }

    /** 時の遅滞の倍率。 */
    public static double slowFactor(double s, boolean boss) {
        return Math.min(INQUIRY_SLOW_MAX, 1 + (boss ? INQUIRY_SLOW / 2 : INQUIRY_SLOW) * s);
    }

    /** 月蝕の減らす割合(levelGap = 敵のレベル − 持ち主のレベル)。 */
    public static double dominionCut(double s, boolean night, int levelGap) {
        double cut = Math.min(DOMINION_MAX, (night ? DOMINION_NIGHT : DOMINION_DAY) * Math.sqrt(s));
        if (levelGap > 0) cut *= Math.max(DOMINION_LEVEL_MIN, 1 - DOMINION_LEVEL_STEP * levelGap);
        return cut;
    }

    // ---- 陣

    /** その人の今の陣(無いか終わっていれば null)。 */
    @Nullable
    public static Zone zone(ServerPlayer p) {
        Zone z = ZONES.get(p.getUUID());
        return z != null && z.until() > p.serverLevel().getGameTime() ? z : null;
    }

    /** 陣を張れるまでの残り tick(0 = 張れる)。 */
    public static long cooldownLeft(ServerPlayer p) {
        return Math.max(0, READY_AT.getOrDefault(p.getUUID(), 0L) - p.serverLevel().getGameTime());
    }

    /** 陣を張る(キー B。held = 押した長さ)。 */
    public static Result plant(ServerPlayer p, int held) {
        DesariaData data = Desarias.get(p);
        if (!data.hatched()) return Result.NOT_HATCHED;
        if (Desarias.form(p) != Form.FIELD) return Result.NOT_FIELD;
        // 陣の中身は孵化の時に選んだ物(依頼者の決定 2026-11-14。選んでいない前の記録は願い)。色は願いの色
        Wish own = Wish.of(data.wish());
        Wish w = Wish.of(Desarias.sub(data));
        if (w == null) w = own;
        if (w == null) return Result.NOT_HATCHED;
        long now = p.serverLevel().getGameTime();
        if (data.arms().broken() > now) return Result.BROKEN;
        if (cooldownLeft(p) > 0) return Result.COOLDOWN;
        if (w == Wish.WEALTH && !Money.spend(p, wealthFee(p))) return Result.NO_VEL;
        // ハイエンド: ワールド = 広く強い陣、ルール = 体に纏う(圧縮なし)
        String branch = Desarias.branch(data);
        boolean rule = HighEnd.RULE.equals(branch);
        int t = rule ? 0 : tier(held);
        double s = strength(data.power(), Baseline.data().desaria().powerStep(), t);
        double radius = RADIUS[t] * FormPassives.fieldRadius(p);
        if (rule) {
            s *= HighEnd.RULE_SCALE;
            radius = HighEnd.RULE_RADIUS;
        } else if (HighEnd.WORLD.equals(branch)) {
            s *= HighEnd.WORLD_SCALE;
            radius *= HighEnd.WORLD_RADIUS;
        }
        int ticks = (int) Math.round(FIELD_TICKS * FormPassives.fieldTime(p));
        Zone z = new Zone(p.level().dimension(), p.position(), radius, s, w, p.getUUID(), now + ticks, ++serial, (own == null ? w : own).color(), rule);
        if (ZONES.containsKey(p.getUUID())) clear(p);
        ZONES.put(p.getUUID(), z);
        READY_AT.put(p.getUUID(), now + Math.round(FIELD_COOLDOWN * FormPassives.fieldWait(p)));
        FormPassives.onPlant(p, z.center(), z.radius());
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.0F, 0.8F + 0.25F * t);
        p.displayClientMessage(Component.translatable("mmmo.desaria.field.planted", Component.translatable("desaria.mmmo.domain." + w.id() + ".name"), (int) z.radius(), ticks / 20), true);
        tick(p);
        return Result.OK;
    }

    /** 最終スキル「万象の陣」: 待ちを無視して大きく強い陣を張る(ルールは体に纏う)。 */
    public static void plantFinal(ServerPlayer p, double radius, double scale, int ticks) {
        DesariaData data = Desarias.get(p);
        Wish own = Wish.of(data.wish());
        Wish w = Wish.of(Desarias.sub(data));
        if (w == null) w = own;
        if (w == null) return;
        boolean rule = HighEnd.RULE.equals(Desarias.branch(data));
        double s = strength(data.power(), Baseline.data().desaria().powerStep(), rule ? 0 : HOLD.length - 1) * scale;
        long now = p.serverLevel().getGameTime();
        Zone z = new Zone(p.level().dimension(), p.position(), rule ? HighEnd.RULE_RADIUS * 2 : radius, s, w, p.getUUID(), now + ticks, ++serial, (own == null ? w : own).color(), rule);
        if (ZONES.containsKey(p.getUUID())) clear(p);
        ZONES.put(p.getUUID(), z);
        tick(p);
    }

    /** 富の陣を張る値段。 */
    public static long wealthFee(ServerPlayer p) {
        return Math.max(1L, Math.round(Baseline.levelIncome(Baseline.data(), Progression.get(p).level()) * WEALTH_FEE));
    }

    /** 陣を消す(倒れた時など)。 */
    public static void clear(ServerPlayer p) {
        Zone z = ZONES.remove(p.getUUID());
        if (z != null) {
            FX_SENT.remove(z.serial());
            ServerLevel level = p.server.getLevel(z.dim());
            if (level != null) sendFx(level, z, p, 0);
        }
    }

    /** テスト用: 状態を全部消す。 */
    public static void reset(ServerPlayer p) {
        clear(p);
        READY_AT.remove(p.getUUID());
        WEALTH_LAST.remove(p.getUUID());
    }

    /** e が入っている、その願いの陣のうち一番強い物(無ければ null)。ally = 持ち主と同じパーティの人の陣だけ(null = 誰の陣でも)。 */
    @Nullable
    public static Zone covering(LivingEntity e, Wish wish, @Nullable ServerPlayer ally) {
        Zone best = null;
        long now = e.level().getGameTime();
        for (Zone z : ZONES.values()) {
            if (z.wish() != wish || z.until() <= now || !z.contains(e)) continue;
            if (ally != null && !sameSide(ally, z.owner())) continue;
            // ルールは持ち主にだけ効く(敵への決まりは周り RULE_RADIUS)
            if (z.rule() && e instanceof Player && !e.getUUID().equals(z.owner())) continue;
            if (best == null || z.strength() > best.strength()) best = z;
        }
        return best;
    }

    private static boolean sameSide(ServerPlayer p, UUID owner) {
        if (p.getUUID().equals(owner)) return true;
        ServerPlayer o = Parties.find(p.server, owner);
        return o != null && Parties.online(o).contains(p);
    }

    private static boolean boss(LivingEntity e) {
        return e instanceof MmmoMob m && m.def().tier() == PoiseTier.BOSS;
    }

    // ---- 仲間への能力値の印(Desarias の keys に入れる)

    public static final String KEY = "domain:";

    static String key(Wish w, double strength) {
        return KEY + w.id() + ":" + Math.round(strength * 1000);
    }

    /** 印から効き目を足す(同じ願いの陣が重なった時は一番強い物だけ)。 */
    static void addKeys(double[] s, Set<String> keys) {
        Map<Wish, Double> best = new EnumMap<>(Wish.class);
        for (String k : keys) {
            if (!k.startsWith(KEY)) continue;
            String[] a = k.substring(KEY.length()).split(":");
            Wish w = a.length == 2 ? Wish.of(a[0]) : null;
            if (w == null) continue;
            try {
                best.merge(w, Long.parseLong(a[1]) / 1000.0, Math::max);
            } catch (NumberFormatException ignored) {
                // 壊れた印は読み飛ばす
            }
        }
        best.forEach((w, str) -> ALLY.getOrDefault(w, Map.of()).forEach((stat, v) -> s[stat.ordinal()] += v * str));
    }

    // ---- 見直し

    /** 見直し(TICK ごと): 仲間へ印・敵へ決まり・持ち主の代償・粒。 */
    public static void tick(ServerPlayer p) {
        Zone was = zone(p);
        if (was == null) {
            ZONES.remove(p.getUUID());
            return;
        }
        // ルール: 持ち主の体に付いて動く(毎 tick は everyTick でも合わせる)
        if (was.rule() && p.level().dimension() == was.dim()) {
            was = was.at(p.position());
            ZONES.put(p.getUUID(), was);
        }
        final Zone z = was;
        ServerLevel level = p.server.getLevel(z.dim());
        if (level == null) return;
        long now = level.getGameTime();
        double s = z.strength();
        String key = key(z.wish(), s);
        for (ServerPlayer m : Parties.online(p)) {
            if (m.isSpectator() || !z.contains(m)) continue;
            if (z.rule() && m != p) continue;
            Desarias.mark(m, key, now + LINGER);
            // 癒しの陣(持ち主のパッシブ)
            double heal = FormPassives.fieldHeal(p);
            if (heal > 0 && m.getHealth() < m.getMaxHealth()) m.heal((float) (m.getMaxHealth() * heal * TICK / 20.0));
            switch (z.wish()) {
                case BOND -> {
                    if (SkillRunner.hasten(m, (int) Math.round(TICK * s)) && m.connection != null) SkillRunner.sync(m);
                }
                case FREEDOM -> {
                    m.addEffect(new MobEffectInstance(MobEffects.JUMP, LINGER, 1, false, false, true));
                    m.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, LINGER, 0, false, false, true));
                }
                default -> { }
            }
        }
        boolean pulse = now % FREEDOM_PULSE < TICK;
        for (Mob e : level.getEntitiesOfClass(Mob.class, box(z), e -> e.isAlive() && z.contains(e))) {
            switch (z.wish()) {
                case DOMINION -> e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, LINGER, s >= 2 ? 2 : 1, false, false, true));
                case INQUIRY -> e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, LINGER, 1, false, false, true));
                case FREEDOM -> {
                    if (pulse) {
                        int stun = (int) Math.min(FREEDOM_STUN_MAX, FREEDOM_STUN * s) / (boss(e) ? 2 : 1);
                        if (!boss(e)) e.addEffect(new MobEffectInstance(MobEffects.LEVITATION, stun, 0, false, false, true));
                        e.addEffect(new MobEffectInstance(ModEffects.STUN, stun, 0, false, true, true));
                    }
                }
                default -> { }
            }
        }
        // 持ち主の代償
        if (z.wish() == Wish.FREEDOM && pulse) p.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 10, 0, false, false, true));
        if (z.wish() == Wish.INQUIRY && now % 20 < TICK) drainMana(p);
        // 見た目: 張った時と FX_EVERY ごとに送り直す(後から来た人にも見える)
        Long sent = FX_SENT.get(z.serial());
        if (sent == null || now - sent >= FX_EVERY) {
            FX_SENT.put(z.serial(), now);
            sendFx(level, z, p, (int) (z.until() - now));
        }
    }

    private static void drainMana(ServerPlayer p) {
        var magic = io.redspace.ironsspellbooks.api.magic.MagicData.getPlayerMagicData(p);
        var max = p.getAttribute(io.redspace.ironsspellbooks.api.registry.AttributeRegistry.MAX_MANA);
        if (max != null) magic.setMana((float) Math.max(0, magic.getMana() - max.getValue() * INQUIRY_MANA));
    }

    /** 毎 tick: 守護の持ち主は陣から出られない・敵の弾は陣の中で消える。 */
    private static void everyTick(ServerPlayer p) {
        Zone was = zone(p);
        // ルール: 持ち主の体に付いて動く
        if (was != null && was.rule() && p.level().dimension() == was.dim()) {
            was = was.at(p.position());
            ZONES.put(p.getUUID(), was);
        }
        final Zone z = was;
        if (z == null || z.wish() != Wish.GUARD || p.level().dimension() != z.dim()) return;
        double dx = p.getX() - z.center().x, dz = p.getZ() - z.center().z, d = Math.sqrt(dx * dx + dz * dz), edge = z.radius() - 0.6;
        // 転移などで一度に遠くへ移った時は、陣から抜けたとして陣を消す(引き戻さない。依頼者の決定 2026-11-26)
        if (!z.rule() && d > edge + GUARD_LEAVE) {
            clear(p);
            return;
        }
        if (!z.rule() && d > edge && d > 0) p.teleportTo(z.center().x + dx / d * edge, p.getY(), z.center().z + dz / d * edge);
        for (Projectile pr : p.serverLevel().getEntitiesOfClass(Projectile.class, box(z), pr -> !(pr.getOwner() instanceof Player) && z.contains(pr.position()))) {
            p.serverLevel().sendParticles(ParticleTypes.END_ROD, pr.getX(), pr.getY(), pr.getZ(), 4, 0.1, 0.1, 0.1, 0.02);
            pr.discard();
        }
    }

    private static AABB box(Zone z) {
        return new AABB(z.center(), z.center()).inflate(z.radius(), z.radius(), z.radius());
    }

    /** 結界の見た目の通し番号(権能の陣 Breaks.Field も同じ番号の列を使う)。 */
    public static int nextSerial() {
        return ++serial;
    }

    /** 権能の陣(Breaks.Field)の結界の見た目を送る(2026-11-20: 魔法陣の輪をやめ、領域と同じ結界のドーム)。 */
    public static void sendDome(ServerLevel level, int serial, @Nullable ServerPlayer owner, Vec3 c, double radius, Wish wish, int color, int ticksLeft, boolean rule) {
        DomainFxPayload msg = new DomainFxPayload(serial, owner == null ? -1 : owner.getId(), c.x, c.y, c.z, (float) radius, wish.ordinal(), color, Math.max(0, ticksLeft), rule);
        for (ServerPlayer viewer : level.players()) {
            if (viewer.connection != null && viewer.distanceToSqr(c) <= FX_RANGE * FX_RANGE) net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(viewer, msg);
        }
    }

    /** 見た目は client/fx/DomainRender(依頼者の指示 2026-11-14: 自作のエフェクト)。近く(FX_RANGE)の人へ送る。 */
    private static void sendFx(ServerLevel level, Zone z, @Nullable ServerPlayer owner, int ticksLeft) {
        DomainFxPayload msg = new DomainFxPayload(z.serial(), owner == null ? -1 : owner.getId(), z.center().x, z.center().y, z.center().z,
                (float) z.radius(), z.wish().ordinal(), z.color(), Math.max(0, ticksLeft), z.rule());
        for (ServerPlayer viewer : level.players()) {
            if (viewer.connection != null && viewer.distanceToSqr(z.center()) <= FX_RANGE * FX_RANGE) net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(viewer, msg);
        }
    }

    // ---- ほかの所から引く関数

    /** 敵の技の溜めの伸び(MoveGoal から。1 = そのまま)。 */
    public static double windupScale(LivingEntity mob) {
        Zone z = covering(mob, Wish.INQUIRY, null);
        return z == null ? 1.0 : slowFactor(z.strength(), boss(mob));
    }

    /** 回避できないか(一撃の陣の持ち主が中に居る間。MmmoCombatSkills.Step から)。 */
    public static boolean noDodge(ServerPlayer p) {
        Zone z = zone(p);
        return z != null && z.wish() == Wish.STRIKE && z.contains(p);
    }

    // ---- 傷のイベント

    /** 支配の減らし(受ける側の補正。足し算: DamageSum。2026-11-25)。 */
    @SubscribeEvent
    public static void onDamageBonus(LivingDamageEvent.Pre event) {
        LivingEntity hurt = event.getEntity();
        if (event.getNewDamage() <= 0F || hurt.level().isClientSide || !(hurt instanceof ServerPlayer p)) return;
        if (event.getSource().getEntity() instanceof Mob mob) {
            Zone dz = covering(mob, Wish.DOMINION, p);
            if (dz != null) {
                ServerPlayer owner = Parties.find(p.server, dz.owner());
                if (owner == null && p.getUUID().equals(dz.owner())) owner = p;
                int gap = mob instanceof MmmoMob m && owner != null ? m.mobLevel() - Progression.get(owner).level() : 0;
                com.mmmo.combat.DamageSum.cut(p, event.getSource(), dominionCut(dz.strength(), mob.level().isNight(), gap));
            }
        }
    }

    /** 補正の後の傷: 守護の耐え・一撃の処刑。 */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDamage(LivingDamageEvent.Pre event) {
        LivingEntity hurt = event.getEntity();
        float dmg = event.getNewDamage();
        if (dmg <= 0F || hurt.level().isClientSide) return;
        if (hurt instanceof ServerPlayer p) {
            // 守護: 倒れる一撃を陣ごとに 1 回だけ耐える
            if (dmg >= p.getHealth()) {
                Zone gz = covering(p, Wish.GUARD, p);
                if (gz != null && ENDURED.add(gz.serial() + ":" + p.getUUID())) {
                    dmg = Math.max(0F, p.getHealth() - 1F);
                    p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.6F, 1.4F);
                }
            }
            event.setNewDamage(dmg);
            return;
        }
        // 一撃: 処刑
        if (event.getSource().getEntity() instanceof ServerPlayer attacker && !(hurt instanceof Player) && !boss(hurt)) {
            Zone sz = covering(hurt, Wish.STRIKE, attacker);
            if (sz != null && hurt.getHealth() - dmg <= hurt.getMaxHealth() * executeLine(sz.strength())) {
                event.setNewDamage(Math.max(dmg, hurt.getHealth() + 1F));
            }
        }
    }

    /** 傷の後: 一撃の裂け目・富のヴェル。 */
    @SubscribeEvent
    public static void onDamagePost(LivingDamageEvent.Post event) {
        LivingEntity hurt = event.getEntity();
        if (event.getNewDamage() <= 0F || hurt instanceof Player || !(event.getSource().getEntity() instanceof ServerPlayer attacker)) return;
        Zone sz = covering(hurt, Wish.STRIKE, attacker);
        if (sz != null && Crit.wasCrit(hurt) && !exploding) addRift(attacker, hurt, sz.strength());
        Zone wz = covering(hurt, Wish.WEALTH, attacker);
        if (wz != null) {
            long now = attacker.serverLevel().getGameTime();
            if (now - WEALTH_LAST.getOrDefault(attacker.getUUID(), -WEALTH_HIT_INTERVAL - 1L) >= WEALTH_HIT_INTERVAL) {
                WEALTH_LAST.put(attacker.getUUID(), now);
                Money.add(attacker, wealthHit(attacker, wz.strength()));
            }
        }
    }

    /** 富: 1 回叩いて落ちるヴェル。 */
    public static long wealthHit(ServerPlayer p, double s) {
        return Math.max(1L, Math.round(Baseline.levelIncome(Baseline.data(), Progression.get(p).level()) * WEALTH_HIT * s));
    }

    /** 裂け目を 1 つ足す(RIFT_STACK で爆ぜる。テストからも呼ぶ)。 */
    public static void addRift(ServerPlayer attacker, LivingEntity target, double s) {
        int n = RIFTS.merge(target.getId(), 1, Integer::sum);
        if (n >= RIFT_STACK) {
            RIFTS.remove(target.getId());
            rift(attacker, target, s);
        }
    }

    /** 裂け目が爆ぜる(攻撃力 × RIFT_SCALE × s)。 */
    public static void rift(ServerPlayer attacker, LivingEntity target, double s) {
        if (!(target.level() instanceof ServerLevel level) || !target.isAlive()) return;
        float damage = (float) (attacker.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE) * RIFT_SCALE * s);
        HitFeel.play(level, attacker, target, HitFeel.hitPos(attacker, target), HitGrade.HEAVY, Wish.STRIKE.color());
        level.sendParticles(ParticleTypes.SONIC_BOOM, target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(), 1, 0, 0, 0, 0);
        exploding = true;
        try {
            target.invulnerableTime = 0;
            target.hurt(attacker.damageSources().playerAttack(attacker), damage);
        } finally {
            exploding = false;
        }
    }

    /** 裂け目の数(テスト用)。 */
    public static int rifts(LivingEntity e) {
        return RIFTS.getOrDefault(e.getId(), 0);
    }

    // ---- 出来事

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        if (p.tickCount % TICK == 0) tick(p);
        everyTick(p);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        ZONES.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        ZONES.clear();
        FX_SENT.clear();
        READY_AT.clear();
        RIFTS.clear();
        ENDURED.clear();
        WEALTH_LAST.clear();
    }

    /** 今ある陣(テスト用)。 */
    public static List<Zone> zones() {
        return new ArrayList<>(ZONES.values());
    }
}
