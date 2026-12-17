package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.desaria.DesariaArmsLooks;
import com.mmmo.desaria.DesariaLooks;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** デザリア武具型の武器の見た目: 5 人までは武器の種類ごとに被らず、同じ人は同じ見た目のまま。杖は願いの杖が空いていればそれ。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class DesariaArmsLooksGameTests {

    @GameTest(template = "empty", batch = "moth_swarm")
    public static void desariaArmsLooksUnique(GameTestHelper helper) {
        DesariaArmsLooks d = new DesariaArmsLooks();   // 世界の記録はほかのテストの人が使うので、空の記録で確かめる
        RandomSource rnd = RandomSource.create(7);
        List<UUID> people = new ArrayList<>();
        for (int i = 0; i < 5; i++) people.add(UUID.randomUUID());
        for (String kind : List.of("sword", "spear", "dagger", "bow", "staff")) {
            T.check(DesariaLooks.poolSize(kind) >= 5, kind + " の候補が 5 つ無い");
            var seen = new HashSet<Integer>();
            for (UUID u : people) {
                int k = d.assign(u, kind, -1, rnd);
                T.check(k >= 0 && k < DesariaLooks.poolSize(kind), kind + " の番号が範囲の外: " + k);
                T.check(seen.add(k), kind + " で被った: " + k);
                T.check(d.assign(u, kind, -1, rnd) == k, kind + " で同じ人の見た目が変わった");
            }
        }
        UUID mage = UUID.randomUUID();
        int free = -1;
        for (int i = 0; i < DesariaLooks.poolSize("staff"); i++) {
            final int k = i;
            if (people.stream().noneMatch(u -> d.assign(u, "staff", -1, rnd) == k)) free = k;
        }
        T.check(free >= 0 && d.assign(mage, "staff", free, rnd) == free, "空いている願いの杖を選ばない");
        helper.succeed();
    }
}
