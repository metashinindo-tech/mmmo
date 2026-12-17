package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.mob.kinds.AltarBoss;
import com.mmmo.mob.kinds.FistTwin;
import com.mmmo.world.Altars;
import com.mmmo.world.EldaAltars;
import com.mmmo.world.FistNight;
import com.mmmo.world.LeafeAltars;
import com.mmmo.world.MysticPlaces;
import com.mmmo.world.WorldShape;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 祭壇の主は昼か夜の決まった間だけ現れる(依頼者の決定 2026-11-28。捧げ物は廃止)。拳は剣の巨人の峡谷に夜だけ 2 体。
 * 時間の合う時に近くへ来ると 1 体だけ現れる・時間が違えば出ない・倒すとその時間はもう出ず、次の同じ時間に出る・
 * 時間が変わっても近くに人が居る間は残り、誰も居なければ去る。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class AltarTimeGameTests {

    /** 純関数と表: 全部の祭壇に昼か夜が決まっている(昼 9・夜 8)。 */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void altarTimesTable(GameTestHelper helper) {
        List<EldaAltars.Altar> all = Altars.all();
        T.check(all.size() == 18, "祭壇の数: " + all.size());
        int nights = 0;
        for (EldaAltars.Altar a : all) {
            T.check(Altars.NIGHT.containsKey(a.id()), a.id() + " の時間が無い");
            if (Altars.night(a)) nights++;
        }
        T.check(nights == 9 && Altars.NIGHT.size() == 18, "夜の祭壇の数: " + nights);
        T.check(Altars.period(0, false) == 0 && Altars.period(13000, true) == 1 && Altars.period(24000, false) == 2, "昼と夜の番号");
        T.check(Altars.canAppear(true, true, 5, null, false) && !Altars.canAppear(true, false, 4, null, false), "時間が合う時だけ");
        T.check(!Altars.canAppear(false, false, 4, 4L, false) && Altars.canAppear(false, false, 6, 4L, false), "倒した時間は出ず、次の同じ時間に出る");
        T.check(!Altars.canAppear(false, false, 4, null, true), "居る間は出ない");
        T.check(FistNight.canAppear(true, 3, 2, false) && !FistNight.canAppear(true, 3, 3, false) && !FistNight.canAppear(false, 3, 2, false), "拳の出る時");
        helper.succeed();
    }

    private static int count(ServerLevel lv, EldaAltars.Altar a, int[] c) {
        return lv.getEntitiesOfClass(AltarBoss.class, new AABB(c[0] - 80, c[1] - 40, c[2] - 80, c[0] + 80, c[1] + 40, c[2] + 80), b -> b.isAlive() && a.id().equals(b.altar())).size();
    }

    /** リーフェの祭壇(今の時間に合う方)で、時間で出る・倒すと出ない・時間が変わると近くに人が居る間だけ残る。 */
    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void altarAppearsByTime(GameTestHelper helper) {
        ServerLevel lv = helper.getLevel();
        ServerPlayer p = T.fakePlayer(helper, "altar_time");
        boolean night = lv.isNight();
        EldaAltars.Altar a = night ? LeafeAltars.WIND_HILL : LeafeAltars.SUN_POND;
        int[] bs = LeafeAltars.bossSpot(a), al = LeafeAltars.altar(a);
        net.minecraft.world.level.ChunkPos cp = new net.minecraft.world.level.ChunkPos(bs[0] >> 4, bs[2] >> 4);
        lv.getChunkSource().addRegionTicket(net.minecraft.server.level.TicketType.FORCED, cp, 3, cp);
        Altars.reset();
        helper.succeedWhen(() -> {
            if (!lv.isPositionEntityTicking(new BlockPos(bs[0], bs[1], bs[2]))) throw new GameTestAssertException(a.id() + " の区画を読み込み中");
            long per = Altars.period(lv.getDayTime(), night), now = lv.getGameTime();
            List<ServerPlayer> near = List.of(p);
            p.moveTo(al[0] + 0.5 + 60, al[1], al[2] + 0.5);
            Altars.tick(lv, night, per, now, near);
            T.check(count(lv, a, al) == 0, "遠くに居るのに現れた");
            p.moveTo(al[0] + 0.5 + 10, al[1], al[2] + 0.5);
            Altars.tick(lv, !night, per + 1, now, near);
            T.check(count(lv, a, al) == 0, "時間が違うのに現れた");
            Altars.tick(lv, night, per, now, near);
            T.check(count(lv, a, al) == 1, "時間が合うのに現れない");
            Altars.tick(lv, night, per, now, near);
            T.check(count(lv, a, al) == 1, "2 体目が現れた");
            // 時間が変わっても、近くに人が居れば残る。誰も居なければ去る(倒していないので、次の時間にまた出る)
            Altars.tick(lv, !night, per + 1, now, near);
            T.check(count(lv, a, al) == 1, "近くに人が居るのに去った");
            Altars.tick(lv, !night, per + 1, now, List.of());
            T.check(count(lv, a, al) == 0, "時間が変わって誰も居ないのに残った");
            // 倒すと、その時間はもう出ない。次の同じ時間に出る
            Altars.tick(lv, night, per, now, near);
            AltarBoss b = Altars.bossOf(lv, a);
            T.check(b != null, "また現れない");
            Altars.onDefeated(lv, a.id());
            b.discard();
            Altars.tick(lv, night, Altars.period(lv.getDayTime(), lv.isNight()), now, near);
            T.check(count(lv, a, al) == 0, "倒した時間にまた現れた");
            Altars.tick(lv, night, Altars.period(lv.getDayTime(), lv.isNight()) + 2, now, near);
            T.check(count(lv, a, al) == 1, "次の同じ時間に現れない");
            Altars.bossOf(lv, a).discard();
            Altars.reset();
            lv.getChunkSource().removeRegionTicket(net.minecraft.server.level.TicketType.FORCED, cp, 3, cp);
        });
    }

    /** 剣の巨人の峡谷: 夜に人が来ると拳が 2 つ現れて組む。2 つとも倒すとその夜は出ず、夜明けに誰も居なければ去る。 */
    @GameTest(template = "empty", timeoutTicks = 6000)   // 遠い峡谷の地形の生成を待つ
    public static void fistsAppearAtNight(GameTestHelper helper) {
        ServerLevel lv = helper.getLevel();
        ServerPlayer p = T.fakePlayer(helper, "fist_night");
        MysticPlaces.Place pl = FistNight.place();
        T.check(pl != null && pl.region() == com.mmmo.world.Continent.Region.CALM, "峡谷が無い");
        net.minecraft.world.level.ChunkPos cp = new net.minecraft.world.level.ChunkPos(pl.x() >> 4, pl.z() >> 4);
        lv.getChunkSource().addRegionTicket(net.minecraft.server.level.TicketType.FORCED, cp, 3, cp);
        FistNight.reset();
        helper.succeedWhen(() -> {
            int fx = pl.x() + FistNight.FEET[0][0], fz = pl.z() + FistNight.FEET[0][1], y = WorldShape.standY(fx, fz);
            if (!lv.isPositionEntityTicking(new BlockPos(fx, y, fz))) throw new GameTestAssertException("峡谷の区画を読み込み中");
            for (int[] ft : FistNight.FEET) {
                int qx = pl.x() + ft[0], qz = pl.z() + ft[1], qy = WorldShape.standY(qx, qz);
                T.check(WorldShape.open(qx, qy, qz), "拳の出る所に立てない: " + qx + ", " + qy + ", " + qz);
            }
            p.moveTo(pl.x() + 0.5 - 10, y, pl.z() + 0.5);
            long day = lv.getDayTime() / 24000L;
            FistNight.tick(lv, false, day, List.of(p));
            T.check(FistNight.current(lv).isEmpty(), "昼に拳が現れた");
            FistNight.tick(lv, true, day, List.of(p));
            
            List<FistTwin> fs = FistNight.current(lv);
            T.check(fs.size() == 2, "拳が 2 つでない: " + fs.size());
            FistNight.tick(lv, true, day, List.of(p));
            T.check(FistNight.current(lv).size() == 2, "拳が増えた");
            // 夜明け: 近くに人が居れば残る、居なければ去る
            FistNight.tick(lv, false, day, List.of(p));
            T.check(FistNight.current(lv).size() == 2, "近くに人が居るのに去った");
            FistNight.tick(lv, false, day, List.of());
            T.check(FistNight.current(lv).isEmpty(), "夜明けに誰も居ないのに残った");
            // 2 つとも倒すと、その夜はもう出ない
            FistNight.tick(lv, true, day, List.of(p));
            List<FistTwin> again = FistNight.current(lv);
            T.check(again.size() == 2, "また現れない");
            for (FistTwin f : again) {
                FistNight.onDied(lv, f.getUUID());
                f.discard();
            }
            FistNight.tick(lv, true, lv.getDayTime() / 24000L, List.of(p));
            T.check(FistNight.current(lv).isEmpty(), "倒した夜にまた現れた");
            FistNight.reset();
            lv.getChunkSource().removeRegionTicket(net.minecraft.server.level.TicketType.FORCED, cp, 3, cp);
        });
    }
}
