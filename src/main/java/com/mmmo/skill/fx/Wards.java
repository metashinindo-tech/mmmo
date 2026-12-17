package com.mmmo.skill.fx;

import com.mmmo.Mmmo;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 防壁系のスキルの膜(依頼者の指示 2026-12-08「魔装の盾と防壁系のスキルは専用のエフェクト」。見せ方は「張る瞬間 + 効いている間の膜 + 被弾で波紋・割れ」)。
 * 効き目はそれぞれのスキルのまま。ここは見た目の合図だけ: 張った時(SET)・効いている間の送り直し(SET。後から見えた人にも届く)・被弾(HIT)・
 * 1 枚割れる(CRACK)・噛む(BITE)・返す(REFLECT)・時間で消える(FADE)・破れる(BREAK)。絵と動きは client/fx/WardRender。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Wards {

    /** 膜の形: 魔装の盾(結晶の殻)・魔力の盾(流れる泡)・多重障壁(六角の殻を重ねる)・護りの祈り(光の幕と文字の輪)・反射の盾(前の鏡)・悪食の盾(前の渦と牙)。 */
    public enum Style { MAGI, MANA, LAYERS, HOLY, MIRROR, MAW }

    public static final int SET = 0, HIT = 1, CRACK = 2, BITE = 3, REFLECT = 4, FADE = 5, BREAK = 6;
    /** 送り直す間隔、被弾の波紋を送る最短の間(tick)。 */
    public static final int REFRESH = 20, HIT_GAP = 3;

    private static final class W {
        LivingEntity who;
        ServerLevel level;
        Style style;
        int color, count;
        long until, lastHit;
        Predicate<LivingEntity> holds;
    }

    /** 膜は人と形ごと(魔力の盾と護りの祈りは重ねて見せる)。 */
    private static final Map<String, W> ACTIVE = new HashMap<>();

    private static String key(Entity e, Style s) {
        return e.getUUID() + "/" + s.ordinal();
    }

    /** GameTest で送った物を見るための聞き手(普段は null)。 */
    public static Consumer<WardPayload> spy;

    private Wards() {}

    /** who に style の膜を ticks の間張る。holds が偽になったら(マナ切れ・枚数切れなど)破れる。count = 枚数・牙の数(無ければ 0)。 */
    public static void raise(LivingEntity who, Style style, int color, int ticks, int count, Predicate<LivingEntity> holds) {
        if (!(who.level() instanceof ServerLevel level) || ticks <= 0) return;
        W w = new W();
        w.who = who;
        w.level = level;
        w.style = style;
        w.color = color;
        w.count = count;
        w.until = level.getGameTime() + ticks;
        w.holds = holds;
        ACTIVE.put(key(who, style), w);
        send(w, SET, Vec3.ZERO);
    }

    /** 見た目の確認用(/mmmo ward): 色は各スキルの色、長さ 30 秒。 */
    public static int debug(LivingEntity who, String styleName, String what) {
        Style style;
        try {
            style = Style.valueOf(styleName.toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return 0;
        }
        int color = switch (style) {
            case MAGI -> 0x6A3CC0;
            case MANA -> 0x7AA8FF;
            case LAYERS -> 0x9FD8FF;
            case HOLY -> 0xA8E0F0;
            case MIRROR -> 0xD8E8FF;
            case MAW -> 0x7A2A9A;
        };
        W w = ACTIVE.get(key(who, style));
        Vec3 front = Vec3.directionFromRotation(0F, who.getYRot());
        switch (what) {
            case "set" -> raise(who, style, color, 600, style == Style.MAW ? 10 : 3, e -> true);
            case "hit" -> { if (w != null) send(w, HIT, front.add(0, 0.2, 0).normalize()); }
            case "crack" -> { if (w != null) count(who, style, w.count - 1, CRACK); }
            case "bite" -> { if (w != null) count(who, style, w.count - 1, BITE); }
            case "reflect" -> { if (w != null) send(w, REFLECT, front); }
            case "fade", "break" -> {
                if (w != null) {
                    end(w, "fade".equals(what) ? FADE : BREAK);
                    ACTIVE.remove(key(who, style));
                }
            }
            default -> {
                return 0;
            }
        }
        return 1;
    }

    /** 膜が張られているか(GameTest 用)。 */
    public static boolean active(LivingEntity who, Style style) {
        return ACTIVE.containsKey(key(who, style));
    }

    /** 残りの枚数・牙の数が減った(CRACK・BITE)。0 になったら破れる。 */
    public static void count(LivingEntity who, Style style, int left, int event) {
        W w = ACTIVE.get(key(who, style));
        if (w == null) return;
        w.count = Math.max(0, left);
        if (w.count <= 0) {
            end(w, BREAK);
            ACTIVE.remove(key(who, style));
            return;
        }
        send(w, event, Vec3.ZERO);
    }

    /** 反射の盾が返した(相手の向きへ光が飛ぶ)。 */
    public static void reflect(LivingEntity who, Entity attacker) {
        W w = ACTIVE.get(key(who, Style.MIRROR));
        if (w == null) return;
        w.lastHit = w.level.getGameTime();
        send(w, REFLECT, toward(who, attacker.position().add(0, attacker.getBbHeight() * 0.5, 0)));
    }

    private static Vec3 toward(LivingEntity who, Vec3 at) {
        Vec3 d = at.subtract(who.position().add(0, who.getBbHeight() * 0.5, 0));
        return d.lengthSqr() < 1e-6 ? Vec3.directionFromRotation(0F, who.getYRot()) : d.normalize();
    }

    private static void end(W w, int event) {
        send(w, event, Vec3.ZERO);
    }

    private static void send(W w, int event, Vec3 dir) {
        int left = (int) Math.max(0, w.until - w.level.getGameTime());
        WardPayload p = new WardPayload(w.who.getId(), w.style.ordinal(), event, w.color, left, w.count, (float) dir.x, (float) dir.y, (float) dir.z);
        if (spy != null) spy.accept(p);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(w.who, p);
    }

    /** 被弾の波紋(止めた攻撃にも出す。取り消された傷も見る)。 */
    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onIncoming(LivingIncomingDamageEvent event) {
        if (ACTIVE.isEmpty()) return;
        LivingEntity hurt = event.getEntity();
        for (Style s : Style.values()) {
            W w = ACTIVE.get(key(hurt, s));
            if (w == null || w.who != hurt) continue;
            long now = w.level.getGameTime();
            if (now - w.lastHit < HIT_GAP) continue;
            Vec3 from = event.getSource().getSourcePosition();
            if (from == null && event.getSource().getEntity() != null) from = event.getSource().getEntity().position();
            Vec3 dir = from == null ? Vec3.directionFromRotation(0F, hurt.getYRot()) : toward(hurt, from.add(0, 0.9, 0));
            w.lastHit = now;
            send(w, HIT, dir);
        }
    }

    @SubscribeEvent
    public static void onTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || ACTIVE.isEmpty()) return;
        long now = level.getGameTime();
        for (Iterator<W> it = ACTIVE.values().iterator(); it.hasNext(); ) {
            W w = it.next();
            if (w.level != level) continue;
            if (!w.who.isAlive() || w.who.isRemoved() || w.who.level() != level) {
                it.remove();
                continue;
            }
            if (now >= w.until) {
                end(w, FADE);
                it.remove();
            } else if (!w.holds.test(w.who)) {
                end(w, BREAK);
                it.remove();
            } else if ((w.until - now) % REFRESH == 0) {
                send(w, SET, Vec3.ZERO);
            }
        }
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        ACTIVE.clear();
    }
}
