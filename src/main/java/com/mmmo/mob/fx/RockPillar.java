package com.mmmo.mob.fx;

import com.mmmo.core.Scheduler;
import com.mmmo.quest.Scenes;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * 地面から突き出る地層の柱(台地豺の技。2026-12-24)。赤い台地の地層と同じ順に積んだブロックの表示が、下から伸びて、少し止まり、沈む。
 * 当たりは無い(傷は技の側で当てる)。途中で保存された残りは、読み込みの時に消える(Scenes.TAG)。
 */
public final class RockPillar {

    /** 伸びる長さ・止まる長さ・沈む長さ(tick)。 */
    public static final int RISE = 3, HOLD = 12, SINK = 6;
    private static final Block[] LAYERS = {Blocks.RED_SANDSTONE, Blocks.ORANGE_TERRACOTTA, Blocks.RED_TERRACOTTA, Blocks.BROWN_TERRACOTTA};

    private RockPillar() {}

    private static ListTag floats(float... v) {
        ListTag l = new ListTag();
        for (float f : v) l.add(FloatTag.valueOf(f));
        return l;
    }

    /** 高さ height・幅 width の柱を立てる(上の段は硬い蓋で、少し張り出す)。 */
    public static void raise(ServerLevel level, Vec3 at, float height, float width, float yaw) {
        List<Display.BlockDisplay> parts = new ArrayList<>();
        int n = LAYERS.length;
        for (int i = 0; i < n; i++) {
            Display.BlockDisplay e = EntityType.BLOCK_DISPLAY.create(level);
            if (e == null) return;
            float w = width * (i == n - 1 ? 1.1F : 1F - 0.13F * i), h = height / n;
            CompoundTag tag = new CompoundTag(), tr = new CompoundTag();
            tag.put("block_state", NbtUtils.writeBlockState(LAYERS[i].defaultBlockState()));
            tr.put("translation", floats(-w / 2, h * i, -w / 2));
            tr.put("scale", floats(w, h, w));
            tr.put("left_rotation", floats(0, 0, 0, 1));
            tr.put("right_rotation", floats(0, 0, 0, 1));
            tag.put("transformation", tr);
            tag.putInt("teleport_duration", RISE);
            CompoundTag light = new CompoundTag();   // 地面の中から出るので、明るさは空の下の値に決める(中の暗さで真っ黒になる)
            light.putInt("sky", 15);
            light.putInt("block", 0);
            tag.put("brightness", light);
            e.load(tag);
            e.moveTo(at.x, at.y - height - 0.1, at.z, yaw + i * 9, 0F);
            e.addTag(Scenes.TAG);
            if (level.addFreshEntity(e)) parts.add(e);
        }
        Scheduler.later(level, 1, () -> parts.forEach(e -> e.setPos(at.x, at.y - 0.1, at.z)));
        Scheduler.later(level, RISE + HOLD, () -> parts.forEach(e -> e.setPos(at.x, at.y - height - 0.2, at.z)));
        Scheduler.later(level, RISE + HOLD + SINK, () -> parts.forEach(Display.BlockDisplay::discard));
    }
}
