package com.mmmo.guild;

import com.mmmo.Mmmo;
import com.mmmo.mob.MmmoMob;
import com.mmmo.world.TravelPoints;
import com.mmmo.world.WorldShape;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * 護衛の依頼(依頼者の決定 2026-11-14)。受けるとその場に依頼人(EscortEntity)が現れてついて来る。行き先の転移地点の近く(ARRIVE)まで連れて行けば達成で、
 * 掲示板で報告する。道中では AMBUSH ごとに、出発地と行き先から SAFE より離れた所で、依頼人を狙う敵(依頼の mob)が群れで出る。
 * 依頼人が倒れる・受けた人が抜ける・依頼人が消える(区画の読み込みが外れた)と失敗で、依頼は外れる。護衛は 1 人ずつ。数値は私の判断の初期値。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Escorts {

    /** 報酬の経験値 = 雑魚 1 体の経験値 × EXP。 */
    public static final double EXP = 2.0;
    /**
     * 報酬のヴェル = 雑魚 1 体のヴェル × 道のり(掲示板の町の広場から行き先の広場まで、ブロック)÷ 100 × KILLS_PER_100(依頼者の指示 2026-11-21:
     * 道のりに合わせる)。短い道でも MIN_KILLS 体分。起点が分からない掲示板は MIN_KILLS。数値は私の判断の初期値。
     */
    public static final double KILLS_PER_100 = 10, MIN_KILLS = 8;
    /** お礼の品(依頼者の指示 2026-11-21: 品物も渡す。依頼のレベルの回復薬と魔力薬)。数は私の判断の初期値。 */
    public static final int HEAL_TONICS = 3, MANA_TONICS = 2;
    public static final double ARRIVE = 12, SAFE = 60;
    public static final int CHECK = 10, AMBUSH = 600, AMBUSH_MIN = 2, AMBUSH_MAX = 4, AMBUSH_NEAR = 12, AMBUSH_FAR = 16;
    /** 依頼人の体力 = HP_BASE + HP_STEP × 依頼のレベル。 */
    public static final int HP_BASE = 30, HP_STEP = 6;
    public static final List<String> SKINS = List.of("hugo", "tobin", "pell", "timo", "berta", "hanna", "bran");

    /** 動いている護衛(受けた人ごと)。 */
    public record State(UUID entity, String key, TravelPoints.Point dest, double startX, double startZ, String mob, int level, long nextAmbush) {
        State ambushed(long next) {
            return new State(entity, key, dest, startX, startZ, mob, level, next);
        }
    }

    private static final Map<UUID, State> ACTIVE = new HashMap<>();

    private Escorts() {}

    /** 報酬のヴェルが雑魚何体分か(上の式)。 */
    public static double rewardKills(String board, net.minecraft.resources.ResourceLocation dest) {
        GuildBoardDef def = board == null ? null : Guild.LOADER.get(Mmmo.id(board));
        TravelPoints.Point from = def == null || def.home().isEmpty() ? null : TravelPoints.plaza(def.home());
        TravelPoints.Point to = TravelPoints.plaza(dest.getPath());
        if (from == null || to == null) return MIN_KILLS;
        return Math.max(MIN_KILLS, Math.hypot(from.x() - to.x(), from.z() - to.z()) / 100.0 * KILLS_PER_100);
    }

    /** お礼の品を渡す(持ち物に入らなければ足元に落とす)。 */
    public static void giveItems(ServerPlayer p, int level) {
        for (var it : java.util.List.of(com.mmmo.economy.ShopDef.goods(Mmmo.id("heal_tonic"), level, "", ""), com.mmmo.economy.ShopDef.goods(Mmmo.id("mana_tonic"), level, "", ""))) {
            net.minecraft.world.item.ItemStack s = it.copyWithCount(it.is(com.mmmo.core.registry.ModItems.HEAL_TONIC.get()) ? HEAL_TONICS : MANA_TONICS);
            if (!p.getInventory().add(s)) p.drop(s, false);
        }
        p.sendSystemMessage(Component.translatable("mmmo.guild.escort_items", HEAL_TONICS, MANA_TONICS));
    }

    public static double health(int level) {
        return HP_BASE + HP_STEP * level;
    }

    @Nullable
    public static State of(ServerPlayer p) {
        return ACTIVE.get(p.getUUID());
    }

    /** 始める(依頼人を出す)。出せなければ false。 */
    static boolean begin(ServerPlayer p, GuildData.Taken t) {
        if (ACTIVE.containsKey(p.getUUID())) {
            p.displayClientMessage(Component.translatable("mmmo.guild.escort_one"), true);
            return false;
        }
        TravelPoints.Point dest = TravelPoints.plaza(t.target().getPath());
        if (dest == null) return false;
        ServerLevel level = p.serverLevel();
        EscortEntity e = EscortEntity.create(level, p, SKINS.get(p.getRandom().nextInt(SKINS.size())), t.level());
        e.moveTo(p.getX() + 1, p.getY(), p.getZ() + 1, p.getYRot() + 180F, 0F);
        if (!level.addFreshEntity(e)) return false;
        ACTIVE.put(p.getUUID(), new State(e.getUUID(), t.key(), dest, p.getX(), p.getZ(), t.mob(), t.level(), level.getGameTime() + AMBUSH));
        p.sendSystemMessage(Component.translatable("mmmo.guild.escort_begin", Component.translatable("site.mmmo." + dest.id())));
        return true;
    }

    /** やめた・失敗した時: 依頼人を消す。 */
    static void drop(ServerPlayer p) {
        State s = ACTIVE.remove(p.getUUID());
        if (s != null && p.serverLevel().getEntity(s.entity()) instanceof EscortEntity e) e.discard();
    }

    static void talk(ServerPlayer p, EscortEntity e) {
        for (Map.Entry<UUID, State> en : ACTIVE.entrySet()) {
            if (!en.getValue().entity().equals(e.getUUID())) continue;
            State s = en.getValue();
            double d = Math.hypot(e.getX() - s.dest().x(), e.getZ() - s.dest().z());
            p.displayClientMessage(Component.translatable("mmmo.guild.escort_talk", Component.translatable("site.mmmo." + s.dest().id()), (int) d), true);
            return;
        }
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % CHECK != 0 || ACTIVE.isEmpty()) return;
        tick(server);
    }

    public static final int GOING = 0, ARRIVED = 1, FAILED = 2;

    /** 全員の護衛を進める。 */
    public static void tick(MinecraftServer server) {
        for (UUID u : new java.util.ArrayList<>(ACTIVE.keySet())) {
            ServerPlayer p = server.getPlayerList().getPlayer(u);
            if (p == null) ACTIVE.remove(u);
            else step(p);
        }
    }

    /** 1 人の護衛を進める(着いた・倒れた・待ち伏せ)。テストからも呼ぶ。 */
    public static int step(ServerPlayer p) {
        State s = ACTIVE.get(p.getUUID());
        if (s == null) return FAILED;
        ServerLevel level = p.serverLevel();
        if (!(level.getEntity(s.entity()) instanceof EscortEntity e) || !e.isAlive()) {
            ACTIVE.remove(p.getUUID());
            Guild.fail(p, s.key());
            p.sendSystemMessage(Component.translatable("mmmo.guild.escort_fail"));
            return FAILED;
        }
        if (Math.hypot(e.getX() - s.dest().x(), e.getZ() - s.dest().z()) <= ARRIVE) {
            ACTIVE.remove(p.getUUID());
            Guild.setProgress(p, s.key(), 1);
            e.discard();
            p.sendSystemMessage(Component.translatable("mmmo.guild.escort_done", Component.translatable("site.mmmo." + s.dest().id())));
            return ARRIVED;
        }
        long now = level.getGameTime();
        boolean away = Math.hypot(e.getX() - s.startX(), e.getZ() - s.startZ()) > SAFE && Math.hypot(e.getX() - s.dest().x(), e.getZ() - s.dest().z()) > SAFE;
        if (now >= s.nextAmbush() && away) {
            ambush(p, e, s);
            ACTIVE.put(p.getUUID(), s.ambushed(now + AMBUSH / 2 + level.random.nextInt(AMBUSH)));
        }
        return GOING;
    }

    /** 依頼人の周りに、依頼人を狙う敵を出す。 */
    static int ambush(ServerPlayer p, EscortEntity e, State s) {
        ServerLevel level = p.serverLevel();
        RandomSource rand = level.random;
        ResourceLocation id = ResourceLocation.tryParse(s.mob());
        if (id == null || !BuiltInRegistries.ENTITY_TYPE.containsKey(id)) return 0;
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(id);
        int n = AMBUSH_MIN + rand.nextInt(AMBUSH_MAX - AMBUSH_MIN + 1), made = 0;
        double a = rand.nextDouble() * Math.PI * 2;
        for (int i = 0; i < n; i++) {
            double d = AMBUSH_NEAR + rand.nextDouble() * (AMBUSH_FAR - AMBUSH_NEAR), aa = a + (rand.nextDouble() - 0.5) * 0.8;
            int x = (int) Math.floor(e.getX() + Math.cos(aa) * d), z = (int) Math.floor(e.getZ() + Math.sin(aa) * d);
            if (!level.hasChunkAt(new BlockPos(x, 64, z))) continue;
            int y = WorldShape.standY(x, z);
            if (y < 0) y = (int) e.getY();
            if (!(type.create(level) instanceof MmmoMob mob)) continue;
            mob.moveTo(x + 0.5, y, z + 0.5, rand.nextFloat() * 360F, 0F);
            mob.finalizeSpawn(level, level.getCurrentDifficultyAt(new BlockPos(x, y, z)), MobSpawnType.EVENT, null);
            mob.setMobLevel(s.level());
            mob.setTarget(e);
            if (level.addFreshEntity(mob)) made++;
        }
        if (made > 0) p.displayClientMessage(Component.translatable("mmmo.guild.escort_ambush"), true);
        return made;
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        State s = ACTIVE.get(p.getUUID());
        if (s == null) return;
        drop(p);
        Guild.fail(p, s.key());
    }

    /** テスト用: 行き先の場所を近くへ置き換える(名前はそのまま)。 */
    public static void moveDestForTest(ServerPlayer p, int x, int y, int z) {
        State s = ACTIVE.get(p.getUUID());
        if (s != null) ACTIVE.put(p.getUUID(), new State(s.entity(), s.key(), new TravelPoints.Point(s.dest().id(), x, y, z), s.startX(), s.startZ(), s.mob(), s.level(), s.nextAmbush()));
    }

    /** テスト用: 依頼人を出したまま、待ち伏せを今すぐ起こす。 */
    public static int ambushNow(ServerPlayer p) {
        State s = ACTIVE.get(p.getUUID());
        if (s == null || !(p.serverLevel().getEntity(s.entity()) instanceof EscortEntity e)) return 0;
        return ambush(p, e, s);
    }
}
