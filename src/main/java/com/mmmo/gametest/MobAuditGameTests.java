package com.mmmo.gametest;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mmmo.Mmmo;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.MoveTiming;
import com.mmmo.mob.fx.TelegraphPayload;
import com.mmmo.mob.fx.Telegraphs;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 敵の技の点検(2026-12-23。普段の試験では走らない: 名前空間が mmmo_audit。走らせ方は docs/notes/p4-audit.md の第 9 回)。
 * 全部の敵に全部の技を出させ、周りに並べた動かない的(人の幅)のどれに、いつ、いくつ傷が入ったかと、その技が出した予兆を 1 行の JSON に書く。
 */
@GameTestHolder("mmmo_audit")
@PrefixGameTestTemplate(false)
public class MobAuditGameTests {

    private static final int LANES = 6, GAP = 320, RINGS_MAX = 5;
    private static final double[] RINGS = {1.6, 3.2, 5, 8, 12};
    private static final float HP = 1000F;

    /** 持ち主ごとの予兆(この試験の間だけ聞く)。 */
    public static final Map<Integer, List<Object[]>> SEEN = new HashMap<>();

    /** 点検の最中か(普段の試験では聞かない)。 */
    public static boolean on;

    private static final class Lane {
        int kind = -1, move = -1, t, wait;
        Vec3 c;
        MmmoMob mob;
        List<String> ids = new ArrayList<>();
        final List<Villager> dummies = new ArrayList<>();
        JsonArray hits;
        JsonObject row;
        MoveTiming tm;
        Villager target;
        final Set<Integer> spawned = new HashSet<>();
        TelegraphPayload lastTele;
        boolean started;
        long startedAt;
    }

    @GameTest(template = "empty", timeoutTicks = 2_000_000)
    public static void allMoves(GameTestHelper helper) throws Exception {
        if (System.getProperty("mmmo.audit.out") == null) {   // 重さの点検だけの時
            helper.succeed();
            return;
        }
        on = true;
        ServerLevel lv = helper.getLevel();
        List<EntityType<?>> kinds = new ArrayList<>();
        String only = System.getProperty("mmmo.audit.only", "");
        for (EntityType<?> t : BuiltInRegistries.ENTITY_TYPE) {
            var key = BuiltInRegistries.ENTITY_TYPE.getKey(t);
            if (!key.getNamespace().equals(Mmmo.MOD_ID) || !only.isEmpty() && !List.of(only.split(",")).contains(key.getPath())) continue;
            try {
                Entity e = t.create(lv);
                if (e instanceof MmmoMob) kinds.add(t);
                if (e != null) e.discard();
            } catch (RuntimeException ex) {
                Mmmo.LOGGER.warn("点検: {} を作れない", key, ex);
            }
        }
        Path out = Path.of(System.getProperty("mmmo.audit.out", "/tmp/mob_audit.jsonl"));
        Writer w = Files.newBufferedWriter(out, StandardCharsets.UTF_8);
        BlockPos o = helper.absolutePos(new BlockPos(0, 0, 0));
        List<Lane> lanes = new ArrayList<>();
        int[] next = {0}, done = {0};
        for (int i = 0; i < Math.min(LANES, kinds.size()); i++) {
            Lane l = new Lane();
            l.c = new Vec3(o.getX() + 0.5 + (i + 1) * GAP, o.getY(), o.getZ() + 0.5 + GAP);
            int cx = (int) l.c.x >> 4, cz = (int) l.c.z >> 4;
            for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
                lv.setChunkForced(cx + x, cz + z, true);
                lv.getChunk(cx + x, cz + z);
            }
            lanes.add(l);
        }
        helper.onEachTick(() -> {
            boolean busy = false;
            for (Lane l : lanes) {
                try {
                    if (step(lv, l, kinds, next, w)) busy = true;
                } catch (Exception ex) {
                    Mmmo.LOGGER.error("点検が止まった {} {}", l.kind, l.move, ex);
                    clean(lv, l);
                    l.move++;
                }
            }
            if (!busy && done[0]++ == 0) {
                try {
                    w.close();
                } catch (java.io.IOException ignored) {}
                Mmmo.LOGGER.info("MOB_AUDIT_DONE 種類 {}", kinds.size());
                helper.succeed();
            }
        });
    }

    private static void clean(ServerLevel lv, Lane l) {
        for (Entity e : lv.getEntities((Entity) null, new AABB(l.c, l.c).inflate(60, 40, 60), e -> true)) e.discard();
        l.dummies.clear();
        l.mob = null;
    }

    private static JsonArray p(Vec3 v, Vec3 c) {
        JsonArray a = new JsonArray();
        a.add(r(v.x - c.x));
        a.add(r(v.y - c.y));
        a.add(r(v.z - c.z));
        return a;
    }

    private static double r(double v) {
        return Math.round(v * 100) / 100.0;
    }

    /** 1 刻み。仕事が残っていれば true。 */
    private static boolean step(ServerLevel lv, Lane l, List<EntityType<?>> kinds, int[] next, Writer w) throws java.io.IOException {
        if (l.kind < 0 || l.move >= l.ids.size() * 2) {   // 次の敵
            clean(lv, l);
            if (next[0] >= kinds.size()) {
                l.kind = Integer.MAX_VALUE;
                l.move = -1;
                l.ids = List.of();
                return false;
            }
            l.kind = next[0]++;
            l.move = 0;
            MmmoMob probe = (MmmoMob) kinds.get(l.kind).create(lv);
            l.ids = new ArrayList<>();
            for (Move m : probe.moveGoal().moves()) l.ids.add(m.id);
            probe.discard();
            l.wait = 0;
            return true;
        }
        if (l.kind == Integer.MAX_VALUE) return false;
        if (l.mob == null) {   // 場を作る(技ごとに新しい敵)。偶数 = 近い相手、奇数 = 間合いの端の相手
            clean(lv, l);
            MmmoMob m = (MmmoMob) kinds.get(l.kind).create(lv);
            m.moveTo(l.c.x, l.c.y, l.c.z, 0F, 0F);
            m.setPersistenceRequired();
            lv.addFreshEntity(m);
            l.mob = m;
            Move mv = m.moveGoal().moves().stream().filter(x -> x.id.equals(l.ids.get(l.move / 2))).findFirst().orElse(null);
            if (mv == null) {
                l.move++;
                return true;
            }
            double s = m.sizeScale(), far = Math.max(1.5 + m.getBbWidth() / 2, Math.min(mv.reach(m) * s * 0.85, 16)), near = Math.min(far, 1.4 + m.getBbWidth() / 2);
            double d = l.move % 2 == 0 ? near : far;
            l.target = dummy(lv, l, l.c.add(0, 0, d));
            for (int ri = 0; ri < RINGS_MAX; ri++) for (int k = 0; k < 8; k++) {
                double rr = RINGS[ri] + m.getBbWidth() / 2, a = Math.PI / 4 * k;
                Vec3 at = l.c.add(Math.sin(a) * rr, 0, Math.cos(a) * rr);
                if (at.distanceTo(l.target.position()) > 1.0 && (k != 0 || rr > d)) dummy(lv, l, at);   // 相手までの道の上は空ける
            }
            l.t = 0;
            l.started = false;
            l.hits = new JsonArray();
            l.lastTele = null;
            l.spawned.clear();
            l.row = new JsonObject();
            l.row.addProperty("mob", m.kindId());
            l.row.addProperty("move", mv.id);
            l.row.addProperty("near", l.move % 2 == 0);
            l.row.addProperty("dist", r(d));
            l.row.addProperty("max", mv.reach(m));
            l.row.addProperty("scale", r(s));
            l.row.addProperty("width", r(m.getBbWidth()));
            l.row.addProperty("parry", mv.parryable());
            l.row.addProperty("grade", mv.grade().toString());
            l.tm = mv.timing(m);
            l.row.addProperty("w", l.tm.windup());
            l.row.addProperty("a", l.tm.active());
            l.row.addProperty("r", l.tm.recover());
            l.row.add("tele", new JsonArray());
            l.row.add("spawn", new JsonArray());
            l.row.add("path", new JsonArray());
            return true;
        }
        l.t++;
        MmmoMob m = l.mob;
        if (l.t < 3) {
            for (Entity e : lv.getEntities((Entity) null, new AABB(l.c, l.c).inflate(50, 30, 50), e -> true)) l.spawned.add(e.getId());
            m.setYRot(0F);
            m.yBodyRot = 0F;
            m.setHealth(m.getMaxHealth());
            return true;
        }
        if (!m.isAlive() || m.isRemoved()) {
            finish(l, w, "敵が消えた");
            return true;
        }
        if (l.t == 3) {
            m.forceTarget(l.target);
            m.moveGoal().force(l.ids.get(l.move / 2));
        }
        if (m.getTarget() != l.target) m.forceTarget(l.target);
        Move cur = m.moveGoal().current();
        if (!l.started) {
            if (cur != null && cur.id.equals(l.ids.get(l.move / 2))) {
                l.started = true;
                l.startedAt = l.t;
                l.tm = cur.timing(m);
                l.row.addProperty("w", l.tm.windup());
                l.row.add("from", p(m.position(), l.c));
                l.row.addProperty("yaw", r(m.getYRot()));
                l.row.addProperty("startDist", r(m.distanceTo(l.target)));
            } else {
                if (l.t > 60) finish(l, w, "技が始まらない");
                else if (l.t % 10 == 0) m.moveGoal().force(l.ids.get(l.move / 2));
                return true;
            }
        }
        int e = (int) (l.t - l.startedAt);
        // 予兆
        TelegraphPayload tp = Telegraphs.lastOf(m.getId());
        List<Object[]> seen = SEEN.remove(m.getId());
        if (seen != null) for (Object[] x : seen) {
            TelegraphPayload q = (TelegraphPayload) x[0];
            JsonObject j = new JsonObject();
            j.addProperty("t", e);
            j.addProperty("shape", q.area().shape().name());
            j.add("at", p(q.area().origin(), l.c));
            j.addProperty("yaw", r(q.area().yaw()));
            j.addProperty("a", r(q.area().a()));
            j.addProperty("b", r(q.area().b()));
            j.addProperty("ticks", q.ticks());
            j.addProperty("el", q.elapsed());
            l.row.getAsJsonArray("tele").add(j);
        }
        // 当たり
        for (Villager v : l.dummies) {
            v.setOnGround(true);   // 動かない(NoAI)と地面に居る事にならず、地を伝う揺れが当たらない
            float lost = HP - v.getHealth();
            if (lost > 0.01F) {
                JsonObject h = new JsonObject();
                h.addProperty("t", e);
                h.add("at", p(v.position(), l.c));
                h.addProperty("dmg", r(lost));
                if (v == l.target) h.addProperty("target", true);
                h.addProperty("from", v.getLastDamageSource() == null || v.getLastDamageSource().getDirectEntity() == null ? "-" : BuiltInRegistries.ENTITY_TYPE.getKey(v.getLastDamageSource().getDirectEntity().getType()).getPath());
                l.hits.add(h);
                v.setHealth(HP);
            }
            v.invulnerableTime = 0;
        }
        // 出てきた物(弾・手下)と、敵の道のり
        if (e % 2 == 0) l.row.getAsJsonArray("path").add(p(m.position(), l.c));
        for (Entity x : lv.getEntities((Entity) null, new AABB(l.c, l.c).inflate(50, 30, 50), x -> true)) if (l.spawned.add(x.getId())) {
            JsonObject j = new JsonObject();
            j.addProperty("t", e);
            j.addProperty("k", BuiltInRegistries.ENTITY_TYPE.getKey(x.getType()).getPath());
            j.add("at", p(x.position(), l.c));
            l.row.getAsJsonArray("spawn").add(j);
        }
        boolean over = cur == null || !cur.id.equals(l.ids.get(l.move / 2));
        if (over && !l.row.has("end")) l.row.addProperty("end", e);
        if (over && e > l.tm.windup() + l.tm.active() + 50 || e > 700) finish(l, w, null);
        return true;
    }

    private static void finish(Lane l, Writer w, String problem) throws java.io.IOException {
        if (problem != null) l.row.addProperty("problem", problem);
        l.row.add("hits", l.hits);
        synchronized (w) {
            w.write(l.row + "\n");
            w.flush();
        }
        l.mob = null;
        l.move++;
    }

    private static Villager dummy(ServerLevel lv, Lane l, Vec3 at) {
        Villager v = EntityType.VILLAGER.create(lv);
        v.moveTo(at.x, at.y, at.z, 180F, 0F);
        v.setNoAi(true);
        v.setSilent(true);
        v.setPersistenceRequired();
        v.getAttribute(Attributes.MAX_HEALTH).setBaseValue(HP);
        v.setHealth(HP);
        lv.addFreshEntity(v);
        l.dummies.add(v);
        return v;
    }
}
