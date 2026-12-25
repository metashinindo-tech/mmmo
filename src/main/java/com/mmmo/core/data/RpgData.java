package com.mmmo.core.data;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitFeelDefs;
import com.mmmo.combat.weapon.WeaponDefs;
import com.mmmo.core.balance.Baseline;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.mob.MobDefs;
import com.mmmo.mob.ai.MoveTimings;
import com.mmmo.npc.Dialogues;
import com.mmmo.npc.NpcDefs;
import com.mmmo.quest.QuestDefs;
import com.mmmo.skill.SkillDefs;
import com.mmmo.world.Spawner;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

import java.util.List;

/** data/mmmo/rpg/ を読む部品の一覧。新しい種類の JSON を足したら、ここに1行足す。 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class RpgData {

    public static final List<RpgJsonLoader<?>> LOADERS = List.of(
            Baseline.LOADER,
            HitFeelDefs.LOADER,
            WeaponDefs.LOADER,
            ClassDefs.LOADER,
            com.mmmo.playerclass.JobDefs.LOADER,
            com.mmmo.world.Regions.LOADER,
            com.mmmo.world.Gates.LOADER,
            com.mmmo.world.SiegeRoles.LOADER,
            SkillDefs.LOADER,
            MobDefs.LOADER,
            MoveTimings.LOADER,
            com.mmmo.mob.ai.BossStyle.LOADER,
            Spawner.LOADER,
            NpcDefs.LOADER,
            Dialogues.LOADER,
            QuestDefs.LOADER,
            com.mmmo.quest.QuestScene.LOADER,
            com.mmmo.world.DungeonDef.LOADER,
            com.mmmo.world.Explore.LOADER,
            com.mmmo.economy.Shops.LOADER,
            com.mmmo.desaria.Desarias.WISHES,
            com.mmmo.desaria.Desarias.PARTS,
            com.mmmo.craft.Crafting.MATERIALS,
            com.mmmo.craft.Crafting.RECIPES,
            com.mmmo.craft.Gathering.LOADER,
            com.mmmo.fishing.Fishing.LOADER,
            com.mmmo.world.event.WorldEvents.LOADER,
            com.mmmo.guild.Guild.LOADER,
            com.mmmo.economy.Peddlers.LOADER,
            com.mmmo.passive.Passives.DEFS,
            com.mmmo.skillboard.SkillBoard.LOADER,
            com.mmmo.npc.Affinity.LOADER,
            com.mmmo.tavern.CardTables.LOADER,
            com.mmmo.casino.Casino.LOADER,
            com.mmmo.loot.DropTable.LOADER
    );

    private RpgData() {}

    @SubscribeEvent
    public static void onReload(AddReloadListenerEvent event) {
        LOADERS.forEach(event::addListener);
    }
}
