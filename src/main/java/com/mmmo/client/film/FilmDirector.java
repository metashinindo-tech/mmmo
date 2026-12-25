package com.mmmo.client.film;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mmmo.Mmmo;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * PV の撮影(開発用。配布 jar には入らない: build.gradle の jar は com/mmmo/gametest/** を外す)。
 * 起動: ./gradlew runFilm -PfilmScript=<台本の JSON>(build.gradle の film の run。-Dmmmo.film が無ければ何もしない)。
 * 台本の場面ごとに: 準備のコマンド → 地形の描画を待つ → ゲームの速さを落とし(tickRate)、カメラを台本の道筋で動かし、毎フレーム画面を PNG に書く。
 * 時刻はゲームの時刻(刻み + 刻みの途中)で測るので、書き出しが遅くても動きは崩れない(後で tools/film/cut.py が等間隔のコマへ並べ直す)。
 * 画面には触らない(キーは KeyMapping を中から押す)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class FilmDirector {

    private static final String PROP = "mmmo.film";
    /** 入ってから最初の場面までの待ち(実時間ミリ秒)、地形の描画を待つ上限。 */
    private static final long JOIN_WAIT = 20_000, PREP_MAX = 90_000;
    /** 撮影の安全: 時刻がこれだけ(実時間ミリ秒)進まなければ打ち切る、1 秒(ゲーム)あたりのコマの上限。 */
    private static final long STALL = 15_000;
    private static final double MAX_FRAMES_PER_SEC = 400;
    private static double lastT;
    private static long lastAdvance;

    private enum Phase { JOIN, PREP, RECORD, DONE }

    private static JsonObject script;
    private static Path out;
    private static Phase phase = Phase.JOIN;
    private static int shot = -1;
    private static long phaseStart = -1;
    private static JsonObject cur;
    private static long startTick;
    private static Vec3 anchor = Vec3.ZERO;
    private static float anchorYaw;
    private static int frame, nextDo;
    private static Writer times;
    private static Entity cam;
    private static float camYaw, camPitch, camRoll;
    /** drive: 他の MOD が前進の入力を止めても、乗り手の前進入力を台本で押し続ける(馬の撮影)。 */
    private static boolean driveForward;
    private static double camFov = 70;
    private static boolean hidePlayer;

    /** Epic Fight の試験版の注意(画面の右上の 2 行。HUD の層の外で描く)を消す。Epic Fight の RenderEngine.versionNotifier.visible。 */
    private static void hideTestingNote() {
        try {
            Object n = yesman.epicfight.client.events.engine.RenderEngine.getInstance().versionNotifier;
            java.lang.reflect.Field f = n.getClass().getDeclaredField("visible");
            f.setAccessible(true);
            f.setBoolean(n, false);
        } catch (ReflectiveOperationException | RuntimeException ex) {
            Mmmo.LOGGER.warn("FILM 試験版の注意を消せない", ex);
        }
    }
    private static net.minecraft.client.CameraType savedCamera;
    /** スキルボードを伸ばす撮影: 取れなかったマスと、枝の向きの乱数(毎回同じ形)。 */
    private static final java.util.Set<String> BOARD_SKIP = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static final java.util.Random BOARD_RAND = new java.util.Random(7);

    private static final ThreadPoolExecutor WRITER = new ThreadPoolExecutor(4, 4, 30, TimeUnit.SECONDS, new ArrayBlockingQueue<>(12),
            new ThreadPoolExecutor.CallerRunsPolicy());

    private FilmDirector() {}

    private static boolean on() {
        if (script != null) return true;
        String p = System.getProperty(PROP);
        if (p == null || p.isEmpty()) return false;
        try {
            script = JsonParser.parseString(Files.readString(Path.of(p), StandardCharsets.UTF_8)).getAsJsonObject();
            out = Path.of(str(script, "out", "C:/tools/mmmo-video/raw"));
            Files.createDirectories(out);
            Mmmo.LOGGER.info("FILM 台本 {}(場面 {})", p, script.getAsJsonArray("shots").size());
        } catch (Exception e) {
            Mmmo.LOGGER.error("FILM 台本を読めない {}", p, e);
            System.clearProperty(PROP);
            return false;
        }
        return true;
    }

    // ---- 進行(刻みごと)

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post e) {
        if (!on()) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer pl = mc.player;
        if (pl == null || mc.level == null) {
            if (phase != Phase.DONE) phaseStart = -1;
            return;
        }
        // 撮影のカメラは別の物なので、プレイヤー自身の移動の入力は読まれない(WASD が効かない)。drive の間は前進の入力を直接置く
        if (driveForward && phase == Phase.RECORD && pl.input != null) {
            pl.input.forwardImpulse = 1F;
            pl.input.up = true;
            pl.zza = 1F;
        }
        // カメラが別の物の間、クライアントは自分の位置を送らない(サーバーでは動いていない事になり、踏み込む技が当たらない)。代わりに送る(2026-12-23)
        if (mc.getCameraEntity() != pl && phase == Phase.RECORD && pl.getVehicle() == null) {
            pl.connection.send(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot(pl.getX(), pl.getY(), pl.getZ(), pl.getYRot(), pl.getXRot(), pl.onGround()));
        }
        long now = System.currentTimeMillis();
        if (phaseStart < 0) phaseStart = now;
        // 入った時に開く画面(一時停止する物)が残るとゲームの時刻が止まる: 撮影の間は閉じる
        if (mc.screen != null && phase != Phase.DONE && !ui() && (mc.screen.isPauseScreen() || mc.screen instanceof com.mmmo.client.ui.MmmoScreen)) {
            Mmmo.LOGGER.info("FILM 画面を閉じた {}", mc.screen.getClass().getName());
            mc.setScreen(null);
        }
        switch (phase) {
            case JOIN -> {
                if (now - phaseStart < JOIN_WAIT) return;
                for (JsonElement c : arr(script, "setup")) run(c.getAsString());
                StringBuilder names = new StringBuilder();
                for (KeyMapping k : mc.options.keyMappings) names.append(k.getName()).append(' ');
                Mmmo.LOGGER.info("FILM キー {}", names);
                next(mc);
            }
            case PREP -> {
                long wait = (long) (num(cur, "wait", 6) * 1000);
                if (now - phaseStart < wait) return;
                if (!mc.levelRenderer.hasRenderedAllSections() && now - phaseStart < PREP_MAX) return;
                begin(mc, pl);
            }
            case RECORD -> {
                double t = time(mc, 0);
                act(mc, pl, t);
                audit(mc, pl, t);
                // 安全: 時刻が進まない・コマが多すぎる時は打ち切る(ディスクを埋めない)
                if (t > lastT) {
                    lastT = t;
                    lastAdvance = now;
                }
                boolean stalled = now - lastAdvance > STALL, tooMany = frame > num(cur, "len", 4) * MAX_FRAMES_PER_SEC;
                if (stalled || tooMany) Mmmo.LOGGER.error("FILM 打ち切り {}({})", str(cur, "id", ""), stalled ? "時刻が止まった" : "コマが多すぎる");
                if (t >= num(cur, "len", 4) || stalled || tooMany) end(mc);
            }
            case DONE -> {}
        }
    }

    private static void next(Minecraft mc) {
        shot++;
        JsonArray shots = script.getAsJsonArray("shots");
        if (shot >= shots.size()) {
            phase = Phase.DONE;
            shaders(true);
            run("tick rate 20");
            Mmmo.LOGGER.info("FILM_DONE");
            try {
                Files.writeString(out.resolve("DONE"), "ok");
            } catch (IOException ignored) {}
            WRITER.shutdown();
            mc.stop();
            return;
        }
        cur = shots.get(shot).getAsJsonObject();
        if (cur.has("skip") && cur.get("skip").getAsBoolean()) {
            next(mc);
            return;
        }
        Mmmo.LOGGER.info("FILM 準備 {}", str(cur, "id", "s" + shot));
        shaders(!cur.has("shaders") || cur.get("shaders").getAsBoolean());
        for (JsonElement c : arr(cur, "prep")) run(c.getAsString());
        phase = Phase.PREP;
        phaseStart = System.currentTimeMillis();
    }

    private static void begin(Minecraft mc, LocalPlayer pl) {
        String id = str(cur, "id", "s" + shot);
        anchor = pl.position();
        anchorYaw = pl.getYRot();
        if (cur.has("anchor")) anchor = vec(cur.getAsJsonArray("anchor"));
        Path dir = out.resolve(id);
        try {
            if (Files.isDirectory(dir)) try (var s = Files.list(dir)) {
                for (Path f : s.toList()) Files.delete(f);
            }
            Files.createDirectories(dir);
            times = Files.newBufferedWriter(dir.resolve("times.txt"), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            Mmmo.LOGGER.error("FILM 書き出し先を作れない {}", dir, ex);
        }
        AUDIT_SEEN.clear();
        auditOut = null;
        if (cur.has("audit") && cur.get("audit").getAsBoolean()) try {
            auditOut = Files.newBufferedWriter(dir.resolve("audit.jsonl"), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            Mmmo.LOGGER.error("FILM 点検の記録を作れない {}", dir, ex);
        }
        // playerCam: 撮影のカメラを使わず、プレイヤー自身の目(Diegesis の場面のカメラなど、ゲームが動かすカメラ)で撮る
        boolean playerCam = cur.has("playerCam") && cur.get("playerCam").getAsBoolean();
        cam = playerCam ? null : EntityType.MARKER.create(mc.level);
        if (cam == null && !playerCam) cam = EntityType.ARMOR_STAND.create(mc.level);
        hidePlayer = cur.has("hidePlayer") && cur.get("hidePlayer").getAsBoolean();
        mc.options.hideGui = !ui();
        mc.gameRenderer.setRenderHand(false);
        run("tick rate " + num(script, "tickRate", 5));
        frame = 0;
        nextDo = 0;
        startTick = mc.level.getGameTime();
        lastT = -1;
        lastAdvance = System.currentTimeMillis();
        place(mc, 0);
        // 三人称だと Camera.setup が 4 ブロック後ろへ下げる: 撮影の間は一人称(カメラの実体は別なので、プレイヤーは映る)
        savedCamera = mc.options.getCameraType();
        mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
        if (cam != null) mc.setCameraEntity(cam);
        phase = Phase.RECORD;
        hideTestingNote();
        com.mmmo.client.mob.MmmoMobRenderer.hidePlates = !ui();
        Mmmo.LOGGER.info("FILM 撮影 {}", id);
    }

    /** 場面ごとの影シェーダーの入り切り(Iris があれば。shaders:false の場面だけ切る)。Iris のクラスは名前で引き、無い時は何もしない。 */
    private static void shaders(boolean on) {
        if (!net.neoforged.fml.ModList.get().isLoaded("iris")) return;
        try {
            Object api = Class.forName("net.irisshaders.iris.api.v0.IrisApi").getMethod("getInstance").invoke(null);
            Object cfg = api.getClass().getMethod("getConfig").invoke(api);
            Class<?> ci = Class.forName("net.irisshaders.iris.api.v0.IrisApiConfig");
            if ((boolean) ci.getMethod("areShadersEnabled").invoke(cfg) != on) {
                ci.getMethod("setShadersEnabledAndApply", boolean.class).invoke(cfg, on);
                Mmmo.LOGGER.info("FILM シェーダー {}", on);
            }
        } catch (ReflectiveOperationException e) {
            Mmmo.LOGGER.warn("FILM シェーダーを切り替えられない", e);
        }
    }

    private static void end(Minecraft mc) {
        Mmmo.LOGGER.info("FILM 撮り終え {}({} コマ)", str(cur, "id", ""), frame);
        try {
            if (times != null) times.close();
        } catch (IOException ignored) {}
        times = null;
        auditOut = null;
        for (KeyMapping k : mc.options.keyMappings) k.setDown(false);
        mc.setCameraEntity(mc.player);
        if (savedCamera != null) mc.options.setCameraType(savedCamera);
        mc.gameRenderer.setRenderHand(true);
        hidePlayer = false;
        run("tick rate 20");
        com.mmmo.client.mob.MmmoMobRenderer.hidePlates = false;
        driveForward = false;
        for (JsonElement c : arr(cur, "after")) run(c.getAsString());
        next(mc);
    }

    // ---- 点検の記録(audit: true の場面。2026-12-23)

    private static final java.util.Set<Object> AUDIT_SEEN = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    private static Writer auditOut;

    /** 1 刻みごとに 1 行の JSON: サーバーの使い手と周りの生き物(種類・番号・位置・体力・状態)と、その刻みに出た見本帳のエフェクトの場所。 */
    private static void audit(Minecraft mc, LocalPlayer pl, double t) {
        if (auditOut == null) return;
        MinecraftServer server = mc.getSingleplayerServer();
        JsonObject o = new JsonObject();
        o.addProperty("t", Math.round(t * 1000) / 1000.0);
        o.add("cl", at(pl.position()));
        JsonArray fx = new JsonArray();
        try {
            java.lang.reflect.Field f = com.mmmo.client.fx.book.BookShows.class.getDeclaredField("SHOWS");
            f.setAccessible(true);
            for (Object w : new ArrayList<>((List<?>) f.get(null))) {
                if (!AUDIT_SEEN.add(w)) continue;
                JsonObject q = new JsonObject();
                double[] v = new double[3];
                String[] n = {"x", "y", "z"};
                for (int i = 0; i < 3; i++) {
                    var g = w.getClass().getDeclaredField(n[i]);
                    g.setAccessible(true);
                    v[i] = g.getDouble(w);
                }
                var a = w.getClass().getDeclaredField("art");
                a.setAccessible(true);
                q.addProperty("art", a.get(w).toString());
                q.addProperty("mini", w.getClass().getField("mini").getInt(w));
                q.add("at", at(new Vec3(v[0], v[1], v[2])));
                fx.add(q);
            }
        } catch (ReflectiveOperationException ex) {
            Mmmo.LOGGER.warn("FILM 点検: エフェクトを読めない", ex);
        }
        o.add("fx", fx);
        Writer w = auditOut;
        if (server == null) return;
        server.execute(() -> {
            ServerPlayer sp = server.getPlayerList().getPlayer(pl.getUUID());
            if (sp == null) return;
            o.add("me", at(sp.position()));
            o.addProperty("hp", sp.getHealth());
            o.addProperty("abs", sp.getAbsorptionAmount());
            o.addProperty("yaw", sp.getYRot());
            o.addProperty("atk", sp.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE));
            o.add("fxs", effects(sp));
            JsonArray l = new JsonArray();
            for (Entity e : sp.serverLevel().getEntities(sp, sp.getBoundingBox().inflate(40))) {
                if (e instanceof net.minecraft.world.entity.item.ItemEntity) continue;
                JsonObject q = new JsonObject();
                q.addProperty("id", e.getId());
                q.addProperty("k", net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString());
                q.add("at", at(e.position()));
                if (e instanceof LivingEntity le) {
                    q.addProperty("hp", le.getHealth());
                    q.add("fxs", effects(le));
                }
                l.add(q);
            }
            o.add("mobs", l);
            try {
                synchronized (w) { w.write(o + "\n"); w.flush(); }
            } catch (IOException ignored) {}
        });
    }

    private static JsonArray at(Vec3 v) {
        JsonArray a = new JsonArray();
        for (double d : new double[] {v.x, v.y, v.z}) a.add(Math.round(d * 100) / 100.0);
        return a;
    }

    private static JsonArray effects(LivingEntity e) {
        JsonArray a = new JsonArray();
        for (var i : e.getActiveEffects()) a.add(i.getEffect().unwrapKey().map(k -> k.location().toString()).orElse("?") + ":" + i.getAmplifier() + ":" + i.getDuration());
        return a;
    }

    /** 撮影を始めてからのゲームの秒(刻みの途中まで)。 */
    private static double time(Minecraft mc, float partial) {
        return (mc.level.getGameTime() - startTick + partial) / 20.0;
    }

    // ---- 台本の出来事(コマンド・キー・向き)

    private static void act(Minecraft mc, LocalPlayer pl, double t) {
        JsonArray dos = arr(cur, "do");
        while (nextDo < dos.size() && num(dos.get(nextDo).getAsJsonObject(), "t", 0) <= t) {
            JsonObject d = dos.get(nextDo++).getAsJsonObject();
            if (d.has("cmd")) run(d.get("cmd").getAsString());
            if (d.has("key")) {
                KeyMapping k = key(mc, d.get("key").getAsString());
                String a = str(d, "act", "click");
                if (k == null) Mmmo.LOGGER.warn("FILM キーが無い {}", d.get("key"));
                else if (a.equals("click")) KeyMapping.click(k.getKey());
                else k.setDown(a.equals("down"));
            }
            if (d.has("drive")) driveForward = d.get("drive").getAsBoolean();
            if (d.has("face")) face(mc, pl, d.get("face"));
            if (d.has("respawn") && mc.player != null && mc.player.isDeadOrDying()) mc.player.respawn();
            if (d.has("say") && mc.player != null) mc.player.connection.sendChat(d.get("say").getAsString());
            if (d.has("srv")) srv(d.get("srv").getAsString());
            if (d.has("screen")) {
                String sc = d.get("screen").getAsString();
                if (sc.equals("board")) mc.setScreen(new com.mmmo.client.ui.SkillBoardScreen());
                else if (sc.equals("map")) mc.setScreen(new com.mmmo.client.ui.menu.MenuScreen(com.mmmo.client.ui.menu.MenuScreen.Tab.MAP));
                else if (sc.equals("title")) mc.setScreen(new com.mmmo.client.ui.TitleScreen());
                else if (sc.equals("passive")) mc.setScreen(new com.mmmo.client.ui.PassiveScreen());
                else if (sc.equals("guide")) mc.setScreen(new com.mmmo.client.ui.GuideScreen());
                else if (sc.equals("classes")) mc.setScreen(new com.mmmo.client.ui.ClassScrollScreen());
                else if (sc.equals("recruit")) net.neoforged.neoforge.network.PacketDistributor.sendToServer(new com.mmmo.party.RecruitActionPayload(com.mmmo.party.RecruitActionPayload.OPEN, "", ""));
                else if (sc.equals("fort")) net.neoforged.neoforge.network.PacketDistributor.sendToServer(new com.mmmo.world.SiegeActionPayload(com.mmmo.world.SiegeActionPayload.OPEN, ""));
                else if (sc.startsWith("mini:")) {   // 生産のミニゲーム(中身だけ。サーバーの遊びは始めない)
                    String[] mg = sc.split(":");
                    var start = new com.mmmo.craft.forge.ForgeStartPayload(0, 7L, Integer.parseInt(mg[2]), 3, 1, 1, 1, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SWORD));
                    switch (mg[1]) {
                        case "forge" -> com.mmmo.client.ui.ForgeScreen.open(start);
                        case "cook" -> com.mmmo.client.ui.CookScreen.open(start);
                        case "jewel" -> com.mmmo.client.ui.JewelScreen.open(start);
                        default -> com.mmmo.client.ui.AlchScreen.open(start);
                    }
                }
                else if (sc.equals("main")) mc.setScreen(new net.minecraft.client.gui.screens.TitleScreen());
                else if (sc.startsWith("chat:")) mc.setScreen(new net.minecraft.client.gui.screens.ChatScreen(sc.substring(5)));
                else if (sc.equals("loading")) mc.setScreen(new net.minecraft.client.gui.screens.ReceivingLevelScreen(() -> false, net.minecraft.client.gui.screens.ReceivingLevelScreen.Reason.OTHER));
                else if (sc.equals("connect")) try {
                    var k = net.minecraft.client.gui.screens.ConnectScreen.class.getDeclaredConstructor(net.minecraft.client.gui.screens.Screen.class, net.minecraft.network.chat.Component.class);
                    k.setAccessible(true);
                    mc.setScreen(k.newInstance(null, net.minecraft.network.chat.Component.empty()));
                } catch (ReflectiveOperationException ex) {
                    Mmmo.LOGGER.warn("FILM 接続画面を出せない", ex);
                }
                else if (sc.equals("loading_world")) {
                    var pl2 = net.minecraft.server.level.progress.StoringChunkProgressListener.create(5);
                    for (int k = 0; k < 75; k++) pl2.onStatusChange(new net.minecraft.world.level.ChunkPos(k % 11 - 5, k / 11 - 5), net.minecraft.world.level.chunk.status.ChunkStatus.FULL);
                    mc.setScreen(new net.minecraft.client.gui.screens.LevelLoadingScreen(pl2));
                }
                else if (sc.equals("pause")) mc.setScreen(new net.minecraft.client.gui.screens.PauseScreen(true));
                else if (sc.equals("none")) mc.setScreen(null);
            }
            // カーソルを画面の端へ(地図の上の説明の札を出さない)
            if (d.has("mouse")) {
                JsonArray a = d.get("mouse").getAsJsonArray();
                org.lwjgl.glfw.GLFW.glfwSetCursorPos(mc.getWindow().getWindow(), a.get(0).getAsDouble(), a.get(1).getAsDouble());
                try {   // 画面の描画はマウスの持つ位置を使う(GLFW の移動だけでは届かない)
                    for (String f : new String[] {"xpos", "ypos"}) {
                        var fld = net.minecraft.client.MouseHandler.class.getDeclaredField(f);
                        fld.setAccessible(true);
                        fld.setDouble(mc.mouseHandler, a.get(f.equals("xpos") ? 0 : 1).getAsDouble());
                    }
                } catch (ReflectiveOperationException ex) {
                    Mmmo.LOGGER.warn("FILM カーソルを動かせない", ex);
                }
            }
            // 全体地図を (x, z) へ拡大 zoom で滑らかに寄せる(画面の flyTo を呼ぶ)
            // 画面の操作(スキルボードの確認): scroll = [x, y, 段]、click = [x, y](どちらも GUI の座標)
            if (d.has("scroll") && mc.screen != null) {
                JsonArray a = d.get("scroll").getAsJsonArray();
                for (int k = 0; k < Math.abs(a.get(2).getAsInt()); k++) mc.screen.mouseScrolled(a.get(0).getAsDouble(), a.get(1).getAsDouble(), 0, Math.signum(a.get(2).getAsDouble()));
            }
            if (d.has("boardring")) {   // 輪の開き方と取ったマスを変えた時の見え方(画面だけ。サーバーの状態は変えない)
                var b = com.mmmo.client.ui.SkillBoardScreen.state();
                var own = new java.util.ArrayList<>(b.taken());
                if (d.has("boardtake")) for (JsonElement id : d.getAsJsonArray("boardtake")) own.add(id.getAsString());
                com.mmmo.client.ui.SkillBoardScreen.set(new com.mmmo.skillboard.BoardStatePayload(b.nodes(), own, d.get("boardring").getAsInt(), d.has("boardpoints") ? d.get("boardpoints").getAsInt() : b.points(), b.stones(), b.classId(), b.lordStones()));
            }
            if (d.has("click") && mc.screen != null) {
                JsonArray a = d.get("click").getAsJsonArray();
                mc.screen.mouseClicked(a.get(0).getAsDouble(), a.get(1).getAsDouble(), 0);
                mc.screen.mouseReleased(a.get(0).getAsDouble(), a.get(1).getAsDouble(), 0);
            }
            if (d.has("mapfly") && mc.screen instanceof com.mmmo.client.ui.menu.MenuScreen ms) {
                JsonArray a = d.get("mapfly").getAsJsonArray();
                try {
                    var m = com.mmmo.client.ui.menu.MenuScreen.class.getDeclaredMethod("flyTo", double.class, double.class, double.class, double.class);
                    m.setAccessible(true);
                    m.invoke(ms, a.get(0).getAsDouble(), a.get(1).getAsDouble(), com.mmmo.ui.ObliqueMap.BASE, a.get(2).getAsDouble());
                } catch (ReflectiveOperationException ex) {
                    Mmmo.LOGGER.warn("FILM 地図を寄せられない", ex);
                }
            }
            // 竜翼の叩きつけ: 本物は攻撃のマウスの押し込みを DragoonSlamInput が拾って送る(キーの押し下げでは届かない)ので、同じ合図を送る
            if (d.has("slam")) net.neoforged.neoforge.network.PacketDistributor.sendToServer(new com.mmmo.skill.DragoonSlamPayload());
            if (d.has("log")) Mmmo.LOGGER.info("FILM_MARK {} {} {}", str(cur, "id", ""), String.format("%.3f", t), d.get("log").getAsString());
        }
        if (cur.has("aim")) face(mc, pl, cur.get("aim"));
    }

    private static KeyMapping key(Minecraft mc, String name) {
        for (KeyMapping k : mc.options.keyMappings) if (k.getName().equals(name)) return k;
        return null;
    }

    /** 体の向きを、相手(一番近い生き物 "mob"・[x,y,z] の相対の位置)へ向ける。 */
    private static void face(Minecraft mc, LocalPlayer pl, JsonElement target) {
        Vec3 at = target(mc, pl, target);
        if (at == null) return;
        Vec3 d = at.subtract(pl.getEyePosition());
        float yaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90F;
        pl.setYRot(yaw);
        pl.setYHeadRot(yaw);
        pl.yBodyRot = yaw;
        pl.setXRot((float) -(Mth.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * Mth.RAD_TO_DEG));
    }

    private static Vec3 target(Minecraft mc, LocalPlayer pl, JsonElement t) {
        if (t.isJsonArray()) return local(vec(t.getAsJsonArray()));
        String s = t.getAsString();
        if (s.equals("player")) return pl.position().add(0, 1.1, 0);
        if (s.equals("mid")) {
            LivingEntity m = nearest(mc, pl);
            Vec3 a = pl.position().add(0, 1.1, 0);
            return m == null ? a : a.add(m.position().add(0, m.getBbHeight() * 0.5, 0)).scale(0.5);
        }
        if (s.startsWith("mob")) {
            double up = s.contains(":") ? Double.parseDouble(s.substring(s.indexOf(':') + 1)) : 0.5;
            LivingEntity m = nearest(mc, pl);
            return m == null ? null : m.position().add(0, m.getBbHeight() * up, 0);
        }
        return null;
    }

    private static LivingEntity nearest(Minecraft mc, LocalPlayer pl) {
        List<LivingEntity> l = new ArrayList<>();
        for (Entity e : mc.level.entitiesForRendering())
            if (e instanceof LivingEntity le && e != pl && le.isAlive() && e.distanceToSqr(pl) < 96 * 96 && !(e instanceof net.minecraft.world.entity.decoration.ArmorStand)) l.add(le);
        return l.stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(pl))).orElse(null);
    }

    // ---- カメラ(毎フレーム)

    /** 台本の位置(場面の初めのプレイヤーの位置と向きから見た相対。[右, 上, 前])を世界の位置へ。 */
    private static Vec3 local(Vec3 v) {
        if (cur.has("world") && cur.get("world").getAsBoolean()) return v;
        double r = Math.toRadians(anchorYaw);
        Vec3 fwd = new Vec3(-Math.sin(r), 0, Math.cos(r)), right = new Vec3(-fwd.z, 0, fwd.x);
        // follow: 今のプレイヤーの位置から測る(騎獣で動く人を追って撮る。向きは場面の初めのまま)
        Minecraft mc = Minecraft.getInstance();
        Vec3 base = cur.has("follow") && cur.get("follow").getAsBoolean() && mc.player != null
                ? mc.player.getPosition(mc.getTimer().getGameTimeDeltaPartialTick(true)) : anchor;
        return base.add(right.scale(v.x)).add(0, v.y, 0).add(fwd.scale(v.z));
    }

    /** 数値の列 [t, ...] から、時刻 t の値(滑らかな線形)を引く。keys = [{t, <name>}...]。 */
    private static double keyed(JsonArray keys, String name, double t, double dflt) {
        int n = keys.size();
        if (n == 0) return dflt;
        int i = 0;
        while (i < n - 1 && num(keys.get(i + 1).getAsJsonObject(), "t", 0) <= t) i++;
        JsonObject a = keys.get(i).getAsJsonObject(), b = keys.get(Math.min(n - 1, i + 1)).getAsJsonObject();
        double ta = num(a, "t", 0), tb = num(b, "t", 0);
        double u = tb > ta ? Mth.clamp((t - ta) / (tb - ta), 0, 1) : 0;
        u = u * u * (3 - 2 * u);
        return Mth.lerp(u, num(a, name, dflt), num(b, name, dflt));
    }

    /** steer: 乗り物の進む向きを台本で曲げる(場面の初めの向きからの差 yaw と、pitch)。プレイヤーの向きを毎コマ書く。 */
    private static void steer(Minecraft mc, double t) {
        if (!cur.has("steer") || mc.player == null) return;
        JsonArray k = cur.getAsJsonArray("steer");
        mc.player.setYRot((float) (anchorYaw + keyed(k, "yaw", t, 0)));
        mc.player.setXRot((float) keyed(k, "pitch", t, 0));
        mc.player.setYHeadRot(mc.player.getYRot());
    }

    /** chase: 三人称の追いかけ。乗り手の今の向き(上下も)の後ろから、向いている先を見る。chase = [{t, d(後ろへ), h(上へ), s(右へ), ahead(先を見る距離), fov}...]。 */
    private static boolean chase(Minecraft mc, double t) {
        if (!cur.has("chase") || cam == null || mc.player == null) return false;
        JsonArray k = cur.getAsJsonArray("chase");
        float pt = mc.getTimer().getGameTimeDeltaPartialTick(true);
        LocalPlayer pl = mc.player;
        Vec3 dir = Vec3.directionFromRotation(pl.getViewXRot(pt), pl.getViewYRot(pt)).normalize();
        Vec3 right = new Vec3(-dir.z, 0, dir.x).normalize();
        Vec3 eye = pl.getEyePosition(pt);
        double d = keyed(k, "d", t, 6), h = keyed(k, "h", t, 2), s = keyed(k, "s", t, 0), ahead = keyed(k, "ahead", t, 16);
        Vec3 pos = eye.subtract(dir.scale(d)).add(0, h, 0).add(right.scale(s));
        Vec3 at = eye.add(dir.scale(ahead));
        Vec3 dd = at.subtract(pos);
        float yaw = (float) (Mth.atan2(dd.z, dd.x) * Mth.RAD_TO_DEG) - 90F, pitch = (float) -(Mth.atan2(dd.y, Math.sqrt(dd.x * dd.x + dd.z * dd.z)) * Mth.RAD_TO_DEG);
        float lag = (float) num(cur, "lookLag", 0);
        camYaw = frame == 0 || lag <= 0 ? yaw : camYaw + Mth.wrapDegrees(yaw - camYaw) * (1 - lag);
        camPitch = frame == 0 || lag <= 0 ? pitch : camPitch + (pitch - camPitch) * (1 - lag);
        camRoll = 0;
        camFov = keyed(k, "fov", t, num(cur, "fov", 70));
        double eh = cam.getEyeHeight();
        cam.setPos(pos.x, pos.y - eh, pos.z);
        cam.xo = cam.xOld = pos.x;
        cam.yo = cam.yOld = pos.y - eh;
        cam.zo = cam.zOld = pos.z;
        cam.setYRot(camYaw);
        cam.yRotO = camYaw;
        cam.setXRot(camPitch);
        cam.xRotO = camPitch;
        return true;
    }

    private static void place(Minecraft mc, double t) {
        steer(mc, t);
        if (chase(mc, t)) return;
        JsonArray keys = arr(cur, "cam");
        if (keys.isEmpty() || cam == null) return;
        int n = keys.size();
        int i = 0;
        while (i < n - 1 && num(keys.get(i + 1).getAsJsonObject(), "t", 0) <= t) i++;
        JsonObject a = keys.get(i).getAsJsonObject(), b = keys.get(Math.min(n - 1, i + 1)).getAsJsonObject();
        double ta = num(a, "t", 0), tb = num(b, "t", 0);
        double u = tb > ta ? Mth.clamp((t - ta) / (tb - ta), 0, 1) : 0;
        String ease = str(cur, "ease", "smooth");
        if (ease.equals("smooth")) u = u * u * (3 - 2 * u);
        else if (ease.equals("out")) u = 1 - (1 - u) * (1 - u);
        else if (ease.equals("in")) u = u * u;
        // 位置: 4 点の Catmull-Rom(端は繰り返し)
        Vec3 p0 = local(vec(keys.get(Math.max(0, i - 1)).getAsJsonObject().getAsJsonArray("p"))), p1 = local(vec(a.getAsJsonArray("p"))),
                p2 = local(vec(b.getAsJsonArray("p"))), p3 = local(vec(keys.get(Math.min(n - 1, i + 2)).getAsJsonObject().getAsJsonArray("p")));
        Vec3 pos = catmull(p0, p1, p2, p3, u);
        LocalPlayer pl = mc.player;
        JsonElement look = a.has("look") ? a.get("look") : cur.get("look");
        Vec3 at = look != null && pl != null ? target(mc, pl, look) : null;
        if (at != null) {
            Vec3 d = at.subtract(pos);
            float yaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90F, pitch = (float) -(Mth.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * Mth.RAD_TO_DEG);
            // 動く相手を追う時の揺れを抑える(ゲームの時刻に比例しないが、コマが細かいので十分)
            float k = (float) num(cur, "lookLag", 0);
            camYaw = frame == 0 || k <= 0 ? yaw : camYaw + Mth.wrapDegrees(yaw - camYaw) * (1 - k);
            camPitch = frame == 0 || k <= 0 ? pitch : camPitch + (pitch - camPitch) * (1 - k);
        } else {
            camYaw = (float) (anchorYawIf() + Mth.lerp(u, num(a, "yaw", 0), num(b, "yaw", 0)));
            camPitch = (float) Mth.lerp(u, num(a, "pitch", 0), num(b, "pitch", 0));
        }
        camRoll = (float) Mth.lerp(u, num(a, "roll", 0), num(b, "roll", 0));
        camFov = Mth.lerp(u, num(a, "fov", num(cur, "fov", 70)), num(b, "fov", num(cur, "fov", 70)));
        double eye = cam.getEyeHeight();
        cam.setPos(pos.x, pos.y - eye, pos.z);
        cam.xo = cam.xOld = pos.x;
        cam.yo = cam.yOld = pos.y - eye;
        cam.zo = cam.zOld = pos.z;
        cam.setYRot(camYaw);
        cam.yRotO = camYaw;
        cam.setXRot(camPitch);
        cam.xRotO = camPitch;
    }

    private static double anchorYawIf() {
        return cur.has("world") && cur.get("world").getAsBoolean() ? 0 : anchorYaw;
    }

    private static Vec3 catmull(Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, double u) {
        double u2 = u * u, u3 = u2 * u;
        return p1.scale(2).add(p2.subtract(p0).scale(u)).add(p0.scale(2).subtract(p1.scale(5)).add(p2.scale(4)).subtract(p3).scale(u2))
                .add(p0.scale(-1).add(p1.scale(3)).subtract(p2.scale(3)).add(p3).scale(u3)).scale(0.5);
    }

    @SubscribeEvent
    public static void onFrameStart(RenderFrameEvent.Pre e) {
        if (phase != Phase.RECORD || script == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        place(mc, time(mc, e.getPartialTick().getGameTimeDeltaPartialTick(true)));
    }

    @SubscribeEvent
    public static void onAngles(ViewportEvent.ComputeCameraAngles e) {
        if (phase != Phase.RECORD || script == null || cam == null) return;
        e.setYaw(camYaw);
        e.setPitch(camPitch);
        e.setRoll(camRoll);
    }

    @SubscribeEvent
    public static void onFov(ViewportEvent.ComputeFov e) {
        if (phase != Phase.RECORD || script == null || cam == null) return;
        e.setFOV(camFov);
    }

    /** 撮影の間は画面の表示(照準・HUD)を描かない(他の MOD の HUD は hideGui を見ない物がある)。 */
    @SubscribeEvent
    public static void onGui(net.neoforged.neoforge.client.event.RenderGuiEvent.Pre e) {
        if (phase == Phase.RECORD && script != null && !ui()) e.setCanceled(true);
    }

    /** 画面(UI)を撮る場面か: 開いた画面を閉じず、HUD も消さない。 */
    private static boolean ui() {
        return cur != null && cur.has("ui") && cur.get("ui").getAsBoolean();
    }

    @SubscribeEvent
    public static void onGuiLayer(net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre e) {
        if (phase == Phase.RECORD && script != null && !ui()) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onPlayer(RenderPlayerEvent.Pre e) {
        if (hidePlayer && phase == Phase.RECORD && e.getEntity() == Minecraft.getInstance().player) e.setCanceled(true);
    }

    /** 1 フレーム描き終えたら、画面をそのまま PNG に(書くのは別の糸)。 */
    @SubscribeEvent
    public static void onFrameEnd(RenderFrameEvent.Post e) {
        if (phase != Phase.RECORD || script == null || times == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        double t = time(mc, e.getPartialTick().getGameTimeDeltaPartialTick(true));
        NativeImage img = Screenshot.takeScreenshot(mc.getMainRenderTarget());
        int n = frame++;
        Path f = out.resolve(str(cur, "id", "s" + shot)).resolve(String.format("%06d.png", n));
        try {
            times.write(n + " " + String.format(java.util.Locale.ROOT, "%.5f", t) + "\n");
        } catch (IOException ignored) {}
        WRITER.execute(() -> {
            try (img) {
                img.writeToFile(f);
            } catch (IOException ex) {
                Mmmo.LOGGER.error("FILM コマを書けない {}", f, ex);
            }
        });
    }

    /** コマンドの無い操作をサーバーで直接(開発用)。casino_stand: カジノの 1 台目のスロットの前へ立つ。casino_spin: 一番近いスロットのレバーを引く。 */
    private static void srv(String what) {
        Minecraft mc = Minecraft.getInstance();
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null || mc.player == null) return;
        var uuid = mc.player.getUUID();
        if (what.equals("pos")) {
            var cv = mc.player.getVehicle();
            Mmmo.LOGGER.info("FILM 手元 前入力 {} 横 {} 前キー {} 乗り物 {} 手元の位置 {} 操作中 {} 走り {}", mc.player.zza, mc.player.xxa, mc.options.keyUp.isDown(),
                    cv == null ? "無し" : cv.getClass().getSimpleName(), cv == null ? "" : String.format("%.1f,%.1f", cv.getX(), cv.getZ()),
                    cv == null ? "" : String.valueOf(cv.isControlledByLocalInstance()), mc.player.isSprinting());
        }
        server.execute(() -> {
            ServerPlayer sp = server.getPlayerList().getPlayer(uuid);
            if (sp == null) return;
            var lv = server.getLevel(com.mmmo.world.ModDimensions.WORLD);
            if (lv == null) return;
            if (what.equals("probe")) {
                // 足の高さと地面の高さ(撮影で体が地面に沈んで見える時の調べ)。地面 = その列の当たりのある一番上の面
                for (net.minecraft.world.entity.LivingEntity e : sp.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, sp.getBoundingBox().inflate(12))) {
                    int gx = Mth.floor(e.getX()), gz = Mth.floor(e.getZ());
                    int ground = sp.serverLevel().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, gx, gz);
                    Mmmo.LOGGER.info("FILM 調べ {} 足 {} 地面 {} 差 {} 足元 {}", e.getType().getDescriptionId(), String.format("%.2f", e.getY()), ground,
                            String.format("%.2f", e.getY() - ground), sp.serverLevel().getBlockState(e.blockPosition()).getBlock().getDescriptionId());
                }
                return;
            }
            // surface:<x>:<z>[:向き] MMMO の世界の、その列の地面の上へ(葉は数えない)
            if (what.startsWith("surface:")) {
                String[] a = what.split(":");
                var here = lv;
                int gx = Integer.parseInt(a[1]), gz = Integer.parseInt(a[2]);
                here.getChunk(gx >> 4, gz >> 4);
                int gy = here.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, gx, gz);
                sp.teleportTo(here, gx + 0.5, gy, gz + 0.5, a.length > 3 ? Float.parseFloat(a[3]) : 0F, 0F);
                return;
            }
            // cast:<スキル> 動きつきでスキルを出す(クラス・マナ・待ち時間は見ない。2026-12-23)
            if (what.startsWith("ruins:")) {   // ruins:<dodge|guard|skill|crit|hits>: 遺跡の技の加護を起こす
                var foe = sp.serverLevel().getEntitiesOfClass(com.mmmo.mob.MmmoMob.class, sp.getBoundingBox().inflate(20), LivingEntity::isAlive).stream().min(java.util.Comparator.comparingDouble(sp::distanceToSqr)).orElse(null);
                switch (what.substring(6)) {
                    case "dodge" -> com.mmmo.world.ruins.BoonEffects.onDodge(sp);
                    case "guard" -> com.mmmo.world.ruins.BoonEffects.onGuard(sp);
                    case "skill" -> com.mmmo.world.ruins.BoonEffects.onSkill(sp);
                    case "crit" -> { if (foe != null) com.mmmo.world.ruins.BoonEffects.onCrit(sp, foe); }
                    default -> {
                        for (int i = 0; foe != null && i < com.mmmo.world.ruins.BoonEffects.RIME_EVERY; i++) {
                            foe.invulnerableTime = 0;
                            foe.hurt(sp.damageSources().playerAttack(sp), 1F);
                        }
                    }
                }
                return;
            }
            if (what.startsWith("mobmove:")) {   // mobmove:<敵>:<技>: 近くのその敵の 1 体が、自分へその技を出す
                String[] mv = what.split(":");
                var found = sp.serverLevel().getEntitiesOfClass(com.mmmo.mob.MmmoMob.class, sp.getBoundingBox().inflate(40), m -> m.kindId().equals(mv[1]) && m.isAlive());
                found.sort(java.util.Comparator.comparingDouble(sp::distanceToSqr));
                if (!found.isEmpty()) {
                    for (var m : found) m.forceTarget(sp);
                    com.mmmo.Mmmo.LOGGER.info("FILM 技 {} {} {}", mv[1], mv[2], found.getFirst().moveGoal().force(mv[2]));
                }
                return;
            }
            if (what.startsWith("cast:")) {
                var def = com.mmmo.skill.SkillDefs.of(what.substring(5));
                if (def != null) com.mmmo.skill.SkillRunner.start(sp, def);
                return;
            }
            if (what.equals("pos")) {
                var v = sp.getVehicle();
                Mmmo.LOGGER.info("FILM 位置 {} {} {} 向き {} 乗り物 {} {} 速さ {}", String.format("%.1f", sp.getX()), String.format("%.1f", sp.getY()), String.format("%.1f", sp.getZ()),
                        String.format("%.0f", sp.getYRot()), v == null ? "無し" : v.getType().getDescriptionId(), v == null ? "" : String.format("%.1f,%.1f", v.getX(), v.getZ()),
                        v == null ? "" : String.format("%.3f", v.getDeltaMovement().horizontalDistance()));
                return;
            }
            if (what.equals("dungeon_list")) {
                for (var site : com.mmmo.world.Dungeons.ALL)
                    for (var room : site.plan().rooms())
                        Mmmo.LOGGER.info("FILM 部屋 {} {} x{} z{} 半幅{}x{} 床{} 高さ{}", site.id(), room.id(), room.x(), room.z(), room.hw(), room.hd(), site.roomFloor(room.id()), room.air());
                return;
            }
            if (what.startsWith("dungeon:")) {
                // dungeon:<id>:<部屋>[:dx:dz] ダンジョンの部屋の真ん中(からのずれ)へ。床の上に立たせる
                String[] a = what.split(":");
                var site = com.mmmo.world.Dungeons.byId(a[1]);
                if (site == null) return;
                var room = site.plan().room(a[2]);
                if (room == null) return;
                double dx = a.length > 3 ? Double.parseDouble(a[3]) : 0, dz = a.length > 4 ? Double.parseDouble(a[4]) : 0;
                sp.teleportTo(lv, room.x() + 0.5 + dx, site.roomFloor(room.id()) + 1, room.z() + 0.5 + dz, sp.getYRot(), 0F);
                return;
            }
            if (what.equals("quests_main")) {
                // 全体地図の霧を晴らす: メインの依頼を章の順に全部終える
                var defs = new java.util.ArrayList<>(com.mmmo.quest.QuestDefs.LOADER.all().entrySet());
                defs.sort(java.util.Comparator.comparingInt(e -> e.getValue().chapter()));
                for (var e : defs) if (e.getValue().chapter() >= 0) com.mmmo.quest.QuestRunner.complete(sp, e.getKey().getPath(), true);
                return;
            }
            if (what.equals("board_ready")) {
                // スキルボード: 輪を全部開き、点と石を持たせて、盤を出発点だけに戻す
                for (String b : com.mmmo.skillboard.SkillBoard.RING2_LORDS) com.mmmo.title.Titles.add(sp, com.mmmo.world.ThroneSeal.counter(b), 1);
                for (String b : com.mmmo.skillboard.SkillBoard.RING3_LORDS) com.mmmo.title.Titles.add(sp, com.mmmo.world.ThroneSeal.counter(b), 1);
                com.mmmo.playerclass.Progression.setLevel(sp, 999);
                com.mmmo.skillboard.SkillBoard.clear(sp);
                sp.getInventory().add(new net.minecraft.world.item.ItemStack(com.mmmo.core.registry.ModItems.ENHANCE_STONE.get(), 64));
                sp.getInventory().add(new net.minecraft.world.item.ItemStack(com.mmmo.core.registry.ModItems.ENHANCE_STONE.get(), 64));
                for (String l : com.mmmo.skillboard.LordStones.LORDS) com.mmmo.skillboard.LordStones.give(sp, l, 64);
                BOARD_SKIP.clear();
                return;
            }
            if (what.startsWith("board_grow:")) {
                // 取れるマスを n 個取る(本物の take)。出発点の近くとパッシブ・要石を好む(盤が塊で広がって見える)
                int n = Integer.parseInt(what.substring(11));
                var board = com.mmmo.skillboard.SkillBoard.board();
                var log = com.mmmo.skillboard.SkillBoard.log(sp);
                com.mmmo.skillboard.BoardDef.Node start = null;
                for (var node : board.nodes()) if (com.mmmo.skillboard.BoardDef.START.equals(node.kind()) && log.has(node.id())) start = node;
                if (start == null) return;
                for (int k = 0; k < n; k++) {
                    com.mmmo.skillboard.BoardDef.Node best = null;
                    double bestScore = -1;
                    for (var node : board.nodes()) {
                        if (BOARD_SKIP.contains(node.id())) continue;
                        if (com.mmmo.skillboard.SkillBoard.check(sp, node.id()) != com.mmmo.skillboard.SkillBoard.Result.OK) continue;
                        int dq = node.q() - start.q(), dr = node.r() - start.r();
                        double score = -(Math.abs(dq) + Math.abs(dr) + Math.abs(dq + dr)) / 2.0 * 0.7
                                + (com.mmmo.skillboard.BoardDef.STAT.equals(node.kind()) ? 0 : 2.5) + BOARD_RAND.nextDouble() * 3;
                        if (score > bestScore) {
                            bestScore = score;
                            best = node;
                        }
                    }
                    if (best == null) return;
                    if (com.mmmo.skillboard.SkillBoard.take(sp, best.id()) != com.mmmo.skillboard.SkillBoard.Result.OK) BOARD_SKIP.add(best.id());
                }
                return;
            }
            if (what.equals("craft_cook")) {
                // 料理の台の 3D の場面の確かめ(シェーダーで場面が見えるか。2026-12-14)。目の前 2 マス(南)に台を置いて見下ろす。
                // 回は craft_cook_go で始める(向きがクライアントへ届いてから。クライアントは台を見ているとそのまま場面へ入る: CookStage.expect)
                sp.serverLevel().setBlockAndUpdate(sp.blockPosition().south(2), com.mmmo.core.registry.ModBlocks.COOKING_STATION.get().defaultBlockState());
                sp.teleportTo(sp.serverLevel(), sp.getX(), sp.getY(), sp.getZ(), 0F, 30F);
                return;
            }
            if (what.equals("craft_cook_go")) {
                var at = sp.blockPosition().south(2);
                try {
                    Class<?> t = Class.forName("com.mmmo.gametest.CraftGameTests");
                    var skilled = t.getDeclaredMethod("skilled");
                    var give = t.getDeclaredMethod("giveSeconds", ServerPlayer.class);
                    var second = t.getDeclaredMethod("second", String.class);
                    skilled.setAccessible(true);
                    give.setAccessible(true);
                    second.setAccessible(true);
                    sp.setData(com.mmmo.core.registry.ModAttachments.CRAFT, (com.mmmo.craft.CraftLog) skilled.invoke(null));
                    com.mmmo.playerclass.Progression.setLevel(sp, 10);
                    give.invoke(null, sp);
                    sp.getInventory().add(new net.minecraft.world.item.ItemStack(com.mmmo.core.registry.ModItems.GAME_MEAT.get(), 4));
                    java.util.List<net.minecraft.resources.ResourceLocation> slots = new java.util.ArrayList<>();
                    slots.add(Mmmo.id("game_meat"));
                    for (int k = 0; k < com.mmmo.craft.CraftPlan.LEGACY_SIZE - 1; k++) slots.add(null);
                    var board = new com.mmmo.craft.Crafting.Board(slots, 1, (net.minecraft.resources.ResourceLocation) second.invoke(null, "game_meat"), 1, 0);
                    Mmmo.LOGGER.info("FILM 料理の台 {} {}", at, com.mmmo.craft.forge.Forging.start(sp, Mmmo.id("cooking_meat"), board, 0, com.mmmo.craft.CraftLine.COOKING, at));
                } catch (ReflectiveOperationException e) {
                    Mmmo.LOGGER.warn("FILM 料理の台を始められない", e);
                }
                return;
            }
            int[] row = com.mmmo.world.MilfenLayout.CASINO_SLOT_ROWS[0];
            int mx = com.mmmo.world.MilfenLayout.castleX(com.mmmo.world.MilfenLayout.CASINO_SLOT_XS[2]), y = com.mmmo.world.MilfenLayout.CASINO_Y;
            net.minecraft.core.BlockPos machine = new net.minecraft.core.BlockPos(mx, y, com.mmmo.world.MilfenLayout.castleZ(row[0]));
            if (what.startsWith("open_box:")) {   // 箱の画面(中身は持ち物の写しと林檎)
                int rows = Integer.parseInt(what.substring(9));
                var box = new net.minecraft.world.SimpleContainer(rows * 9);
                for (int k = 0; k < box.getContainerSize(); k++) if (k % 3 != 1) box.setItem(k, sp.getInventory().items.get(k * 7 % 36).copy());
                sp.openMenu(new net.minecraft.world.SimpleMenuProvider((id, inv, pl) -> rows == 6 ? net.minecraft.world.inventory.ChestMenu.sixRows(id, inv, box)
                        : new net.minecraft.world.inventory.ChestMenu(rows == 1 ? net.minecraft.world.inventory.MenuType.GENERIC_9x1 : net.minecraft.world.inventory.MenuType.GENERIC_9x3, id, inv, box, rows),
                        net.minecraft.network.chat.Component.literal(rows == 6 ? "倉庫" : "腰のポーチ")));
                return;
            }
            // 遊びの机: "casino_table:<机の番号>" で客の位置に立ち、最初の枠に賭ける。"casino_click:<机>:<枠>" で枠を押す
            if (what.startsWith("casino_table:") || what.startsWith("casino_click:")) {
                String[] a = what.split(":");
                var spot = com.mmmo.casino.table.CasinoTables.ALL.get(Integer.parseInt(a[1]));
                var game = com.mmmo.casino.table.CasinoTables.game(spot);
                boolean roulette = spot.kind() == com.mmmo.casino.table.TableSpot.Kind.ROULETTE;
                int zone;
                if (a[0].equals("casino_table")) {
                    net.minecraft.world.phys.Vec3 stand = spot.world(spot.cols() / 2.0, -0.9);
                    float yaw = (float) (Mth.atan2(spot.facing().getStepZ(), spot.facing().getStepX()) * Mth.RAD_TO_DEG) - 90F;
                    sp.teleportTo(lv, stand.x, spot.origin().getY(), stand.z, yaw, 35F);
                    zone = roulette ? com.mmmo.casino.table.Roulette.RED : com.mmmo.casino.table.SeatZones.BET;
                } else zone = Integer.parseInt(a[2]);
                double[] r = switch (spot.kind()) {
                    case ROULETTE -> com.mmmo.casino.table.Roulette.rect(zone);
                    case RACE, ARENA -> com.mmmo.casino.table.PoolZones.rect(spot.kind(), zone);
                    case MIMIC -> com.mmmo.casino.table.MimicChests.rect(zone);
                    default -> com.mmmo.casino.table.SeatZones.rect(spot.kind(), zone);
                };
                if (r == null) return;
                game.click(sp, (r[0] + r[2]) / 2, (r[1] + r[3]) / 2);
                Mmmo.LOGGER.info("FILM 机 {} {} 枠 {}", a[1], spot.kind(), zone);
                return;
            }
            switch (what) {
                case "casino_stand" -> {
                    double sz = com.mmmo.world.MilfenLayout.castleZ(row[1]) + 0.5;
                    float yaw = (float) (Mth.atan2(machine.getZ() + 0.5 - sz, 0) * Mth.RAD_TO_DEG) - 90F;
                    sp.teleportTo(lv, mx + 0.5, y, sz, yaw, 10F);
                }
                case "casino_spin" -> {
                    net.minecraft.core.BlockPos best = null;
                    for (net.minecraft.core.BlockPos q : net.minecraft.core.BlockPos.betweenClosed(sp.blockPosition().offset(-4, -2, -4), sp.blockPosition().offset(4, 2, 4)))
                        if (lv.getBlockState(q).is(com.mmmo.core.registry.ModBlocks.SLOT_MACHINE.get()) && (best == null || q.distSqr(sp.blockPosition()) < best.distSqr(sp.blockPosition())))
                            best = q.immutable();
                    Mmmo.LOGGER.info("FILM スロット {} {}", best, best == null ? null : java.util.Arrays.toString(com.mmmo.casino.Casino.useLever(sp, best)));
                }
                default -> Mmmo.LOGGER.warn("FILM 知らない操作 {}", what);
            }
        });
    }

    // ---- 下回り

    /** サーバー(同じ JVM の統合サーバー)で、プレイヤーとしてコマンドを打つ(権限 4)。 */
    private static void run(String cmd) {
        if (cmd.equals("srv close")) {   // 開いている画面を閉じる(読み込み中の画面は次の場面まで残る)
            Minecraft.getInstance().setScreen(null);
            return;
        }
        if (cmd.startsWith("srv ")) {   // 台本の prep / setup からも srv の操作(ダンジョンへの移動など)を呼べる
            srv(cmd.substring(4));
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        MinecraftServer srv = mc.getSingleplayerServer();
        if (srv == null || mc.player == null) return;
        var uuid = mc.player.getUUID();
        srv.execute(() -> {
            ServerPlayer sp = srv.getPlayerList().getPlayer(uuid);
            var src = sp != null ? sp.createCommandSourceStack() : srv.createCommandSourceStack();
            srv.getCommands().performPrefixedCommand(src.withPermission(4).withSuppressedOutput(), cmd);
        });
    }

    private static JsonArray arr(JsonObject o, String k) {
        return o != null && o.has(k) ? o.getAsJsonArray(k) : new JsonArray();
    }

    private static double num(JsonObject o, String k, double d) {
        return o != null && o.has(k) ? o.get(k).getAsDouble() : d;
    }

    private static String str(JsonObject o, String k, String d) {
        return o != null && o.has(k) ? o.get(k).getAsString() : d;
    }

    private static Vec3 vec(JsonArray a) {
        return new Vec3(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble());
    }
}
