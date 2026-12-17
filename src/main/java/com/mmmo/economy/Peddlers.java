package com.mmmo.economy;

import com.mmmo.Mmmo;
import com.mmmo.core.data.RpgJsonLoader;
import com.mmmo.world.ModDimensions;
import com.mmmo.world.WorldShape;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * 露天商(依頼者の決定 2026-11-14)。地域ごとに 1 人。ゲーム内 PERIOD_DAYS 日ごとに、場所(定義の候補から 1 つ)と品(候補から count 個)が変わる。
 * 居場所は知らせない。品は全て一点もの(誰かが買えば全員の店から消える。売れた物は PeddlerRecords に保存)。場所と品は地域と期間で決まる(乱数の種)。
 * 店は Shops のその場で組む店(shop.mmmo.peddler_&lt;地域&gt;)。売れた品は値段の無い品(空気)に置き換え、番号をずらさない。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Peddlers {

    public static final RpgJsonLoader<PeddlerDef> LOADER = new RpgJsonLoader<>("peddlers", PeddlerDef.CODEC, Map.of());

    public static final int PERIOD_DAYS = 3, KEEP_EVERY = 100;
    private static final ShopDef.Entry SOLD = new ShopDef.Entry(ResourceLocation.withDefaultNamespace("air"), 1, "", "");

    private Peddlers() {}

    public static long period(ServerLevel level) {
        return level.getServer().overworld().getDayTime() / (24000L * PERIOD_DAYS);
    }

    private static RandomSource rand(String region, long period) {
        return RandomSource.create(region.hashCode() * 1_000_003L + period * 7919L);
    }

    /** 今の期間の場所。 */
    public static PeddlerDef.Spot spot(String region, long period) {
        PeddlerDef d = LOADER.get(Mmmo.id(region));
        if (d == null || d.spots().isEmpty()) return null;
        return d.spots().get(rand(region, period).nextInt(d.spots().size()));
    }

    /** 今の期間の品(重みで、重ならないように選ぶ)。 */
    public static List<ShopDef.Entry> stock(String region, long period) {
        PeddlerDef d = LOADER.get(Mmmo.id(region));
        List<ShopDef.Entry> out = new ArrayList<>();
        if (d == null) return out;
        RandomSource r = rand(region, period);
        r.nextInt(Math.max(1, d.spots().size()));   // 場所で 1 回使った後から
        List<PeddlerDef.Item> pool = new ArrayList<>(d.items());
        for (int k = 0; k < d.count() && !pool.isEmpty(); k++) {
            int sum = 0;
            for (PeddlerDef.Item it : pool) sum += it.weight();
            int x = r.nextInt(sum);
            for (int i = 0; i < pool.size(); i++) {
                if ((x -= pool.get(i).weight()) < 0) {
                    out.add(pool.remove(i).goods());
                    break;
                }
            }
        }
        return out;
    }

    public static ResourceLocation shopId(String region) {
        return Mmmo.id("peddler_" + region);
    }

    /** 今の店(売れた品は値段の無い品に)を Shops に置く。 */
    private static void refresh(ServerLevel level, String region) {
        long now = period(level);
        Set<Integer> sold = PeddlerRecords.get(level.getServer()).sold(region, now);
        List<ShopDef.Entry> items = new ArrayList<>(stock(region, now));
        for (int i = 0; i < items.size(); i++) if (sold.contains(i)) items.set(i, SOLD);
        Shops.putDynamic(shopId(region), new ShopDef(items, false, false, false));
    }

    /** 店を開く(露天商と話した時)。 */
    public static boolean open(ServerPlayer p, String region) {
        if (LOADER.get(Mmmo.id(region)) == null) return false;
        refresh(p.serverLevel(), region);
        return Shops.open(p, "peddler_" + region);
    }

    /** 買えた(Shops.buy から)。露天商の店なら売れた印を付ける。 */
    static void onBought(ServerPlayer p, ResourceLocation shop, int index) {
        String path = shop.getPath();
        if (!path.startsWith("peddler_")) return;
        String region = path.substring("peddler_".length());
        ServerLevel level = p.serverLevel();
        PeddlerRecords.get(level.getServer()).markSold(region, period(level), index);
        refresh(level, region);
    }

    // ---- 置き直す

    @SubscribeEvent
    public static void onTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !ModDimensions.isWorld(level) || level.getGameTime() % KEEP_EVERY != 0) return;
        keep(level);
    }

    /** 今の場所に 1 人ずつ居るようにし、前の場所の露天商は消す。 */
    public static void keep(ServerLevel level) {
        long now = period(level);
        for (ResourceLocation id : LOADER.all().keySet()) {
            String region = id.getPath();
            PeddlerDef.Spot s = spot(region, now);
            for (PeddlerEntity e : level.getEntities(com.mmmo.core.registry.ModEntityTypes.PEDDLER.get(), e -> e.region().equals(region))) {
                if (s == null || Math.hypot(e.getX() - (s.x() + 0.5), e.getZ() - (s.z() + 0.5)) > 4) e.discard();
            }
            if (s == null || !level.hasChunkAt(new BlockPos(s.x(), 64, s.z()))) continue;
            List<PeddlerEntity> here = level.getEntitiesOfClass(PeddlerEntity.class, new AABB(new BlockPos(s.x(), 64, s.z())).inflate(6, 200, 6), e -> e.region().equals(region));
            for (int i = 1; i < here.size(); i++) here.get(i).discard();
            if (!here.isEmpty()) continue;
            int y = WorldShape.standY(s.x(), s.z());
            if (y < 0) continue;
            PeddlerEntity e = PeddlerEntity.create(level, region);
            e.moveTo(s.x() + 0.5, y, s.z() + 0.5, level.random.nextFloat() * 360F, 0F);
            level.addFreshEntity(e);
        }
    }
}
