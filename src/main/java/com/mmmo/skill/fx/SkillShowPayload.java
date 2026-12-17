package com.mmmo.skill.fx;

import com.mmmo.Mmmo;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * スキルごとの自作エフェクト(サーバー → 近くの人。依頼者の指示 2026-11-20「全スキルのエフェクトを自作して凝って」)。
 * skill = スキルの ID、effect = 効果の種類(組み立てが無い時の形の選び方)、entity = 使った人(付いて回る演出)、
 * lead = 動きの始まりから効果が出るまでの tick(構えの演出)、hits = 連撃の当たりの、効果が出た時からの tick(動きの表の hits。演出を剣の頂点に合わせる)。
 */
public record SkillShowPayload(String skill, String effect, int entity, double x, double y, double z, float yaw, float pitch,
                               float radius, float angle, float forward, float lunge, int color, boolean ultimate, int lead, int[] hits) implements CustomPacketPayload {

    public static final Type<SkillShowPayload> TYPE = new Type<>(Mmmo.id("skill_show"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SkillShowPayload> CODEC = new StreamCodec<>() {
        @Override
        public SkillShowPayload decode(RegistryFriendlyByteBuf buf) {
            String skill = buf.readUtf(64), effect = buf.readUtf(32);
            int entity = buf.readVarInt();
            double x = buf.readDouble(), y = buf.readDouble(), z = buf.readDouble();
            float yaw = buf.readFloat(), pitch = buf.readFloat(), radius = buf.readFloat(), angle = buf.readFloat(), forward = buf.readFloat(), lunge = buf.readFloat();
            int color = buf.readInt();
            boolean ult = buf.readBoolean();
            int lead = buf.readVarInt();
            int n = Math.min(64, buf.readVarInt());
            int[] hits = new int[n];
            for (int i = 0; i < n; i++) hits[i] = buf.readVarInt();
            return new SkillShowPayload(skill, effect, entity, x, y, z, yaw, pitch, radius, angle, forward, lunge, color, ult, lead, hits);
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, SkillShowPayload p) {
            buf.writeUtf(p.skill, 64);
            buf.writeUtf(p.effect, 32);
            buf.writeVarInt(p.entity);
            buf.writeDouble(p.x);
            buf.writeDouble(p.y);
            buf.writeDouble(p.z);
            buf.writeFloat(p.yaw);
            buf.writeFloat(p.pitch);
            buf.writeFloat(p.radius);
            buf.writeFloat(p.angle);
            buf.writeFloat(p.forward);
            buf.writeFloat(p.lunge);
            buf.writeInt(p.color);
            buf.writeBoolean(p.ultimate);
            buf.writeVarInt(p.lead);
            buf.writeVarInt(p.hits.length);
            for (int h : p.hits) buf.writeVarInt(h);
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
