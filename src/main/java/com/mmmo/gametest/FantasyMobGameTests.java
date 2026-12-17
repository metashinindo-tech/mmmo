package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.MobDefs;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.MoveTimings;
import java.util.List;
import com.mmmo.craft.Crafting;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.IronGolem;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** ファンタジーの敵 22 体(2026-12-10)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class FantasyMobGameTests {

    static List<EntityType<? extends MmmoMob>> all() {
        return List.of(ModEntityTypes.ROLLING_STONE.get(), ModEntityTypes.FLOWER_PIXIE.get(), ModEntityTypes.MANDRAGORA.get(), ModEntityTypes.CHEST_MIMIC.get(),
                ModEntityTypes.DRYAD.get(), ModEntityTypes.CENTAUR_ARCHER.get(), ModEntityTypes.BLACK_UNICORN.get(),
                ModEntityTypes.LAMP_DJINN.get(), ModEntityTypes.GLASS_GOLEM.get(), ModEntityTypes.LAMIA.get(), ModEntityTypes.MANTICORE.get(),
                ModEntityTypes.RIME_ELEMENTAL.get(), ModEntityTypes.BLIZZARD_HARPY.get(), ModEntityTypes.GRIFFON.get(), ModEntityTypes.FROST_GIANT.get(),
                ModEntityTypes.MIRE_TROLL.get(), ModEntityTypes.BANSHEE.get(), ModEntityTypes.MIRE_LICH.get(), ModEntityTypes.MIRE_HYDRA.get(),
                ModEntityTypes.ASH_IFRIT.get(), ModEntityTypes.OBSIDIAN_GARGOYLE.get(), ModEntityTypes.CHIMERA.get());
    }

    /** 22 体とも出せて、能力値の表に居て、技の時刻が全部表にある。 */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void fantasyMobsSpawn(GameTestHelper helper) {
        List<EntityType<? extends MmmoMob>> types = all();
        T.check(types.size() == 22, "数: " + types.size());
        for (EntityType<? extends MmmoMob> t : types) {
            MmmoMob m = helper.spawn(t, 3.5F, 2F, 3.5F);
            String id = m.kindId();
            T.check(MobDefs.LOADER.defaults().containsKey(Mmmo.id(id)), id + " が能力値の表に無い");
            T.check(m.getHealth() > 0 && m.isAlive(), id + " が生きていない");
            T.check(m.moveGoal().moves().size() >= 2, id + " の技が足りない");
            for (Move mv : m.moveGoal().moves()) T.check(MoveTimings.of(id, mv.anim(), null) != null, id + " " + mv.id + " の時刻が表に無い");
            m.discard();
        }
        helper.succeed();
    }

    /** 敵ごとの素材(tools/gen_craft.py の DROPS): プレイヤーが倒すと落とす。素材の表にも載っている。雑魚 60%・精鋭 100% なので 30 回振る。 */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void fantasyMobsDropMaterials(GameTestHelper helper) {
        Map<String, String> drops = Map.ofEntries(Map.entry("rolling_stone", "rock_core"), Map.entry("flower_pixie", "pixie_wing"), Map.entry("mandragora", "mandrake_root"), Map.entry("chest_mimic", "mimic_tooth"), Map.entry("dryad", "dryad_bark"), Map.entry("centaur_archer", "centaur_fletching"), Map.entry("black_unicorn", "unicorn_horn"), Map.entry("lamp_djinn", "djinn_orb"), Map.entry("glass_golem", "golem_glass"), Map.entry("lamia", "lamia_scale"), Map.entry("manticore", "manticore_stinger"), Map.entry("rime_elemental", "rime_core"), Map.entry("blizzard_harpy", "harpy_quill"), Map.entry("griffon", "griffon_feather"), Map.entry("frost_giant", "giant_beard"), Map.entry("mire_troll", "troll_hide"), Map.entry("banshee", "banshee_veil"), Map.entry("mire_lich", "lich_phylactery"), Map.entry("mire_hydra", "hydra_fang"), Map.entry("ash_ifrit", "ifrit_ember"), Map.entry("obsidian_gargoyle", "gargoyle_obsidian"), Map.entry("chimera", "chimera_mane"));
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        for (EntityType<? extends MmmoMob> t : all()) {
            MmmoMob m = helper.spawn(t, 3.5F, 2F, 3.5F);
            String id = m.kindId();
            var item = BuiltInRegistries.ITEM.get(Mmmo.id(drops.get(id)));
            T.check(Crafting.MATERIALS.get(Mmmo.id(drops.get(id))) != null, id + " の素材が素材の表に無い");
            var table = helper.getLevel().getServer().reloadableRegistries().getLootTable(m.getLootTable());
            LootParams params = new LootParams.Builder(helper.getLevel()).withParameter(LootContextParams.THIS_ENTITY, m)
                    .withParameter(LootContextParams.ORIGIN, m.position()).withParameter(LootContextParams.DAMAGE_SOURCE, helper.getLevel().damageSources().generic())
                    .withParameter(LootContextParams.LAST_DAMAGE_PLAYER, player).create(LootContextParamSets.ENTITY);
            boolean got = false;
            for (int i = 0; i < 30 && !got; i++) got = table.getRandomItems(params).stream().anyMatch(s -> s.is(item));
            T.check(got, id + " が " + drops.get(id) + " を落とさない");
            m.discard();
        }
        helper.succeed();
    }

    /** 霜の巨人の地割り(slam 型)が周りの相手に当たる。 */
    @GameTest(template = "empty", timeoutTicks = 120)
    public static void frostGiantQuakeHits(GameTestHelper helper) {
        MmmoMob m = helper.spawn(ModEntityTypes.FROST_GIANT.get(), 3.5F, 2F, 3.5F);
        IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 3.5F, 2F, 6.0F);
        float max = golem.getMaxHealth();
        var tm = MoveTimings.of("frost_giant", "quake", null);
        helper.runAfterDelay(2, () -> {
            m.forceTarget(golem);
            T.check(m.moveGoal().force("quake"), "地割りが無い");
        });
        helper.runAfterDelay(2 + tm.windup() + tm.active() + 4, () -> {
            T.check(golem.getHealth() < max, "地割りが当たらない");
            m.discard();
            helper.succeed();
        });
    }
}
