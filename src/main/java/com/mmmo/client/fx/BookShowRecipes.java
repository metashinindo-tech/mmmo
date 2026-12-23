package com.mmmo.client.fx;

import com.mmmo.client.fx.book.BookShows;
import com.mmmo.core.config.ClientConfig;
import com.mmmo.skill.JobSkills;
import com.mmmo.skill.SkillDef;
import com.mmmo.skill.SkillDefs;
import com.mmmo.skill.ThrownBlades;
import com.mmmo.skill.fx.BookFx;
import com.mmmo.skill.fx.BookFx.Art;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * 見本帳の案を使うスキルの組み立て(依頼者の決定 2026-12-23。割り当ては skill/fx/BookFx)。SkillShowRecipes の後に登録して、その名前の組み立てを置き換える。
 * 連撃は途中の当たりを小さく、締めを本体で出す。弾・呪文・罠・爆発は、撃つ時の演出を前のまま残し、当たりはサーバーの合図(BookShows.signal)が出す。
 */
final class BookShowRecipes {

    /** 地走り: 周りへ広がる技の向きの数、輪の届く距離、前へ走る技の長さ。飛ぶ斬撃と光線の長さ。 */
    private static final int RADIAL = 6;
    private static final double RADIAL_REACH = 4.0, LINE_REACH = 10, FLY_REACH = 9, CANNON_REACH = 14, FROST_REACH = 12;

    private BookShowRecipes() {}

    static void register(BiConsumer<String, Consumer<SkillShows.S>> put) {
        // ---- 近接: 前の一番近い敵の所で、当たりの瞬間に
        for (String id : new String[]{"sword_ultimate", "dual_flurry", "dual_parry", "dual_rise", "dual_cross", "dual_ultimate", "paladin_mend", "paladin_smite", "sword_rising", "sword_lunge", "shield_bash",
                "venom_edge", "execute", "shade_flurry"})
            put.accept(id, s -> combo(s, id, s.p.radius() + Math.max(0, s.p.forward()) + 1.5));
        // 突進: 着く先までの一番近い敵
        for (String id : new String[]{"spear_pierce", "lancer_charge", "lancer_brace", "shield_charge", "gale_charge", "hunter_instinct", "spear_ultimate"})
            put.accept(id, s -> dash(s, id, Math.max(5, s.p.radius()) + Math.max(0, s.p.forward()) + 1));
        put.accept("berserk_frenzy", BookShowRecipes::frenzy);
        put.accept("aerial_slash", s -> {
            for (int i = 0; i < 2; i++) {
                boolean last = i == 1;
                s.later(s.e() + i * 6, () -> main(s, Art.LAYER_CUT, s.p.radius() + 2, last, w -> {}));
            }
            s.shake(s.e() + 6, 0.9F, 6);
        });
        // 跳んで背後へ・刃へ
        put.accept("shadow_step", s -> blink(s, Art.SHADE));
        put.accept("blade_walk", s -> blink(s, Art.FANG));
        put.accept("blaze_rush", s -> blink(s, Art.SPARK_CUT));
        put.accept("shade_mark", s -> {
            Vec3 from = s.at(0, 0, 0);
            s.later(s.e() + 1, () -> main(s, Art.SHADE, s.p.radius() + 2, false, w -> w.from(from)));
            cover(s, s.e() + 6);
            s.shake(s.e() + 2, 0.8F, 6);
        });
        // ---- 自分の周り
        for (String id : new String[]{"spear_sweep", "sword_whirl", "golden_storm"}) put.accept(id, s -> lap(s, "golden_storm".equals(id)));
        for (String id : new String[]{"lancer_stake", "berserk_rage", "bastion_quake"}) put.accept(id, BookShowRecipes::wave);
        put.accept("shadow_ultimate", s -> around(s, 0));
        put.accept("assassin_ultimate", s -> around(s, s.p.forward()));
        put.accept("knife_rain", BookShowRecipes::knifeRain);
        // ---- 着地
        put.accept("spear_vault", s -> land(s, MixFx.VAULT_WATCH, 8));
        put.accept("dragoon_leap", s -> land(s, MixFx.LEAP_WATCH, MixFx.LEAP_FROM));
        // ---- 飛ぶ斬撃・地割れ・矢
        put.accept("sword_wave", s -> {
            s.later(Math.max(0, s.e() - 2), () -> fly(s.level, s.p.entity(), s.body(0), s.yaw, s.c, own(s)));
            s.shake(s.e(), 0.6F, 5);
        });
        put.accept("ground_fissure", s -> {
            s.later(s.e(), () -> {
                BookShows.Show w = BookShows.add(Art.GROUND_POP, new BookShows.Contact(s.at(1.0, 0, 0), s.yaw, 1.0, 1, true), s.c, 0, own(s)).len(Math.max(5, s.p.radius()));
                w.crit(true);
            });
            s.shake(s.e(), 1.0F, 8);
        });
        put.accept("arrow_rain", s -> {
            loft(s, s.e() - 3);
            cover(s, s.e() + 14);                                     // 降る矢は、サーバーの合図の所(SkillFx.show)
        });
        put.accept("leap_shot", s -> {
            MixFx.leapShot(s);
            s.later(s.e(), () -> rain(s, near(s, 10, false), 2.4, 3));
        });
        // ---- 魔法: 唱える演出は前のまま、撃つ物を足す
        put.accept("starburst", s -> {
            MixFx.starburst(s);
            s.later(s.e(), () -> BookShows.add(Art.VOXEL_BALL, new BookShows.Contact(s.at(Math.max(2.5, s.p.forward()), 0, 0), s.yaw, 2.5, 1.6F, true), s.c, 0, own(s)).crit(true));
        });
        put.accept("arcane_burst", s -> {
            MixFx.arcaneBurst(s);
            float k = Math.min(2.6F, Math.max(3F, s.p.radius()) / 1.9F);
            s.later(s.e(), () -> BookShows.add(Art.VOXEL_BALL, new BookShows.Contact(s.at(s.p.forward(), 1.6 - 1.12 * k, 0), s.yaw, 3, k, true), s.c, 0, own(s)));   // 球の中心を胸の高さに
        });
        put.accept("ray_of_frost", s -> {
            MixFx.spell(s, 0x62BCF0);
            s.later(s.e(), () -> {
                Vec3 a = MixFx.staff(s), b = s.target(FROST_REACH);
                BookShows.beam(a, b, a.distanceTo(b), 0.75F, 0x62BCF0, own(s));
            });
        });
        put.accept("charged_cannon", s -> {
            SkillDef def = SkillDefs.of(s.p.skill());
            int e = def != null && def.extra().duration() > 0 ? def.extra().duration() : 20;
            MixFx.charging(s, e);
            s.later(e, () -> {
                Vec3 a = MixFx.bow(s), b = s.target(CANNON_REACH);
                BookShows.beam(a, b, a.distanceTo(b), 1.4F, s.c, own(s)).crit(true);
            });
            s.shake(e, 1.4F, 8);
        });
        put.accept("frostwave", s -> radial(s, 0x62BCF0));
        put.accept("shockwave", s -> radial(s, 0xF4E03E));
        put.accept("ice_spikes", s -> line(s, 0x62BCF0));
        put.accept("gravity_fissure", s -> line(s, 0x9A5CF0));
    }

    // ---- 部品

    private static boolean own(SkillShows.S s) {
        return s.mc.player != null && s.p.entity() == s.mc.player.getId();
    }

    private static Vec3 ground(SkillShows.S s, Vec3 at) {
        return MixFx.ground(s.level, at);
    }

    private static void cover(SkillShows.S s, int ticks) {
        BookShows.cover(s.p.entity(), ticks);
    }

    private static BookShows.Contact near(SkillShows.S s, double reach, boolean any) {
        Entity who = s.level.getEntity(s.p.entity());
        return BookShows.contact(s.level, who, who == null ? s.at(0, 0, 0) : who.position(), who == null ? s.yaw : who.getYRot(), reach, any);
    }

    /** 当たった敵の所で(サーバーの当たりの知らせを待つ。外れなら前の空中)。 */
    private static void struck(SkillShows.S s, double reach, Consumer<BookShows.Contact> then) {
        BookShows.onBlow(s.p.entity(), s.at(0, 0, 0), reach, then);
    }

    private static void flash(SkillShows.S s) {
        if (s.ult && own(s) && ClientConfig.SKILL_FLASH.get()) ScreenFx.flash(MobFxClient.mix(s.c, 0xFFFFFF, 0.6F), 0.2F, 3);
    }

    private static void main(SkillShows.S s, Art art, double reach, boolean crit, Consumer<BookShows.Show> set) {
        struck(s, reach, c -> set.accept(BookShows.add(art, c, s.c, 0, own(s)).crit(crit).len(reach)));
    }

    /** 連撃: 途中の当たりは小さく、最後の当たりで本体。 */
    private static void combo(SkillShows.S s, String id, double reach) {
        Art art = BookFx.of(id);
        int n = s.hits(), last = s.last();
        for (int i = 0; i < n - 1; i++) {
            int k = i, t = s.h(i);
            if (n > 8 && !own(s) && (i & 1) == 1) continue;           // 他の人の長い連撃は半分に間引く
            s.later(t, () -> main(s, art, reach, false, w -> {
                w.mini = k;
                w.hold = art == Art.STITCH ? last - t : 0;
            }));
        }
        s.later(last, () -> main(s, art, reach, s.ult, w -> {
            w.len(art == Art.THOUSAND ? 1.6 : reach);
            if (s.ult && art == Art.SHARD_ARC) w.scale(1.5F);
            flash(s);
        }));
        cover(s, last + 6);
        s.shake(last, s.ult ? 1.8F : 0.7F, s.ult ? 11 : 5);
    }

    /** 突進と突き: 効果が出る瞬間に、通り道の一番近い敵の所で。 */
    private static void dash(SkillShows.S s, String id, double reach) {
        Art art = BookFx.of(id);
        int e = s.e();
        if (s.ult) for (int i = 0; i < 2; i++) {                      // 流星槍: 狙いの二突き
            int t = e - 15 + i * 4;
            if (t < 0) continue;
            int k = i;
            s.later(t, () -> main(s, art, reach, false, w -> w.mini = k));
        }
        s.later(e, () -> main(s, art, reach, s.ult, w -> {
            if (art == Art.CORE_PIERCE) w.len(Math.max(6, reach));
            if (s.ult) w.scale(1.3F);
            flash(s);
        }));
        cover(s, e + 8);
        s.shake(e + 1, s.ult ? 2.0F : 0.9F, s.ult ? 12 : 6);
    }

    private static void frenzy(SkillShows.S s) {
        int e = s.e(), n = JobSkills.FRENZY_HITS;
        for (int i = 0; i < n; i++) {
            boolean last = i == n - 1;
            int k = i;
            s.later(e + i * JobSkills.FRENZY_STEP, () -> main(s, Art.SPLASH_CUT, Math.max(3, s.p.radius()) + 1, last, w -> {
                if (!last) w.mini = k;
            }));
        }
        cover(s, e + n * JobSkills.FRENZY_STEP + 6);
        s.shake(e + (n - 1) * JobSkills.FRENZY_STEP, 1.2F, 8);
    }

    /** 跳んだ先で: 元の所の煙と細い筋、着いた所の前の敵に本体。 */
    private static void blink(SkillShows.S s, Art art) {
        int pal = PixelParticle.paletteOf(s.c);
        Vec3 from = ground(s, s.at(0, 0.5, 0));
        s.later(s.e() + 1, () -> {
            if (art != Art.SHADE) MixFx.blink(s, from, pal);
            main(s, art, 3.5, false, w -> {
                if (art == Art.SHADE && s.body(0).distanceToSqr(from) > 1) w.from(from);
            });
        });
        cover(s, s.e() + 7);
        s.shake(s.e() + 1, 0.6F, 5);
    }

    /** 周りを薙ぐ: 途中の当たりは前の敵への斬り筋、最後の当たりで一周。 */
    private static void lap(SkillShows.S s, boolean coins) {
        int last = s.last(), pre = Math.min(2, last);
        double r = Math.max(2.4, s.p.radius());
        for (int i = 0; i < s.hits() - 1; i++) {
            int k = i;
            s.later(s.h(i), () -> main(s, Art.LAP_CUT, r, false, w -> w.mini = k));
        }
        s.later(last - pre, () -> BookShows.add(Art.LAP_CUT, ring(near(s, r, false), s, r * 0.75), s.c, -pre, own(s)).crit(coins));
        cover(s, last + 6);
        s.shake(last, 0.9F, 6);
    }

    /** 一周の帯の大きさ: 敵が居なければ範囲の 3/4。 */
    private static BookShows.Contact ring(BookShows.Contact c, SkillShows.S s, double r) {
        if (c.hit()) return c;
        Vec3 b = s.body(0);
        return new BookShows.Contact(b.add(Vec3.directionFromRotation(0, c.yaw()).scale(r)), c.yaw(), r, 1, false);
    }

    private static void wave(SkillShows.S s) {
        int e = s.last();
        s.later(e, () -> {
            BookShows.Contact c = near(s, 2.4, false);
            Vec3 b = ground(s, s.body(0.5));
            BookShows.Contact at = new BookShows.Contact(new Vec3(c.at().x, b.y, c.at().z), c.yaw(), c.dist(), 1, true);
            BookShows.add(Art.GROUND_WAVE, at, s.c, 0, own(s)).crit(s.ult).len(Math.max(3, s.p.radius()));
            flash(s);
        });
        cover(s, e + 6);
        s.shake(e, 1.4F, 10);
    }

    private static void around(SkillShows.S s, double forward) {
        s.later(s.e(), () -> {
            Vec3 c = s.body(0).add(s.look().scale(forward));
            BookShows.add(Art.THOUSAND, new BookShows.Contact(c, s.yaw, Math.max(0.5, forward), 1, true), s.c, 0, own(s)).crit(true).len(Math.max(3, s.p.radius()) * 0.8);
            flash(s);
        });
        cover(s, s.e() + 8);
        s.shake(s.e(), 1.8F, 12);
    }

    /** 霧切: 跳ぶたびに細い筋。締めの千筋はサーバーの合図(真ん中へ戻った所)。 */
    private static void knifeRain(SkillShows.S s) {
        int e = s.e(), n = ThrownBlades.STORM_JUMPS;
        for (int i = 0; i < n; i++) for (int j = 0; j < 2; j++) {
            int k = i * 2 + j;
            s.later(e + i * ThrownBlades.STORM_STEP, () -> main(s, Art.THOUSAND, 3.5, false, w -> w.mini = k));
        }
        cover(s, e + ThrownBlades.STORM_FINAL + 6);
        s.shake(e + ThrownBlades.STORM_FINAL, 1.6F, 10);
    }

    /** 跳んで降りる: 踏み切りの粒、通った所の細い筋、着いた瞬間に竜落とし。 */
    private static void land(SkillShows.S s, int watch, int from) {
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        s.later(e, () -> MixFx.sparks(s.mc, s.rand, ground(s, s.at(0.6, 0.5, 0)).add(0, 0.15, 0), own(s) ? 6 : 2, 0.18, pal));
        Vec3[] prev = {null};
        boolean[] done = {false};
        for (int t = 1; t <= watch; t++) {
            int tt = t;
            s.later(e + t, () -> {
                if (done[0]) return;
                if (tt >= from && SkillShowRecipes.landed(s)) {
                    done[0] = true;
                    BookShows.Contact c = near(s, 2.5, false);
                    Vec3 b = ground(s, s.body(0.5));
                    BookShows.add(Art.DIVE, new BookShows.Contact(new Vec3(c.at().x, b.y, c.at().z), c.yaw(), c.dist(), Math.min(1.4F, c.k()), true), s.c, 0, own(s)).crit(s.p.radius() >= 3 && s.ult);
                    cover(s, 6);
                    s.shake(0, 1.6F, 10);
                    return;
                }
                if (tt % 2 != 0) return;
                Vec3 b = s.body(1.0);
                if (prev[0] != null && prev[0].distanceToSqr(b) > 0.09) MixRender.thrust(prev[0], b, MixFx.VAULT_TRAIL, pal, 6);
                prev[0] = b;
            });
        }
    }

    /** 飛ぶ斬撃(烈風剣・魔刃): 使った人の前から FLY_REACH まで。振りの 2 tick 前から。 */
    static void fly(net.minecraft.client.multiplayer.ClientLevel level, int entity, Vec3 body, float yaw, int color, boolean own) {
        Entity who = level.getEntity(entity);
        BookShows.Contact c = who == null ? new BookShows.Contact(body.add(Vec3.directionFromRotation(0, yaw).scale(2.3)), yaw, 2.3, 1, false) : BookShows.contact(level, who, body, yaw, 5, false);
        BookShows.add(Art.FLY_CUT, new BookShows.Contact(c.at(), yaw, c.dist(), 1.1F, c.hit()), color, -2, own).len(FLY_REACH);
    }

    private static void loft(SkillShows.S s, int t) {
        int pal = PixelParticle.paletteOf(s.c);
        s.later(Math.max(0, t), () -> {
            Vec3 b = MixFx.bow(s);
            MixRender.thrust(b, b.add(s.look().scale(1.8)).add(0, 5.5, 0), 0.14F, pal, 6);
        });
    }

    private static void rain(SkillShows.S s, BookShows.Contact c, double r, int pre) {
        BookShows.add(Art.ARROW_RAIN, c, s.c, -pre, own(s)).crit(r >= 3.5).len(r);
        cover(s, pre + 14);
    }

    /** 自分を中心に広がる地走り(6 方向)。 */
    private static void radial(SkillShows.S s, int color) {
        MixFx.spell(s, color);
        int pre = Math.min(4, s.e());
        s.later(s.e() - pre, () -> {
            Vec3 b = ground(s, s.body(0.5));
            for (int i = 0; i < RADIAL; i++) {
                float yaw = s.yaw + i * 360F / RADIAL;
                BookShows.add(Art.RUNNER, new BookShows.Contact(ground(s, b.add(Vec3.directionFromRotation(0, yaw).scale(RADIAL_REACH * 0.7)).add(0, 0.5, 0)), yaw, RADIAL_REACH * 0.7, 0.8F, true), color, -pre, own(s));
            }
        });
    }

    /** 見ている先へ走る地走り。 */
    private static void line(SkillShows.S s, int color) {
        MixFx.spell(s, color);
        int pre = Math.min(4, s.e());
        s.later(s.e() - pre, () -> {
            BookShows.Contact c = near(s, LINE_REACH, false);
            Vec3 b = s.body(0), t = c.hit() ? c.at() : s.target(LINE_REACH);
            Vec3 d = new Vec3(t.x - b.x, 0, t.z - b.z);
            double l = Math.max(2, d.length());
            float yaw = d.lengthSqr() < 1.0E-4 ? s.yaw : (float) Math.toDegrees(Math.atan2(-d.x, d.z));
            BookShows.add(Art.RUNNER, new BookShows.Contact(ground(s, new Vec3(t.x, t.y + 0.5, t.z)), yaw, l, 1.1F, true), color, -pre, own(s));
        });
    }
}
