package com.mmmo.world;

import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.GearRarity;
import com.mmmo.core.registry.ModDataComponents;
import com.mmmo.core.registry.ModItems;
import com.mmmo.loot.GearGen;
import com.mmmo.playerclass.ClassDef;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.Progression;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import org.jetbrains.annotations.Nullable;

/**
 * ダンジョンの入口の交換屋を、バニラの村人の取引画面で開く(依頼者の指示 2026-11-23)。払うのはそのダンジョンの主の証。
 * 品: 5 種の武器(自分のクラスの物が先頭)・防具 4 部位・装飾品 3 種・カードパック・強化石・レアの装飾品 3 種(レベル − 8)・ジェム 5 属性。
 * 鍵は外した(依頼者の指示 2026-11-24「ダンジョンの交換の鍵消して」)。
 * 装備は 1 つ換えるごとに引き直す(画面に出ている値の物が手に入る)。
 */
public final class DungeonTrade implements Merchant {
    /** 装飾品 1 つの証の数(依頼者の指示 2026-11-24: 35。前は 10)。他は DungeonKeys.Offer。 */
    public static final int ACCESSORY_COST = 35;
    /**
     * 装備のレベル = ダンジョンの報酬のレベル + GEAR_LEVEL_UP(依頼者の指示 2026-11-27「ダンジョンで買える装備少し弱くして」: 前は + 2。私の判断で + 0。
     * 続けて「もう少し弱く」で − 3。1 より下にはしない)。
     * ジェムの段はそのまま(報酬のレベル + OTHER_LEVEL_UP から)。
     */
    public static final int GEAR_LEVEL_UP = -3, OTHER_LEVEL_UP = 2;
    /** レアの装飾品 1 つ・ジェム 1 つの証の数(私の判断 2026-11-23)。レアの装飾品はダンジョンの報酬のレベル − RARE_ACCESSORY_DOWN。 */
    public static final int RARE_ACCESSORY_COST = 4, RARE_ACCESSORY_DOWN = 8;
    /**
     * 交換屋の武器と防具の見た目(依頼者の指示 2026-11-26「作成した装備はダンジョンの交換武器の見た目に当てて」。形は tools/gen_sample_gear.py)。
     * どのダンジョンにどれを当てるかは私の判断(主題で)。風穴と根の洞の 2 組は後から足した(依頼者の指示 2026-11-26 13:17「作って」)。
     */
    public static final java.util.Map<String, String> LOOKS = java.util.Map.ofEntries(
            java.util.Map.entry("goblin_fort", "sample_dealer"), java.util.Map.entry("overgrown_temple", "sample_saint"),
            java.util.Map.entry("bandit_fort", "sample_masque"), java.util.Map.entry("wish_shrine", "sample_ember"),
            java.util.Map.entry("bergholm_mine", "sample_amethyst"), java.util.Map.entry("ice_fortress", "sample_dice"),
            java.util.Map.entry("puppet_manor", "sample_jester"), java.util.Map.entry("dead_city", "sample_monarch"),
            java.util.Map.entry("gale_cave", "sample_gale"), java.util.Map.entry("root_hollow", "sample_root"),
            java.util.Map.entry("colossus", "sample_verdigris"), java.util.Map.entry("frozen_falls", "sample_koi"),
            java.util.Map.entry("beast_bones", "sample_bones"), java.util.Map.entry("elder_hollow", "sample_elder"),
            java.util.Map.entry("sky_isles", "sample_warden"));
    /** 1 つの品を換えられる回数(実質の上限なし)。 */
    static final int MAX_USES = 9999;

    private final ServerPlayer player;
    private final DungeonSite site;
    private final MerchantOffers offers = new MerchantOffers();
    private final List<Supplier<ItemStack>> makers = new ArrayList<>();
    private final List<Integer> costs = new ArrayList<>();
    @Nullable
    private Player trading;

    public DungeonTrade(ServerPlayer player, DungeonSite site) {
        this.player = player;
        this.site = site;
        build();
    }

    /** 交換の画面を開く。開けたら true。 */
    public static boolean open(ServerPlayer p, String dungeon) {
        DungeonSite site = Dungeons.byId(dungeon);
        if (site == null || !ModItems.DUNGEON_TOKENS.containsKey(dungeon)) return false;
        DungeonTrade t = new DungeonTrade(p, site);
        t.setTradingPlayer(p);
        t.openTradingScreen(p, Component.translatable("mmmo.exchange.title", Component.translatable(DungeonKeys.nameKey(dungeon))), 0);
        return true;
    }

    /** 並ぶ品(テスト用にも)。 */
    public MerchantOffers offers() {
        return offers;
    }

    private void build() {
        int level = Math.max(1, site.def().rewardLevel() + GEAR_LEVEL_UP);
        RandomSource rnd = player.getRandom();
        // 武器: 自分のクラスの武器を先頭に、基本職 5 種
        List<Item> weapons = new ArrayList<>();
        ClassDef own = ClassDefs.of(Progression.get(player).classId());
        if (own != ClassDef.NONE) weapons.add(BuiltInRegistries.ITEM.get(own.weapon()));
        for (String c : List.of(ClassDefs.WARRIOR, ClassDefs.KNIGHT, ClassDefs.MAGE, ClassDefs.ASSASSIN, ClassDefs.ARCHER)) {
            if (!ClassDefs.exists(c)) continue;
            Item w = BuiltInRegistries.ITEM.get(ClassDefs.of(c).weapon());
            if (w != Items.AIR && !weapons.contains(w)) weapons.add(w);
        }
        for (Item w : weapons) add(DungeonKeys.Offer.WEAPON.cost, () -> weapon(w, level, rnd));
        for (Item a : List.of(ModItems.HELM.get(), ModItems.ARMOR.get(), ModItems.GREAVES.get(), ModItems.BOOTS.get()))
            add(DungeonKeys.Offer.ARMOR.cost, () -> armor(a, level, rnd));
        for (Item a : List.of(ModItems.RING.get(), ModItems.NECKLACE.get(), ModItems.BRACELET.get()))
            add(ACCESSORY_COST, () -> GearGen.create(Baseline.data(), a, level, GearRarity.EPIC, rnd));
        add(DungeonKeys.Offer.CARDS.cost, () -> new ItemStack(ModItems.CARD_PACK.get(), 3));
        add(DungeonKeys.Offer.STONES.cost, () -> new ItemStack(ModItems.ENHANCE_STONE.get(), 5));
        // レアの装飾品(レベル帯 − 8)(依頼者の指示 2026-11-23。ジェムは 2026-11-28 に無くした)
        int rareLevel = Math.max(1, level - RARE_ACCESSORY_DOWN);
        for (Item a : List.of(ModItems.RING.get(), ModItems.NECKLACE.get(), ModItems.BRACELET.get()))
            add(RARE_ACCESSORY_COST, () -> GearGen.create(Baseline.data(), a, rareLevel, GearRarity.RARE, rnd));
    }

    private void add(int cost, Supplier<ItemStack> maker) {
        makers.add(maker);
        costs.add(cost);
        offers.add(offer(cost, maker.get()));
    }

    private MerchantOffer offer(int cost, ItemStack result) {
        return new MerchantOffer(new ItemCost(DungeonKeys.token(site.id()), cost), java.util.Optional.empty(), result, MAX_USES, 0, 0F);
    }

    /** ダンジョンの名の付いたエピックの武器(決まった追加効果があればそれ)。 */
    ItemStack weapon(Item item, int level, RandomSource rnd) {
        ItemStack s = new ItemStack(item);
        DungeonKeys.Sharp sh = DungeonKeys.SHARP.get(site.id());
        if (sh != null) s.set(ModDataComponents.GEAR, DungeonKeys.sharpGear(Baseline.data(), level, sh.weaponPlus(), sh.weaponMinus(), rnd));
        else s = GearGen.create(Baseline.data(), item, level, GearRarity.EPIC, rnd);
        s.set(DataComponents.ITEM_NAME, Component.translatable("reward.mmmo." + site.id() + "." + BuiltInRegistries.ITEM.getKey(item).getPath()));
        com.mmmo.loot.GearLooks.mark(s, LOOKS.get(site.id()));
        return s;
    }

    ItemStack armor(Item piece, int level, RandomSource rnd) {
        DungeonKeys.Sharp sh = DungeonKeys.SHARP.get(site.id());
        if (sh == null) {
            ItemStack g = GearGen.create(Baseline.data(), piece, level, GearRarity.EPIC, rnd);
            com.mmmo.loot.GearLooks.mark(g, LOOKS.get(site.id()));
            return g;
        }
        ItemStack s = new ItemStack(piece);
        s.set(ModDataComponents.GEAR, DungeonKeys.sharpGear(Baseline.data(), level, sh.armorPlus(), sh.armorMinus(), rnd));
        com.mmmo.loot.GearLooks.mark(s, LOOKS.get(site.id()));
        return s;
    }

    // ---- Merchant

    @Override
    public void setTradingPlayer(@Nullable Player p) {
        trading = p;
    }

    @Nullable
    @Override
    public Player getTradingPlayer() {
        return trading;
    }

    @Override
    public MerchantOffers getOffers() {
        return offers;
    }

    @Override
    public void overrideOffers(MerchantOffers o) {}

    /** 換えた: その品を引き直して画面へ送り直す。 */
    @Override
    public void notifyTrade(MerchantOffer done) {
        int i = offers.indexOf(done);
        if (i < 0) return;
        offers.set(i, offer(costs.get(i), makers.get(i).get()));
        if (player.containerMenu instanceof MerchantMenu m) {
            player.sendMerchantOffers(m.containerId, offers, 0, 0, false, false);
            m.slotsChanged(m.getSlot(0).container);
        }
    }

    @Override
    public void notifyTradeUpdated(ItemStack stack) {}

    @Override
    public int getVillagerXp() {
        return 0;
    }

    @Override
    public void overrideXp(int xp) {}

    @Override
    public boolean showProgressBar() {
        return false;
    }

    @Override
    public SoundEvent getNotifyTradeSound() {
        return SoundEvents.VILLAGER_YES;
    }

    @Override
    public boolean isClientSide() {
        return false;
    }
}
