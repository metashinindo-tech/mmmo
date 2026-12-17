package com.mmmo.client.casino;

import com.mmmo.Mmmo;
import com.mmmo.mob.MmmoMob;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.HashMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * カジノの机の上のミニチュアの魔物(③ 依頼者の決定: 机の上のミニチュアが走る・戦う)。本物の魔物の模型と動きを、世界に入れないクライアントだけの実体で小さく描く。
 * 実体は机と枠ごとに 1 つ覚え、出る魔物が変わったら作り直す。歩きの速さは外から決める(MmmoMob.miniatureTick)。頭の上の札は出ない。
 */
public final class Miniatures {

    private static final Map<String, MmmoMob> CACHE = new HashMap<>();

    private Miniatures() {}

    public static void reset() {
        CACHE.clear();
    }

    /** 机 table の枠 slot に立つ魔物 id のミニチュア(作れなければ null)。at = 机の場所(実体の居場所として覚えさせるだけ)。 */
    @Nullable
    public static MmmoMob get(Minecraft mc, int table, int slot, String id, Vec3 at) {
        String key = table + ":" + slot;
        MmmoMob e = CACHE.get(key);
        if (e != null && e.level() == mc.level && BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath().equals(id)) return e;
        CACHE.remove(key);
        if (mc.level == null) return null;
        Entity made = BuiltInRegistries.ENTITY_TYPE.get(Mmmo.id(id)).create(mc.level);
        if (!(made instanceof MmmoMob mob)) return null;
        mob.absMoveTo(at.x, at.y, at.z, 0F, 0F);
        mob.setNoAi(true);
        CACHE.put(key, mob);
        return mob;
    }

    /**
     * 今の場所(pose の原点 = 足元)に、高さか幅の大きい方が size ブロックになる大きさで描く。yaw = 向き(今の向きの中で、0 = +Z、-90 = +X)。
     * tilt = 横倒しの角度(度)。
     */
    public static void render(MmmoMob e, PoseStack pose, MultiBufferSource buf, int light, float size, float yaw, float tilt, float partial) {
        EntityRenderDispatcher d = Minecraft.getInstance().getEntityRenderDispatcher();
        float s = size / Math.max(e.getBbHeight(), e.getBbWidth());
        e.setYRot(yaw);
        e.yRotO = yaw;
        e.yBodyRot = e.yBodyRotO = yaw;
        e.yHeadRot = e.yHeadRotO = yaw;
        pose.pushPose();
        if (tilt != 0) pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(tilt));
        pose.scale(s, s, s);
        d.setRenderShadow(false);
        try {
            d.render(e, 0, 0, 0, yaw, partial, pose, buf, light);
        } finally {
            d.setRenderShadow(true);
        }
        pose.popPose();
    }
}
