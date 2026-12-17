package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.mob.MmmoMob;
import com.mmmo.core.balance.MobRole;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;

/**
 * ボスを倒すまでの時間(2026-11-30。依頼者の決定「レア装備」「約 2 分」の確かめ)。
 * 型のあるボス(レイド以外の全部)ごとに 1 件。一人のプレイヤーがレア装備の実際の火力(表の火力 × 役の real_dps)で、
 * 10 tick ごとに周りを回りながら打ち続ける。実際に倒れるまでの時間(形態・守り・無敵・持ち味の正面の守りなどが全部入る)を測り、
 * 当て続けられる割合 UPTIME で割った値を、遊んだ時の時間の見込みとする。
 * 見込みが目標(ttk × outsideHp ÷ UPTIME。外の地域で約 2 分、リーフェで約 80 秒)の ±TOLERANCE に入らないボスは失敗にする。
 */
@GameTestHolder(Mmmo.MOD_ID)
public class BossTimeGameTests {

    /** 当て続けられる時間の割合(p4-balance の「ボスの体力を実際の火力から」)。 */
    public static final double UPTIME = 0.55;
    /** 目標からのずれの許し。 */
    public static final double TOLERANCE = 0.3;
    /** 打つ間隔(tick)。 */
    public static final int HIT_EVERY = 10;
    /** 打つ人の立ち位置の数(周りを回る)。 */
    public static final int SIDES = 8;
    public static final int MAX_TICKS = 4000;
    /**
     * 仕掛けで傷の入り方が変わるボス(この試験の打ち方では遊び方を真似できない。時間は記録だけして判定しない):
     * 灰の不死鳥(灰になったら頁を壊す)、楽団の指揮者(楽団を倒すまで傷を受けない)、蛾の群れ(群れより女王を狙う)、
     * 影絵の人形(光で暴くまで打てない。暴ける間が乱数で変わり、125 秒の回と 166 秒の回があった: 2026-12-09)。
     */
    public static final java.util.Set<String> GIMMICK = java.util.Set.of("ash_phoenix", "orchestra_conductor", "moth_swarm", "shadow_puppet");

    @GameTestGenerator
    public static Collection<TestFunction> bossTime() {
        // 試験を作る時はまだデータを読んでいない: 型の JSON の名前を MOD の中から直に並べる
        List<TestFunction> out = new ArrayList<>();
        List<ResourceLocation> ids = new ArrayList<>();
        java.nio.file.Path dir = net.neoforged.fml.ModList.get().getModFileById(Mmmo.MOD_ID).getFile().findResource("data", Mmmo.MOD_ID, "rpg", "boss_styles");
        try (var files = java.nio.file.Files.list(dir)) {
            files.map(f -> f.getFileName().toString()).filter(f -> f.endsWith(".json")).sorted()
                    .forEach(f -> ids.add(Mmmo.id(f.substring(0, f.length() - 5))));
        } catch (java.io.IOException e) {
            throw new RuntimeException(e);
        }
        for (ResourceLocation id : ids)
            out.add(new TestFunction("boss_time", "bosstime_" + id.getPath(), Mmmo.MOD_ID + ":empty", MAX_TICKS, 0L, true, h -> run(h, id)));
        return out;
    }

    private static void run(GameTestHelper helper, ResourceLocation id) {
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(id);
        T.check(type != null, id + ": 実体の種類が無い");
        MmmoMob m = (MmmoMob) helper.spawn(type, 7.5F, 2F, 7.5F);
        m.setMobLevel(m.def().level());   // 出る時のレベル(定義の値)
        Player p = helper.makeMockPlayer(GameType.SURVIVAL);
        p.setInvulnerable(true);
        int level = m.mobLevel();
        double dps = Baseline.playerDps(level) * Baseline.data().role(MobRole.BOSS).realDps();
        float per = (float) (dps * HIT_EVERY / 20.0);
        // 目標は体力の倍(定義の hpScale。中ボス 0.6 など、意図して短く・長くしたボス)も掛ける
        double target = Baseline.data().role(MobRole.BOSS).ttk() * Baseline.outsideHp(level) * m.def().hpScale() / UPTIME;
        boolean gimmick = GIMMICK.contains(id.getPath());
        float maxHp = m.getMaxHealth();
        int[] n = {0};
        long[] dead = {-1};
        boolean[] told = {false};
        helper.onEachTick(() -> {
            if (dead[0] >= 0) return;
            if (!m.isAlive() || m.isRemoved()) {
                dead[0] = helper.getTick();
                return;
            }
            if (helper.getTick() % HIT_EVERY != 0) return;
            double ang = Math.PI * 2 * (n[0]++ % SIDES) / SIDES, r = m.getBbWidth() * 0.5 + 2;
            p.moveTo(m.getX() + Math.cos(ang) * r, m.getY(), m.getZ() + Math.sin(ang) * r);
            m.invulnerableTime = 0;
            m.hurt(m.damageSources().playerAttack(p), per);
        });
        helper.succeedWhen(() -> {
            if (gimmick && helper.getTick() >= MAX_TICKS - 2) {
                if (!told[0]) Mmmo.LOGGER.info("BOSSTIME {} 仕掛けのボス: 打ち続けても {} tick で体力 {}/{}", id.getPath(), helper.getTick(), Math.round(m.getHealth()), Math.round(maxHp));
                told[0] = true;
                return;
            }
            T.check(dead[0] >= 0, id.getPath() + ": 倒れない(体力 " + Math.round(m.getHealth()) + "/" + Math.round(maxHp) + "、" + helper.getTick() + " tick)");
            double sec = dead[0] / 20.0 / UPTIME;
            if (!told[0]) Mmmo.LOGGER.info("BOSSTIME {} lv{} hp{} 実測{}秒 見込み{}秒 目標{}秒", id.getPath(), level, Math.round(maxHp),
                    Math.round(dead[0] / 20.0), Math.round(sec), Math.round(target));
            told[0] = true;
            T.check(gimmick || Math.abs(sec / target - 1) <= TOLERANCE, id.getPath() + ": 倒すまで約 " + Math.round(sec) + " 秒(目標 " + Math.round(target) + " 秒、Lv" + level + "、体力 " + Math.round(maxHp) + ")");
        });
    }
}
