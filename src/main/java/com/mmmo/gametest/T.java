package com.mmmo.gametest;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.gametest.framework.GameTestAssertException;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/** GameTest の共通の小道具。 */
final class T {

    private T() {}

    static void check(boolean ok, String message) {
        if (!ok) throw new GameTestAssertException(message);
    }

    static void near(double actual, double expected, double eps, String what) {
        if (Math.abs(actual - expected) > eps) throw new GameTestAssertException(what + ": 期待 " + expected + "、実際 " + actual);
    }

    static void between(double actual, double min, double max, String what) {
        if (actual < min || actual > max) throw new GameTestAssertException(what + ": " + min + "〜" + max + " のはずが " + actual);
    }

    /**
     * テスト用のプレイヤー(NeoForge の FakePlayer。通信は捨てられる)。
     * 模擬の ServerPlayer(makeMockServerPlayerInLevel)は Epic Fight の通信で落ちるので使わない(KNOWHOW §7.2)。Epic Fight の体は付かない。
     * ワールドには居ない(見つからない・狙われない)。名前ごとに別人。
     */
    static ServerPlayer fakePlayer(GameTestHelper helper, String name) {
        return FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.nameUUIDFromBytes(("mmmo-test-" + name).getBytes(StandardCharsets.UTF_8)), name));
    }

    /** jar の中の JSON を読む(例: /data/mmmo/rpg/balance/baseline.json)。 */
    static JsonElement resourceJson(String path) {
        try (InputStream in = T.class.getResourceAsStream(path)) {
            if (in == null) throw new GameTestAssertException(path + " が無い");
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (java.io.IOException e) {
            throw new GameTestAssertException(path + " を読めない: " + e);
        }
    }
}
