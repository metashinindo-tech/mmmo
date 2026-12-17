package com.mmmo.world;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.GearRarity;
import com.mmmo.core.balance.MobRole;
import com.mmmo.core.registry.ModItems;
import com.mmmo.loot.AffixType;
import com.mmmo.loot.Gear;
import com.mmmo.loot.GearGen;
import com.mmmo.playerclass.ClassDef;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.Progression;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import org.jetbrains.annotations.Nullable;

/**
 * ダンジョンの鍵と主の証(依頼者の指示 2026-11-15)。
 * 鍵: 入るには、そのダンジョンの鍵が要る。ダンジョンの入口から KEY_RANGE の内(同じ地域)の敵を倒すと、役割ごとの割合で落とす(倒した人だけが拾える)。
 *   鍵を持って入ると 1 本使い、本人と組の仲間がその挑戦の間は出入りできる(ダンジョンが作り直されるまで)。鍵の無い人は入口の外へ戻す。
 * 証: ダンジョンの主を倒すと、組の全員に 1 つずつ。入口の交換屋(NPC の役目 exchange。tools/gen_dungeon_trade.py)で特別な品と換える。
 * 数値は私の判断の初期値。
 */
public final class DungeonKeys {

    /** ダンジョンの名前(Dungeons.ALL の id と同じ並び)。 */
    public static final List<String> IDS = List.of("gale_cave", "root_hollow", "overgrown_temple", "wish_shrine", "bandit_fort", "goblin_fort",
            "dead_city", "puppet_manor", "ice_fortress", "bergholm_mine", "colossus", "frozen_falls", "beast_bones", "elder_hollow", "sky_isles");
    /** 鍵を落とす範囲(入口から)と、役割ごとの割合。 */
    public static final double KEY_RANGE = 350, KEY_MINION = 0.04, KEY_ELITE = 0.25, KEY_BOSS = 1.0;

    /** 交換の品(名前・証の数)。 */
    public enum Offer {
        WEAPON(15), ARMOR(12), CARDS(3), STONES(2);   // ミシックは交換できない(依頼者の決定 2026-11-15)

        public final int cost;

        Offer(int cost) {
            this.cost = cost;
        }
    }

    /**
     * 交換屋の尖った装備(依頼者の決定 2026-11-15): ダンジョンごとに決まった追加効果。プラス 3 行は基準の SHARP_POS_MIN〜MAX 倍、マイナス 2 行は SHARP_NEG_MIN〜MAX 倍。
     * 武器はクラスの武器(ダンジョンの名の付いたエピック)、防具は 4 部位のどれか。主の数値はエピックの決まった値。
     */
    public record Sharp(List<AffixType> weaponPlus, List<AffixType> weaponMinus, List<AffixType> armorPlus, List<AffixType> armorMinus) {}

    public static final double SHARP_POS_MIN = 1.5, SHARP_POS_MAX = 2.0, SHARP_NEG_MIN = 1.0, SHARP_NEG_MAX = 1.5;

    private static Sharp sharp(AffixType w1, AffixType w2, AffixType w3, AffixType wm1, AffixType wm2, AffixType a1, AffixType a2, AffixType a3, AffixType am1, AffixType am2) {
        return new Sharp(List.of(w1, w2, w3), List.of(wm1, wm2), List.of(a1, a2, a3), List.of(am1, am2));
    }

    public static final java.util.Map<String, Sharp> SHARP = java.util.Map.ofEntries(
            // 風穴: 速さ / 脆い
            java.util.Map.entry("gale_cave", sharp(AffixType.ATTACK_SPEED, AffixType.WALK_SPEED, AffixType.MELEE_RAW, AffixType.MAX_HP, AffixType.DEFENSE,
                    AffixType.WALK_SPEED, AffixType.AGILITY, AffixType.THORNS, AffixType.MAX_HP, AffixType.HP_REGEN)),
            // 地下砦: 略奪
            java.util.Map.entry("goblin_fort", sharp(AffixType.AGILITY, AffixType.LOOT_BONUS, AffixType.CRIT_DAMAGE, AffixType.XP_BONUS, AffixType.MAX_MANA,   // 盗みは消した(2026-12-09): 武器は敏捷、防具は経験値へ
                    AffixType.LOOT_BONUS, AffixType.XP_BONUS, AffixType.MAX_HP, AffixType.DEFENSE, AffixType.WALK_SPEED)),
            // 根の洞: 精霊と毒
            java.util.Map.entry("root_hollow", sharp(AffixType.POISON, AffixType.HP_REGEN, AffixType.MANA_REGEN, AffixType.ATTACK_SPEED, AffixType.MELEE_PCT,
                    AffixType.HP_REGEN, AffixType.MAX_HP, AffixType.THORNS, AffixType.WALK_SPEED, AffixType.MANA_REGEN)),
            // 神殿: 盾
            java.util.Map.entry("overgrown_temple", sharp(AffixType.THORNS, AffixType.DEFENSE, AffixType.MAX_HP, AffixType.ATTACK_SPEED, AffixType.DEXTERITY,
                    AffixType.DEFENSE, AffixType.THORNS, AffixType.MAX_HP, AffixType.WALK_SPEED, AffixType.ATTACK_SPEED)),
            // 盗賊の砦: 急所
            java.util.Map.entry("bandit_fort", sharp(AffixType.CRIT_DAMAGE, AffixType.DEXTERITY, AffixType.LOOT_BONUS, AffixType.MAX_HP, AffixType.HP_REGEN,   // 盗みは消した(2026-12-09): 落とし物の量へ
                    AffixType.AGILITY, AffixType.WALK_SPEED, AffixType.LOOT_BONUS, AffixType.DEFENSE, AffixType.MAX_HP)),
            // 大祭殿: 呪文
            java.util.Map.entry("wish_shrine", sharp(AffixType.SPELL_RAW, AffixType.SPELL_PCT, AffixType.SPELL_COST_1, AffixType.MELEE_PCT, AffixType.MAX_HP,
                    AffixType.MAX_MANA, AffixType.MANA_REGEN, AffixType.SPELL_PCT, AffixType.MAX_HP, AffixType.DEFENSE)),
            // 廃坑: 爆破
            java.util.Map.entry("bergholm_mine", sharp(AffixType.EXPLODING, AffixType.MELEE_PCT, AffixType.STRENGTH, AffixType.ATTACK_SPEED, AffixType.WALK_SPEED,
                    AffixType.DEFENSE, AffixType.MAX_HP, AffixType.EXPLODING, AffixType.WALK_SPEED, AffixType.AGILITY)),
            // 氷の砦: 返す
            java.util.Map.entry("ice_fortress", sharp(AffixType.MELEE_RAW, AffixType.THORNS, AffixType.MAX_HP, AffixType.ATTACK_SPEED, AffixType.MANA_REGEN,
                    AffixType.THORNS, AffixType.MAX_HP, AffixType.DEFENSE, AffixType.WALK_SPEED, AffixType.HP_REGEN)),
            // 人形館: 吸う
            java.util.Map.entry("puppet_manor", sharp(AffixType.LIFE_STEAL, AffixType.MANA_STEAL, AffixType.CRIT_DAMAGE, AffixType.MAX_HP, AffixType.DEFENSE,
                    AffixType.LIFE_STEAL, AffixType.MANA_STEAL, AffixType.MAX_MANA, AffixType.MAX_HP, AffixType.HP_REGEN)),
            // 死者の街: 弔い
            java.util.Map.entry("dead_city", sharp(AffixType.XP_BONUS, AffixType.LOOT_BONUS, AffixType.POISON, AffixType.MAX_HP, AffixType.HP_REGEN,
                    AffixType.XP_BONUS, AffixType.LOOT_BONUS, AffixType.MAX_MANA, AffixType.DEFENSE, AffixType.MAX_HP)),
            // 巨像: 重い一撃と硬さ / 遅い
            java.util.Map.entry("colossus", sharp(AffixType.MELEE_PCT, AffixType.STRENGTH, AffixType.DEFENSE, AffixType.ATTACK_SPEED, AffixType.WALK_SPEED,
                    AffixType.DEFENSE, AffixType.MAX_HP, AffixType.THORNS, AffixType.WALK_SPEED, AffixType.AGILITY)),
            // 大滝: 冷たい速さ / 体力が細い
            java.util.Map.entry("frozen_falls", sharp(AffixType.ATTACK_SPEED, AffixType.CRIT_DAMAGE, AffixType.DEXTERITY, AffixType.MAX_HP, AffixType.HP_REGEN,
                    AffixType.WALK_SPEED, AffixType.AGILITY, AffixType.DEFENSE, AffixType.MAX_HP, AffixType.THORNS)),
            // 骸: 毒と吸う / 守りが薄い
            java.util.Map.entry("beast_bones", sharp(AffixType.POISON, AffixType.LIFE_STEAL, AffixType.WATER_DAMAGE, AffixType.MAX_HP, AffixType.HP_REGEN,
                    AffixType.POISON, AffixType.WATER_DEFENSE, AffixType.DEFENSE, AffixType.MAX_HP, AffixType.FIRE_DEFENSE)),
            // 千年樹: 大地と癒え / 火に弱い
            java.util.Map.entry("elder_hollow", sharp(AffixType.EARTH_DAMAGE, AffixType.HP_REGEN, AffixType.MAX_HP, AffixType.DEXTERITY, AffixType.AGILITY,
                    AffixType.EARTH_DEFENSE, AffixType.HP_REGEN, AffixType.FIRE_DEFENSE, AffixType.MAX_HP, AffixType.WALK_SPEED)),
            // 浮き島: 風と火 / 重さが無い
            java.util.Map.entry("sky_isles", sharp(AffixType.AIR_DAMAGE, AffixType.FIRE_DAMAGE, AffixType.WALK_SPEED, AffixType.AGILITY, AffixType.CRIT_DAMAGE,
                    AffixType.AIR_DEFENSE, AffixType.FIRE_DEFENSE, AffixType.DEFENSE, AffixType.MAX_HP, AffixType.STRENGTH)));

    /** 武器に付かない種類を除く(GearGen.NOT_ON_WEAPON)。 */
    private static List<AffixType> weaponOnly(List<AffixType> types) {
        return types.stream().filter(t -> GearGen.allowed(t, 0)).toList();
    }

    /** 尖った装備の記録(plus はプラス、minus はマイナス。行の値は上の倍率の幅の乱数。段の種類は個体差なし)。 */
    public static com.mmmo.loot.GearData sharpGear(com.mmmo.core.balance.BaselineData d, int level, List<AffixType> plus, List<AffixType> minus, RandomSource rnd) {
        List<com.mmmo.loot.GearData.Affix> affixes = new java.util.ArrayList<>();
        for (AffixType t : plus) affixes.add(new com.mmmo.loot.GearData.Affix(t, (float) (SHARP_POS_MIN - 1 + rnd.nextDouble() * (SHARP_POS_MAX - SHARP_POS_MIN)), false));
        for (AffixType t : minus) affixes.add(new com.mmmo.loot.GearData.Affix(t, (float) (SHARP_NEG_MIN - 1 + rnd.nextDouble() * (SHARP_NEG_MAX - SHARP_NEG_MIN)), true));
        List<Float> rolls = new java.util.ArrayList<>();
        for (int k = 0; k < com.mmmo.loot.GearData.Main.values().length; k++) rolls.add(0F);
        return com.mmmo.loot.GearData.of(Baseline.clampLevel(d, level), GearRarity.EPIC, (float) Baseline.rarityBonusMax(d, GearRarity.EPIC), rolls, affixes, com.mmmo.loot.GearData.MAX_DURABILITY);
    }

    private DungeonKeys() {}

    public static String nameKey(String dungeon) {
        return dungeon.equals("gale_cave") ? "place.mmmo.dungeon" : "place.mmmo." + dungeon;
    }

    public static Item key(String dungeon) {
        return ModItems.DUNGEON_KEYS.get(dungeon).get();
    }

    public static Item token(String dungeon) {
        return ModItems.DUNGEON_TOKENS.get(dungeon).get();
    }

    // ---- 鍵が落ちる

    /** 敵を (x, z) で倒した時に落とす鍵(無ければ空)。ダンジョンの中の敵は落とさない。 */
    public static ItemStack keyDrop(MobRole role, double x, double z, boolean inDungeon, RandomSource rnd) {
        if (inDungeon) return ItemStack.EMPTY;
        String d = nearDungeon(x, z);
        if (d == null) return ItemStack.EMPTY;
        double chance = role == MobRole.BOSS ? KEY_BOSS : role == MobRole.ELITE ? KEY_ELITE : KEY_MINION;
        return rnd.nextDouble() < chance ? new ItemStack(key(d)) : ItemStack.EMPTY;
    }

    /** (x, z) の近く(KEY_RANGE の内、同じ地域)のダンジョン(一番近い物)。 */
    @Nullable
    public static String nearDungeon(double x, double z) {
        Continent.Region here = Continent.regionAt(x, z);
        String best = null;
        double bd = KEY_RANGE;
        for (DungeonSite s : Dungeons.ALL) {
            BlockPos e = s.entranceTop();
            double d = Math.hypot(e.getX() - x, e.getZ() - z);
            if (d < bd && Continent.regionAt(e.getX(), e.getZ()) == here) {
                bd = d;
                best = s.id();
            }
        }
        return best;
    }

    // ---- 入口で鍵を確かめる(DungeonRun.tick)

    /** 中に居てよいか。許されていなければ、鍵を持っていれば 1 本使って本人と組の仲間を許す。鍵も無ければ false。 */
    public static boolean admit(ServerPlayer p, DungeonSite site, Set<UUID> allowed) {
        if (allowed.contains(p.getUUID()) || p.isCreative()) return true;
        Item key = ModItems.DUNGEON_KEYS.containsKey(site.id()) ? key(site.id()) : null;
        if (key == null) return true;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (!s.is(key)) continue;
            s.shrink(1);
            for (ServerPlayer m : com.mmmo.party.Parties.sharing(p)) allowed.add(m.getUUID());
            allowed.add(p.getUUID());
            p.displayClientMessage(Component.translatable("mmmo.dungeon_key.used", Component.translatable(nameKey(site.id()))), false);
            return true;
        }
        return false;
    }

    // ---- 交換屋(会話の合図 exchange:<ダンジョン>:<品>)

    public static void act(ServerPlayer p, String arg) {
        int k = arg.lastIndexOf(':');
        if (k < 0) return;
        String d = arg.substring(0, k);
        if (arg.endsWith(":open")) {
            DungeonTrade.open(p, d);   // 村人の取引画面(2026-11-23)
            return;
        }
        Offer o;
        try {
            o = Offer.valueOf(arg.substring(k + 1).toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return;
        }
        trade(p, d, o);
    }

    /** 証 offer.cost 個で品と換える。換えたら true。 */
    public static boolean trade(ServerPlayer p, String dungeon, Offer offer) {
        DungeonSite site = Dungeons.byId(dungeon);
        if (site == null || !ModItems.DUNGEON_TOKENS.containsKey(dungeon)) return false;
        Item token = token(dungeon);
        int have = com.mmmo.pouch.PouchStore.count(p, token);   // ポーチの中も(2026-12-07)
        if (have < offer.cost) {
            p.displayClientMessage(Component.translatable("mmmo.exchange.short", Component.translatable(token.getDescriptionId()), offer.cost, have), false);
            return false;
        }
        List<ItemStack> goods = goods(p, site, offer);
        if (goods.isEmpty()) return false;
        com.mmmo.pouch.PouchStore.take(p, token, offer.cost);
        for (ItemStack g : goods) {
            p.displayClientMessage(Component.translatable("mmmo.exchange.done", g.getHoverName()), false);
            com.mmmo.house.Mail.give(p, g);
        }
        return true;
    }

    /** 品(特別な武器 = ダンジョンの名の付いたエピックの武器、防具 = エピックの防具 1、ミシックの武器、カードパック 3、強化石 5)。 */
    public static List<ItemStack> goods(ServerPlayer p, DungeonSite site, Offer offer) {
        int level = Math.max(1, site.def().rewardLevel() + DungeonTrade.GEAR_LEVEL_UP);   // 2026-11-27: + 2 → − 3
        String classId = Progression.get(p).classId();
        RandomSource rnd = p.getRandom();
        return switch (offer) {
            case WEAPON -> {
                ClassDef c = ClassDefs.of(classId);
                Item item = c == ClassDef.NONE ? Items.AIR : BuiltInRegistries.ITEM.get(c.weapon());
                if (item == Items.AIR) yield List.of();
                ItemStack s = new ItemStack(item);
                Sharp sh = SHARP.get(site.id());
                if (sh != null) s.set(com.mmmo.core.registry.ModDataComponents.GEAR, sharpGear(Baseline.data(), level, weaponOnly(sh.weaponPlus()), weaponOnly(sh.weaponMinus()), rnd));
                else s = GearGen.create(Baseline.data(), item, level, GearRarity.EPIC, rnd);
                s.set(DataComponents.ITEM_NAME, Component.translatable("reward.mmmo." + site.id() + "." + c.weapon().getPath()));
                yield List.of(s);
            }
            case ARMOR -> {
                Item[] armor = {ModItems.HELM.get(), ModItems.ARMOR.get(), ModItems.GREAVES.get(), ModItems.BOOTS.get()};
                Item piece = armor[rnd.nextInt(armor.length)];
                Sharp sh = SHARP.get(site.id());
                if (sh == null) yield List.of(GearGen.create(Baseline.data(), piece, level, GearRarity.EPIC, rnd));
                ItemStack s = new ItemStack(piece);
                s.set(com.mmmo.core.registry.ModDataComponents.GEAR, sharpGear(Baseline.data(), level, sh.armorPlus(), sh.armorMinus(), rnd));
                yield List.of(s);
            }
            case CARDS -> List.of(new ItemStack(ModItems.CARD_PACK.get(), 3));
            case STONES -> List.of(new ItemStack(ModItems.ENHANCE_STONE.get(), 5));
        };
    }

    // ---- アイテム

    public static class KeyItem extends Item {
        private final String dungeon;

        public KeyItem(String dungeon, Properties props) {
            super(props);
            this.dungeon = dungeon;
        }

        public String dungeon() {
            return dungeon;
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            tooltip.add(Component.translatable("mmmo.dungeon_key.tip", Component.translatable(nameKey(dungeon))).withStyle(s -> s.withColor(0x9A9AA8)));
        }
    }

    public static class TokenItem extends Item {
        private final String dungeon;

        public TokenItem(String dungeon, Properties props) {
            super(props);
            this.dungeon = dungeon;
        }

        public String dungeon() {
            return dungeon;
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            tooltip.add(Component.translatable("mmmo.dungeon_token.tip", Component.translatable(nameKey(dungeon))).withStyle(s -> s.withColor(0x9A9AA8)));
        }
    }
}
