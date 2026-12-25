package com.mmmo.world;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.MobRole;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.MobDef;
import com.mmmo.mob.MobDefs;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.party.Clans;
import com.mmmo.party.Downed;
import com.mmmo.party.Parties;
import com.mmmo.skill.summon.Necromancy;
import com.mmmo.skill.summon.Summoned;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * 攻城戦のユニット(依頼者の指示 2026-12-09「攻城戦をモンスターをユニットとして配置して出来るようにしたい」)。
 *
 * 依頼者の決定(質問への答え): 置くのは攻める側と守る側の両方・倒した事のある敵をヴェルで雇う・置いたら自動で動く・全部の攻城戦(クラン対クランと持ち主の居ない砦)。
 * - 雇う: 砦の画面の「傭兵」。倒した事のある敵(雑魚と精鋭。ボスは雇えない)を、その敵のレベルの雑魚 PRICE_KILLS 体分のヴェル(精鋭は ELITE_PRICE 倍)で。
 *   「傭兵の札」(UnitSealItem)を 1 枚もらう。倒した記録は人ごと(ModAttachments.HUNTED。この仕組みを入れた後に倒した分から)。
 * - 置く: 攻城戦の間に(始まってすぐから)、札を地面へ使う。攻める側は城壁から 30 より外(赤い線の外)で攻城戦の範囲の中、守る側は城壁から 30 の内。1 つの側が同時に CAP 体まで。
 * - 動き: 攻める側は門の外 → 門の内 → 本丸 → 地下の旗へ進み(FortDefense.path)、守る側は置いた場所(持ち場)を守る。どちらも近くの相手の側の人・ユニット・衛兵を狙う。
 *   門が閉じている間、門のそばに居る攻める側のユニットは門を叩き、GATE_BATTER(体 × 秒)溜まると落とし格子が破れる。
 * - 傷: 味方の人とユニットは傷つけ合わない。攻城戦に関わらない人とも傷つけ合わない。ユニット・衛兵どうしの傷は、プレイヤーへ当てた時と同じ割合になるように
 *   「受ける者のレベルの雑魚の体力 ÷ プレイヤーの体力」を掛ける(敵の攻撃力はプレイヤーの体力に合わせてあるので、そのままだと決着が遅い)。
 * - 旗: 守る側のユニットが旗のそばに居る間は占拠が止まる。攻める側のユニットだけでは占拠は進まない(人が立つ)。
 * - 倒しても報酬は無い(経験値・ヴェル・落とし物)。攻城戦が終わると消え、生き残った分は札で持ち主へ戻る(居なければ戻らない)。状態はメモリだけ。
 * 数値は私の判断の初期値。
 *
 * 役割(依頼者の指示 2026-12-09「それぞれのモンスターに攻城兵器の役割を移植したい」。割り振りは world/SiegeRoles と data/mmmo/rpg/siege/roles.json):
 * - 兵: 門へ進み、門を叩く(今まで通り)。城壁に入口(穴・梯子)が出来たら、門より近ければそちらから入る(門が閉じている間は門を GATE_WAIT ブロック遠いと数える)。
 * - 破城槌: 門を叩く量が RAM_GATE 倍。門の面の外(砦の横や裏)に置くと一番近い城壁へ行き、WALL_BATTER(体 × 秒)叩いて穴(幅 3・高さ BREACH_H)を開けて入る。
 * - 攻城梯子: 一番近い城壁へ行き、梯子を掛けて登り、向こうへ降りる。梯子は残り、人と幅 LADDER_WIDTH までの傭兵も登る。
 * - 移動盾: 半径 MANTLET_R の味方(人・傭兵・衛兵)が受ける飛び道具の傷を MANTLET_CUT 倍にする(飛び道具 = 投射物か、MANTLET_FAR より遠くからの傷)。
 * - 投石機・平衡錘投石機・大砲: 置いた場所から撃つ(届かなければ届く所まで進む)。届く範囲の相手を撃ち、居なければ攻める側は前の城壁(門の正面なら門)を撃って壊す。
 *   弾は山なり(大砲はほぼまっすぐ)に飛び、当たった所の周りの相手に傷、攻める側の弾は城壁も壊す(写しがある時だけ。終わると写しで直る)。門に当たると叩いた量に足す。
 * - 坑道: 一番近い城壁の前で掘り、内側へ出る(本人だけ)。
 * - 軍楽: 半径 HORN_R の味方の与える傷を HORN_UP 倍にする。
 * - 守る側: 撃つ役は持ち場から届く範囲の相手を撃つ(城壁は壊さない)。移動盾と軍楽は同じ働き。槌・梯子・坑道はただの兵。
 * - 撃つ役は撃つ前に溜める(一番遠くへ届く技の動きを始め、体へ光が集まり、動きの当たりの時刻 WINDUP_MIN〜WINDUP_MAX tick で放つ。2026-12-09)。
 *
 * 防衛戦(依頼者の指示 2026-12-09): 持ち主のクランの人が防衛戦の間に札を赤い線の内に置ける(守る側)。入れ物は FortDefense の Defense.units、波の敵は攻める側(Siege.raiders)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class SiegeUnits {

    public enum Side { ATTACK, DEFEND }

    public enum Result { OK, NO_SIEGE, OUT, CAP, TOO_NEAR, TOO_FAR, UNKNOWN, NOT_HUNTED, NO_CLAN, POOR, FULL }

    /** ユニットの印(保存から読まれた残りは捨てる)。 */
    public static final String TAG = "mmmo_siege_unit";
    /** 1 つの側が同時に出しておける数。 */
    public static final int CAP = 12;
    /** 値段: その敵のレベルの雑魚 PRICE_KILLS 体分のヴェル。精鋭は ELITE_PRICE 倍。 */
    public static final double PRICE_KILLS = 8, ELITE_PRICE = 3;
    /** 狙いを探す距離、守る側が持ち場から追う距離。 */
    public static final double SEEK = 16, POST_R = 10;
    /** 門を叩く距離と、破れるまでの量(門のそばのユニット 1 体につき毎秒 1)。 */
    public static final double GATE_R = 5;
    public static final int GATE_BATTER = 45;
    /** 見直しの間隔(tick)。 */
    public static final int TICK = 10;
    /** 雇える敵の一覧の上限(画面へ送る数)。 */
    public static final int MAX_LIST = 128;

    /** 置かれたユニット(側・置いた人・種類・置いた場所・役割・歩き)。 */
    public record Unit(Side side, UUID owner, String mob, Vec3 post, SiegeRoles.Role role, SiegeUnitGoal goal) {}

    // ---- 役割の数値(私の判断の初期値)

    /** 槌 1 体が門を叩く量(兵の何体分か)、槌が城壁に穴を開けるまで(体 × 秒)、叩いているとみなす距離。 */
    public static final int RAM_GATE = 4, WALL_BATTER = 20;
    public static final double WALL_R = 6.0;
    /** 穴の幅の半分と高さ。 */
    public static final int BREACH_HALF = 1, BREACH_H = 3;
    /** 移動盾: 守る半径、飛び道具の傷の倍率、飛び道具とみなす距離。軍楽: 半径と与える傷の倍率。 */
    public static final double MANTLET_R = 6, MANTLET_CUT = 0.4, MANTLET_FAR = 6, HORN_R = 8, HORN_UP = 1.2;
    /** 撃つ役が自分で殴りに行く距離、弾が当たる半径の足し、弾が門に当たった時の叩いた量(tick × 威力)。 */
    public static final double SHOOTER_SEEK = 5, HIT_PAD = 1.5;
    public static final int GATE_SHOT = 100;
    /** 弾の寿命(tick)と、撃ってすぐのブロックを素通りする間(足元の胸壁に当たらないように)。 */
    public static final int SHOT_LIFE = 200, SHOT_FREE = 3;
    /** 入口の選び方: 門が閉じている間に足す距離、梯子に足す距離、梯子を登れる幅。 */
    public static final double GATE_WAIT = 60, LADDER_COST = 10, LADDER_WIDTH = 1.0;
    /** 城壁の面で入口にする範囲(塔を避ける)と、門の面で城門楼を避ける幅。 */
    public static final int LAT_MAX = FortLayout.TOWER_IN - 3, GATE_CLEAR = FortLayout.GATEHOUSE_HALF + 3;
    /** 外の点・内の点の、城壁からの距離(真ん中からの輪)。 */
    public static final int OUT_RING = FortLayout.HALF + 3, IN_RING = FortLayout.HALF - FortLayout.WALL_T - 2;
    public static final String SHOT_TAG = "mmmo_siege_shot";

    /** 城壁の面の 1 点(門の向きを北に揃えた座標)。nx, nz = 外向き、lat = 面に沿った位置。 */
    public record Face(int nx, int nz, int lat) {
        /** 真ん中から ring 離れた列。 */
        public int[] cell(int ring) {
            return nx != 0 ? new int[] {nx * ring, lat} : new int[] {lat, nz * ring};
        }

        public Face shift(int d) {
            return new Face(nx, nz, lat + d);
        }

        public long key() {
            return ((long) (nx + 1) << 40) | ((long) (nz + 1) << 32) | (lat & 0xFFFFFFFFL);
        }

        public boolean sameSide(Face o) {
            return nx == o.nx && nz == o.nz;
        }
    }

    /** 城壁の入口の種類(穴 = 歩いて通る、梯子 = 登る)。 */
    public enum Way { BREACH, LADDER }

    /** 城壁の入口(面の点、外の点、内の点)。 */
    public record Opening(Way way, Face face, Vec3 out, Vec3 in) {}

    /** 飛んでいる弾。 */
    public static final class Flying {
        final UUID shooter;
        final Side side;
        final SiegeRoles.Shot def;
        final float damage;
        final Vec3 aim;
        final BlockState block;
        @Nullable
        final Entity display;
        Vec3 pos, vel;
        int age;

        Flying(UUID shooter, Side side, SiegeRoles.Shot def, float damage, Vec3 aim, BlockState block, @Nullable Entity display, Vec3 pos, Vec3 vel) {
            this.shooter = shooter;
            this.side = side;
            this.def = def;
            this.damage = damage;
            this.aim = aim;
            this.block = block;
            this.display = display;
            this.pos = pos;
            this.vel = vel;
        }

        public Vec3 pos() {
            return pos;
        }
    }

    /** 撃つ前の溜め(技の動きの当たりの時刻で放つ)。target = 狙う相手(居なければ aim の場所)。 */
    public static final class Charging {
        final UUID shooter;
        @Nullable
        final UUID target;
        final Vec3 aim;
        int left;

        Charging(UUID shooter, @Nullable UUID target, Vec3 aim, int left) {
            this.shooter = shooter;
            this.target = target;
            this.aim = aim;
            this.left = left;
        }
    }

    /** 溜めの長さ(tick): 技の動きの構えの長さ(当たりの時刻)を、この幅に収める。動きの無い敵は役割ごとの既定。 */
    public static final int WINDUP_MIN = 8, WINDUP_MAX = 30;
    public static int windupOf(SiegeRoles.Role r) {
        return switch (r) {
            case TREBUCHET -> 26;
            case CANNON -> 14;
            default -> 18;
        };
    }

    /** 雇える敵 1 種。 */
    public record Offer(String mob, int level, long price) {}

    /** ユニット → その攻城戦(傷と狙いの判定を速くする)。 */
    private static final Map<UUID, Sieges.Siege> BY_UNIT = new HashMap<>();
    /** 飛んでいる弾の見た目(保存から読まれた残りを捨てるための控え)。 */
    private static final java.util.Set<UUID> SHOTS = new java.util.HashSet<>();

    private SiegeUnits() {}

    // ---- 倒した記録と雇う

    /** 倒した事があるか。 */
    public static boolean hunted(Player p, String mob) {
        return p.getData(ModAttachments.HUNTED).contains(mob);
    }

    /** 倒した記録に足す(足したら true)。 */
    public static boolean record(Player p, String mob) {
        List<String> now = p.getData(ModAttachments.HUNTED);
        if (now.contains(mob)) return false;
        List<String> next = new ArrayList<>(now);
        next.add(mob);
        p.setData(ModAttachments.HUNTED, List.copyOf(next));
        return true;
    }

    /** 雇える種類か(本作の敵で、雑魚か精鋭)。 */
    public static boolean hireable(String mob) {
        if (!MobDefs.LOADER.all().containsKey(Mmmo.id(mob)) || MobDefs.of(mob).role() == MobRole.BOSS) return false;
        return BuiltInRegistries.ENTITY_TYPE.containsKey(Mmmo.id(mob));
    }

    /** 値段(その敵のレベルの雑魚 PRICE_KILLS 体分。精鋭は ELITE_PRICE 倍)。 */
    public static long price(String mob) {
        MobDef d = MobDefs.of(mob);
        double k = PRICE_KILLS * (d.role() == MobRole.ELITE ? ELITE_PRICE : 1);
        return Math.max(1L, Math.round(Baseline.mobVel(Baseline.data(), MobRole.MINION, d.level()) * k));
    }

    /** その人が雇える敵(レベルの低い順)。 */
    public static List<Offer> offers(Player p) {
        List<Offer> out = new ArrayList<>();
        for (String mob : p.getData(ModAttachments.HUNTED)) if (hireable(mob)) out.add(new Offer(mob, MobDefs.of(mob).level(), price(mob)));
        out.sort((a, b) -> a.level() != b.level() ? Integer.compare(a.level(), b.level()) : a.mob().compareTo(b.mob()));
        return out.size() > MAX_LIST ? List.copyOf(out.subList(0, MAX_LIST)) : List.copyOf(out);
    }

    /** 雇う(クランに入っている人だけ。攻城の道具と同じ)。札を 1 枚渡す。 */
    public static Result hire(ServerPlayer p, String mob) {
        if (Clans.get(p.server).of(p.getUUID()) == null) return tell(p, Result.NO_CLAN);
        if (!hireable(mob)) return tell(p, Result.UNKNOWN);
        if (!hunted(p, mob)) return tell(p, Result.NOT_HUNTED);
        if (p.getInventory().getFreeSlot() < 0) return tell(p, Result.FULL);
        long cost = price(mob);
        if (!com.mmmo.economy.Money.spend(p, cost)) return tell(p, Result.POOR);
        ItemStack stack = UnitSealItem.of(mob);
        p.getInventory().add(stack);
        p.displayClientMessage(Component.translatable("mmmo.unit.hired", name(mob), cost), true);
        return Result.OK;
    }

    private static Result tell(ServerPlayer p, Result r) {
        p.displayClientMessage(Component.translatable("mmmo.unit.result." + r.name().toLowerCase(Locale.ROOT), Sieges.DEPLOY_R - FortLayout.HALF, CAP), true);
        return r;
    }

    public static Component name(String mob) {
        return Component.translatable("entity.mmmo." + mob);
    }

    // ---- 置く

    /** その人がその場所で加わっている攻城戦(範囲の中)。 */
    @Nullable
    public static Sieges.Siege siegeFor(ServerPlayer p, BlockPos pos) {
        Clans.Clan c = Clans.get(p.server).of(p.getUUID());
        if (c == null) return null;
        for (Sieges.Siege s : battles()) {
            if (s.level != p.level() || !(c.id().equals(s.attacker) || c.id().equals(s.defender))) continue;
            WorldLayout.Fort f = Forts.byId(s.fort);
            if (f != null && Sieges.inZone(f, pos.getX(), pos.getZ())) return s;
        }
        return null;
    }

    /** 置けるか(置かない)。 */
    public static Result check(ServerPlayer p, String mob, BlockPos pos) {
        if (!hireable(mob)) return Result.UNKNOWN;
        Sieges.Siege s = siegeFor(p, pos);
        if (s == null) return Result.NO_SIEGE;   // 砦を写す前でも置ける(写すのは砦の全部の区画が読み込まれた時で、見える距離が短いと外からは届かない)
        if (s.out(p.getUUID())) return Result.OUT;
        WorldLayout.Fort f = Forts.byId(s.fort);
        Side side = Clans.get(p.server).of(p.getUUID()).id().equals(s.attacker) ? Side.ATTACK : Side.DEFEND;
        if (count(s, side) >= CAP) return Result.CAP;
        boolean inner = Math.abs(pos.getX() - f.x()) <= Sieges.DEPLOY_R && Math.abs(pos.getZ() - f.z()) <= Sieges.DEPLOY_R;
        if (side == Side.ATTACK && inner) return Result.TOO_NEAR;
        if (side == Side.DEFEND && !inner) return Result.TOO_FAR;
        return Result.OK;
    }

    /** 札を使って置く。置けたら OK(札を減らすのは呼ぶ側)。 */
    public static Result place(ServerPlayer p, String mob, BlockPos pos) {
        Result r = check(p, mob, pos);
        if (r != Result.OK) return tell(p, r);
        Sieges.Siege s = siegeFor(p, pos);
        Clans.Clan c = Clans.get(p.server).of(p.getUUID());
        Side side = c.id().equals(s.attacker) ? Side.ATTACK : Side.DEFEND;
        MmmoMob unit = spawn(s, side, p.getUUID(), c.name(), mob, new Vec3(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5), p.getYRot());
        if (unit == null) return tell(p, Result.UNKNOWN);
        p.displayClientMessage(Component.translatable("mmmo.unit.placed", name(mob), count(s, side), CAP), true);
        return Result.OK;
    }

    /** ユニットを 1 体出す(置く・テスト)。 */
    @Nullable
    public static MmmoMob spawn(Sieges.Siege s, Side side, UUID owner, String clanName, String mob, Vec3 at, float yaw) {
        WorldLayout.Fort f = Forts.byId(s.fort);
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(Mmmo.id(mob));
        if (f == null || !(type.create(s.level) instanceof MmmoMob unit)) return null;
        unit.moveTo(at.x, at.y, at.z, yaw, 0F);
        unit.finalizeSpawn(s.level, s.level.getCurrentDifficultyAt(unit.blockPosition()), MobSpawnType.EVENT, null);
        unit.setMobLevel(MobDefs.of(mob).level());
        unit.setPartySize(1);
        unit.setSummoned(true);   // 倒しても報酬なし
        unit.clearTargetGoals();   // 狙いはここで決める
        unit.setPersistenceRequired();
        unit.addTag(TAG);
        unit.setCustomName(Component.translatable("mmmo.unit.name", clanName, name(mob)));
        unit.setCustomNameVisible(true);
        SiegeUnitGoal goal = new SiegeUnitGoal(unit, List.of(), 0, side == Side.DEFEND ? at : null);
        unit.addExtraGoal(3, goal);
        Unit u = new Unit(side, owner, mob, at, SiegeRoles.of(mob), goal);
        if (side == Side.ATTACK) route(s, f, unit, u);
        s.units.put(unit.getUUID(), u);
        BY_UNIT.put(unit.getUUID(), s);
        Mmmo.LOGGER.info("攻城戦 {}: 傭兵 {}({}・{})を置いた", s.fort, mob, side, u.role());
        if (!s.level.addFreshEntity(unit)) {
            s.units.remove(unit.getUUID());
            BY_UNIT.remove(unit.getUUID());
            return null;
        }
        s.level.sendParticles(ParticleTypes.POOF, at.x, at.y + 0.6, at.z, 12, 0.3, 0.5, 0.3, 0.02);
        s.level.playSound(null, at.x, at.y, at.z, SoundEvents.ARMOR_EQUIP_CHAIN.value(), SoundSource.HOSTILE, 0.8F, 0.9F);
        return unit;
    }

    /** 砦の外を回る道(門の向きを北に揃えた座標で)。城壁から AROUND 離れた角。 */
    public static final int AROUND = FortLayout.HALF + 8;

    /**
     * 砦の横や裏に置かれた攻める側のユニットが、門の前へ回る道しるべ。門の側の面(城壁の外の線より手前)に居れば空。
     * 裏に居る時は横へ出てから(1 つ目)、門の側の角へ(2 つ目)。
     */
    public static List<Vec3> around(WorldLayout.Fort f, Vec3 at) {
        int[] l = FortLayout.local(f, (int) Math.floor(at.x), (int) Math.floor(at.z));
        List<Vec3> out = new ArrayList<>();
        if (l[1] <= -(FortLayout.HALF + 3)) return out;
        int sx = l[0] >= 0 ? 1 : -1;
        if (Math.abs(l[0]) < AROUND) out.add(ground(f, sx * AROUND, Math.max(l[1], -AROUND)));
        out.add(ground(f, sx * AROUND, -AROUND));
        return out;
    }

    private static Vec3 ground(WorldLayout.Fort f, int lx, int lz) {
        int[] w = FortLayout.world(f, lx, lz);
        int y = WorldShape.standY(w[0], w[1]);
        if (y < 0 || Math.abs(y - (f.y() + 1)) > 6) y = f.y() + 1;
        return new Vec3(w[0] + 0.5, y, w[1] + 0.5);
    }

    /** その側の生きているユニットの数。 */
    public static int count(Sieges.Siege s, Side side) {
        int n = 0;
        for (Map.Entry<UUID, Unit> e : s.units.entrySet()) {
            if (e.getValue().side() != side) continue;
            Entity u = s.level.getEntity(e.getKey());
            if (u != null && u.isAlive()) n++;
        }
        return n;
    }

    // ---- 役割: 城壁の面と入口

    /** at から一番近い城壁の面の点(塔と城門楼を避ける)。 */
    public static Face face(WorldLayout.Fort f, Vec3 at) {
        int[] l = FortLayout.local(f, Mth.floor(at.x), Mth.floor(at.z));
        boolean ew = Math.abs(l[0]) > Math.abs(l[1]);
        int nx = ew ? (l[0] >= 0 ? 1 : -1) : 0, nz = ew ? 0 : (l[1] >= 0 ? 1 : -1);
        int lat = Mth.clamp(ew ? l[1] : l[0], -LAT_MAX, LAT_MAX);
        if (nz < 0 && Math.abs(lat) < GATE_CLEAR) lat = (l[0] >= 0 ? 1 : -1) * GATE_CLEAR;
        return new Face(nx, nz, lat);
    }

    /** 門の正面(門の面で、城門楼の幅の内)に居るか。 */
    public static boolean gateFront(WorldLayout.Fort f, Vec3 at) {
        int[] l = FortLayout.local(f, Mth.floor(at.x), Mth.floor(at.z));
        return l[1] < 0 && Math.abs(l[1]) >= Math.abs(l[0]) && Math.abs(l[0]) < GATE_CLEAR;
    }

    /** 面の点の外の点(城壁の外の地面)。 */
    public static Vec3 outside(WorldLayout.Fort f, Face fc) {
        int[] c = fc.cell(OUT_RING);
        return ground(f, c[0], c[1]);
    }

    /** 面の点の内の点(中庭。飾りや建物で埋まっていれば、空いている高さまで上げる)。 */
    public static Vec3 inside(ServerLevel level, WorldLayout.Fort f, Face fc) {
        int[] c = fc.cell(IN_RING);
        int[] w = FortLayout.world(f, c[0], c[1]);
        int y = f.y() + 1;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        while (y < f.y() + FortLayout.WALL_H && level.isLoaded(p.set(w[0], y, w[1]))
                && !(level.getBlockState(p).getCollisionShape(level, p).isEmpty() && level.getBlockState(p.above()).getCollisionShape(level, p.above()).isEmpty())) y++;
        return new Vec3(w[0] + 0.5, y, w[1] + 0.5);
    }

    /** 面の点の、城壁の外の面の真ん中(撃つ役が狙う所)。 */
    public static Vec3 wallPoint(WorldLayout.Fort f, Face fc) {
        int[] c = fc.cell(FortLayout.HALF);
        int[] w = FortLayout.world(f, c[0], c[1]);
        return new Vec3(w[0] + 0.5, f.y() + 2.5, w[1] + 0.5);
    }

    /** 門の真ん中(撃つ役が狙う所)。 */
    public static Vec3 gatePoint(WorldLayout.Fort f) {
        BlockPos g = Forts.gatePos(f);
        return new Vec3(g.getX() + 0.5, f.y() + 3.0, g.getZ() + 0.5);
    }

    /** from → to が城壁の四角を横切るか(門の向きを北に揃えた座標)。 */
    private static boolean cuts(double ax, double az, double bx, double bz) {
        double b = FortLayout.HALF + 1, t0 = 0, t1 = 1, dx = bx - ax, dz = bz - az;
        double[] pp = {-dx, dx, -dz, dz}, qq = {ax + b, b - ax, az + b, b - az};
        for (int i = 0; i < 4; i++) {
            if (Math.abs(pp[i]) < 1.0E-9) {
                if (qq[i] <= 0) return false;
                continue;
            }
            double t = qq[i] / pp[i];
            if (pp[i] < 0) t0 = Math.max(t0, t);
            else t1 = Math.min(t1, t);
        }
        return t0 < t1 - 1.0E-6;
    }

    /** 砦の外を回って from から to へ行く道しるべ(城壁から AROUND 離れた角。まっすぐ行ければ空)。 */
    public static List<Vec3> detour(WorldLayout.Fort f, Vec3 from, Vec3 to) {
        int[] a = FortLayout.local(f, Mth.floor(from.x), Mth.floor(from.z)), b = FortLayout.local(f, Mth.floor(to.x), Mth.floor(to.z));
        if (!cuts(a[0], a[1], b[0], b[1])) return List.of();
        int[][] c = {{-AROUND, -AROUND}, {AROUND, -AROUND}, {AROUND, AROUND}, {-AROUND, AROUND}};
        List<int[]> best = null;
        double bestLen = Double.MAX_VALUE;
        for (int dir = -1; dir <= 1; dir += 2) {
            for (int i = 0; i < 4; i++) {
                if (cuts(a[0], a[1], c[i][0], c[i][1])) continue;
                List<int[]> way = new ArrayList<>();
                double len = Math.hypot(c[i][0] - a[0], c[i][1] - a[1]);
                int j = i;
                way.add(c[j]);
                for (int n = 0; n < 3 && cuts(c[j][0], c[j][1], b[0], b[1]); n++) {
                    int k = (j + dir + 4) % 4;
                    len += Math.hypot(c[k][0] - c[j][0], c[k][1] - c[j][1]);
                    j = k;
                    way.add(c[j]);
                }
                if (cuts(c[j][0], c[j][1], b[0], b[1])) continue;
                len += Math.hypot(b[0] - c[j][0], b[1] - c[j][1]);
                if (len < bestLen) {
                    bestLen = len;
                    best = way;
                }
            }
        }
        List<Vec3> out = new ArrayList<>();
        if (best != null) for (int[] l : best) out.add(ground(f, l[0], l[1]));
        return out;
    }

    /** その入口を使えるか(穴は誰でも。梯子は、諦めていない・元の幅(大きさを揃える前)が LADDER_WIDTH までの・槌でない者)。 */
    private static boolean usable(Opening o, MmmoMob mob, Unit u) {
        if (o.way() == Way.BREACH) return true;
        return !u.goal().gaveUp && u.role() != SiegeRoles.Role.RAM && mob.getType().getWidth() <= LADDER_WIDTH;
    }

    @Nullable
    private static Opening opening(Sieges.Siege s, Face fc, Way way, int slack) {
        for (Opening o : s.openings) if (o.way() == way && o.face().sameSide(fc) && Math.abs(o.face().lat() - fc.lat()) <= slack) return o;
        return null;
    }

    /**
     * 攻める側のユニットの道を決める(置いた時と、入口が増えた・門が破れた時)。
     * 撃つ役は撃つ場所を持ち場にする。梯子・坑道は一番近い城壁を越える。槌は、門の面の外なら一番近い城壁の前まで(そこで叩く)。
     * それ以外(と、城壁を越えるのを諦めた者)は、門と入口のうち近い方から入る。
     */
    static void route(Sieges.Siege s, WorldLayout.Fort f, MmmoMob mob, Unit u) {
        SiegeUnitGoal g = u.goal();
        g.seen = s.routes;
        g.face = null;
        Vec3 at = mob.position();
        SiegeRoles.Role r = u.role();
        if (r.shooter()) {
            g.post(firingSpot(f, at, SiegeRoles.shot(r)));
            return;
        }
        List<Vec3> gatePath = FortDefense.path(f);
        List<Vec3> rest = gatePath.subList(2, gatePath.size());
        int[] l = FortLayout.local(f, Mth.floor(at.x), Mth.floor(at.z));
        if (Math.max(Math.abs(l[0]), Math.abs(l[1])) <= FortLayout.HALF - FortLayout.WALL_T) {   // もう城壁の内に居る(入った後に道を引き直す時): 本丸へ
            g.routeInside(rest);
            return;
        }
        if (!g.gaveUp && (r == SiegeRoles.Role.LADDER || r == SiegeRoles.Role.SAPPER)) {
            Face fc = face(f, at);
            Vec3 out = outside(f, fc);
            List<Vec3> path = new ArrayList<>(detour(f, at, out));
            int outer = path.size();
            path.add(out);
            path.add(inside(s.level, f, fc));
            path.addAll(rest);
            g.route(path, outer, outer + 1, r == SiegeRoles.Role.LADDER ? SiegeUnitGoal.Cross.CLIMB : SiegeUnitGoal.Cross.TUNNEL);
            g.face = fc;
            if (r == SiegeRoles.Role.LADDER) g.climbAt(ladderBase(f, fc), crest(s.level, f, fc));
            return;
        }
        if (!g.gaveUp && r == SiegeRoles.Role.RAM && !gateSide(f, at)) {
            Face fc = face(f, at);
            if (opening(s, fc, Way.BREACH, 4) == null) {
                Vec3 out = outside(f, fc);
                List<Vec3> path = new ArrayList<>(detour(f, at, out));
                int outer = path.size();
                path.add(out);
                g.face = fc;
                g.route(path, outer, -1, SiegeUnitGoal.Cross.NONE);
                return;
            }
        }
        Opening best = null;
        double cost = at.distanceTo(gatePath.get(0)) + (s.gateShut && !s.gateBroken ? GATE_WAIT : 0);
        for (Opening o : s.openings) {
            if (!usable(o, mob, u)) continue;
            double c = at.distanceTo(o.out()) + (o.way() == Way.LADDER ? LADDER_COST : 0);
            if (c < cost) {
                cost = c;
                best = o;
            }
        }
        if (best == null) {
            List<Vec3> around = around(f, at);
            List<Vec3> path = new ArrayList<>(around);
            path.addAll(gatePath);
            g.route(path, around.size(), around.size() + 1, SiegeUnitGoal.Cross.NONE);
            return;
        }
        List<Vec3> path = new ArrayList<>(detour(f, at, best.out()));
        int outer = path.size();
        path.add(best.out());
        path.add(best.in());
        path.addAll(rest);
        g.route(path, outer, outer + 1, best.way() == Way.LADDER ? SiegeUnitGoal.Cross.CLIMB : SiegeUnitGoal.Cross.NONE);
        if (best.way() == Way.LADDER) g.climbAt(ladderBase(f, best.face()), crest(s.level, f, best.face()));
    }

    /** 梯子の列(城壁のすぐ外)の真ん中・地面の高さ。 */
    public static Vec3 ladderBase(WorldLayout.Fort f, Face fc) {
        int[] c = fc.cell(FortLayout.HALF + 1);
        return ground(f, c[0], c[1]);
    }

    /** 梯子で越える高さ: その面の点の城壁(と両隣・持ち主の飾り)の一番高い所の 1 つ上。 */
    public static double crest(ServerLevel level, WorldLayout.Fort f, Face fc) {
        int top = f.y() + FortLayout.WALL_H;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int w = -1; w <= 1; w++) {
            for (int ring = IN_RING + 1; ring <= FortLayout.HALF + 1; ring++) {
                int[] c = fc.shift(w).cell(ring);
                int[] wc = FortLayout.world(f, c[0], c[1]);
                for (int y = f.y() + Forts.DECOR_H; y > top; y--) {
                    if (!level.isLoaded(p.set(wc[0], y, wc[1])) || level.getBlockState(p).getCollisionShape(level, p).isEmpty()) continue;
                    top = y;
                    break;
                }
            }
        }
        return top + 1.05;
    }

    /** 門の面(門へそのまま歩ける側)に居るか。 */
    private static boolean gateSide(WorldLayout.Fort f, Vec3 at) {
        return around(f, at).isEmpty();
    }

    /** 壊してよい砦のブロックか(地面より上・旗の台と旗と落とし格子を除く・箱などは除く)。 */
    private static boolean breakable(ServerLevel level, WorldLayout.Fort f, BlockPos pos) {
        if (pos.getY() <= f.y() || !level.isLoaded(pos) || !Forts.fortSpot(f, pos) || pos.equals(Forts.flagPos(f))) return false;
        int[] l = FortLayout.local(f, pos.getX(), pos.getZ());
        if (FortLayout.gate(l[0], l[1]) && pos.getY() <= f.y() + FortLayout.GATE_H) return false;
        BlockState st = level.getBlockState(pos);
        return !st.isAir() && st.getDestroySpeed(level, pos) >= 0 && level.getBlockEntity(pos) == null;
    }

    /** 槌が城壁を叩く。写しが無い砦(全部が読み込まれていない)では壊せないので、門へ回る。 */
    private static void batter(Sieges.Siege s, WorldLayout.Fort f, MmmoMob mob, SiegeUnitGoal g) {
        Face fc = g.face;
        Vec3 wall = wallPoint(f, fc);
        if (mob.position().distanceToSqr(outside(f, fc)) > WALL_R * WALL_R) return;
        if (!s.snapped) {
            g.gaveUp = true;
            g.seen = -1;
            Mmmo.LOGGER.info("攻城戦 {}: 砦の写しが無いので、槌は城壁を壊さず門へ回る", s.fort);
            return;
        }
        mob.getLookControl().setLookAt(wall.x, wall.y, wall.z);
        int hits = s.wallHits.merge(fc.key(), TICK, Integer::sum);
        if (s.level.getGameTime() % 20 < TICK) {
            s.level.playSound(null, BlockPos.containing(wall), SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, SoundSource.HOSTILE, 1.0F, 0.6F);
            s.level.sendParticles(ParticleTypes.CRIT, wall.x, wall.y, wall.z, 8, 0.8, 0.8, 0.8, 0.1);
        }
        if (hits >= WALL_BATTER * 20) {
            s.wallHits.remove(fc.key());
            breach(s, f, fc);
        }
    }

    /** 城壁に穴を開ける(幅 BREACH_HALF × 2 + 1、高さ BREACH_H、城壁の厚みと内の点まで)。壊した数を返す。 */
    public static int breach(Sieges.Siege s, WorldLayout.Fort f, Face fc) {
        int n = 0;
        BlockState dust = Blocks.STONE.defaultBlockState();
        for (int w = -BREACH_HALF; w <= BREACH_HALF; w++) {
            for (int ring = IN_RING; ring <= FortLayout.HALF; ring++) {   // 城壁の厚みと、すぐ内側の物(柵など)まで
                int[] c = fc.shift(w).cell(ring);
                int[] wc = FortLayout.world(f, c[0], c[1]);
                for (int y = f.y() + 1; y <= f.y() + BREACH_H; y++) {
                    BlockPos pos = new BlockPos(wc[0], y, wc[1]);
                    if (!breakable(s.level, f, pos)) continue;
                    dust = s.level.getBlockState(pos);
                    s.level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                    n++;
                }
            }
        }
        Vec3 wall = wallPoint(f, fc);
        s.level.playSound(null, BlockPos.containing(wall), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 1.2F, 0.7F);
        s.level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, dust), wall.x, wall.y, wall.z, 80, 1.5, 1.5, 1.5, 0.2);
        s.level.sendParticles(ParticleTypes.POOF, wall.x, wall.y, wall.z, 30, 1.5, 1.2, 1.5, 0.05);
        open(s, f, fc, Way.BREACH);
        Mmmo.LOGGER.info("攻城戦 {}: 傭兵が城壁に穴を開けた(面 {} {} の {}。{} 個)", s.fort, fc.nx(), fc.nz(), fc.lat(), n);
        return n;
    }

    /** 入口を足す(同じ所に同じ種類が在れば足さない)。攻める側のユニットは次の見直しで道を引き直す。 */
    private static void open(Sieges.Siege s, WorldLayout.Fort f, Face fc, Way way) {
        if (opening(s, fc, way, 2) != null) return;
        s.openings.add(new Opening(way, fc, outside(f, fc), inside(s.level, f, fc)));
        s.routes++;
    }

    /** 面の点が歩いて通れるか(城壁の厚みと内の点までの全部で、足元と頭の高さが空いている)。 */
    public static boolean passable(ServerLevel level, WorldLayout.Fort f, Face fc) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int ring = IN_RING; ring <= FortLayout.HALF; ring++) {
            int[] c = fc.cell(ring);
            int[] w = FortLayout.world(f, c[0], c[1]);
            for (int y = f.y() + 1; y <= f.y() + 2; y++) {
                if (!level.isLoaded(p.set(w[0], y, w[1])) || !level.getBlockState(p).getCollisionShape(level, p).isEmpty()) return false;
            }
        }
        return true;
    }

    /** 城壁の外の面に梯子を掛ける(掛けた数を返す)。砦の外なので scars に覚え、終わると地形の形へ戻る。 */
    public static int ladder(Sieges.Siege s, WorldLayout.Fort f, Face fc) {
        int[] wc = fc.cell(FortLayout.HALF), lc = fc.cell(FortLayout.HALF + 1);
        int[] ww = FortLayout.world(f, wc[0], wc[1]), lw = FortLayout.world(f, lc[0], lc[1]);
        Direction dir = Direction.fromDelta(lw[0] - ww[0], 0, lw[1] - ww[1]);
        if (dir == null || s.level.getServer() == null) return 0;
        BlockState ladder = Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, dir);
        Forts forts = Forts.get(s.level.getServer());
        int n = 0;
        for (int y = f.y() - 2; y <= f.y() + FortLayout.WALL_H + 2; y++) {
            BlockPos p = new BlockPos(lw[0], y, lw[1]);
            BlockState cur = s.level.getBlockState(p);   // 草花(当たりの無い物)は梯子に置き換える
            if (!s.level.isLoaded(p) || !(cur.canBeReplaced() || cur.getCollisionShape(s.level, p).isEmpty()) || !s.level.getFluidState(p).isEmpty()
                    || s.level.getBlockEntity(p) != null || !ladder.canSurvive(s.level, p)) continue;
            s.level.setBlock(p, ladder, Block.UPDATE_ALL);
            forts.addScar(f.id(), p);
            n++;
        }
        if (n > 0) {
            s.level.playSound(null, new BlockPos(lw[0], f.y() + 2, lw[1]), SoundEvents.LADDER_PLACE, SoundSource.HOSTILE, 1.2F, 0.8F);
            open(s, f, fc, Way.LADDER);
        }
        Mmmo.LOGGER.info("攻城戦 {}: 傭兵が梯子を掛けた(面 {} {} の {}。{} 段)", s.fort, fc.nx(), fc.nz(), fc.lat(), n);
        return n;
    }

    // ---- 壊して進む(依頼者の指示 2026-12-09「モンスターは攻城戦の間ブロック破壊可能」「地下に入れないモンスターがいる」)

    /** 詰まってから壊し始めるまで(tick)、壊す間(tick)。 */
    public static final int DIG_AFTER = 20, DIG_EVERY = 20;

    /**
     * 攻める側の傭兵が、城壁の内で詰まった時に、向かう先の前のブロックを壊す(本丸の扉・柵・地下への段の周りの床など。体の大きい敵が地下へ下りられるように)。
     * 壊せるのは砦の写しがある時の、地面より上の砦のブロックと本丸の床(終わると写しで直る)。旗の台・落とし格子・箱などは壊さない。城壁の外では壊さない(門と城壁は今までの決まりで破る)。
     * 壊した数を返す。
     */
    public static int dig(MmmoMob mob, Vec3 toward) {
        Sieges.Siege s = BY_UNIT.get(mob.getUUID());
        Unit u = s == null ? null : s.units.get(mob.getUUID());
        if (u == null || u.side() != Side.ATTACK || !s.snapped) return 0;
        WorldLayout.Fort f = Forts.byId(s.fort);
        if (f == null) return 0;
        int[] l = FortLayout.local(f, Mth.floor(mob.getX()), Mth.floor(mob.getZ()));
        if (Math.max(Math.abs(l[0]), Math.abs(l[1])) > FortLayout.HALF - FortLayout.WALL_T) return 0;
        Vec3 d = Moves.flat(mob.position(), toward);
        if (d.lengthSqr() < 1.0E-6) return 0;
        AABB box = mob.getBoundingBox();
        AABB ahead = box.move(d.x * 0.9, 0, d.z * 0.9).expandTowards(0, 0.5, 0);
        int feet = Mth.floor(mob.getY() + 0.01);
        int minY = feet - (toward.y < mob.getY() - 0.5 ? 1 : 0);   // 下りる先なら、足の高さの 1 つ下も(体の下は掘らない)
        int n = 0;
        BlockState broke = null;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = Mth.floor(ahead.minX); x <= Mth.floor(ahead.maxX - 1.0E-4); x++) {
            for (int z = Mth.floor(ahead.minZ); z <= Mth.floor(ahead.maxZ - 1.0E-4); z++) {
                boolean under = x + 1 > box.minX && x < box.maxX && z + 1 > box.minZ && z < box.maxZ;
                for (int y = minY; y <= Mth.floor(ahead.maxY); y++) {
                    if (y < feet && under) continue;
                    p.set(x, y, z);
                    if (!diggable(s.level, f, p)) continue;
                    broke = s.level.getBlockState(p);
                    s.level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                    n++;
                }
            }
        }
        if (n > 0) {
            Vec3 c = ahead.getCenter();
            s.level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, broke), c.x, c.y, c.z, 12 + 4 * n, ahead.getXsize() * 0.4, ahead.getYsize() * 0.4, ahead.getZsize() * 0.4, 0.1);
            s.level.playSound(null, BlockPos.containing(c), broke.getSoundType().getBreakSound(), SoundSource.HOSTILE, 1.0F, 0.8F);
            s.level.playSound(null, BlockPos.containing(c), SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, SoundSource.HOSTILE, 0.5F, 1.2F);
        }
        return n;
    }

    /** 傭兵が壊して進めるブロックか(地面より上の砦のブロックと、本丸の床。当たりのある物だけ)。 */
    private static boolean diggable(ServerLevel level, WorldLayout.Fort f, BlockPos pos) {
        if (pos.getY() < f.y() || !level.isLoaded(pos) || !Forts.fortSpot(f, pos) || pos.equals(Forts.flagPos(f))) return false;
        int[] l = FortLayout.local(f, pos.getX(), pos.getZ());
        if (FortLayout.gate(l[0], l[1]) && pos.getY() <= f.y() + FortLayout.GATE_H) return false;
        if (pos.getY() == f.y() && !FortLayout.keep(l[0], l[1])) return false;   // 地面は掘らない(本丸の床だけ。下に地下がある)
        BlockState st = level.getBlockState(pos);
        return !st.isAir() && !st.getCollisionShape(level, pos).isEmpty() && st.getDestroySpeed(level, pos) >= 0 && level.getBlockEntity(pos) == null;
    }

    // ---- 役割: 撃つ

    /** 撃つ場所: 置いた場所から前の城壁(門の正面なら門)へ届けばそこ、届かなければ届く所(届く距離の 8 割)まで寄る。 */
    public static Vec3 firingSpot(WorldLayout.Fort f, Vec3 at, SiegeRoles.Shot d) {
        boolean gate = gateFront(f, at);
        Face fc = face(f, at);
        Vec3 aim = gate ? gatePoint(f) : wallPoint(f, fc);
        if (at.distanceTo(aim) <= d.range() * 0.9) return at;
        int ring = FortLayout.HALF + (int) (d.range() * 0.8);
        if (gate) {
            int[] l = FortLayout.local(f, Mth.floor(at.x), Mth.floor(at.z));
            return ground(f, l[0], -ring);
        }
        int[] c = fc.cell(ring);
        return ground(f, c[0], c[1]);
    }

    /** 届く範囲の一番近い相手。 */
    @Nullable
    private static LivingEntity far(Sieges.Siege s, Unit u, MmmoMob mob, double range) {
        LivingEntity best = null;
        double bestD = range * range;
        for (LivingEntity e : s.level.getEntitiesOfClass(LivingEntity.class, new AABB(mob.position(), mob.position()).inflate(range, 24, range), x -> x != mob && x.isAlive())) {
            Side other = sideOf(s, e);
            if (other == null || other == u.side()) continue;
            if (e instanceof ServerPlayer p && (p.isCreative() || p.isSpectator() || Downed.is(p))) continue;
            double d = e.distanceToSqr(mob);
            if (d < bestD) {
                best = e;
                bestD = d;
            }
        }
        return best;
    }

    /** 攻める側の撃つ役が、相手の居ない時に撃つ所(門の正面なら閉じている門、それ以外は前の城壁。もう開いていれば null)。 */
    @Nullable
    private static Vec3 siegeAim(Sieges.Siege s, WorldLayout.Fort f, Vec3 at, double range) {
        Vec3 aim;
        if (gateFront(f, at)) {
            if (!s.gateShut || s.gateBroken) return null;
            aim = gatePoint(f);
        } else {
            Face fc = face(f, at);
            if (!s.snapped || opening(s, fc, Way.BREACH, 2) != null) return null;
            aim = wallPoint(f, fc);
        }
        return at.distanceTo(aim) <= range + 2 ? aim : null;
    }

    /** 撃つ役の見直し: 撃てるなら、届く範囲の相手か、(攻める側は)前の城壁・門を撃つ。 */
    private static void shoot(Sieges.Siege s, WorldLayout.Fort f, MmmoMob mob, Unit u) {
        SiegeRoles.Shot d = SiegeRoles.shot(u.role());
        SiegeUnitGoal g = u.goal();
        if (g.reload > 0) g.reload -= TICK;
        if (d == null || g.reload > 0 || !mob.canAct()) return;
        if (g.post() != null && mob.position().distanceToSqr(g.post()) > 9) return;   // 撃つ場所へ歩いている最中
        if (charging(s, mob)) return;
        LivingEntity foe = far(s, u, mob, d.range());
        Vec3 aim = foe != null ? foe.position().add(0, foe.getBbHeight() * 0.5, 0) : u.side() == Side.ATTACK ? siegeAim(s, f, mob.position(), d.range()) : null;
        if (aim == null) return;
        charge(s, mob, u, foe, aim);
        g.reload = d.cooldown();
    }

    private static boolean charging(Sieges.Siege s, MmmoMob mob) {
        for (Charging c : s.charging) if (c.shooter.equals(mob.getUUID())) return true;
        return false;
    }

    /** 一番遠くへ届く技(撃つ時の動きに使う)。 */
    @Nullable
    private static Move longest(MmmoMob mob) {
        Move best = null;
        for (Move m : mob.moveGoal() == null ? List.<Move>of() : mob.moveGoal().moves()) if (best == null || m.maxRange() > best.maxRange()) best = m;
        return best;
    }

    /** 溜めを始める: 技の動きを始め、体へ光が集まる。動きの当たりの時刻に放つ(fly で数える)。 */
    public static Charging charge(Sieges.Siege s, MmmoMob mob, Unit u, @Nullable LivingEntity foe, Vec3 aim) {
        Move m = longest(mob);
        int w = m != null ? Mth.clamp(m.timing(mob).windup(), WINDUP_MIN, WINDUP_MAX) : windupOf(u.role());
        if (m != null && mob.moveGoal().current() == null) mob.playAction(m.anim());
        mob.getNavigation().stop();
        mob.getLookControl().setLookAt(aim.x, aim.y, aim.z);
        int color = chargeColor(ammo(u.mob(), u.role()));
        com.mmmo.mob.fx.MobFx.play(s.level, com.mmmo.mob.fx.MobFx.Kind.GATHER, mob.position().add(0, mob.getBbHeight() * 0.6, 0), Math.max(0.8, mob.getBbWidth()), color);
        s.level.playSound(null, mob.blockPosition(), u.role() == SiegeRoles.Role.CANNON ? SoundEvents.FIRECHARGE_USE : SoundEvents.CROSSBOW_LOADING_MIDDLE.value(),
                SoundSource.HOSTILE, 1.0F, u.role() == SiegeRoles.Role.TREBUCHET ? 0.5F : 0.8F);
        Charging c = new Charging(mob.getUUID(), foe == null ? null : foe.getUUID(), aim, w);
        s.charging.add(c);
        return c;
    }

    /** 溜めの光の色(弾の見た目から)。 */
    private static int chargeColor(BlockState ammo) {
        if (ammo.is(Blocks.MAGMA_BLOCK)) return 0xFF7A2A;
        if (ammo.is(Blocks.PACKED_ICE) || ammo.is(Blocks.BLUE_ICE)) return 0x9EDCFF;
        if (ammo.is(Blocks.HAY_BLOCK) || ammo.is(Blocks.SANDSTONE)) return 0xF0D070;
        if (ammo.is(Blocks.MUD) || ammo.is(Blocks.MOSSY_COBBLESTONE)) return 0x8FB070;
        return 0xD8D0C0;
    }

    /** 溜めを 1 tick 進める(崩れた・倒れた・攻城戦から外れた者はやめる)。 */
    private static void tickCharges(Sieges.Siege s) {
        for (Iterator<Charging> it = s.charging.iterator(); it.hasNext(); ) {
            Charging c = it.next();
            Unit u = s.units.get(c.shooter);
            Entity e = s.level.getEntity(c.shooter);
            if (u == null || !(e instanceof MmmoMob mob) || !mob.isAlive() || mob.incapacitated()) {
                it.remove();
                continue;
            }
            Entity t = c.target == null ? null : s.level.getEntity(c.target);
            Vec3 aim = t != null && t.isAlive() ? t.position().add(0, t.getBbHeight() * 0.5, 0) : c.aim;
            mob.getLookControl().setLookAt(aim.x, aim.y, aim.z);
            if (--c.left > 0) continue;
            it.remove();
            SiegeRoles.Shot d = SiegeRoles.shot(u.role());
            if (d != null) fire(s, mob, u, d, aim);
        }
    }

    /** 弾の見た目(敵ごと。無ければ役割の既定)。 */
    private static final Map<String, Block> AMMO = Map.of(
            "scarecrow", Blocks.HAY_BLOCK, "dust_wraith", Blocks.SANDSTONE, "rotten_boatman", Blocks.MOSSY_COBBLESTONE, "peat_walker", Blocks.MUD,
            "ice_ape", Blocks.PACKED_ICE, "eye_toad", Blocks.MUD, "frost_sprite", Blocks.BLUE_ICE);

    public static BlockState ammo(String mob, SiegeRoles.Role role) {
        Block b = AMMO.get(mob);
        if (b == null) b = role == SiegeRoles.Role.CANNON ? Blocks.MAGMA_BLOCK : Blocks.COBBLESTONE;
        return b.defaultBlockState();
    }

    /** 撃つ: aim に落ちる速さで弾を出す(T tick で届く。p += v、v.y -= 落ちる速さ、の順で進む)。 */
    public static Flying fire(Sieges.Siege s, MmmoMob mob, Unit u, SiegeRoles.Shot d, Vec3 aim) {
        Vec3 from = mob.position().add(0, mob.getBbHeight() + 0.3, 0);
        double dx = aim.x - from.x, dy = aim.y - from.y, dz = aim.z - from.z;
        int t = Math.max(6, (int) Math.ceil(Math.sqrt(dx * dx + dz * dz) / d.speed()));
        Vec3 vel = new Vec3(dx / t, (dy + d.gravity() * t * (t - 1) / 2.0) / t, dz / t);
        BlockState block = ammo(u.mob(), u.role());
        Flying sh = new Flying(mob.getUUID(), u.side(), d, (float) (mob.getAttributeValue(Attributes.ATTACK_DAMAGE) * d.power()), aim, block, display(s.level, from, block, d.size()), from, vel);
        s.shots.add(sh);
        // 落ちる所の予兆: 敵の技と同じ赤いエリア(2026-12-10 に赤い粒の輪から統一)。届く tick で埋まり切る
        com.mmmo.mob.fx.Telegraphs.mark(mob, com.mmmo.mob.fx.Area.circle(aim, d.radius() + HIT_PAD), t, -1, false);
        Mmmo.LOGGER.debug("攻城戦 {}: {} が撃った({} → {}。{} tick)", s.fort, u.mob(), from, aim, t);
        mob.getLookControl().setLookAt(aim.x, aim.y, aim.z);
        boolean cannon = u.role() == SiegeRoles.Role.CANNON;
        s.level.playSound(null, mob.blockPosition(), cannon ? SoundEvents.BLAZE_SHOOT : SoundEvents.CROSSBOW_SHOOT, SoundSource.HOSTILE, 1.4F, cannon ? 0.7F : 0.5F);
        // 放つ: 大砲は筒先の閃光と煙の輪、投石機は足元の土煙(反動)
        Vec3 dir = new Vec3(dx, 0, dz).normalize();
        if (cannon) {
            Vec3 muzzle = from.add(dir.scale(0.6));
            com.mmmo.mob.fx.MobFx.play(s.level, com.mmmo.mob.fx.MobFx.Kind.BURST, muzzle, 0.9, chargeColor(block));
            s.level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, muzzle.x, muzzle.y, muzzle.z, 6, 0.25, 0.15, 0.25, 0.01);
        } else {
            com.mmmo.mob.fx.MobFx.play(s.level, com.mmmo.mob.fx.MobFx.Kind.DUST, mob.position(), u.role() == SiegeRoles.Role.TREBUCHET ? 1.6 : 1.0, 0xB8A888);
            s.level.sendParticles(ParticleTypes.POOF, from.x, from.y, from.z, 6, 0.2, 0.2, 0.2, 0.03);
        }
        return sh;
    }

    /** 弾の見た目(ブロックの表示。位置は毎 tick 動かし、クライアントが間を繋ぐ)。 */
    @Nullable
    private static Entity display(ServerLevel level, Vec3 at, BlockState block, float size) {
        Entity e = EntityType.BLOCK_DISPLAY.create(level);
        if (e == null) return null;
        CompoundTag tag = new CompoundTag();
        tag.put("block_state", NbtUtils.writeBlockState(block));
        CompoundTag tr = new CompoundTag();
        tr.put("translation", floats(-size / 2, -size / 2, -size / 2));
        tr.put("scale", floats(size, size, size));
        tr.put("left_rotation", floats(0, 0, 0, 1));
        tr.put("right_rotation", floats(0, 0, 0, 1));
        tag.put("transformation", tr);
        tag.putInt("teleport_duration", 2);
        tag.putFloat("view_range", 4F);
        e.load(tag);
        e.moveTo(at.x, at.y, at.z, 0F, 0F);
        e.addTag(SHOT_TAG);
        SHOTS.add(e.getUUID());
        if (!level.addFreshEntity(e)) {
            SHOTS.remove(e.getUUID());
            return null;
        }
        return e;
    }

    private static ListTag floats(float... v) {
        ListTag l = new ListTag();
        for (float x : v) l.add(FloatTag.valueOf(x));
        return l;
    }

    private static void drop(Flying sh) {
        if (sh.display == null) return;
        SHOTS.remove(sh.display.getUUID());
        sh.display.discard();
    }

    /** 飛んでいる弾を 1 tick 進める(ブロックか相手に当たったら着弾)。 */
    public static void fly(Sieges.Siege s) {
        if (!s.charging.isEmpty()) tickCharges(s);
        WorldLayout.Fort f = Forts.byId(s.fort);
        for (Iterator<Flying> it = s.shots.iterator(); it.hasNext(); ) {
            Flying sh = it.next();
            Vec3 next = sh.pos.add(sh.vel);
            boolean loaded = s.level.isLoaded(BlockPos.containing(sh.pos)) && s.level.isLoaded(BlockPos.containing(next));
            Vec3 hit = null;
            if (loaded && sh.age >= SHOT_FREE) {
                BlockHitResult bh = s.level.clip(new ClipContext(sh.pos, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
                if (bh.getType() != HitResult.Type.MISS) hit = bh.getLocation();
            }
            if (loaded) {
                Vec3 end = hit != null ? hit : next;
                double near = Double.MAX_VALUE;
                for (LivingEntity e : s.level.getEntitiesOfClass(LivingEntity.class, new AABB(sh.pos, end).inflate(0.8), LivingEntity::isAlive)) {
                    Side other = sideOf(s, e);
                    if (other == null || other == sh.side) continue;
                    AABB box = e.getBoundingBox().inflate(0.4);
                    Vec3 c = box.contains(sh.pos) ? sh.pos : box.clip(sh.pos, end).orElse(null);
                    if (c != null && c.distanceToSqr(sh.pos) < near) {
                        near = c.distanceToSqr(sh.pos);
                        hit = c;
                    }
                }
            }
            if (hit != null || !loaded || ++sh.age > SHOT_LIFE) {
                if (hit != null && f != null) impact(s, f, sh, hit);
                drop(sh);
                it.remove();
                continue;
            }
            sh.pos = next;
            sh.vel = sh.vel.add(0, -sh.def.gravity(), 0);
            if (sh.display != null) sh.display.setPos(next.x, next.y, next.z);
            ParticleOptions trail = sh.block.is(Blocks.MAGMA_BLOCK) ? ParticleTypes.FLAME : sh.block.is(Blocks.PACKED_ICE) || sh.block.is(Blocks.BLUE_ICE) ? ParticleTypes.SNOWFLAKE : ParticleTypes.SMOKE;
            s.level.sendParticles(trail, next.x, next.y, next.z, 1, 0.05, 0.05, 0.05, 0.0);
        }
    }

    /** 着弾: 周りの相手に傷。攻める側の弾は、門に当たれば叩いた量に足し、砦のブロックを壊す(写しがある時だけ)。 */
    public static void impact(Sieges.Siege s, WorldLayout.Fort f, Flying sh, Vec3 at) {
        double r = sh.def.radius() + HIT_PAD;
        // 着弾: 火の弾は爆炎、氷の弾は砕ける氷、石・土は地面の衝撃と土煙(大きさは壊す半径)。どれも弾の素材の破片
        com.mmmo.mob.fx.MobFx.Kind kind = sh.block.is(Blocks.MAGMA_BLOCK) ? com.mmmo.mob.fx.MobFx.Kind.FIRE_BLAST
                : sh.block.is(Blocks.PACKED_ICE) || sh.block.is(Blocks.BLUE_ICE) ? com.mmmo.mob.fx.MobFx.Kind.ICE_SHATTER : com.mmmo.mob.fx.MobFx.Kind.SHOCKWAVE;
        com.mmmo.mob.fx.MobFx.play(s.level, kind, at, r, chargeColor(sh.block));
        if (kind == com.mmmo.mob.fx.MobFx.Kind.SHOCKWAVE) com.mmmo.mob.fx.MobFx.play(s.level, com.mmmo.mob.fx.MobFx.Kind.DUST, at, r * 0.8, 0xB8A888);
        if (sh.def.radius() >= 2) s.level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, at.x, at.y, at.z, 1, 0, 0, 0, 0);
        s.level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, sh.block), at.x, at.y, at.z, 30 * sh.def.radius(), 0.6, 0.6, 0.6, 0.15);
        s.level.playSound(null, BlockPos.containing(at), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 0.8F + 0.4F * sh.def.radius(), 1.3F - 0.25F * sh.def.radius());
        if (s.level.getEntity(sh.shooter) instanceof MmmoMob shooter && shooter.isAlive()) {
            for (LivingEntity e : s.level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(r + 1), LivingEntity::isAlive)) {
                Side other = sideOf(s, e);
                if (other == null || other == sh.side) continue;
                if (e.position().add(0, e.getBbHeight() * 0.5, 0).distanceTo(at) > r + e.getBbWidth() * 0.5) continue;
                Moves.hit(shooter, null, e, sh.damage, Moves.flat(at, e.position()).scale(0.5), 0.25);
            }
        }
        if (sh.side != Side.ATTACK) return;
        BlockPos gate = Forts.gatePos(f);
        if (s.gateShut && !s.gateBroken && at.distanceToSqr(gate.getX() + 0.5, at.y, gate.getZ() + 0.5) <= 16 && at.y <= f.y() + FortLayout.GATE_H + 2) {
            s.gateHits += (int) (GATE_SHOT * sh.def.power());
            s.level.playSound(null, gate, SoundEvents.ZOMBIE_ATTACK_IRON_DOOR, SoundSource.HOSTILE, 1.2F, 0.6F);
            if (s.gateHits >= GATE_BATTER * 20) breakGate(s, f);
        }
        if (!s.snapped) return;
        int rad = sh.def.radius(), n = 0;
        BlockPos c = BlockPos.containing(at);
        for (BlockPos pos : BlockPos.betweenClosed(c.offset(-rad, -rad, -rad), c.offset(rad, rad, rad))) {
            if (pos.distSqr(c) > rad * rad + 1 || !breakable(s.level, f, pos)) continue;
            s.level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            n++;
        }
        Mmmo.LOGGER.debug("攻城戦 {}: 弾が {} に当たり、砦のブロックを {} 個壊した", s.fort, at, n);
        if (n == 0) return;
        Face fc = face(f, at);
        for (int d : new int[] {0, -1, 1}) {
            if (!passable(s.level, f, fc.shift(d))) continue;
            open(s, f, fc.shift(d), Way.BREACH);
            break;
        }
    }

    // ---- 側

    public static boolean isUnit(@Nullable Entity e) {
        return e != null && BY_UNIT.containsKey(e.getUUID());
    }

    @Nullable
    public static Unit unit(@Nullable Entity e) {
        Sieges.Siege s = e == null ? null : BY_UNIT.get(e.getUUID());
        return s == null ? null : s.units.get(e.getUUID());
    }

    /** その攻城戦での側(ユニット・衛兵・残機のある人・その人の召喚)。関わらない者は null。 */
    @Nullable
    public static Side sideOf(Sieges.Siege s, @Nullable Entity e) {
        if (e == null) return null;
        Unit u = s.units.get(e.getUUID());
        if (u != null) return u.side();
        if (s.guards.contains(e.getUUID())) return Side.DEFEND;
        if (s.raiders.contains(e.getUUID())) return Side.ATTACK;   // 防衛戦の波の敵
        UUID who = null;
        if (e instanceof Player) who = e.getUUID();
        else if (e instanceof Summoned sm) who = sm.summonOwner();
        else if (Necromancy.raised(e)) who = Necromancy.ownerOf(e);
        if (who == null || s.level.getServer() == null || s.out(who)) return null;
        Clans.Clan c = Clans.get(s.level.getServer()).of(who);
        if (c == null) return null;
        return c.id().equals(s.attacker) ? Side.ATTACK : c.id().equals(s.defender) ? Side.DEFEND : null;
    }

    /**
     * 敵の技が当たる相手か(mob/ai/Moves.foe から)。ユニットは相手の側の人・ユニット・衛兵を、衛兵は攻める側のユニットも打つ。
     * 攻城戦のユニットでも衛兵でもない敵は null(普段の決まり)。
     */
    @Nullable
    public static Boolean foe(MmmoMob m, LivingEntity e) {
        if (BY_UNIT.isEmpty()) return null;
        Sieges.Siege s = BY_UNIT.get(m.getUUID());
        if (s != null) {
            if (e instanceof Player p && (p.isCreative() || p.isSpectator())) return false;
            Side mine = s.units.get(m.getUUID()).side(), other = sideOf(s, e);
            return other != null && other != mine;
        }
        Sieges.Siege es = BY_UNIT.get(e.getUUID());
        if (es != null) {   // 衛兵は攻める側のユニットを、防衛戦の波の敵は守る側のユニットを打つ。野の敵はユニットを打たない
            Side us = es.units.get(e.getUUID()).side();
            return (es.guards.contains(m.getUUID()) && us == Side.ATTACK) || (es.raiders.contains(m.getUUID()) && us == Side.DEFEND);
        }
        return null;
    }

    /** 傭兵が動く戦い: 進行中の攻城戦と、防衛戦の入れ物(FortDefense)。 */
    public static List<Sieges.Siege> battles() {
        List<Sieges.Siege> out = new ArrayList<>(Sieges.active());
        out.addAll(FortDefense.unitBattles());
        return out;
    }

    // ---- 動き(狙い・門)

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (BY_UNIT.isEmpty() && SHOTS.isEmpty()) return;
        boolean review = event.getServer().getTickCount() % TICK == 0;
        for (Sieges.Siege s : battles()) {
            if (!s.shots.isEmpty() || !s.charging.isEmpty()) fly(s);
            if (review && !s.units.isEmpty()) step(s);
        }
    }

    /** 見直し: 倒れた者を外し、狙いを決め、門を叩く。 */
    public static void step(Sieges.Siege s) {
        WorldLayout.Fort f = Forts.byId(s.fort);
        if (f == null) return;
        BlockPos gate = Forts.gatePos(f);
        int atGate = 0;
        for (Iterator<Map.Entry<UUID, Unit>> it = s.units.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Unit> en = it.next();
            Entity e = s.level.getEntity(en.getKey());
            if (!(e instanceof MmmoMob mob) || !mob.isAlive()) {
                if (e == null || !e.isAlive()) {
                    it.remove();
                    BY_UNIT.remove(en.getKey());
                }
                continue;
            }
            Unit u = en.getValue();
            SiegeRoles.Role r = u.role();
            LivingEntity t = mob.getTarget();
            if (t == null || !t.isAlive() || !valid(s, u, mob, t)) mob.setTarget(pick(s, u, mob));
            if (r.shooter()) {
                shoot(s, f, mob, u);
                continue;
            }
            if (u.side() != Side.ATTACK) continue;
            SiegeUnitGoal g = u.goal();
            // 狙う相手へ届かず動けない(地下の相手など): 相手へ向けて壊して進む
            LivingEntity tt = mob.getTarget();
            if (tt != null && tt.isAlive() && mob.distanceTo(tt) > mob.moveRange(tt) + 1.0 && mob.position().distanceToSqr(g.seenAt) < 0.25) {
                if ((g.seenStill += TICK) >= DIG_AFTER && dig(mob, tt.position()) > 0) g.seenStill = DIG_AFTER - DIG_EVERY;
            } else {
                g.seenStill = 0;
            }
            g.seenAt = mob.position();
            if (g.seen != s.routes && !g.entered() && !g.crossing()) route(s, f, mob, u);
            if (r == SiegeRoles.Role.RAM && g.face != null && g.arrived()) batter(s, f, mob, g);
            if (r == SiegeRoles.Role.LADDER && g.face != null && g.crossing() && !g.laddered) {
                g.laddered = true;
                ladder(s, f, g.face);
            }
            if (mob.distanceToSqr(gate.getX() + 0.5, gate.getY(), gate.getZ() + 0.5) <= GATE_R * GATE_R) atGate += r == SiegeRoles.Role.RAM ? RAM_GATE : 1;
        }
        if (atGate > 0 && s.gateShut && !s.gateBroken) {
            s.gateHits += atGate * TICK;
            if (s.level.getGameTime() % 20 < TICK) s.level.playSound(null, gate, SoundEvents.ZOMBIE_ATTACK_IRON_DOOR, SoundSource.HOSTILE, 0.9F, 0.8F);
            if (s.gateHits >= GATE_BATTER * 20) breakGate(s, f);
        }
    }

    /** 門が破れる(攻城戦の間は開いたまま。終わると砦の写しと一緒に直る)。 */
    public static void breakGate(Sieges.Siege s, WorldLayout.Fort f) {
        s.gateBroken = true;
        s.routes++;
        Mmmo.LOGGER.info("攻城戦 {}: 門が破れた", s.fort);
        Sieges.setGate(s.level, f, false);
        BlockPos gate = Forts.gatePos(f);
        s.level.playSound(null, gate, SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, SoundSource.HOSTILE, 1.2F, 0.7F);
        s.level.sendParticles(ParticleTypes.CRIT, gate.getX() + 0.5, gate.getY() + 2, gate.getZ() + 0.5, 40, 1.5, 1.5, 1.5, 0.2);
    }

    /** 今の狙いを続けてよいか(相手の側で、守る側は持ち場のそば、どちらも攻城戦の範囲の中)。 */
    private static boolean valid(Sieges.Siege s, Unit u, MmmoMob mob, LivingEntity t) {
        Side other = sideOf(s, t);
        if (other == null || other == u.side()) return false;
        if (t instanceof ServerPlayer p && (p.isCreative() || p.isSpectator() || Downed.is(p))) return false;
        if (u.role().shooter()) return mob.distanceToSqr(t) <= (SHOOTER_SEEK + 2) * (SHOOTER_SEEK + 2);   // 撃つ役は、寄られた時だけ殴る
        if (u.side() == Side.DEFEND) return t.position().distanceToSqr(u.post()) <= (POST_R + 4) * (POST_R + 4);
        return mob.distanceToSqr(t) <= (SEEK + 8) * (SEEK + 8);
    }

    /** 一番近い相手(SEEK の内)。 */
    @Nullable
    private static LivingEntity pick(Sieges.Siege s, Unit u, MmmoMob mob) {
        LivingEntity best = null;
        double bestD = Double.MAX_VALUE;
        for (LivingEntity e : s.level.getEntitiesOfClass(LivingEntity.class, new AABB(mob.position(), mob.position()).inflate(SEEK, 8, SEEK), x -> x != mob && x.isAlive())) {
            if (!valid(s, u, mob, e)) continue;
            double d = e.distanceToSqr(mob);
            if (d < bestD && d <= (u.role().shooter() ? SHOOTER_SEEK * SHOOTER_SEEK : SEEK * SEEK)) {
                best = e;
                bestD = d;
            }
        }
        return best;
    }

    /** 旗のそばに守る側のユニットが居るか(占拠が止まる)。 */
    public static boolean contests(Sieges.Siege s, WorldLayout.Fort f) {
        for (Map.Entry<UUID, Unit> en : s.units.entrySet()) {
            if (en.getValue().side() != Side.DEFEND) continue;
            Entity e = s.level.getEntity(en.getKey());
            if (e != null && e.isAlive() && Sieges.onFlag(f, e)) return true;
        }
        return false;
    }

    // ---- 終わり

    /** 攻城戦が終わった: ユニットを消し、生き残った分を札で持ち主へ戻す。 */
    public static void onEnd(MinecraftServer server, Sieges.Siege s) {
        Map<UUID, List<String>> back = new HashMap<>();
        for (Map.Entry<UUID, Unit> en : s.units.entrySet()) {
            BY_UNIT.remove(en.getKey());
            Entity e = s.level.getEntity(en.getKey());
            if (e == null || !e.isAlive()) continue;
            e.discard();
            back.computeIfAbsent(en.getValue().owner(), k -> new ArrayList<>()).add(en.getValue().mob());
        }
        s.units.clear();
        for (Flying sh : s.shots) drop(sh);
        s.shots.clear();
        s.charging.clear();
        s.openings.clear();
        s.wallHits.clear();
        for (Map.Entry<UUID, List<String>> en : back.entrySet()) {
            ServerPlayer p = Parties.find(server, en.getKey());
            if (p == null) continue;
            for (String mob : en.getValue()) com.mmmo.house.Mail.give(p, UnitSealItem.of(mob));
            p.sendSystemMessage(Component.translatable("mmmo.unit.returned", en.getValue().size()));
        }
    }

    // ---- 傷の決まり

    /**
     * 味方・関わらない者とは傷つけ合わない。ユニット・衛兵どうしの傷は、プレイヤーへ当てた時と同じ割合にする。
     * 役割: 打つ側のそばに味方の軍楽が居れば HORN_UP 倍、受ける側のそばに味方の移動盾が居れば飛び道具の傷を MANTLET_CUT 倍(人どうしの傷にも効く)。
     */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onIncoming(LivingIncomingDamageEvent event) {
        if (BY_UNIT.isEmpty()) return;
        LivingEntity victim = event.getEntity();
        Entity src = event.getSource().getEntity();
        if (src == null || victim.level().isClientSide) return;   // 落下など
        Sieges.Siege vs = BY_UNIT.get(victim.getUUID());
        Sieges.Siege ss = BY_UNIT.get(src.getUUID());
        Sieges.Siege s = vs != null ? vs : ss;
        boolean unit = s != null;
        if (s == null) s = between(victim, src);
        if (s == null) return;
        Side a = sideOf(s, src), v = sideOf(s, victim);
        if (a == null || v == null || a == v) {
            if (unit) event.setCanceled(true);
            return;
        }
        float amount = event.getAmount();
        if (unit && src instanceof MmmoMob && victim instanceof MmmoMob hit) amount *= (float) mobScale(hit.mobLevel());
        if (aura(s, a, SiegeRoles.Role.HORN, src.position(), HORN_R)) amount *= (float) HORN_UP;
        if (ranged(event.getSource(), src, victim) && aura(s, v, SiegeRoles.Role.MANTLET, victim.position(), MANTLET_R)) amount *= (float) MANTLET_CUT;
        if (amount != event.getAmount()) event.setAmount(amount);
    }

    /** ユニットの居る攻城戦のうち、2 人がどちらも関わっている物(人・衛兵どうしの傷に、盾と軍楽を効かせるため)。 */
    @Nullable
    private static Sieges.Siege between(Entity a, Entity b) {
        for (Sieges.Siege s : battles()) {
            if (s.units.isEmpty() || s.level != a.level()) continue;
            if (sideOf(s, a) != null && sideOf(s, b) != null) return s;
        }
        return null;
    }

    /** 飛び道具の傷か(投射物か、撃った者と当てた物が別か、MANTLET_FAR より遠くから)。 */
    public static boolean ranged(DamageSource source, Entity src, Entity victim) {
        return source.is(DamageTypeTags.IS_PROJECTILE) || (source.getDirectEntity() != null && source.getDirectEntity() != src)
                || src.distanceToSqr(victim) > MANTLET_FAR * MANTLET_FAR;
    }

    /** その側の、その役割の生きているユニットが、pos から r の内に居るか。 */
    public static boolean aura(Sieges.Siege s, Side side, SiegeRoles.Role role, Vec3 pos, double r) {
        for (Map.Entry<UUID, Unit> en : s.units.entrySet()) {
            Unit u = en.getValue();
            if (u.side() != side || u.role() != role) continue;
            Entity e = s.level.getEntity(en.getKey());
            if (e != null && e.isAlive() && e.position().distanceToSqr(pos) <= r * r) return true;
        }
        return false;
    }

    /** ユニット・衛兵どうしの傷の倍率(受ける者のレベルの雑魚の体力 ÷ プレイヤーの体力)。 */
    public static double mobScale(int level) {
        return Math.max(1.0, Baseline.mobHp(MobRole.MINION, level) / Baseline.playerHp(level));
    }

    /** 倒した敵を記録する(本人と、近くの仲間)。ユニット・呼ばれた子・起こした者は数えない。 */
    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity dead = event.getEntity();
        if (dead.level().isClientSide || !(dead instanceof MmmoMob mob) || mob.summoned() || isUnit(dead) || Necromancy.raised(dead)) return;
        ServerPlayer p = event.getSource().getEntity() instanceof ServerPlayer sp ? sp : dead.getKillCredit() instanceof ServerPlayer kc ? kc : null;
        if (p == null) return;
        String id = com.mmmo.mob.Variants.countsAs(dead).getPath();   // 変種は元の種類として数える
        if (!hireable(id)) return;
        for (ServerPlayer member : Parties.sharing(p)) {
            record(member, id);
        }
    }

    /** 保存から読まれたユニット(終わった攻城戦の残り)は捨てる。 */
    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        Entity e = event.getEntity();
        boolean stale = (e.getTags().contains(TAG) && !BY_UNIT.containsKey(e.getUUID())) || (e.getTags().contains(SHOT_TAG) && !SHOTS.contains(e.getUUID()));
        if (stale) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        BY_UNIT.clear();
        SHOTS.clear();
    }
}
