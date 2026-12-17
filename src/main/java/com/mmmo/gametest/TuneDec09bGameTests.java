package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.registry.ModAttributes;
import com.mmmo.core.registry.ModItems;
import com.mmmo.guild.Guild;
import com.mmmo.guild.GuildBoardDef;
import com.mmmo.guild.GuildRank;
import com.mmmo.loot.Gear;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.Progression;
import com.mmmo.skill.SkillDef;
import com.mmmo.skill.SkillDefs;
import com.mmmo.skill.SkillEffects;
import com.mmmo.skill.SkillRunner;
import com.mmmo.world.DungeonDef;
import com.mmmo.world.DungeonRun;
import com.mmmo.world.Dungeons;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 調整(依頼者の指示 2026-12-09「死都のレベル上限を 60 までにして、溜まり方と表記直して、文の通りに、50 からは格下狩りのみ 入り直しなし 依頼入れる、2」)。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class TuneDec09bGameTests {

    private static ServerPlayer knight(GameTestHelper helper, String name, Vec3 rel) {
        ServerPlayer p = T.fakePlayer(helper, name);
        Vec3 at = helper.absoluteVec(rel);
        p.moveTo(at.x, at.y, at.z, 0F, 0F);
        Progression.assignClass(p, ClassDefs.KNIGHT);
        ItemStack weapon = new ItemStack(ModItems.SWORD.get());
        p.setItemInHand(InteractionHand.MAIN_HAND, weapon);
        weapon.forEachModifier(EquipmentSlot.MAINHAND, (attr, mod) -> p.getAttribute(attr).addOrUpdateTransientModifier(mod));
        p.getAttribute(ModAttributes.CRIT_CHANCE).addOrUpdateTransientModifier(new AttributeModifier(Mmmo.id("test_no_crit"), -1.0, AttributeModifier.Operation.ADD_VALUE));
        SkillRunner.clearCooldowns(p);
        SkillRunner.setGauge(p, 0F);
        return p;
    }

    private static IronGolem dummy(GameTestHelper helper, float x, float z, float yaw) {
        IronGolem g = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, x, 2F, z);
        g.setNoGravity(true);
        g.setYRot(yaw);
        g.yBodyRot = yaw;
        g.yHeadRot = yaw;
        return g;
    }

    /** 死者の都: 中に居る人のレベルに合わせて 60 まで上がる。待ち時間なし(浮き島の回廊も)。ほかのダンジョンは今までどおり。 */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void deadCityScalesToSixty(GameTestHelper helper) {
        DungeonDef def = Dungeons.DEAD_CITY.def();
        T.check(def.levelCap() == 60 && def.rewardLevel() == 50, "死者の都の上限 " + def.levelCap());
        T.check(def.boost(45) == 0 && def.boost(50) == 0 && def.boost(55) == 5 && def.boost(60) == 10 && def.boost(70) == 10, "足す数");
        T.check(def.cooldownTicks() == 0 && Dungeons.SKY_ISLES.def().cooldownTicks() == 0, "待ち時間が残っている");
        for (var site : Dungeons.ALL) if (site != Dungeons.DEAD_CITY) T.check(site.def().boost(60) == 0, site.id() + " のレベルが上がる");
        // 報酬の武器も同じだけ上がる
        ServerPlayer p = knight(helper, "dead_city_scale", new Vec3(3.5, 2, 3.5));
        T.check(Gear.data(DungeonRun.rewardWeapon(p, Dungeons.DEAD_CITY)).level() == 50, "報酬の武器(足さない時)");
        T.check(Gear.data(DungeonRun.rewardWeapon(p, Dungeons.DEAD_CITY, def.boost(60))).level() == 60, "報酬の武器(Lv60 の人)");
        helper.succeed();
    }

    /** Lv50 からは、自分より上の敵で報酬が減らない(格下は減る)。Lv49 までは上下とも減る。 */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void rewardCutOnlyBelowFromFifty(GameTestHelper helper) {
        var d = Baseline.data();
        int g = d.underlevelGrace();
        T.near(Baseline.rewardFactor(d, 50, 60), 1.0, 1e-9, "Lv50 が Lv60 の敵");
        T.near(Baseline.rewardFactor(d, 52, 70), 1.0, 1e-9, "Lv52 が Lv70 の敵");
        T.near(Baseline.rewardFactor(d, 60, 60 - g - 1), 1.0 - d.underlevelDecay(), 1e-9, "Lv60 が格下");
        T.near(Baseline.rewardFactor(d, 49, 49 + g + 1), 1.0 - d.underlevelDecay(), 1e-9, "Lv49 が格上");
        helper.succeed();
    }

    /** 奥義ゲージ: 同じ tick に何体へ当てても、与えた側に溜まるのは 1 体分。次の tick はまた溜まる。 */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void gaugeOncePerAttack(GameTestHelper helper) {
        ServerPlayer p = knight(helper, "gauge_once", new Vec3(3.5, 2, 3.5));
        IronGolem a = dummy(helper, 2.5F, 5.5F, 0F), b = dummy(helper, 3.5F, 5.5F, 0F), c = dummy(helper, 4.5F, 5.5F, 0F);
        helper.runAfterDelay(2, () -> {
            for (IronGolem g : new IronGolem[] {a, b, c}) g.hurt(p.damageSources().playerAttack(p), 4F);
            T.check(a.getHealth() < a.getMaxHealth() && c.getHealth() < c.getMaxHealth(), "的に当たっていない");
            T.near(SkillRunner.gauge(p), SkillRunner.GAUGE_PER_HIT, 1e-4, "3 体に当てたゲージ");
        });
        helper.runAfterDelay(4, () -> {
            a.invulnerableTime = 0;
            a.hurt(p.damageSources().playerAttack(p), 4F);
            T.near(SkillRunner.gauge(p), SkillRunner.GAUGE_PER_HIT * 2, 1e-4, "次の攻撃のゲージ");
            helper.succeed();
        });
    }

    /** 背後の倍率は技の倍率に比例する(文のとおり 150%)。正面は今までどおり。 */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void backScaleIsProportional(GameTestHelper helper) {
        SkillDef def = SkillDefs.of("hunter_instinct");
        T.near(def.extra().backScale(), 1.5, 1e-6, "狩人の本能の背後の倍率");
        T.near(SkillDefs.of("shadow_step").extra().backScale(), 1.5, 1e-6, "影走りの背後の倍率");
        ServerPlayer p = knight(helper, "back_scale", new Vec3(3.5, 2, 2.5));
        p.lookAt(EntityAnchorArgument.Anchor.FEET, helper.absoluteVec(new Vec3(3.5, 2, 5.5)));
        p.setYHeadRot(p.getYRot());
        float toward = p.getYRot() + 180F;   // こちらを向く = 正面から当たる
        IronGolem front = dummy(helper, 3.5F, 5.0F, toward);
        helper.runAfterDelay(2, () -> {
            float full = front.getHealth();
            SkillEffects.apply(p, def, HitGrade.HEAVY);
            float plain = full - front.getHealth();
            T.check(plain > 0, "正面の的に当たらない");
            front.discard();
            IronGolem back = dummy(helper, 3.5F, 5.0F, p.getYRot());   // 同じ向き = 背中を見せている
            T.check(SkillEffects.behind(p, back), "背後の判定");
            float full2 = back.getHealth();
            SkillEffects.apply(p, def, HitGrade.HEAVY);
            T.near((full2 - back.getHealth()) / plain, 1.5, 0.01, "背後 ÷ 正面");
            helper.succeed();
        });
    }

    /** ノクティアの掲示板に灰都の討伐(Lv56〜60。繰り返せる)。地域の依頼とは別の帯なので、地域の依頼の枠は減らない。 */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void ashvelRequestsOnNoctBoard(GameTestHelper helper) {
        T.check(Guild.band(40, 50) == 2 && Guild.band(40, 51) == 3 && Guild.band(40, 60) == 3, "帯の分け方");
        GuildBoardDef def = Guild.LOADER.get(Mmmo.id("noct"));
        int ash = 0;
        for (GuildBoardDef.Template t : def.requests()) {
            if (GuildBoardDef.URGENT.equals(t.type()) || t.level() < 56) continue;
            ash++;
            T.check(GuildBoardDef.KILL.equals(t.type()) && t.level() <= 60 && com.mmmo.mob.MobDefs.of(t.target().getPath()) != null
                    && com.mmmo.mob.MobDefs.of(t.target().getPath()).level() >= 51, "灰都の依頼の相手 " + t.target());
        }
        T.check(ash == 3, "灰都の依頼の数 " + ash);
        ServerPlayer p = T.fakePlayer(helper, "ashvel_board");
        Progression.assignClass(p, ClassDefs.KNIGHT);
        Guild.addMerit(p, (int) GuildRank.NEED[6]);
        var board = Guild.board(p, "noct");
        int[] perBand = new int[Guild.BANDS];
        for (var r : board) if (!GuildBoardDef.URGENT.equals(r.type())) perBand[Guild.band(40, r.level())]++;
        T.check(perBand[3] == 3 && perBand[0] == Guild.BAND_SIZE && perBand[1] == Guild.BAND_SIZE && perBand[2] == Guild.BAND_SIZE, "帯の件数 " + java.util.Arrays.toString(perBand));
        // 報酬は依頼のレベルから
        var r60 = board.stream().filter(r -> r.level() == 60).findFirst().orElseThrow();
        T.check(r60.exp() > 0 && r60.vel() > 0, "Lv60 の依頼の報酬");
        helper.succeed();
    }

    /** 洞窟の表(装飾品あり): 落ちた装備の 4 割が装飾品。装飾品の無い表は今までどおり全部の品が同じ割合。 */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void caveAccessoryShare(GameTestHelper helper) {
        com.mmmo.loot.DropTable cave = null, field = null;
        for (var t : com.mmmo.loot.DropTable.LOADER.all().values()) {
            boolean acc = t.entries().stream().anyMatch(e -> e.item().getPath().equals("ring"));
            if (acc && cave == null) cave = t;
            if (!acc && field == null) field = t;
        }
        T.check(cave != null && field != null, "表が無い");
        var rnd = net.minecraft.util.RandomSource.create(40);
        int n = 6000, acc = 0, weapon = 0, sword = 0;
        for (int k = 0; k < n; k++) {
            String item = com.mmmo.loot.GearGen.pickEntry(cave, "knight", com.mmmo.core.balance.GearRarity.NORMAL, rnd).item().getPath();
            if (item.equals("ring") || item.equals("necklace") || item.equals("bracelet")) acc++;
            if (com.mmmo.loot.GearGen.pickEntry(field, "knight", com.mmmo.core.balance.GearRarity.NORMAL, rnd).item().getPath().equals("sword")) sword++;
            if (item.equals("sword") || item.equals("spear") || item.equals("dagger") || item.equals("bow") || item.equals("staff")) weapon++;
        }
        T.near(acc / (double) n, com.mmmo.loot.GearGen.ACCESSORY_SHARE, 0.025, "洞窟の装飾品の割合");
        T.near(weapon / (double) n, (1 - com.mmmo.loot.GearGen.ACCESSORY_SHARE) * 5 / 9, 0.025, "洞窟の武器の割合");
        T.near(sword / (double) n, 1 / 9.0, 0.02, "狩場の剣の割合");
        helper.succeed();
    }

    /** 目録: 落とし物・洞窟・レベル・カジノ・露天商・親交・地図の頁がある。数を差す行は、文の %s の数と差す数が合う。 */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void catalogCoversDropsAndMore(GameTestHelper helper) {
        var lang = T.resourceJson("/assets/mmmo/lang/ja_jp.json").getAsJsonObject();
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (var f : com.mmmo.world.Catalog.FEATURES) ids.add(f.id());
        for (String id : java.util.List.of("gear", "cave", "level", "casino", "peddler", "affinity", "map", "dungeon", "raid", "house", "job"))
            T.check(ids.contains(id), "機能の頁が無い: " + id);
        var args = com.mmmo.world.Catalog.featureArgs();
        for (var f : com.mmmo.world.Catalog.FEATURES) {
            for (int i = 1; i <= f.lines(); i++) {
                String key = "catalog.mmmo.feature." + f.id() + "." + i;
                T.check(lang.has(key), "文が無い: " + key);
                String text = lang.get(key).getAsString();
                int want = 0;
                for (int at = text.indexOf("%s"); at >= 0; at = text.indexOf("%s", at + 2)) want++;
                Object[] a = args.get(key);
                T.check((a == null ? 0 : a.length) == want, key + " の差す数 " + (a == null ? 0 : a.length) + " / " + want);
                if (a != null) T.check(!text.replace("%%", "").replace("%s", "").contains("%"), key + " に裸の % がある");
            }
        }
        T.check(args.get("catalog.mmmo.feature.gear.8")[0].equals("40") && args.get("catalog.mmmo.feature.gear.5")[0].equals("8"), "落とし物の数");
        T.check(args.get("catalog.mmmo.feature.level.1")[0].equals(Baseline.data().levelCap()), "レベルの上限");
        // 追加効果の種類の数は、早見の「装備の追加効果」の頁の行の数と同じ(頭の 1 行を除く)
        for (var page : com.mmmo.world.Catalog.build().pages())
            if (page.title().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc && tc.getKey().equals("catalog.mmmo.page.affixes"))
                T.check(args.get("catalog.mmmo.feature.gear.1")[0].equals(page.lines().size() - 1), "追加効果の数 " + args.get("catalog.mmmo.feature.gear.1")[0] + " / " + (page.lines().size() - 1));
        helper.succeed();
    }

    /** 絵: 16×16 のまま残っていた 5 品は第 4 版の絵(32×32)、修練の装身具はほかの装飾品と同じ元の絵(textures/item/acc)。模型の指す絵がある。 */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void leftoverIconsRedrawn(GameTestHelper helper) throws Exception {
        for (String name : java.util.List.of("class_scroll", "card_pack", "wyvern_whistle", "wyvern_speed_charm", "wyvern_stamina_feed",
                "training_ring", "training_necklace", "training_bracelet")) {
            String tex = T.resourceJson("/assets/mmmo/models/item/" + name + ".json").getAsJsonObject().getAsJsonObject("textures").get("layer0").getAsString();
            T.check(tex.startsWith("mmmo:item/"), name + " の絵 " + tex);
            boolean training = name.startsWith("training_");
            T.check(tex.equals("mmmo:item/" + (training ? "acc/" : "") + name), name + " の絵の場所 " + tex);
            try (java.io.InputStream in = Mmmo.class.getResourceAsStream("/assets/mmmo/textures/" + tex.substring(5) + ".png")) {
                T.check(in != null, name + " の絵が無い");
                var img = javax.imageio.ImageIO.read(in);
                T.check(img.getWidth() == (training ? 16 : 32) && img.getHeight() == img.getWidth(), name + " の絵の大きさ " + img.getWidth());
            }
        }
        helper.succeed();
    }

    /** 氷の敵 10 種: 凍結は効かず(耐性 1)、燃焼は効く(耐性 0)。獣化を忘れようとした時の文はデザリアを言わない。 */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void iceMobsResistFreezeNotBurn(GameTestHelper helper) {
        for (String id : java.util.List.of("frost_sprite", "frost_wolf", "frost_wyvern", "frozen_keeper", "glacier_worm", "ice_ape", "ice_ape_king", "ice_ibex",
                "snow_leopard", "snow_leopard_queen")) {
            var d = com.mmmo.mob.MobDefs.of(id);
            T.check(d != null && d.resistOf("freeze") == 1F, id + " の凍結の耐性 " + (d == null ? "無い" : d.resistOf("freeze")));
            T.check(d.resistOf("burn") == 0F, id + " の燃焼の耐性 " + d.resistOf("burn"));
        }
        // 凍結の持続は (1 − 耐性) 倍 = 付かない。燃焼は付く
        var wolf = helper.spawnWithNoFreeWill(com.mmmo.core.registry.ModEntityTypes.FROST_WOLF.get(), 3.5F, 2F, 3.5F);
        com.mmmo.mob.status.Statuses.apply(wolf, com.mmmo.core.registry.ModEffects.FREEZE, 100);
        com.mmmo.mob.status.Statuses.apply(wolf, com.mmmo.core.registry.ModEffects.BURN, 100);
        T.check(!wolf.hasEffect(com.mmmo.core.registry.ModEffects.FREEZE), "霜狼が凍った");
        T.check(wolf.hasEffect(com.mmmo.core.registry.ModEffects.BURN), "霜狼が燃えない");
        var lang = T.resourceJson("/assets/mmmo/lang/ja_jp.json").getAsJsonObject();
        for (String key : java.util.List.of("mmmo.skill_edit.locked_beast", "mmmo.menu.skill_edit.beast"))
            T.check(lang.has(key) && !lang.get(key).getAsString().contains("デザリア"), key);
        helper.succeed();
    }
}
