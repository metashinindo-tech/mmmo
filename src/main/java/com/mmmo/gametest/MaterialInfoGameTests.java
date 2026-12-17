package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.craft.Crafting;
import com.mmmo.craft.MaterialInfoPayload;
import io.netty.buffer.Unpooled;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 生産の素材の説明(2026-11-22): 全部の素材が載り、送って戻しても同じ。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class MaterialInfoGameTests {

    @GameTest(template = "empty")
    public static void materialInfoCoversAll(GameTestHelper helper) {
        MaterialInfoPayload p = Crafting.materialInfo();
        T.check(p.entries().size() == Crafting.MATERIALS.all().size() && !p.entries().isEmpty(), "素材の数: " + p.entries().size());
        T.check(p.entries().stream().anyMatch(e -> e.item().equals("mmmo:quartz_gem")) && p.entries().stream().anyMatch(e -> e.item().startsWith("#")), "石英かタグの素材が無い");
        // 鉄の鉱脈の石英は 60%(依頼者の指示 2026-11-27)
        T.check(com.mmmo.craft.Gathering.LOADER.get(com.mmmo.Mmmo.id("iron_vein")).drops().stream().anyMatch(d -> d.item().toString().equals("mmmo:quartz_gem") && d.chance() >= 0.6), "鉄の鉱脈の石英の確率");
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        MaterialInfoPayload.CODEC.encode(buf, p);
        MaterialInfoPayload back = MaterialInfoPayload.CODEC.decode(buf);
        T.check(back.entries().equals(p.entries()), "送って戻すと変わる");
        helper.succeed();
    }
}
