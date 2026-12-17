package com.mmmo.client;

import com.mmmo.Mmmo;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** 専用スキルの持ち主(assets/mmmo/skill_owners.json。tools/gen_skill_owners.py)をスキルの説明に出す。判定はサーバーの skill/SkillOwners。 */
public final class ClientSkillOwners {

    private static Map<String, List<String>> owners;

    private ClientSkillOwners() {}

    private static Map<String, List<String>> owners() {
        if (owners != null) return owners;
        Map<String, List<String>> out = new HashMap<>();
        try {
            var res = Minecraft.getInstance().getResourceManager().getResource(Mmmo.id("skill_owners.json"));
            if (res.isPresent()) try (var r = new InputStreamReader(res.get().open(), StandardCharsets.UTF_8)) {
                for (var e : JsonParser.parseReader(r).getAsJsonObject().entrySet()) {
                    List<String> l = new java.util.ArrayList<>();
                    for (var v : e.getValue().getAsJsonArray()) l.add(v.getAsString());
                    out.put(e.getKey(), l);
                }
            }
        } catch (Exception ignored) {
        }
        owners = out;
        return out;
    }

    /** スキルの名前・説明・専用の行(説明の吹き出し)。 */
    public static MutableComponent tip(String skill) {
        // 権能の枠(break_*)はデザリアの部品の名前と説明(2026-11-25: 前は言語の鍵がそのまま出ていた)
        String key = (skill.startsWith(com.mmmo.desaria.Breaks.BREAK) ? "desaria.mmmo.part." : "skill.mmmo.") + skill;
        MutableComponent t = Component.translatable(key).append("\n").append(Component.translatable(key + ".desc"));
        List<String> o = owners().get(skill);
        if (o == null || o.isEmpty()) return t;
        var rpg = ClientPlayerRpg.get();
        boolean mine = false;
        MutableComponent names = Component.empty();
        for (int i = 0; i < o.size(); i++) {
            String[] kv = o.get(i).split(":", 2);
            if (kv[0].equals("class") ? kv[1].equals(rpg.classId()) : kv[1].equals(rpg.job())) mine = true;
            if (i > 0) names.append("・");
            names.append(Component.translatable((kv[0].equals("class") ? "class.mmmo." : "job.mmmo.") + kv[1]));
        }
        boolean half = !mine;
        return t.append("\n").append(Component.translatable(half ? "mmmo.skill.owner_half" : "mmmo.skill.owner", names).withStyle(s -> s.withColor(half ? 0xFF7070 : 0xC8B070)));
    }
}
