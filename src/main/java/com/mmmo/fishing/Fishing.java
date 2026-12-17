package com.mmmo.fishing;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.BaselineData;
import com.mmmo.core.balance.MobRole;
import com.mmmo.core.data.RpgJsonLoader;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.economy.Money;
import com.mmmo.economy.ShopDef;
import com.mmmo.world.BestiaryPayload;
import com.mmmo.world.Continent;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemFishedEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 釣り(依頼者の決定 2026-11-17: Tide 2 と Stardew Fishing を任意の MOD として入れ、データだけで繋ぐ。相手のクラスは読まない)。
 * <ul>
 *   <li>魚の出方は data/mmmo/fishing/(Tide のデータ)。地域の魚・主・木箱は rpg/fishing/&lt;地域&gt;.json(tools/gen_fishing.py)</li>
 *   <li>釣ると釣りの経験(FishLog)。レベルごとに運(Attributes.LUCK)が上がり、運で珍しい魚と主が釣れるようになる</li>
 *   <li>竿は Hands-On Fishing の竿(2026-12-13。釣具は地域の漁師の店: fishing/Tackle)。釣った物は HandsOn.landed から</li>
 *   <li>地域の魚を主まで全部釣ると記念品 fish_&lt;地域&gt;</li>
 *   <li>釣りの木箱(FishingCrateItem): 地域の素材・お金・強化石、まれに珍しい品</li>
 * </ul>
 * 数は私の判断の初期値。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Fishing {

    public static final RpgJsonLoader<FishRegionDef> LOADER = new RpgJsonLoader<>("fishing", FishRegionDef.CODEC, Map.of());

    /** 釣りの MOD(Tide)の名前。 */
    public static final String TIDE = "tide";

    /** 釣りのレベル 1 ごとの運。 */
    public static final double LUCK_PER_LEVEL = 0.1;
    private static final ResourceLocation LUCK_ID = Mmmo.id("fishing_luck");

    /** 1 匹の経験 = 種類の値 × (1 + 地域の段)。木箱は CRATE_EXP。 */
    public static final int COMMON_EXP = 8, RARE_EXP = 20, LORD_EXP = 80, CRATE_EXP = 6;

    /** 木箱: 珍しい品の確率・お金(精鋭の落とすお金 × CRATE_VEL)・強化石の確率・素材の数。 */
    public static final double CRATE_RARE = 0.05, CRATE_VEL = 2.0, CRATE_STONE = 0.3;
    public static final int CRATE_MATERIALS_MIN = 1, CRATE_MATERIALS_MAX = 3;

    private Fishing() {}

    public static FishLog get(ServerPlayer p) {
        return p.getData(ModAttachments.FISHING);
    }

    public static void set(ServerPlayer p, FishLog log) {
        p.setData(ModAttachments.FISHING, log);
    }

    /** 地域(Continent.Region の小文字)の釣り。無ければ null。 */
    public static FishRegionDef region(String id) {
        return LOADER.get(Mmmo.id(id));
    }

    /** 魚の地域の名前(riefe など)。地域の魚でなければ null。 */
    public static String regionOf(String fish) {
        for (Continent.Region r : Continent.Region.values()) {
            FishRegionDef d = region(key(r));
            if (d != null && d.all().contains(fish)) return key(r);
        }
        return null;
    }

    public static String key(Continent.Region r) {
        return r.name().toLowerCase(java.util.Locale.ROOT);
    }

    // ---- 釣った

    @SubscribeEvent
    public static void onFished(ItemFishedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        for (ItemStack s : event.getDrops()) onCatch(p, s);
    }

    /** 1 つ釣り上げた(魚なら記録と経験、木箱なら経験だけ)。得た経験を返す。 */
    public static int onCatch(ServerPlayer p, ItemStack s) {
        if (s.isEmpty()) return 0;
        String id = BuiltInRegistries.ITEM.getKey(s.getItem()).toString();
        if (s.is(com.mmmo.core.registry.ModItems.FISHING_CRATE.get())) {
            FishRegionDef cd = crateRegion(s) == null ? null : region(crateRegion(s));
            if (cd != null) com.mmmo.playerclass.LifeExp.grant(p, cd.level(), com.mmmo.playerclass.LifeExp.FISH * CRATE_EXP / COMMON_EXP);   // 戦闘以外の経験値(2026-11-23)
            return addExp(p, CRATE_EXP * (1 + tierOf(crateRegion(s))));
        }
        String region = regionOf(id);
        if (region == null) return 0;
        FishRegionDef def = region(region);
        FishLog before = get(p);
        boolean lord = def.lord().equals(id), fresh = !before.has(id);
        int len = lengthMm(s);
        set(p, before.caught(id, len));
        com.mmmo.trophy.Trophies.onFish(p);   // 釣った数の節目(2026-11-23)
        Component name = s.getHoverName();
        Component place = Component.translatable("region.mmmo." + def.biome().replace("mmmo:", ""));
        if (lord) {
            p.server.getPlayerList().broadcastSystemMessage(Component.translatable("mmmo.fishing.lord", place, name).withStyle(ChatFormatting.GOLD), false);
            p.level().playSound(null, p.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.8F, 1.2F);
        }
        if (fresh) {
            int got = 0;
            for (String f : def.all()) if (get(p).has(f)) got++;
            p.sendSystemMessage(Component.translatable("mmmo.fishing.new_fish", name, place, got, def.all().size()).withStyle(ChatFormatting.AQUA));
            if (got == def.all().size()) com.mmmo.trophy.Trophies.award(p, "fish_" + region);
        } else if (len > 0 && len > before.best().getOrDefault(id, 0)) {
            p.displayClientMessage(Component.translatable("mmmo.fishing.record", name, String.format(java.util.Locale.ROOT, "%.1f", len / 10.0)), true);
        }
        int base = lord ? LORD_EXP : def.rare().contains(id) ? RARE_EXP : COMMON_EXP;
        com.mmmo.playerclass.LifeExp.grant(p, def.level(), com.mmmo.playerclass.LifeExp.FISH * base / COMMON_EXP);   // 戦闘以外の経験値。珍しい魚と主は釣りの経験と同じ倍(2026-11-23)
        return addExp(p, base * (1 + def.tier()));
    }

    /** 経験を足す(レベルが上がったら知らせて運を付け直す)。足した経験を返す。 */
    public static int addExp(ServerPlayer p, int amount) {
        FishLog before = get(p);
        FishLog after = before.gain(amount);
        set(p, after);
        if (after.level() > before.level()) {
            p.sendSystemMessage(Component.translatable("mmmo.fishing.level_up", after.level(), luckText(after.level())).withStyle(ChatFormatting.GREEN));
            applyLuck(p);
        }
        return amount;
    }

    private static String luckText(int level) {
        return String.format(java.util.Locale.ROOT, "%.1f", level * LUCK_PER_LEVEL);
    }

    /** Tide の魚の長さ(tide:fish_length、cm)を mm で。無ければ 0。Tide のクラスは読まない。 */
    static int lengthMm(ItemStack s) {
        DataComponentType<?> type = BuiltInRegistries.DATA_COMPONENT_TYPE.get(ResourceLocation.fromNamespaceAndPath(TIDE, "fish_length"));
        if (type == null) return 0;
        Object v = s.get(type);
        return v instanceof Number n ? (int) Math.round(n.doubleValue() * 10) : 0;
    }

    // ---- 運

    /** 釣りのレベルの運を付け直す(ログイン・復活・レベルが上がった時)。 */
    public static void applyLuck(ServerPlayer p) {
        AttributeInstance inst = p.getAttribute(Attributes.LUCK);
        if (inst == null) return;
        double want = get(p).level() * LUCK_PER_LEVEL;
        AttributeModifier old = inst.getModifier(LUCK_ID);
        if (old != null && old.amount() == want) return;
        inst.addOrUpdateTransientModifier(new AttributeModifier(LUCK_ID, want, AttributeModifier.Operation.ADD_VALUE));
    }

    /** 本作の浮きの運(手に持った Hands-On の竿の浮きの枠。1 秒ごとに付け直す。2026-12-13)。 */
    private static final ResourceLocation FLOAT_LUCK_ID = Mmmo.id("float_luck");
    public static final int FLOAT_LUCK_INTERVAL = 20;

    public static void applyFloatLuck(ServerPlayer p) {
        AttributeInstance inst = p.getAttribute(Attributes.LUCK);
        if (inst == null) return;
        Tackle.Charm c = Tackle.charmOn(p.getMainHandItem());
        if (c == null) c = Tackle.charmOn(p.getOffhandItem());
        double want = c == null ? 0 : c.luck();
        AttributeModifier old = inst.getModifier(FLOAT_LUCK_ID);
        if (want <= 0) {
            if (old != null) inst.removeModifier(FLOAT_LUCK_ID);
            return;
        }
        if (old != null && old.amount() == want) return;
        inst.addOrUpdateTransientModifier(new AttributeModifier(FLOAT_LUCK_ID, want, AttributeModifier.Operation.ADD_VALUE));
    }

    @SubscribeEvent
    public static void onPlayerTick(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer p && p.tickCount % FLOAT_LUCK_INTERVAL == 0) applyFloatLuck(p);
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) applyLuck(p);
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) applyLuck(p);
    }

    // ---- 木箱

    /** 木箱の地域(custom_data の region。無ければ riefe)。 */
    public static String crateRegion(ItemStack s) {
        CustomData data = s.get(DataComponents.CUSTOM_DATA);
        String r = data == null ? "" : data.copyTag().getString("region");
        return region(r) == null ? "riefe" : r;
    }

    /** 地域の木箱。 */
    public static ItemStack crate(String region) {
        ItemStack s = new ItemStack(com.mmmo.core.registry.ModItems.FISHING_CRATE.get());
        CompoundTag tag = new CompoundTag();
        tag.putString("region", region);
        s.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return s;
    }

    /** 木箱のヴェルの上乗せ(本作の浮きで釣った木箱。custom_data の vel_bonus。2026-12-13)。 */
    public static void setCrateBonus(ItemStack s, double bonus) {
        CustomData.update(DataComponents.CUSTOM_DATA, s, tag -> tag.putDouble("vel_bonus", bonus));
    }

    public static double crateBonus(ItemStack s) {
        CustomData data = s.get(DataComponents.CUSTOM_DATA);
        return data == null ? 0 : data.copyTag().getDouble("vel_bonus");
    }

    private static int tierOf(String region) {
        FishRegionDef d = region(region);
        return d == null ? 0 : d.tier();
    }

    /** 釣り上げた魚が、その地域の主か。 */
    public static boolean isLord(@org.jetbrains.annotations.Nullable String region, ItemStack fish) {
        FishRegionDef def = region == null ? null : region(region);
        return def != null && BuiltInRegistries.ITEM.getKey(fish.getItem()).toString().equals(def.lord());
    }

    /** 場所の地域の名前(釣りの定義がある地域だけ。無ければ null)。 */
    @org.jetbrains.annotations.Nullable
    public static String regionAt(double x, double z) {
        String k = key(Continent.regionAt(x, z));
        return region(k) == null ? null : k;
    }

    /** 木箱の中身(お金は vel へ)。rare = 珍しい品が出たか。 */
    public record CrateLoot(List<ItemStack> items, long vel, boolean rare) {}

    public static CrateLoot roll(String region, RandomSource rnd) {
        FishRegionDef def = region(region);
        int level = def == null ? 1 : def.level();
        BaselineData d = Baseline.data();
        List<ItemStack> items = new ArrayList<>();
        boolean rare = rnd.nextDouble() < CRATE_RARE;
        if (rare) {
            items.add(ShopDef.goods(ShopDef.Entry.PACK, level, "", ""));   // ジェムは無くした(依頼者の指示 2026-11-28)。まれな品はカードパックだけ
        }
        if (def != null && !def.materials().isEmpty()) {
            int n = CRATE_MATERIALS_MIN + rnd.nextInt(CRATE_MATERIALS_MAX - CRATE_MATERIALS_MIN + 1);
            for (int k = 0; k < n; k++) {
                Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(def.materials().get(rnd.nextInt(def.materials().size()))));
                if (item != Items.AIR) items.add(new ItemStack(item));
            }
        }
        if (rnd.nextDouble() < CRATE_STONE) items.add(ShopDef.goods(ShopDef.Entry.STONE, level, "", ""));
        long vel = Math.max(1L, Math.round(Baseline.mobVel(d, MobRole.ELITE, level) * CRATE_VEL * (0.5 + rnd.nextDouble())));
        return new CrateLoot(items, vel, rare);
    }

    /** 木箱を開ける(1 つ使う)。 */
    public static void open(ServerPlayer p, ItemStack stack) {
        CrateLoot loot = roll(crateRegion(stack), p.getRandom());
        double bonus = crateBonus(stack);
        if (bonus > 0) loot = new CrateLoot(loot.items(), Math.round(loot.vel() * (1 + bonus)), loot.rare());
        stack.consume(1, p);
        for (ItemStack s : loot.items()) if (!p.getInventory().add(s)) p.drop(s, false);
        Money.add(p, loot.vel());
        Money.sync(p);
        p.displayClientMessage(Component.translatable("mmmo.fishing.crate_vel", loot.vel()), true);
        if (loot.rare()) {
            p.sendSystemMessage(Component.translatable("mmmo.fishing.crate_rare").withStyle(ChatFormatting.GOLD));
            p.level().playSound(null, p.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6F, 1.4F);
        } else {
            p.level().playSound(null, p.blockPosition(), SoundEvents.BARREL_OPEN, SoundSource.PLAYERS, 0.8F, 1.0F);
        }
    }

    // ---- 記録の画面(魔物の図録の画面を使う。頁 = Bestiary.FISH)

    public static List<BestiaryPayload.Entry> logEntries(ServerPlayer p) {
        FishLog log = get(p);
        List<BestiaryPayload.Entry> out = new ArrayList<>();
        int all = 0, got = 0;
        for (Continent.Region r : Continent.Region.values()) {
            FishRegionDef d = region(key(r));
            if (d == null) continue;
            for (String f : d.all()) {
                all++;
                if (log.has(f)) got++;
            }
        }
        List<Component> head = new ArrayList<>();
        head.add(Component.translatable("mmmo.fishing.log.level", log.level(), log.toNext(), luckText(log.level())));
        head.add(Component.translatable("mmmo.fishing.log.count", got, all));
        head.add(Component.translatable("mmmo.fishing.log.rods"));
        if (!net.neoforged.fml.ModList.get().isLoaded(TIDE)) head.add(Component.translatable("mmmo.fishing.log.no_mod").withStyle(ChatFormatting.RED));
        out.add(new BestiaryPayload.Entry(com.mmmo.world.Bestiary.FISH, Component.translatable("mmmo.fishing.log.title"), head));
        for (Continent.Region r : Continent.Region.values()) {
            FishRegionDef d = region(key(r));
            if (d == null) continue;
            List<Component> lines = new ArrayList<>();
            int n = 0;
            for (String f : d.all()) if (log.has(f)) n++;
            lines.add(Component.translatable("mmmo.fishing.log.count", n, d.all().size()));
            lines.add(log.has(d.lord()) ? Component.translatable("mmmo.fishing.log.lord", fishName(d.lord())).withStyle(ChatFormatting.GOLD)
                    : Component.translatable("mmmo.fishing.log.lord_unknown", Component.translatable("mmmo.fishing.when." + key(r))));
            for (String f : d.fish()) {
                if (!log.has(f)) {
                    lines.add(Component.translatable("mmmo.fishing.log.fish_unknown"));
                    continue;
                }
                Component tag = d.rare().contains(f) ? Component.translatable("mmmo.fishing.log.rare") : Component.empty();
                Integer best = log.best().get(f);
                Component line = Component.translatable("mmmo.fishing.log.fish", fishName(f), tag);
                if (best != null) line = line.copy().append(Component.translatable("mmmo.fishing.log.best", String.format(java.util.Locale.ROOT, "%.1f", best / 10.0)));
                lines.add(line);
            }
            out.add(new BestiaryPayload.Entry(com.mmmo.world.Bestiary.FISH, Component.translatable("region.mmmo." + r.id), lines));
        }
        return out;
    }

    private static Component fishName(String id) {
        Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
        return item == Items.AIR ? Component.literal(id) : item.getDescription();
    }

    /** 釣りの記録を開く。 */
    public static boolean openLog(ServerPlayer p) {
        if (p.connection == null) return false;
        PacketDistributor.sendToPlayer(p, new BestiaryPayload(Component.translatable("mmmo.fishing.log.title"), logEntries(p)));
        return true;
    }
}
