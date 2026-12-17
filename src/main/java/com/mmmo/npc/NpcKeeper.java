package com.mmmo.npc;

import com.mmmo.Mmmo;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * NPC を定義の場所に1人ずつ立たせる。INTERVAL tick ごとに、区画が読み込まれている NPC だけ見て、居なければ出し、
 * 2人以上なら減らし、離れていたら戻す。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class NpcKeeper {

    public static final int INTERVAL = 100;
    /** この距離より離れていたら戻す。 */
    public static final double HOME_SLACK = 1.5;

    private NpcKeeper() {}

    @SubscribeEvent
    public static void onTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !com.mmmo.world.ModDimensions.isWorld(level) || level.getGameTime() % INTERVAL != 0) return;
        keep(level);
    }

    /** 全部の NPC を見る。出した数を返す。 */
    public static int keep(ServerLevel level) {
        int made = 0;
        for (var en : NpcDefs.LOADER.all().entrySet()) {
            ResourceLocation id = en.getKey();
            NpcDef d = en.getValue();
            BlockPos home = new BlockPos(d.x(), d.y(), d.z());
            if (!level.hasChunkAt(home)) continue;
            List<NpcEntity> found = level.getEntitiesOfClass(NpcEntity.class, new AABB(home).inflate(24), n -> n.npcId().equals(id.getPath()));
            if (found.isEmpty()) {
                NpcEntity n = NpcEntity.create(level, id.getPath(), d);
                n.moveTo(d.x() + 0.5, d.y(), d.z() + 0.5, d.yaw(), 0F);
                n.setYHeadRot(d.yaw());
                n.setYBodyRot(d.yaw());
                if (level.addFreshEntity(n)) made++;
                continue;
            }
            for (int i = 1; i < found.size(); i++) found.get(i).discard();
            NpcEntity n = found.get(0);
            if (n.distanceToSqr(d.x() + 0.5, d.y(), d.z() + 0.5) > HOME_SLACK * HOME_SLACK) n.teleportTo(d.x() + 0.5, d.y(), d.z() + 0.5);
        }
        return made;
    }
}
