package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.skill.SkillDef;
import com.mmmo.skill.SkillDefs;
import com.mmmo.skill.SkillRunner;
import com.mmmo.skill.fx.SkillFx;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 重さの点検(2026-12-23。普段の試験には入らない。-PauditLoad=<書き出す先> の時だけ)。
 * N 人が 1.5 秒ごとに乱数のスキルを使い、1 人につき 4 体の敵が襲う場で、サーバーの 1 刻みの長さと、送る演出の数を測る。
 */
@GameTestHolder("mmmo_audit")
@PrefixGameTestTemplate(false)
public class LoadAuditGameTests {
    private static final int[] PEOPLE = {4, 0, 1, 4, 8, 16};   // 最初の 4 は暖機
    private static final int QUIET = 200, BUSY = 800, EVERY = 30, MOBS = 4;

    private static long begin, last;

    private static void pre(ServerTickEvent.Pre e) {
        begin = System.nanoTime();
        inTick = true;
    }

    private static void post(ServerTickEvent.Post e) {
        last = System.nanoTime() - begin;
        inTick = false;
    }

    private static volatile boolean inTick;
    private static volatile String phaseName = "";
    /** 場面 → 呼んでいる所(本作の一番内側の行と、一番内側の行)→ 見た回数。 */
    private static final List<String> FULL = new java.util.concurrent.CopyOnWriteArrayList<>();
    private static final Map<String, Map<String, Integer>> SEEN = new java.util.concurrent.ConcurrentHashMap<>();

    /** サーバーのスレッドを 4 ミリ秒ごとに覗く。 */
    private static Thread sampler(Thread server) {
        Thread th = new Thread(() -> {
            while (!Thread.interrupted()) {
                try {
                    Thread.sleep(4);
                } catch (InterruptedException ex) {
                    return;
                }
                if (!inTick) continue;
                boolean slow = System.nanoTime() - begin > 400_000_000L;
                StackTraceElement[] st = server.getStackTrace();
                String mine = "-";
                for (StackTraceElement f : st) if (f.getClassName().startsWith("com.mmmo.") && !f.getClassName().contains("LoadAudit")) {
                    mine = f.getClassName().substring(9) + "." + f.getMethodName() + ":" + f.getLineNumber();
                    break;
                }
                if (slow && FULL.size() < 3) {
                    StringBuilder b = new StringBuilder();
                    for (StackTraceElement f : st) b.append("\n      ").append(f);
                    FULL.add(phaseName + b);
                }
                String top = st.length == 0 ? "" : st[0].getClassName() + "." + st[0].getMethodName(), mc = "";
                for (int i = st.length - 1, n = 0; i >= 0 && n < 9; i--) if (st[i].getClassName().startsWith("net.minecraft.") || st[i].getClassName().startsWith("net.neoforged.neoforge")) {
                    n++;
                    if (n >= 4) mc += ">" + st[i].getClassName().replaceAll(".*\\.", "") + "." + st[i].getMethodName();
                }
                SEEN.computeIfAbsent(phaseName + (slow ? " 長い刻み" : ""), k -> new java.util.concurrent.ConcurrentHashMap<>()).merge(mine + " | " + mc + " | " + top, 1, Integer::sum);
            }
        }, "load-audit-sampler");
        th.setDaemon(true);
        th.start();
        return th;
    }

    @GameTest(template = "empty", timeoutTicks = 2_000_000)
    public static void load(GameTestHelper helper) throws Exception {
        String out = System.getProperty("mmmo.audit.load", "");
        if (out.isEmpty()) {
            helper.succeed();
            return;
        }
        ServerLevel lv = helper.getLevel();
        Vec3 c = Vec3.atBottomCenterOf(helper.absolutePos(new net.minecraft.core.BlockPos(40, 0, 40)));
        for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) lv.setChunkForced(((int) c.x >> 4) + x, ((int) c.z >> 4) + z, true);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, LoadAuditGameTests::pre);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, LoadAuditGameTests::post);
        Thread sampler = sampler(Thread.currentThread());
        int[] sent = {0};
        SkillFx.spy = p -> sent[0]++;
        SkillFx.showSpy = p -> sent[0]++;
        List<ResourceLocation> ids = new ArrayList<>(SkillDefs.LOADER.all().keySet());
        ids.sort(null);
        Random rnd = new Random(7);
        List<ServerPlayer> ps = new ArrayList<>();
        List<String> rows = new ArrayList<>();
        int[] phase = {-1}, t = {0};
        double[] ms = new double[BUSY];
        double[] quiet = new double[QUIET];
        Map<String, double[]> slow = new HashMap<>();
        List<String> cast = new ArrayList<>();
        helper.onEachTick(() -> {
            if (phase[0] >= 0 && t[0] > 0) {
                double v = last / 1e6;
                if (t[0] <= QUIET) quiet[t[0] - 1] = v;
                else ms[t[0] - 1 - QUIET] = v;
                for (String s : cast) {
                    double[] a = slow.computeIfAbsent(s, k -> new double[2]);
                    a[0] = Math.max(a[0], v);
                    a[1]++;
                }
                cast.clear();
            }
            if (phase[0] < 0 || t[0] >= QUIET + BUSY) {
                if (phase[0] >= 0) {
                    double[] m = ms.clone(), q = quiet.clone();
                    Arrays.sort(m);
                    Arrays.sort(q);
                    int n = PEOPLE[phase[0]], ents = lv.getEntities((Entity) null, new AABB(c, c).inflate(70), e -> true).size();
                    rows.add(String.format("%d 人 敵 %d: 何もしない 平均 %.2f ms / スキル中 平均 %.2f・95%% %.2f・99%% %.2f・最大 %.1f ms、演出 %.1f 件/秒、物の数 %d", n, n * MOBS,
                            Arrays.stream(q).average().orElse(0), Arrays.stream(m).average().orElse(0), m[(int) (m.length * .95)], m[(int) (m.length * .99)], m[m.length - 1], sent[0] / (BUSY / 20.0), ents));
                    Mmmo.LOGGER.info("LOAD_AUDIT {}", rows.getLast());
                }
                for (Entity e : lv.getEntities((Entity) null, new AABB(c, c).inflate(70), e -> !(e instanceof ServerPlayer))) e.discard();
                for (ServerPlayer p : ps) p.discard();
                ps.clear();
                if (++phase[0] >= PEOPLE.length) {
                    sampler.interrupt();
                    rows.addAll(FULL);
                    SEEN.forEach((k, m) -> {
                        int sum = m.values().stream().mapToInt(i -> i).sum();
                        rows.add("覗いた " + k + " " + sum + " 回");
                        m.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(30).forEach(e -> rows.add(String.format("   %.1f%% %s", 100.0 * e.getValue() / sum, e.getKey())));
                    });
                    SkillFx.spy = null;
                    SkillFx.showSpy = null;
                    slow.entrySet().stream().sorted((a, b) -> Double.compare(b.getValue()[0], a.getValue()[0])).limit(25)
                            .forEach(e -> rows.add(String.format("  %s 最長の刻み %.1f ms(%d 回)", e.getKey(), e.getValue()[0], (int) e.getValue()[1])));
                    try {
                        Files.write(Path.of(out), rows);
                    } catch (java.io.IOException ex) {
                        Mmmo.LOGGER.error("書けない", ex);
                    }
                    helper.succeed();
                    phase[0] = Integer.MIN_VALUE / 2;
                    return;
                }
                t[0] = 0;
                phaseName = phase[0] + ":" + PEOPLE[phase[0]] + "人";
                sent[0] = 0;
                for (int i = 0; i < PEOPLE[phase[0]]; i++) {
                    ServerPlayer p = T.fakePlayer(helper, "load" + phase[0] + "_" + i);
                    double a = i * 2.4, r = 4 + i * 1.6;
                    Vec3 at = c.add(Math.cos(a) * r, 0, Math.sin(a) * r);
                    p.moveTo(at.x, at.y, at.z, rnd.nextFloat() * 360, 0);
                    p.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1024);
                    p.setHealth(1024);
                    lv.addNewPlayer(p);
                    ps.add(p);
                    for (int k = 0; k < MOBS; k++) {
                        LivingEntity g = (LivingEntity) BuiltInRegistries.ENTITY_TYPE.get(Mmmo.id(k % 2 == 0 ? "goblin" : "plains_wolf")).create(lv);
                        g.moveTo(at.x + Math.cos(k * 1.57) * 3, at.y, at.z + Math.sin(k * 1.57) * 3, 0, 0);
                        lv.addFreshEntity(g);
                        ((net.minecraft.world.entity.Mob) g).setTarget(p);
                        ((net.minecraft.world.entity.Mob) g).setPersistenceRequired();
                    }
                }
                return;
            }
            t[0]++;
            for (LivingEntity g : lv.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, new AABB(c, c).inflate(70))) if (g.getHealth() < g.getMaxHealth()) g.setHealth(g.getMaxHealth());
            if (t[0] > QUIET) for (int i = 0; i < ps.size(); i++) if ((t[0] + i * 7) % EVERY == 0) {
                ServerPlayer p = ps.get(i);
                p.setHealth(p.getMaxHealth());
                ResourceLocation id = ids.get(rnd.nextInt(ids.size()));
                SkillDef d = SkillDefs.of(id.getPath());
                if (d == null) continue;
                cast.add(id.getPath());
                try {
                    SkillRunner.start(p, d);
                } catch (RuntimeException ex) {
                    Mmmo.LOGGER.error("LOAD_AUDIT 失敗 {}", id, ex);
                }
            }
        });
    }
}
