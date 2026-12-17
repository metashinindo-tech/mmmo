package com.mmmo.world;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.GearRarity;
import com.mmmo.core.balance.MobRole;
import com.mmmo.economy.Money;
import com.mmmo.loot.GearGen;
import com.mmmo.loot.RaidGear;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.Taunt;
import com.mmmo.mob.kinds.AltarBoss;
import com.mmmo.mob.kinds.CraterDragon;
import com.mmmo.party.Downed;
import com.mmmo.playerclass.ClassDef;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.Progression;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * レイド(依頼者の決定 2026-11-20: 最大 12 人・基本 6 人・3 人などの少人数でも挑める・今の 1 パーティーで戦う形も残す・報酬は週 1 回・制限時間 10 分・
 * 連合は作らない・挑発と敵視・回復の貢献・報酬は貢献の段ごとに固有効果の装備・地域ごとに 1 体、今あるボスをレイド版にする)。
 * 場所(Site)ごとに 1 つ。今あるのは 火口の竜(灰都。CRATER)と 星降りの大角羊(リーフェの東の牧場。夜だけ。PASTURE)。場所を足す時は Site を 1 つ作って SITES に入れる。
 * 流れ: 鐘を鳴らす → 鐘の周り GATHER_R の人(近い順に MAX_PLAYERS 人。1 人から)が参加者 → COUNTDOWN の後、ボスがレイドのボスになる
 * (体力が人数で増える。mob/kinds/AltarBoss.startRaid)→ 封じる所のある場所は、ボスが動き出すか ENTER_TICKS 経つと封じる(間に合わない参加者は外れ、参加者でない人は外へ)→
 * 倒せば勝ち。全員が倒れるか TIME_LIMIT で負け(ボスは消える)。レイドの間、参加者でない人の傷はボスに入らない。
 * 倒れた人: 死なずに鐘の所へ戻って待つ(傷を受けず、狙われない)。倒れた場所に魂の火が残り、仲間がそばに REVIVE_TICKS 居ると、その場所へ体力半分で戻る。
 * 敵視: ボスは敵視の一番高い人を狙う(与えた傷 + 回復 × HEAL_THREAT。毎秒 THREAT_DECAY ずつ薄れる。今の相手の SWITCH 倍を超えた人へ移る)。
 * 騎士の挑発(mob/Taunt)は、その間ボスを引きつけ、敵視を一番上の TAUNT_LEAD 倍まで引き上げる(切れた後もすぐには剥がれない)。
 * 貢献: 与えた傷・受けた傷・仲間への回復(スキル)・蘇生した数。順位で 金・銀・銅 に分け、人ごとに 固有武器(loot/RaidGear。固有能力は無く、強い付与効果の並び。段でレア度が変わる: 金 レジェンド・銀 エピック・銅 レア)と金。
 * 受け取ると LOCKOUT_MS(現実の 7 日。場所ごと)の間は受け取れない(参加はできる)。状態はメモリだけ(サーバーを止めるとレイドは終わる)。数値は私の判断の初期値。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Raids {

    public static final int MAX_PLAYERS = 12, BASE_PLAYERS = 6;
    /** 鐘の周りで参加者に数える距離、鳴らしてから始まるまで・始まってから封じるまで・制限時間(tick。10 分)。 */
    public static final double GATHER_R = 10;
    public static final int COUNTDOWN = 200, ENTER_TICKS = 400, TIME_LIMIT = 12000;
    /** 蘇生: 魂の火からの距離と、そばに居る tick。戻った時の体力の割合。 */
    public static final double REVIVE_R = 2.5;
    public static final int REVIVE_TICKS = 60;
    public static final float REVIVE_HP = 0.5F;
    /** 報酬を受け取れない間(ミリ秒。現実の 7 日)。段ごとのレア度・金(同じレベルのボスの金の何倍か)。 */
    public static final long LOCKOUT_MS = 7L * 24 * 60 * 60 * 1000;
    public static final GearRarity[] REWARD_RARITY = {GearRarity.EPIC, GearRarity.EPIC, GearRarity.RARE};   // 金はエピック(依頼者の指示 2026-11-24。前はレジェンド)
    public static final double[] REWARD_VEL = {4, 3, 2};   // 依頼者の指示 2026-11-23「ヴェル多すぎる。金の段は 4 倍」(前は 10・6・3)
    public static final String[] TIER = {"gold", "silver", "bronze"};
    /** 貢献の点: 与えた傷の割合 + 受けた傷の割合 × TAKEN_W + 回復の割合 × HEAL_W + 蘇生 1 回 REVIVE_W(REVIVE_CAP 回まで)。 */
    public static final double TAKEN_W = 0.6, HEAL_W = 0.8, REVIVE_W = 0.3;
    public static final int REVIVE_CAP = 3;
    /** 貢献の並び: 与えた傷・受けた傷・蘇生した数・回復。 */
    public static final int DEALT = 0, TAKEN = 1, REVIVES = 2, HEALED = 3, SCORES = 4;
    /** 敵視: 回復 1 の重み、1 秒ごとに残る割合、狙いを移す倍率、挑発で引き上げる倍率、見直す間(tick)。 */
    public static final double HEAL_THREAT = 0.5, THREAT_DECAY = 0.98, SWITCH = 1.2, TAUNT_LEAD = 1.3;
    public static final int THREAT_EVERY = 10;
    private static final BlockState SEAL = Blocks.CRYING_OBSIDIAN.defaultBlockState();

    public enum State { IDLE, COUNTDOWN, FIGHT }

    /**
     * レイドの場所。鐘は本作の世界の今の所(依頼者の決定 2026-11-25「今の鐘から飛ぶ」)、戦うのはレイドの専用の場(world/RaidArenas。次元 mmmo:raid)。
     * 始まると参加者を場へ運び、少し後にボスを出す。倒れた人は鐘の所で待ち、蘇生で場へ戻る。終わると鐘の所へ戻す。
     */
    public abstract static class Site {
        /** ボスの種類の名前(= 場所の名前)と、報酬のレベル(ボスのレベル)。戦う場。 */
        public final String id;
        public final int level;
        public final RaidArenas.Arena arena;
        private final java.util.function.Supplier<? extends net.minecraft.world.entity.EntityType<? extends AltarBoss>> type;

        protected Site(String id, int level, java.util.function.Supplier<? extends net.minecraft.world.entity.EntityType<? extends AltarBoss>> type, RaidArenas.Arena arena) {
            this.id = id;
            this.level = level;
            this.type = type;
            this.arena = arena;
        }

        /** 鐘のブロック(1 つ下が台)。 */
        public abstract BlockPos bell();

        /** 鐘の台のブロック。 */
        public BlockState pedestal() {
            return Blocks.POLISHED_BLACKSTONE.defaultBlockState();
        }

        /** 呼ぶ物のブロック(鐘。灰に沈む王は灰の王冠: 2026-12-10)。 */
        public BlockState summoner() {
            return Blocks.BELL.defaultBlockState();
        }

        /** 呼ぶ物を鳴らす(by = 鳴らした人。居なければ音だけ)。 */
        public void ring(ServerLevel level, @Nullable ServerPlayer by, float volume, float pitch) {
            if (by != null && ((BellBlock) Blocks.BELL).attemptToRing(by, level, bell(), null)) return;
            level.playSound(null, bell(), SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, volume, pitch);
        }

        /** 知らせの文(呼ぶ物ごとに言い換える。key = 鐘の時の文)。 */
        public String text(String key) {
            return key;
        }

        /** 倒れた人・終わった人の戻る所(鐘の横。本作の世界)。 */
        public abstract Vec3 waitSpot();

        /** 戦う場の真ん中と半径(レイドの場の次元)。 */
        public Vec3 center() {
            return arena.center();
        }

        public double radius() {
            return arena.radius();
        }

        /** 場所ごとの、始められない理由(null = 始められる)。 */
        @Nullable
        public String cannotStart(ServerLevel level) {
            return null;
        }

        public net.minecraft.world.entity.EntityType<? extends AltarBoss> type() {
            return type.get();
        }

        /** 出したボスの下ごしらえ(場所ごと)。 */
        public void prepare(AltarBoss boss) {}

        public boolean inArena(double x, double z) {
            return arena.contains(x, z);
        }

        /** 倒れた場所(純関数。蘇生で戻る所): 場の外で倒れた時は、縁の内側へ寄せる。高さは床の上。 */
        public Vec3 fallSpot(double x, double z) {
            double dx = x - center().x, dz = z - center().z, r = Math.hypot(dx, dz), max = radius() - 3;
            if (r > max) {
                dx *= max / r;
                dz *= max / r;
            }
            return new Vec3(center().x + dx, RaidArenas.FLOOR_Y, center().z + dz);
        }

        public String record() {
            return "raid:" + id;
        }

        /** その人が加われるか(鐘の周りの人を集める時。灰に沈む王は封印の解けた人だけ)。 */
        public boolean mayJoin(ServerPlayer p) {
            return true;
        }

        /** 勝った後、場から鐘の所へ戻すまで(tick)。 */
        public int leaveTicks() {
            return LEAVE_TICKS;
        }
    }

    /** まわりが空いた、立てる所(鐘を置く所。純関数): (x, z) から近い順に探す。足元と頭の上、四方の隣が空いている列。無ければ (x, z)。 */
    public static int[] clearSpot(int x, int z) {
        for (int r = 0; r <= 12; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                    int cx = x + dx, cz = z + dz, y = WorldShape.standY(cx, cz);
                    // open = 足元が固く、その上 2 つが通れる
                    if (y < 0 || !WorldShape.open(cx, y, cz) || !WorldShape.blockAt(cx, y + 2, cz).isAir()) continue;
                    boolean ok = true;
                    for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}})
                        if (WorldShape.standY(cx + d[0], cz + d[1]) != y || !WorldShape.open(cx + d[0], y, cz + d[1])) ok = false;
                    if (ok) return new int[] {cx, y, cz};
                }
            }
        }
        return new int[] {x, Math.max(0, WorldShape.standY(x, z)), z};
    }

    /** 夜の主の場所(狩場の真ん中あたりの鐘。夜だけ応える)。 */
    private static final class NightSite extends Site {
        private final java.util.function.Supplier<WorldLayout.Zone> zone;
        private final BlockState pedestal;
        private BlockPos bell;

        NightSite(String id, int level, java.util.function.Supplier<? extends net.minecraft.world.entity.EntityType<? extends AltarBoss>> type, RaidArenas.Arena arena,
                  java.util.function.Supplier<WorldLayout.Zone> zone, BlockState pedestal) {
            super(id, level, type, arena);
            this.zone = zone;
            this.pedestal = pedestal;
        }

        @Override
        public BlockPos bell() {
            if (bell == null) {
                WorldLayout.Zone z = zone.get();
                int[] c = clearSpot(z == null ? 0 : z.x(), z == null ? 0 : z.z());
                bell = new BlockPos(c[0], c[1] + 1, c[2]);
            }
            return bell;
        }

        @Override
        public BlockState pedestal() {
            return pedestal;
        }

        @Override
        public Vec3 waitSpot() {
            BlockPos b = bell();
            return new Vec3(b.getX() - 0.5, b.getY() - 1, b.getZ() + 0.5);
        }

        @Override
        public String cannotStart(ServerLevel level) {
            return level.isNight() ? null : "mmmo.raid.night";
        }
    }

    /** 祭壇の主の場所(広場の南の縁の鐘)。 */
    private static class AltarSite extends Site {
        private final EldaAltars.Altar altar;

        AltarSite(EldaAltars.Altar altar, int level, java.util.function.Supplier<? extends net.minecraft.world.entity.EntityType<? extends AltarBoss>> type, RaidArenas.Arena arena) {
            super(altar.boss(), level, type, arena);
            this.altar = altar;
        }

        private int floor() {
            return EldaAltars.floorY(altar) + 1;
        }

        @Override
        public BlockPos bell() {
            return new BlockPos(altar.x() + 5, floor() + 1, altar.z() + EldaAltars.FLOOR_R - 3);
        }

        @Override
        public Vec3 waitSpot() {
            return new Vec3(altar.x() + 3.5, floor(), altar.z() + EldaAltars.FLOOR_R - 2.5);
        }
    }

    /** ダンジョンの主の場所(入口の外の鐘。ダンジョンの中は使わない)。 */
    private static final class RoomSite extends Site {
        private final DungeonSite dungeon;

        RoomSite(String id, int level, DungeonSite dungeon, java.util.function.Supplier<? extends net.minecraft.world.entity.EntityType<? extends AltarBoss>> type, RaidArenas.Arena arena) {
            super(id, level, type, arena);
            this.dungeon = dungeon;
        }

        @Override
        public BlockPos bell() {
            BlockPos e = dungeon.entranceTop();
            return new BlockPos(e.getX() + 2, e.getY() + 1, e.getZ());
        }

        @Override
        public Vec3 waitSpot() {
            BlockPos e = dungeon.entranceTop();
            return new Vec3(e.getX() + 0.5, e.getY(), e.getZ() + 0.5);
        }
    }

    /** 火口の竜(灰都の火山の火口。橋のたもとの鐘)。 */
    public static final Site CRATER = new Site(CraterDragon.ID, 58, com.mmmo.core.registry.ModEntityTypes.CRATER_DRAGON, new RaidArenas.Arena(0, 40, RaidArenas.Theme.CRATER)) {
        @Override
        public BlockPos bell() {
            return new BlockPos(WorldShape.VOLCANO_X + WorldShape.BELL_DX, WorldShape.ARENA_Y + 2, WorldShape.VOLCANO_Z + WorldShape.BELL_DZ);
        }

        @Override
        public Vec3 waitSpot() {
            return new Vec3(WorldShape.VOLCANO_X + 0.5, WorldShape.ARENA_Y + 1, WorldShape.VOLCANO_Z + WorldShape.BELL_DZ + 0.5);
        }

        @Override
        public void prepare(AltarBoss boss) {
            if (boss instanceof CraterDragon d) d.setHome(center(), radius() - 8);      // 空でも場の外へ出ない
        }
    };

    /** 星降りの大角羊(リーフェ平原の東の牧場。夜の主)。 */
    public static final Site PASTURE = new NightSite(com.mmmo.mob.kinds.StarRam.ID, 8, com.mmmo.core.registry.ModEntityTypes.STAR_RAM, new RaidArenas.Arena(1, 30, RaidArenas.Theme.PASTURE),
            StarRamNight::zone, Blocks.MOSSY_COBBLESTONE.defaultBlockState());
    /** 仮面の大梟(エルダ大森林の虚ろの森。夜の主)。 */
    public static final Site HOLLOW_WOOD = new NightSite(com.mmmo.mob.kinds.MaskOwl.ID, 18, com.mmmo.core.registry.ModEntityTypes.MASK_OWL, new RaidArenas.Arena(2, 30, RaidArenas.Theme.FOREST),
            MaskOwlNight::zone, Blocks.MOSSY_STONE_BRICKS.defaultBlockState());
    /** 願いの大器の巨像(カルム荒野の願いの大祭殿の入口)。 */
    public static final Site WISH_SHRINE = new RoomSite("vessel_colossus", 30, Dungeons.WISH_SHRINE, com.mmmo.core.registry.ModEntityTypes.VESSEL_COLOSSUS,
            new RaidArenas.Arena(3, 30, RaidArenas.Theme.SHRINE));
    /** 氷晶の飛竜(グラシエ山脈の氷の砦の入口)。 */
    public static final Site ICE_FORTRESS = new RoomSite("frost_wyvern", 40, Dungeons.ICE_FORTRESS, com.mmmo.core.registry.ModEntityTypes.FROST_WYVERN,
            new RaidArenas.Arena(4, 34, RaidArenas.Theme.ICE));
    /** 恨みの鯨(ノクト湿地の祭壇「鯨の骨の浜」)。 */
    public static final Site WHALE_BONES = new AltarSite(EldaAltars.WHALE_BONES, 49, com.mmmo.core.registry.ModEntityTypes.GRUDGE_WHALE, new RaidArenas.Arena(5, 32, RaidArenas.Theme.BONES));

    /**
     * 灰に沈む玉座(灰都の最後のボス「灰に沈む王」。依頼者の決定 2026-12-08: レイドの仕組みに乗せる)。鐘は玉座の窪地の祭壇、戦うのは灰の場。
     * 王は場の外(北の灰の中)に出て、HP 半分までは場へ手を伸ばして戦い、半分を切ると場の真ん中へ出てくる(mob/kinds/SunkenAshKing)。
     * 加われるのは玉座の封印の解けた人だけ(ThroneSeal)。勝った後は終わりの演出(ui/AshEndingTimeline)が終わってから戻す。
     */
    public static final Site ASH_THRONE = new AltarSite(EldaAltars.THRONE_PIT, 70, com.mmmo.core.registry.ModEntityTypes.SUNKEN_ASH_KING,
            new RaidArenas.Arena(6, 26, RaidArenas.Theme.ASH)) {
        @Override
        public void prepare(AltarBoss boss) {
            if (boss instanceof com.mmmo.mob.kinds.SunkenAshKing k) k.standOutside(center());
        }

        @Override
        public boolean mayJoin(ServerPlayer p) {
            return ThroneSeal.unsealed(p);
        }

        // 呼ぶ物は灰の王冠(依頼者の指示 2026-12-10「灰王の祭壇は専用のものを作成して」: 鐘の代わり)。玉座の前の参道の台の上(EldaAltars.THRONE_CROWN_V)
        @Override
        public BlockPos bell() {
            EldaAltars.Altar a = EldaAltars.THRONE_PIT;
            return new BlockPos(a.x(), EldaAltars.floorY(a) + 2, a.z() + EldaAltars.THRONE_CROWN_V);
        }

        @Override
        public Vec3 waitSpot() {
            EldaAltars.Altar a = EldaAltars.THRONE_PIT;
            return new Vec3(a.x() + 0.5, EldaAltars.floorY(a) + 1, a.z() + EldaAltars.THRONE_CROWN_V + 4.5);
        }

        @Override
        public BlockState pedestal() {
            return Blocks.CHISELED_POLISHED_BLACKSTONE.defaultBlockState();
        }

        @Override
        public BlockState summoner() {
            return com.mmmo.core.registry.ModBlocks.ASH_CROWN.get().defaultBlockState();
        }

        @Override
        public void ring(ServerLevel level, @Nullable ServerPlayer by, float volume, float pitch) {
            BlockPos b = bell();
            level.playSound(null, b, SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.BLOCKS, volume, pitch * 0.7F);
            level.playSound(null, b, SoundEvents.SOUL_ESCAPE.value(), SoundSource.BLOCKS, volume, pitch * 0.6F);
            Vec3 c = Vec3.atCenterOf(b);
            for (int i = 0; i < 24; i++) {   // 冠から魂の火が渦を巻いてのぼる
                double a = i * 0.5, r = 0.4 + i * 0.03;
                level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, c.x + Math.cos(a) * r, c.y + i * 0.12, c.z + Math.sin(a) * r, 1, 0, 0.02, 0, 0.01);
            }
            level.sendParticles(ParticleTypes.LARGE_SMOKE, c.x, c.y + 0.6, c.z, 12, 0.4, 0.3, 0.4, 0.02);
        }

        @Override
        public String text(String key) {
            return switch (key) {
                case "mmmo.raid.gather" -> "mmmo.raid.gather_throne";
                case "mmmo.raid.nobody" -> "mmmo.raid.nobody_throne";
                default -> key;
            };
        }

        @Override
        public int leaveTicks() {
            return com.mmmo.ui.AshEndingTimeline.END + 40;
        }
    };

    public static final List<Site> SITES = List.of(CRATER, PASTURE, HOLLOW_WOOD, WISH_SHRINE, ICE_FORTRESS, WHALE_BONES, ASH_THRONE);

    /** レイドのボスの種類か(ボスの技の飾りを重ねない。MmmoMob.grandFx)。 */
    public static boolean isRaidBoss(String kindId) {
        for (Site s : SITES) if (s.id.equals(kindId)) return true;
        return false;
    }

    @Nullable
    public static Site site(String id) {
        for (Site s : SITES) if (s.id.equals(id)) return s;
        return null;
    }

    /** 進んでいるレイド(場所ごとに 1 つ)。 */
    private static final class Run {
        final Site site;
        State state = State.COUNTDOWN;
        long stateAt;
        /** 戦う場の次元(始まってから。テストは今の次元)と、出したボス。 */
        @Nullable
        ServerLevel arena;
        @Nullable
        UUID bossId;
        /** ボスを出したか(運んだ少し後に出す)。ボスが見えない間(区画の読み込み待ち)の tick。 */
        boolean started;
        int missing;
        final List<UUID> roster = new ArrayList<>();
        /** 倒れた人 → 倒れた場所。倒れた人 → 蘇生の進み(tick)。人 → 貢献。人 → 敵視。今ボスが狙う人。 */
        final Map<UUID, Vec3> downed = new HashMap<>();
        final Map<UUID, Integer> reviving = new HashMap<>();
        final Map<UUID, double[]> score = new HashMap<>();
        final Map<UUID, Double> threat = new HashMap<>();
        @Nullable
        UUID aggro;

        Run(Site site, long now) {
            this.site = site;
            this.stateAt = now;
        }

        double[] score(UUID id) {
            return score.computeIfAbsent(id, k -> new double[SCORES]);
        }

        List<ServerPlayer> online(ServerLevel level) {
            List<ServerPlayer> out = new ArrayList<>();
            for (UUID id : roster) {
                ServerPlayer p = player(level, id);
                if (p != null && p.isAlive()) out.add(p);
            }
            return out;
        }

        void tell(ServerLevel level, Component c) {
            for (ServerPlayer p : online(level)) p.displayClientMessage(c, false);
        }
    }

    private static final Map<String, Run> RUNS = new LinkedHashMap<>();

    private Raids() {}

    /** その人(鐘の所でも場でも。世界に居ないテスト用の人も、仲間の取り出しと同じ経路で探す)。 */
    @Nullable
    private static ServerPlayer player(ServerLevel level, UUID id) {
        ServerPlayer p = level.getServer().getPlayerList().getPlayer(id);
        return p != null ? p : com.mmmo.party.Parties.find(level.getServer(), id);
    }

    /** レイドの場の次元(無ければ null: データパックの dimension/raid.json)。 */
    @Nullable
    public static ServerLevel arenaLevel(net.minecraft.server.MinecraftServer server) {
        return server.getLevel(ModDimensions.RAID);
    }

    /** 鐘の所の次元(本作の世界。無ければ今の次元: テスト)。 */
    private static ServerLevel home(ServerLevel level) {
        ServerLevel w = level.getServer().getLevel(ModDimensions.WORLD);
        return w != null ? w : level;
    }

    /** 人を運ぶ(次元をまたぐ時も)。テスト用の人(FakePlayer)は次元を移さない。 */
    private static void move(ServerPlayer p, ServerLevel to, Vec3 at, float yaw) {
        p.setDeltaMovement(Vec3.ZERO);
        if (p.level() == to || p instanceof net.neoforged.neoforge.common.util.FakePlayer) p.teleportTo(at.x, at.y, at.z);
        else p.teleportTo(to, at.x, at.y, at.z, yaw, 0F);
    }

    /** 今のボス(場に居る、出したボス)。 */
    @Nullable
    private static AltarBoss bossOf(Run run) {
        if (run.arena == null || run.bossId == null) return null;
        return run.arena.getEntity(run.bossId) instanceof AltarBoss b && b.isAlive() ? b : null;
    }

    public static State state(Site site) {
        Run r = RUNS.get(site.id);
        return r == null ? State.IDLE : r.state;
    }

    public static List<UUID> roster(Site site) {
        Run r = RUNS.get(site.id);
        return r == null ? List.of() : List.copyOf(r.roster);
    }

    /**
     * p と同じレイドで戦っている、同じ次元に居る他の参加者(鐘の所で待つ倒れた人は除く)。戦いの最中でなければ空。
     * 戦闘不能(party/Downed)の蘇生役に、組んでいないレイドの参加者も数える(依頼者の報告 2026-11-27「レイドで死んだ瞬間戻される」)。
     */
    public static List<ServerPlayer> fightMates(ServerPlayer p) {
        if (RUNS.isEmpty() || !(p.level() instanceof ServerLevel level)) return List.of();
        Run run = runOf(p.getUUID());
        if (run == null || run.state != State.FIGHT || run.downed.containsKey(p.getUUID())) return List.of();
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer m : run.online(level)) if (m != p && m.level() == p.level() && !run.downed.containsKey(m.getUUID())) out.add(m);
        return out;
    }

    /** p がレイドの戦いの最中(場で戦っている)か。 */
    public static boolean fighting(ServerPlayer p) {
        if (RUNS.isEmpty()) return false;
        Run run = runOf(p.getUUID());
        return run != null && run.state == State.FIGHT && !run.downed.containsKey(p.getUUID());
    }

    @Nullable
    private static Run runOf(UUID player) {
        for (Run r : RUNS.values()) if (r.roster.contains(player)) return r;
        return null;
    }

    @Nullable
    private static Run runOf(LivingEntity boss) {
        if (!(boss instanceof AltarBoss b) || !b.raid() || RUNS.isEmpty()) return null;
        Run r = RUNS.get(b.kindId());
        return r != null && r.state == State.FIGHT ? r : null;
    }

    /** レイドの戦いの最中のボスか(狙いは Raids が決める。mob/Aggro はこの敵を見ない)。 */
    public static boolean governs(LivingEntity boss) {
        return runOf(boss) != null;
    }

    public static boolean isDowned(UUID id) {
        Run r = runOf(id);
        return r != null && r.downed.containsKey(id);
    }

    @Nullable
    public static Vec3 downedAt(UUID id) {
        Run r = runOf(id);
        return r == null ? null : r.downed.get(id);
    }

    /** その人の貢献 {与えた傷, 受けた傷, 蘇生した数, 回復}(無ければ 0)。 */
    public static double[] scoreOf(UUID id) {
        Run r = runOf(id);
        return r == null ? new double[SCORES] : r.score(id).clone();
    }

    public static double threatOf(UUID id) {
        Run r = runOf(id);
        return r == null ? 0 : r.threat.getOrDefault(id, 0.0);
    }

    // ---- 純関数

    /** 始められない理由(純関数。null = 始められる): 進行中・人が居ない・ボスが戦っている最中。 */
    @Nullable
    public static String startProblem(State state, int players, boolean bossBusy) {
        if (state != State.IDLE) return "mmmo.raid.busy";
        if (players < 1) return "mmmo.raid.nobody";
        if (bossBusy) return "mmmo.raid.fighting";
        return null;
    }

    /** 貢献の段(純関数): 人ごとの {与えた傷, 受けた傷, 蘇生した数, 回復} から、0 = 金・1 = 銀・2 = 銅。上から 3 分の 1 ずつ(切り上げ)。 */
    public static int[] tiers(List<double[]> scores) {
        int n = scores.size();
        double maxDealt = 1e-9, maxTaken = 1e-9, maxHealed = 1e-9;
        for (double[] s : scores) {
            maxDealt = Math.max(maxDealt, s[DEALT]);
            maxTaken = Math.max(maxTaken, s[TAKEN]);
            maxHealed = Math.max(maxHealed, s[HEALED]);
        }
        double[] pt = new double[n];
        Integer[] order = new Integer[n];
        for (int i = 0; i < n; i++) {
            double[] s = scores.get(i);
            pt[i] = s[DEALT] / maxDealt + TAKEN_W * s[TAKEN] / maxTaken + HEAL_W * s[HEALED] / maxHealed + REVIVE_W * Math.min(REVIVE_CAP, s[REVIVES]);
            order[i] = i;
        }
        java.util.Arrays.sort(order, Comparator.comparingDouble((Integer i) -> -pt[i]).thenComparingInt(i -> i));
        int third = (n + 2) / 3;
        int[] out = new int[n];
        for (int r = 0; r < n; r++) out[order[r]] = r < third ? 0 : r < third * 2 ? 1 : 2;
        return out;
    }

    /** 報酬を受け取れるか(純関数): readyAt = 次に受け取れる時刻(ミリ秒。0 = 受け取った事が無い)。 */
    public static boolean rewardReady(long nowMs, long readyAt) {
        return nowMs >= readyAt;
    }

    /**
     * ボスが狙う人(純関数): 候補の敵視 threat のうち一番高い人。今の相手 current が候補に居る間は、その SWITCH 倍を超えた時だけ移る。
     * 候補が居なければ null。同じ値なら並びの先(近い順に渡す)。
     */
    @Nullable
    public static UUID pickAggro(List<UUID> candidates, Map<UUID, Double> threat, @Nullable UUID current) {
        UUID best = null;
        double top = -1;
        for (UUID id : candidates) {
            double t = threat.getOrDefault(id, 0.0);
            if (t > top) {
                top = t;
                best = id;
            }
        }
        if (best == null) return null;
        if (current != null && candidates.contains(current) && top <= threat.getOrDefault(current, 0.0) * SWITCH) return current;
        return best;
    }

    // ---- 鐘

    @SubscribeEvent
    public static void onBell(PlayerInteractEvent.RightClickBlock event) {
        if (!ModDimensions.isWorld(event.getLevel())) return;
        for (Site site : SITES) {
            if (!event.getPos().equals(site.bell())) continue;
            // 鐘はレイドの合図だけに使う(手に持った物を使わせない。クライアントでも止める)
            event.setCanceled(true);
            event.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
            if (event.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND && event.getEntity() instanceof ServerPlayer p && p.level() instanceof ServerLevel level) tryStart(level, site, p);
            return;
        }
    }

    /** 鐘と台を置く(無い時)。地形が置いた鐘には中身(揺れる鐘の本体)が無いので、置き直して作る。 */
    private static void ensureBell(ServerLevel level, Site site) {
        BlockPos b = site.bell();
        if (!level.hasChunkAt(b)) return;
        BlockState want = site.summoner();
        boolean bell = want.is(Blocks.BELL);
        if (level.getBlockState(b).is(want.getBlock()) && (!bell || level.getChunkAt(b).getBlockEntity(b, LevelChunk.EntityCreationType.CHECK) != null)
                && level.getBlockState(b.below()).is(site.pedestal().getBlock())) return;
        if (!level.getBlockState(b.below()).is(site.pedestal().getBlock())) level.setBlock(b.below(), site.pedestal(), 3);
        level.setBlock(b, Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(b, want, 3);
        Mmmo.LOGGER.info("レイドの鐘を置いた: {} {}", site.id, b);
    }

    /** 鐘を鳴らした: 周りの人を参加者にして、始まりの合図を数える。 */
    public static boolean tryStart(ServerLevel level, Site site, ServerPlayer by) {
        return tryStart(level, site, by, false);
    }

    /** anyone = 加われるかの決まり(Site.mayJoin)を見ない(確認用のコマンド /mmmo ashking)。 */
    public static boolean tryStart(ServerLevel level, Site site, ServerPlayer by, boolean anyone) {
        Vec3 b = Vec3.atCenterOf(site.bell());
        List<ServerPlayer> near = new ArrayList<>(level.getPlayers(q -> q.isAlive() && !q.isSpectator() && runOf(q.getUUID()) == null && q.position().distanceToSqr(b) <= GATHER_R * GATHER_R
                && (anyone || site.mayJoin(q))));
        if (!anyone && !site.mayJoin(by)) {
            by.displayClientMessage(Component.translatable("mmmo.raid.throne_sealed"), false);
            return false;
        }
        near.sort(Comparator.comparingDouble(q -> q.position().distanceToSqr(b)));
        if (near.size() > MAX_PLAYERS) near = new ArrayList<>(near.subList(0, MAX_PLAYERS));
        String problem = startProblem(state(site), near.size(), false);
        if (problem != null) problem = site.text(problem);
        if (problem == null) problem = site.cannotStart(level);
        if (problem == null && arenaLevel(level.getServer()) == null) problem = "mmmo.raid.cancel";
        if (problem != null) {
            by.displayClientMessage(Component.translatable(problem), false);
            return false;
        }
        Run run = new Run(site, level.getGameTime());
        for (ServerPlayer q : near) {
            run.roster.add(q.getUUID());
            run.score(q.getUUID());
        }
        RUNS.put(site.id, run);
        site.ring(level, by, 2F, 1F);
        long now = System.currentTimeMillis();
        DungeonRecords rec = DungeonRecords.get(level.getServer());
        for (ServerPlayer q : near) {
            q.displayClientMessage(Component.translatable(site.text("mmmo.raid.gather"), near.size(), COUNTDOWN / 20), false);
            tellLocked(q, rec.readyAt(site.record(), q.getUUID()), now);
        }
        return true;
    }

    private static void tellLocked(ServerPlayer p, long readyAt, long now) {
        if (!rewardReady(now, readyAt)) p.displayClientMessage(Component.translatable("mmmo.raid.locked", Math.max(1, (readyAt - now + 86_399_999L) / 86_400_000L)), false);
    }

    // ---- 進行

    @SubscribeEvent
    public static void onTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !ModDimensions.isWorld(level)) return;
        long now = level.getGameTime();
        for (Site site : SITES) {
            Run run = RUNS.get(site.id);
            if (run == null) {
                if (now % 100 == 0) upkeep(level, site);
            } else if (run.state == State.COUNTDOWN) {
                if (now - run.stateAt >= COUNTDOWN) begin(level, run);
            } else tickFight(level, run, now);
        }
    }

    /** レイドの無い間の手入れ(人が近くに居る時だけ): 鐘を置く。 */
    private static void upkeep(ServerLevel level, Site site) {
        if (!level.hasChunkAt(site.bell())) return;
        ensureBell(level, site);
    }

    private static void begin(ServerLevel level, Run run) {
        List<ServerPlayer> ps = run.online(level);
        ServerLevel arena = arenaLevel(level.getServer());
        if (ps.isEmpty() || run.site.cannotStart(level) != null || arena == null) {
            run.tell(level, Component.translatable("mmmo.raid.cancel"));
            RUNS.remove(run.site.id);
            return;
        }
        RaidArenas.ensure(arena, run.site.arena);
        // 前のレイドの残り(読み込まれている物)を消す
        Vec3 c = run.site.center();
        double r = run.site.radius() + 8;
        for (AltarBoss b : arena.getEntitiesOfClass(AltarBoss.class, new net.minecraft.world.phys.AABB(c.x - r, c.y - 16, c.z - r, c.x + r, c.y + 64, c.z + r))) b.discard();
        run.arena = arena;
        run.state = State.FIGHT;
        run.stateAt = level.getGameTime();
        run.tell(level, Component.translatable("mmmo.raid.begin", ps.size(), TIME_LIMIT / 1200));
        run.site.ring(level, null, 3F, 0.6F);
        enter(run, ps);      // ボスは、運んだ先の区画が読み込まれてから出す(tickFight)
    }

    /** 参加者を場へ運ぶ(南の側に並べ、北を向かせる)。 */
    private static void enter(Run run, List<ServerPlayer> players) {
        for (int i = 0; i < players.size(); i++) move(players.get(i), run.arena, run.site.arena.playerSpot(i, players.size()), 180F);
    }

    /** ボスを場に出す(北の側)。出せなければ null。 */
    @Nullable
    private static AltarBoss spawnBoss(Run run) {
        ServerLevel a = run.arena;
        Vec3 at = run.site.arena.bossSpot();
        if (a == null || !a.hasChunkAt(BlockPos.containing(at))) return null;
        AltarBoss b = run.site.type().create(a);
        if (b == null) return null;
        b.moveTo(at.x, at.y, at.z, 0F, 0F);
        b.finalizeSpawn(a, a.getCurrentDifficultyAt(BlockPos.containing(at)), net.minecraft.world.entity.MobSpawnType.EVENT, null);
        b.setPersistenceRequired();
        run.site.prepare(b);
        run.bossId = b.getUUID();      // 先に覚える(onJoin が前のレイドの残りと見分ける)
        if (!a.addFreshEntity(b)) {
            run.bossId = null;
            return null;
        }
        com.mmmo.mob.fx.MobFx.play(a, com.mmmo.mob.fx.MobFx.Kind.APPEAR, b.position(), b.getBbWidth() + 0.6, b.hitColor());
        b.onDungeonSpawn();
        return b;
    }

    /** ボスの登場演出を参加者へ送る(依頼者の指示 2026-11-24。client/ui/hud/RaidIntroHud)。 */
    private static void intro(Run run, AltarBoss boss, List<ServerPlayer> players) {
        for (ServerPlayer p : players) net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, new RaidIntroPayload(boss.getId(), run.site.id));
        boss.markRoared();   // 咆哮は登場の帯が鳴らす(mob/Roars)
    }

    /** 運んでからボスを出すまで(tick)と、ボスが見えない(区画の読み込み待ち)のを待つ長さ。 */
    public static final int SPAWN_DELAY = 40, MISSING_GRACE = 100;

    private static void tickFight(ServerLevel level, Run run, long now) {
        AltarBoss d = bossOf(run);
        long t = now - run.stateAt;
        if (!run.started) {
            // 参加者を運んだ少し後にボスを出す
            if (t < SPAWN_DELAY) return;
            List<ServerPlayer> ps = run.online(level);
            if (d == null && !ps.isEmpty()) d = spawnBoss(run);
            if (d != null) {
                d.startRaid(Math.max(1, ps.size()));
                run.started = true;
                intro(run, d, ps);
            } else if (t > SPAWN_DELAY + MISSING_GRACE) end(level, run, false, "mmmo.raid.fail");
            return;
        }
        if (d == null || !d.raid()) {
            // ボスが居なくなった(倒した時は onBossDeath が先に終わらせている)。区画の読み込み待ちは少し待つ
            if (++run.missing > MISSING_GRACE) end(level, run, false, "mmmo.raid.fail");
            return;
        }
        run.missing = 0;
        if (t >= TIME_LIMIT) {
            end(level, run, false, "mmmo.raid.timeout");
            return;
        }
        for (int left : new int[] {6000, 1200}) if (TIME_LIMIT - t == left) run.tell(level, Component.translatable("mmmo.raid.time", left / 1200));
        if (TIME_LIMIT - t <= AltarBoss.RAGE_LEFT) d.enrage();   // 残り 2 分で怒る(2026-11-23)
        // 居なくなった人は外す
        run.roster.removeIf(id -> player(level, id) == null);
        boolean anyUp = false;
        for (UUID id : run.roster) if (!run.downed.containsKey(id)) anyUp = true;
        if (!anyUp) {
            end(level, run, false, "mmmo.raid.wipe");
            return;
        }
        if (t % THREAT_EVERY == 0) tickThreat(run.arena, run, d);
        tickRevive(run.arena, run, now);
    }

    // ---- 敵視

    /** 立って戦える参加者か。 */
    private static boolean up(Run run, ServerPlayer p) {
        return p.isAlive() && !p.isSpectator() && !run.downed.containsKey(p.getUUID()) && !Downed.is(p);
    }

    /** 敵視を薄め、狙う人を決めてボスへ渡す。挑発されている間は、挑発した人。 */
    private static void tickThreat(ServerLevel level, Run run, AltarBoss boss) {
        double keep = Math.pow(THREAT_DECAY, THREAT_EVERY / 20.0);
        run.threat.replaceAll((k, v) -> v * keep);
        List<ServerPlayer> ups = new ArrayList<>();
        for (ServerPlayer p : run.online(level)) if (up(run, p)) ups.add(p);
        ups.sort(Comparator.comparingDouble(p -> p.distanceToSqr(boss)));
        List<UUID> ids = new ArrayList<>();
        for (ServerPlayer p : ups) ids.add(p.getUUID());
        if (Taunt.holder(boss) instanceof ServerPlayer holder && ids.contains(holder.getUUID())) {
            double top = 0;
            for (UUID id : ids) top = Math.max(top, run.threat.getOrDefault(id, 0.0));
            run.threat.merge(holder.getUUID(), top * TAUNT_LEAD, Math::max);
            run.aggro = holder.getUUID();
            return;      // 狙いは挑発(mob/Taunt)が持つ
        }
        run.aggro = pickAggro(ids, run.threat, run.aggro);
        if (run.aggro == null) return;
        ServerPlayer target = player(level, run.aggro);
        if (target != null && boss.getTarget() != target) boss.setTarget(target);
    }

    /** レイドのボスの狙いは敵視で決める(叩かれた相手へ勝手に移らない)。挑発の間は挑発が決める。 */
    @SubscribeEvent
    public static void onTarget(LivingChangeTargetEvent event) {
        Run run = runOf(event.getEntity());
        if (run == null || run.aggro == null || !(event.getEntity() instanceof AltarBoss boss) || !(boss.level() instanceof ServerLevel level)) return;
        if (Taunt.holder(boss) != null) return;
        ServerPlayer want = player(level, run.aggro);
        if (want != null && up(run, want) && event.getNewAboutToBeSetTarget() != want) event.setNewAboutToBeSetTarget(want);
    }

    /** 仲間を回復した(skill/SkillEffects の回復から): 貢献と敵視に数える。 */
    public static void onHeal(ServerPlayer healer, ServerPlayer target, float amount) {
        if (amount <= 0 || healer == target || RUNS.isEmpty()) return;
        Run run = runOf(healer.getUUID());
        if (run == null || run.state != State.FIGHT || !run.roster.contains(target.getUUID())) return;
        run.score(healer.getUUID())[HEALED] += amount;
        run.threat.merge(healer.getUUID(), amount * HEAL_THREAT, Double::sum);
    }

    // ---- 倒れた人と蘇生

    /** 先に受ける(倒れただけなので、死んだ時の罰や他の仕組みへ進ませない)。 */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDeath(LivingDeathEvent event) {
        if (event.isCanceled() || RUNS.isEmpty() || !(event.getEntity() instanceof ServerPlayer p) || !(p.level() instanceof ServerLevel level)) return;
        Run run = runOf(p.getUUID());
        if (run == null || run.state != State.FIGHT || run.downed.containsKey(p.getUUID())) return;
        event.setCanceled(true);
        fall(level, p);
    }

    /** 倒れる: 死なずに鐘の所へ戻り、倒れた場所に魂の火を残す。 */
    public static void fall(ServerLevel level, ServerPlayer p) {
        Run run = runOf(p.getUUID());
        if (run == null) return;
        run.downed.put(p.getUUID(), run.site.fallSpot(p.getX(), p.getZ()));      // 場の中の場所(蘇生で戻る所)
        run.reviving.remove(p.getUUID());
        run.threat.remove(p.getUUID());
        p.setHealth(p.getMaxHealth());
        p.removeAllEffects();
        p.clearFire();
        p.setDeltaMovement(Vec3.ZERO);
        move(p, home(level), run.site.waitSpot(), p.getYRot());
        p.displayClientMessage(Component.translatable("mmmo.raid.down.self"), false);
        run.tell(level, Component.translatable("mmmo.raid.down", p.getDisplayName()));
    }

    /**
     * レイドの配下の呼び出し(mob/kinds/AltarBoss.callMinions): ボスの居る地域の狩場の出現表から、ボスのレベルに一番近い敵を n 体、ボスの周りに出す。
     * 地域の表が無い(灰都)時は全部の表から。レベルはボスと同じ。出した数。
     */
    public static int minions(ServerLevel level, AltarBoss boss, int n) {
        Run owner = null;
        for (Run r : RUNS.values()) if (r.bossId != null && r.bossId.equals(boss.getUUID())) owner = r;
        // 地域は鐘の所で決める(レイドの場は地域の外)
        BlockPos at = owner != null ? owner.site.bell() : boss.blockPosition();
        String[] prefixes = switch (Continent.regionAt(at.getX(), at.getZ())) {
            case RIEFE -> new String[] {"riefe_", "boar_", "goblin_", "slime_", "wolf_"};
            case ELDA -> new String[] {"elda_"};
            case CALM -> new String[] {"calm_"};
            case GLACIE -> new String[] {"glacie_"};
            case NOCTE -> new String[] {"noct_"};
            default -> new String[0];
        };
        int lv = boss.mobLevel();
        SpawnTable.Entry best = null;
        for (boolean regional : new boolean[] {true, false}) {
            for (Map.Entry<net.minecraft.resources.ResourceLocation, SpawnTable> t : Spawner.LOADER.all().entrySet()) {
                boolean in = false;
                for (String pre : prefixes) if (t.getKey().getPath().startsWith(pre)) in = true;
                if (regional && !in) continue;
                for (SpawnTable.Entry e : t.getValue().entries())
                    if (best == null || Math.abs(e.levelMax() - lv) < Math.abs(best.levelMax() - lv)) best = e;
            }
            if (best != null) break;
        }
        if (best == null) return 0;
        net.minecraft.world.entity.EntityType<?> type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.get(best.mob());
        int made = 0;
        for (int i = 0; i < n; i++) {
            if (!(type.create(level) instanceof com.mmmo.mob.MmmoMob m)) continue;
            Vec3 spot = boss.minionSpot(i);   // ボスの周り(場の外のボスは場の中。AltarBoss.minionSpot)
            m.moveTo(spot.x, spot.y, spot.z, level.random.nextFloat() * 360F, 0F);
            m.finalizeSpawn(level, level.getCurrentDifficultyAt(m.blockPosition()), net.minecraft.world.entity.MobSpawnType.EVENT, null);
            m.setMobLevel(lv);
            m.setPartySize(Math.max(1, boss.raidPlayers()));
            if (level.addFreshEntity(m)) {
                made++;
                level.sendParticles(ParticleTypes.LARGE_SMOKE, m.getX(), m.getY() + 0.5, m.getZ(), 10, 0.3, 0.5, 0.3, 0.02);
            }
        }
        if (owner != null && made > 0) owner.tell(level, Component.translatable("mmmo.raid.minions", made));
        return made;
    }

    /** 倒れて待っている人は傷を受けない。レイドの間、参加者でない人の傷はボスに入らない。 */
    @SubscribeEvent
    public static void onIncoming(LivingIncomingDamageEvent event) {
        if (RUNS.isEmpty()) return;
        if (event.getEntity() instanceof ServerPlayer p) {
            if (isDowned(p.getUUID())) event.setCanceled(true);
            return;
        }
        Run run = runOf(event.getEntity());
        if (run != null && event.getSource().getEntity() instanceof ServerPlayer p && !run.roster.contains(p.getUUID())) event.setCanceled(true);
    }

    private static void tickRevive(ServerLevel level, Run run, long now) {
        if (run.downed.isEmpty()) return;
        List<ServerPlayer> ups = new ArrayList<>();
        for (ServerPlayer p : run.online(level)) if (up(run, p)) ups.add(p);
        for (Map.Entry<UUID, Vec3> e : new ArrayList<>(run.downed.entrySet())) {
            Vec3 at = e.getValue();
            if (now % 10 == 0) level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, at.x, at.y + 0.8, at.z, 6, 0.25, 0.5, 0.25, 0.01);
            ServerPlayer helper = null;
            for (ServerPlayer u : ups) if (u.position().distanceToSqr(at) <= REVIVE_R * REVIVE_R) helper = u;
            int prog = helper != null ? run.reviving.getOrDefault(e.getKey(), 0) + 1 : Math.max(0, run.reviving.getOrDefault(e.getKey(), 0) - 2);
            run.reviving.put(e.getKey(), prog);
            if (helper != null && prog % 10 == 0) helper.displayClientMessage(Component.translatable("mmmo.raid.reviving", prog * 100 / REVIVE_TICKS), true);
            ServerPlayer dp = player(level, e.getKey());
            if (helper != null && prog >= REVIVE_TICKS && dp != null) revive(level, dp, helper);
        }
    }

    /** 蘇生: 倒れた場所へ、体力 REVIVE_HP で戻す。 */
    public static void revive(ServerLevel level, ServerPlayer p, @Nullable ServerPlayer helper) {
        Run run = runOf(p.getUUID());
        if (run == null) return;
        Vec3 at = run.downed.remove(p.getUUID());
        run.reviving.remove(p.getUUID());
        if (at == null) return;
        ServerLevel a = run.arena != null ? run.arena : level;
        // 床の上に岩などが乗っている時は、その上に立たせる
        BlockPos stand = BlockPos.containing(at);
        for (int i = 0; i < 10 && (!a.getBlockState(stand).getCollisionShape(a, stand).isEmpty() || !a.getBlockState(stand.above()).getCollisionShape(a, stand.above()).isEmpty()); i++) stand = stand.above();
        at = new Vec3(at.x, stand.getY(), at.z);
        move(p, a, at, p.getYRot());
        p.setHealth(p.getMaxHealth() * REVIVE_HP);
        a.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, at.x, at.y + 1, at.z, 30, 0.4, 0.8, 0.4, 0.2);
        a.playSound(null, BlockPos.containing(at), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.8F, 1.2F);
        if (helper != null) {
            run.score(helper.getUUID())[REVIVES]++;
            run.tell(level, Component.translatable("mmmo.raid.revived", helper.getDisplayName(), p.getDisplayName()));
        }
    }

    // ---- 貢献と結果

    /** 与えた傷(と敵視)・受けた傷を数える。 */
    @SubscribeEvent
    public static void onDamage(LivingDamageEvent.Post event) {
        if (RUNS.isEmpty() || event.getNewDamage() <= 0) return;
        if (event.getEntity() instanceof ServerPlayer p) {
            Run run = runOf(p.getUUID());
            if (run != null && run.state == State.FIGHT && event.getSource().getEntity() instanceof MmmoMob) run.score(p.getUUID())[TAKEN] += event.getNewDamage();
            return;
        }
        Run run = runOf(event.getEntity());
        if (run != null && event.getSource().getEntity() instanceof ServerPlayer p) dealt(run, p, event.getNewDamage());
    }

    private static void dealt(Run run, ServerPlayer p, float amount) {
        if (!run.roster.contains(p.getUUID())) return;
        run.score(p.getUUID())[DEALT] += amount;
        if (!run.downed.containsKey(p.getUUID())) run.threat.merge(p.getUUID(), amount * com.mmmo.mob.Aggro.tankFactor(p), Double::sum);   // 盾役は TANK_THREAT 倍(2026-11-26)
    }

    /** レイドのボスから参加者へ知らせる(部位が壊れた時など。mob/kinds から)。 */
    public static void announce(AltarBoss boss, Component message) {
        Run run = runOf(boss);
        if (run != null && boss.level() instanceof ServerLevel level) run.tell(level, message);
    }

    /** レイドのボスを倒した(AltarBoss.die から): 貢献の段で報酬を渡す。 */
    public static void onBossDeath(ServerLevel level, AltarBoss boss) {
        Run run = RUNS.get(boss.kindId());
        if (run == null || run.state != State.FIGHT) return;
        List<ServerPlayer> ps = new ArrayList<>();
        List<double[]> ss = new ArrayList<>();
        for (UUID id : run.roster) {
            ServerPlayer p = player(level, id);
            if (p == null) continue;
            ps.add(p);
            ss.add(run.score(id));
        }
        int[] tier = tiers(ss);
        long now = System.currentTimeMillis();
        DungeonRecords rec = DungeonRecords.get(level.getServer());
        Component name = Component.translatable("entity.mmmo." + run.site.id);
        for (int i = 0; i < ps.size(); i++) {
            ServerPlayer p = ps.get(i);
            double[] s = ss.get(i);
            p.displayClientMessage(Component.translatable("mmmo.raid.win", name, Component.translatable("mmmo.raid.tier." + TIER[tier[i]]),
                    Math.round(s[DEALT]), Math.round(s[TAKEN]), Math.round(s[HEALED]), (int) s[REVIVES]), false);
            com.mmmo.party.Clans.onRaid(p);   // クランの経験値(2026-11-23)
            long readyAt = rec.readyAt(run.site.record(), p.getUUID());
            if (!rewardReady(now, readyAt)) {
                tellLocked(p, readyAt, now);
                continue;
            }
            reward(p, run.site, tier[i]);
            rec.setReadyAt(run.site.record(), p.getUUID(), now + LOCKOUT_MS);
        }
        end(level, run, true, null);
    }

    /** 報酬: 段のレア度のクラスの武器(その場所の固有効果つき。クラスなしなら無し)と金。 */
    public static void reward(ServerPlayer p, Site site, int tier) {
        long vel = Math.round(Baseline.mobVel(Baseline.data(), MobRole.BOSS, site.level) * REWARD_VEL[tier]);
        Money.add(p, vel);
        ItemStack w = rewardWeapon(p, site, tier);
        Component name = w.isEmpty() ? Component.literal("-") : w.getHoverName();
        if (!w.isEmpty() && !p.getInventory().add(w)) p.drop(w, false);
        p.displayClientMessage(Component.translatable("mmmo.raid.reward", vel, name), false);
        com.mmmo.playerclass.ClassScroll.rollRaidDrop(p);   // 転職の巻物 1%(依頼者の決定 2026-11-24)
        com.mmmo.title.Titles.add(p, com.mmmo.title.Titles.RAID, 1);   // 称号(2026-11-25)
        com.mmmo.skillboard.LordStones.raidReward(p, site.id);   // スキルボードの魂石(依頼者 2026-12-07)
        if (site == ICE_FORTRESS) com.mmmo.mount.Wyverns.raidWhistle(p);   // 飛竜のレイドで初めての報酬に、飛竜の角笛(依頼者の選択 2026-11-22)
    }

    public static ItemStack rewardWeapon(ServerPlayer p, Site site, int tier) {
        ClassDef c = ClassDefs.of(Progression.get(p).classId());
        if (c == ClassDef.NONE) return ItemStack.EMPTY;
        Item item = BuiltInRegistries.ITEM.get(c.weapon());
        if (item == Items.AIR) return ItemStack.EMPTY;
        ItemStack w = RaidGear.create(Baseline.data(), item, site.id, site.level, REWARD_RARITY[tier], p.getRandom());
        return w;
    }

    /** レイドを終える。負けた時はレイドのボスを消す。場に居る参加者を鐘の所へ戻す(勝った時は少し待つ)。 */
    private static void end(ServerLevel level, Run run, boolean won, @Nullable String message) {
        if (message != null) run.tell(level, Component.translatable(message));
        if (!won) {
            AltarBoss d = bossOf(run);
            if (d != null && d.raid()) d.discard();
        }
        RUNS.remove(run.site.id);
        List<UUID> ids = List.copyOf(run.roster);
        Site site = run.site;
        ServerLevel arena = run.arena;
        if (arena == null) return;
        ServerLevel home = home(level);
        if (won) {
            int leave = site.leaveTicks();
            run.tell(level, Component.translatable("mmmo.raid.leave", leave / 20));
            for (UUID id : ids) LEAVING.put(id, home.getGameTime() + leave);   // 戻すまでは場に居てよい(onArenaTick の STRAY)
            com.mmmo.core.Scheduler.later(home, leave, () -> sendBack(home, arena, site, ids));
        } else sendBack(home, arena, site, ids);
    }

    /** 勝った後、場から鐘の所へ戻すまで(tick)。 */
    public static final int LEAVE_TICKS = 200;

    private static void sendBack(ServerLevel home, ServerLevel arena, Site site, List<UUID> ids) {
        for (UUID id : ids) {
            ServerPlayer p = player(home, id);
            if (p != null && p.isAlive() && runOf(id) == null && p.level() == arena && site.inArena(p.getX(), p.getZ())) move(p, home, site.waitSpot(), p.getYRot());
        }
    }

    /** その人がレイドの参加者か。 */
    public static boolean inRaid(UUID id) {
        return !RUNS.isEmpty() && runOf(id) != null;
    }

    // ---- レイドの場に残った物

    /** 場に、今のレイドのボスでないボスが(保存から)戻ってきた: 消す(サーバーを止めた時の残り)。呼び出した物・分身は新しく出るので触らない。 */
    @SubscribeEvent
    public static void onJoin(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent event) {
        if (!event.loadedFromDisk() || !(event.getEntity() instanceof AltarBoss b) || !ModDimensions.isRaid(event.getLevel()) || b.summoned()) return;
        Run run = RUNS.get(b.kindId());
        if (run == null || run.bossId == null || !run.bossId.equals(b.getUUID())) event.setCanceled(true);
    }

    /** 場に居るのにレイドの参加者でない人(落ちて戻った・終わった後に残った): STRAY_TICKS の後、鐘の所へ戻す。入った時(ログイン)はすぐ。 */
    public static final int STRAY_TICKS = LEAVE_TICKS + 60;
    private static final Map<UUID, Integer> STRAY = new HashMap<>();
    /** 勝った後、鐘の所へ戻すまで場に居てよい人(→ 戻す時刻。本作の世界の時刻)。 */
    private static final Map<UUID, Long> LEAVING = new HashMap<>();

    private static List<RaidArenas.Arena> arenas() {
        List<RaidArenas.Arena> out = new ArrayList<>();
        for (Site s : SITES) out.add(s.arena);
        return out;
    }

    @SubscribeEvent
    public static void onArenaTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !ModDimensions.isRaid(level)) return;
        if (RUNS.isEmpty()) RaidArenas.tick(level, arenas());      // 建てていない場を少しずつ(レイドの間は止める)
        if (level.getGameTime() % 20 != 0) return;
        for (ServerPlayer p : List.copyOf(level.players())) {
            Long until = LEAVING.get(p.getUUID());
            if (until != null && until < home(level).getGameTime()) LEAVING.remove(p.getUUID());
            if (p.isCreative() || p.isSpectator() || runOf(p.getUUID()) != null || LEAVING.containsKey(p.getUUID())) {
                STRAY.remove(p.getUUID());
                continue;
            }
            if (STRAY.merge(p.getUUID(), 20, Integer::sum) >= STRAY_TICKS) sendHome(p);
        }
    }

    @SubscribeEvent
    public static void onLogin(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && ModDimensions.isRaid(p.level()) && !p.isCreative() && runOf(p.getUUID()) == null) sendHome(p);
    }

    /** 場から鐘の所へ戻す(居た場の鐘。どの場でもなければ一番近い場の鐘)。 */
    private static void sendHome(ServerPlayer p) {
        STRAY.remove(p.getUUID());
        Site best = SITES.get(0);
        for (Site s : SITES) if (Math.abs(p.getX() - s.center().x) < Math.abs(p.getX() - best.center().x)) best = s;
        move(p, home(p.serverLevel()), best.waitSpot(), p.getYRot());
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        reset();
    }

    /** テスト用: 覚えている事を消す。 */
    public static void reset() {
        RUNS.clear();
        STRAY.clear();
        RaidArenas.reset();
    }

    /** テスト用: 参加者を決めて戦いの状態にする(鐘と数える間を飛ばす)。 */
    public static void forceFight(ServerLevel level, Site site, List<ServerPlayer> players) {
        Run run = new Run(site, level.getGameTime());
        for (ServerPlayer p : players) {
            run.roster.add(p.getUUID());
            run.score(p.getUUID());
        }
        run.state = State.FIGHT;
        run.started = true;
        run.arena = level;
        RUNS.put(site.id, run);
    }

    /** テスト用: 場を建てて参加者を運び(テスト用の人は運ばない)、ボスを出してレイドのボスにする(鐘と数える間を飛ばす)。出せなければ null。 */
    @Nullable
    public static AltarBoss startInArenaForTest(ServerLevel level, Site site, List<ServerPlayer> players) {
        ServerLevel arena = arenaLevel(level.getServer());
        if (arena == null) arena = level;      // テストのサーバーには本作の次元が無い: 今の次元に建てる
        RaidArenas.ensure(arena, site.arena);
        forceFight(level, site, players);
        Run run = RUNS.get(site.id);
        run.arena = arena;
        run.started = false;
        enter(run, players);
        AltarBoss b = spawnBoss(run);
        if (b != null) {
            b.startRaid(Math.max(1, players.size()));
            run.started = true;
        }
        return b;
    }

    /** テスト用: レイドを終える(負け)。 */
    public static void failForTest(ServerLevel level, Site site) {
        Run run = RUNS.get(site.id);
        if (run != null) end(level, run, false, null);
    }

    /** テスト用: 戦いの状態のレイドのボスを決める。 */
    public static void setBossForTest(Site site, AltarBoss boss) {
        Run run = RUNS.get(site.id);
        if (run != null) run.bossId = boss.getUUID();
    }

    /** テスト用: 敵視を見直す(tickFight の中と同じ)。 */
    public static void tickThreatForTest(ServerLevel level, Site site, AltarBoss boss) {
        Run run = RUNS.get(site.id);
        if (run != null) tickThreat(level, run, boss);
    }
}
