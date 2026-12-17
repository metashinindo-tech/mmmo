package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.core.registry.ModItems;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.MoveTimings;
import com.mmmo.mob.kinds.AltarBoss;
import com.mmmo.world.Altars;
import com.mmmo.world.Continent;
import com.mmmo.world.EldaAltars;
import com.mmmo.world.EldaCaves;
import com.mmmo.world.Paths;
import com.mmmo.world.TravelPoints;
import com.mmmo.world.WorldLayout;
import com.mmmo.world.WorldShape;
import java.io.File;
import java.util.List;
import javax.imageio.ImageIO;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** グラシエの祭壇 3 と主 3(P4。依頼者の決定 2026-11-15: 雪豹の女王・氷背の大猿の王・買い手の代理人)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class GlacierAltarGameTests {

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        try {
            for (EldaAltars.Altar a : EldaAltars.GLACIE) {
                int f = EldaAltars.floorY(a);
                ImageIO.write(SilvaraGameTests.iso(a.x(), a.z(), a.r() + 2, f - 6, f + 16, false, 6), "png", new File(dir, "altar_" + a.id() + ".png"));
            }
        } catch (Exception e) {
            Mmmo.LOGGER.warn("祭壇の絵を書けない: {}", e.toString());
        }
    }

    /** グラシエの中で、拠点・道・狩場・洞窟から離れ、一番近いグラシエの転移地点から祭壇へ歩いて行け、ボスの所から祭壇へ行ける。広場は平ら。 */
    @GameTest(template = "empty", timeoutTicks = 3000)
    public static void glacieAltarsAreBuilt(GameTestHelper helper) {
        render();
        T.check(EldaAltars.GLACIE.size() == 3, "祭壇の数");
        for (EldaAltars.Altar a : EldaAltars.GLACIE) {
            T.check(Continent.regionAt(a.x(), a.z()) == Continent.Region.GLACIE, a.id() + " がグラシエの外");
            for (WorldLayout.Site s : WorldLayout.SITES) T.check(s.dist(a.x(), a.z()) > s.radius() + s.blend() + a.r() + 4, a.id() + " が拠点 " + s.id() + " に近い");
            for (WorldLayout.Road r : WorldLayout.ROADS) T.check(r.dist(a.x(), a.z()) > a.r() + 4, a.id() + " が道に重なる");
            for (WorldLayout.Zone z : WorldLayout.ZONES) T.check(Math.hypot(a.x() - z.x(), a.z() - z.z()) > z.radius() + a.r(), a.id() + " が狩場 " + z.id() + " に重なる");
            for (EldaCaves.Cave c : EldaCaves.EVERY)
                T.check(a.x() + a.r() < c.x0() || c.x1() < a.x() - a.r() || a.z() + a.r() < c.z0() || c.z1() < a.z() - a.r(), a.id() + " が洞窟 " + c.id() + " に重なる");
            int[] al = EldaAltars.altar(a), bs = EldaAltars.bossSpot(a);
            T.check(WorldShape.open(bs[0], bs[1], bs[2]), a.id() + " のボスの出る所に立てない");
            TravelPoints.Point near = null;
            for (TravelPoints.Point tp : TravelPoints.PLAZAS)
                if (Continent.regionAt(tp.x(), tp.z()) == Continent.Region.GLACIE && (near == null || tp.dist(a.x(), a.z()) < near.dist(a.x(), a.z()))) near = tp;
            T.check(near != null && Paths.walk(new BlockPos(near.x(), near.y(), near.z() + 1), al[0], al[2], 2) >= 0, near + " から " + a.id() + " の祭壇へ歩いて行けない");
            T.check(Paths.walk(new BlockPos(bs[0], bs[1], bs[2]), al[0], al[2], 2) >= 0, a.id() + " のボスの所から祭壇へ歩いて行けない");
            int f = EldaAltars.floorY(a), bumps = 0;
            for (int dx = -10; dx <= 10; dx += 2) for (int dz = -8; dz <= 8; dz += 2) if (WorldShape.standY(a.x() + dx, a.z() + dz) != f + 1 && Math.abs(dx) + Math.abs(dz) > 3) bumps++;
            T.check(bumps <= 12, a.id() + " の広場が平らでない: " + bumps);
        }
        helper.succeed();
    }

    /** 祭壇の主は登録があり、技の時刻が表にあり、半分を切ると第二形態。 */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void glacieAltarBosses(GameTestHelper helper) {
        List<EntityType<? extends AltarBoss>> types = List.of(ModEntityTypes.SNOW_LEOPARD_QUEEN.get(), ModEntityTypes.ICE_APE_KING.get(), ModEntityTypes.COIN_AGENT.get());
        int[] n = {8, 6, 8};
        for (int i = 0; i < types.size(); i++) {
            EldaAltars.Altar al = EldaAltars.GLACIE.get(i);
            T.check(al.boss().equals(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(types.get(i)).getPath()), al.id() + " の主");
            AltarBoss b = helper.spawnWithNoFreeWill(types.get(i), 2.5F + i * 4, 2F, 3.5F);
            b.setMobLevel(40);
            b.applyStats(true);
            T.check(b.moveGoal().moves().size() == n[i], b.kindId() + " の技の数: " + b.moveGoal().moves().size());
            for (Move m : b.moveGoal().moves()) T.check(MoveTimings.of(b.kindId(), m.anim(), null) != null, b.kindId() + " の " + m.id + " の時刻が表に無い");
            double base = b.getAttributeValue(Attributes.MOVEMENT_SPEED);
            b.setHealth(b.getMaxHealth() * 0.45F);
            int k = i;
            helper.runAfterDelay(3, () -> T.check(b.phase() == 2 && b.getAttributeValue(Attributes.MOVEMENT_SPEED) > base, types.get(k) + " が第二形態にならない"));
        }
        helper.runAfterDelay(10, helper::succeed);
    }

    /** 祭壇の近くで呼ぶと主がボスの出る所に現れる。1つの祭壇に 1 体だけ。離れていると呼べない(エルダの altarSummonsOnce と同じ確かめ方)。 */
    @GameTest(template = "empty", timeoutTicks = 2400)   // 遠くの祭壇の地形の生成を待つ(重い時は 30 秒で足りなかった: 2026-11-21)
    public static void glacieAltarSummons(GameTestHelper helper) {
        net.minecraft.server.level.ServerLevel lv = helper.getLevel();
        ServerPlayer p = T.fakePlayer(helper, "glacie_altar");
        for (EldaAltars.Altar a : EldaAltars.GLACIE) {
            int[] bs = EldaAltars.bossSpot(a);
            net.minecraft.world.level.ChunkPos cp = new net.minecraft.world.level.ChunkPos(bs[0] >> 4, bs[2] >> 4);
            lv.getChunkSource().addRegionTicket(net.minecraft.server.level.TicketType.FORCED, cp, 3, cp);
        }
        helper.succeedWhen(() -> {
            for (EldaAltars.Altar a : EldaAltars.GLACIE) {
                int[] bs = EldaAltars.bossSpot(a);
                if (!lv.isPositionEntityTicking(new BlockPos(bs[0], bs[1], bs[2]))) throw new net.minecraft.gametest.framework.GameTestAssertException(a.id() + " の区画を読み込み中");
            }
            for (EldaAltars.Altar a : EldaAltars.GLACIE) {
                int[] al = EldaAltars.altar(a), bs = EldaAltars.bossSpot(a);
                p.moveTo(al[0] + 0.5 + 20, al[1], al[2] + 0.5);
                T.check(Altars.summon(lv, p, a) == Altars.Result.FAR, a.id() + " を離れた所から呼べた");
                p.moveTo(al[0] + 0.5, al[1], al[2] + 2.5);
                Altars.Result r = Altars.summon(lv, p, a);
                T.check(r == Altars.Result.OK, a.id() + " で呼べない: " + r);
                AltarBoss b = Altars.bossOf(lv, a);
                T.check(b != null && b.kindId().equals(a.boss()) && a.id().equals(b.altar()), a.id() + " の主が違う: " + b);
                T.check(Altars.summon(lv, p, a) == Altars.Result.BUSY, a.id() + " で 2 体目を呼べた");
                b.discard();
                net.minecraft.world.level.ChunkPos cp = new net.minecraft.world.level.ChunkPos(bs[0] >> 4, bs[2] >> 4);
                lv.getChunkSource().removeRegionTicket(net.minecraft.server.level.TicketType.FORCED, cp, 3, cp);
            }
        });
    }

    /** ボスカード: 3 体のカードはジョーカー・決まった 2 行・元の主。固有効果(背後の傷・近くの相手の鈍化・所持金)。 */
    @GameTest(template = "empty")
    public static void glacieBossCards(GameTestHelper helper) {
        for (String boss : List.of(com.mmmo.loot.GlacieBossCards.LEOPARD, com.mmmo.loot.GlacieBossCards.APE, com.mmmo.loot.GlacieBossCards.AGENT)) {
            com.mmmo.loot.CardData c = com.mmmo.loot.BossCards.create(boss);
            T.check(com.mmmo.loot.BossCards.known(boss) && c.joker() && c.boss().equals(boss) && c.lines().equals(com.mmmo.loot.GlacieBossCards.LINES.get(boss)), boss + " のカード: " + c);
            T.check(com.mmmo.loot.BossCards.of(List.of(c)).equals(java.util.Set.of(boss)), boss + " を数えない");
        }
        // 向き 0 = +z を向く。後ろ(−z)は背後、前(+z)は背後でない
        T.check(com.mmmo.loot.GlacieBossCards.fromBehind(0F, 0, -2) && !com.mmmo.loot.GlacieBossCards.fromBehind(0F, 0, 2), "背後の判定(向き 0)");
        T.check(com.mmmo.loot.GlacieBossCards.fromBehind(90F, 2, 0) && !com.mmmo.loot.GlacieBossCards.fromBehind(90F, -2, 0), "背後の判定(向き 90)");
        T.check(com.mmmo.loot.GlacieBossCards.leopardMult(true) > 1F && com.mmmo.loot.GlacieBossCards.leopardMult(false) == 1F, "背後の倍率");

        ServerPlayer p = com.mmmo.gametest.T.fakePlayer(helper, "glaciecard");
        p.getInventory().clearContent();
        com.mmmo.playerclass.Progression.set(p, com.mmmo.playerclass.PlayerRpg.NEW);
        com.mmmo.playerclass.Progression.assignClass(p, com.mmmo.playerclass.ClassDefs.WARRIOR);
        com.mmmo.playerclass.Progression.setLevel(p, 10);
        p.getInventory().selected = 0;
        T.check(com.mmmo.loot.GlacieBossCards.velScale(p) == 1.0, "カード無しで所持金が増える");
        p.getInventory().setItem(0, cardGear(com.mmmo.loot.GlacieBossCards.AGENT));
        com.mmmo.playerclass.Progression.applyStats(p, false);
        T.check(com.mmmo.loot.GlacieBossCards.velScale(p) > 1.0, "代理人のカードで所持金が増えない");
        p.getInventory().setItem(0, cardGear(com.mmmo.loot.GlacieBossCards.APE));
        com.mmmo.playerclass.Progression.applyStats(p, false);
        T.check(com.mmmo.loot.GlacieBossCards.velScale(p) == 1.0, "外したカードが効いている");
        net.minecraft.world.entity.monster.Zombie z = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(2, 2, 1));
        p.moveTo(z.getX(), z.getY(), z.getZ() + 2);
        p.invulnerableTime = 0;
        // 偽のプレイヤーは傷を受けないので、受けた時の処理を直に呼ぶ
        T.check(com.mmmo.loot.GlacieBossCards.chill(p, p.damageSources().mobAttack(z)) && z.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN), "大猿の王のカードで相手が鈍らない");
        z.removeAllEffects();
        z.moveTo(z.getX(), z.getY(), z.getZ() - 8);
        T.check(!com.mmmo.loot.GlacieBossCards.chill(p, p.damageSources().mobAttack(z)), "遠くの相手が鈍った");
        helper.succeed();
    }

    private static net.minecraft.world.item.ItemStack cardGear(String boss) {
        net.minecraft.world.item.ItemStack s = com.mmmo.loot.GearGen.plain(ModItems.SPEAR.get(), 5);
        s.set(com.mmmo.core.registry.ModDataComponents.GEAR, com.mmmo.loot.Gear.data(s).withEnhance(5, 0).withCard(java.util.Optional.of(com.mmmo.loot.BossCards.create(boss))));
        return s;
    }
}
