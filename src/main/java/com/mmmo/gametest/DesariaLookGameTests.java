package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.desaria.DesariaLooks;
import com.mmmo.desaria.Wish;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 鎧装型の見た目(Fantasy Armor の組): 候補の組が実在し、組と色は個体ごとに決まって散らばる。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class DesariaLookGameTests {

    /** 他社のゲームの装備と同じ名前の組は使わない。 */
    private static final List<String> EXCLUDED = List.of("crucible_knight", "lady_maria", "malenia", "old_knight", "ornstein", "silver_knight", "twinned");

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void desariaArmorLooksPerIndividual(GameTestHelper helper) {
        boolean loaded = ModList.get().isLoaded(DesariaLooks.NAMESPACE);   // 任意にした(2026-12-08)。入っている時だけ実在を見る
        Set<String> all = new HashSet<>();
        for (Wish w : Wish.values()) {
            List<String> pool = DesariaLooks.POOLS.get(w);
            T.check(pool != null && !pool.isEmpty(), w + " の候補が無い");
            for (String set : pool) {
                T.check(all.add(set), set + " が 2 つの願いに入っている");
                T.check(!EXCLUDED.contains(set), set + " は使わない組");
                if (loaded) T.check(BuiltInRegistries.ITEM.containsKey(DesariaLooks.chestItem(set)), set + " が Fantasy Armor に無い");
            }
        }
        T.check(all.size() == 23, "使う組の数: " + all.size());
        // 同じ人は同じ組と色。人が変わると散らばる
        Random rng = new Random(7);
        Map<String, Integer> used = new HashMap<>();
        Set<Integer> colors = new HashSet<>();
        for (int i = 0; i < 200; i++) {
            UUID id = new UUID(rng.nextLong(), rng.nextLong());
            for (Wish w : Wish.values()) {
                String set = DesariaLooks.set(id, w);
                T.check(set.equals(DesariaLooks.set(id, w)), "同じ人で組が変わる");
                T.check(DesariaLooks.POOLS.get(w).contains(set), "願いの候補でない組: " + set);
                used.merge(set, 1, Integer::sum);
            }
            int c = DesariaLooks.color(id);
            T.check(c == DesariaLooks.color(id) && (c & 0xFF000000) == 0, "色が決まらない");
            colors.add(c);
        }
        T.check(used.keySet().equals(all), "選ばれない組がある: " + used.keySet());
        T.check(colors.size() > 190, "色が散らばらない: " + colors.size());
        helper.succeed();
    }

    /** 武具型の武器の見た目(Simply Swords の固有武器): 候補が実在し、持ち主ごとに散らばる。弓は候補なし。 */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void desariaArmsLooksPerIndividual(GameTestHelper helper) {
        boolean loaded = ModList.get().isLoaded(DesariaLooks.ARMS_NAMESPACE);   // 任意にした(2026-12-08)。入っている時だけ実在を見る
        for (String kind : List.of("sword", "spear", "dagger")) {
            List<String> pool = DesariaLooks.ARMS_POOLS.get(kind);
            T.check(pool != null && pool.size() >= 2, kind + " の候補が足りない");
            if (loaded) for (String name : pool) T.check(BuiltInRegistries.ITEM.containsKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(DesariaLooks.ARMS_NAMESPACE, name)), name + " が Simply Swords に無い");
            Random rng = new Random(11);
            Set<Integer> seen = new HashSet<>();
            for (int i = 0; i < 200; i++) {
                UUID id = new UUID(rng.nextLong(), rng.nextLong());
                int k = DesariaLooks.armsIndex(id, kind);
                T.check(k == DesariaLooks.armsIndex(id, kind) && k >= 0 && k < pool.size(), "番号が決まらない: " + kind);
                seen.add(k);
            }
            T.check(seen.size() == pool.size(), kind + " の選ばれない候補がある: " + seen);
        }
        // 杖: 願いごとに Iron's Spells の杖 1 本(8 本とも別)
        Set<String> staffs = new HashSet<>();
        for (Wish w : Wish.values()) {
            String st = DesariaLooks.STAFF_BY_WISH.get(w);
            T.check(st != null && staffs.add(st), w + " の杖が無いか重なる");
            T.check(BuiltInRegistries.ITEM.containsKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(DesariaLooks.STAFF_NAMESPACE, st)), st + " が Iron's Spells に無い");
            T.check(DesariaLooks.staffIndex(w.id()) == w.ordinal(), "杖の番号がずれる");
        }
        T.check(DesariaLooks.staffIndex("") == -1 && DesariaLooks.armsIndex(UUID.randomUUID(), "staff") == -1, "杖に個体の候補がある");
        T.check(DesariaLooks.armsIndex(UUID.randomUUID(), "bow") == -1 && DesariaLooks.armsLook(UUID.randomUUID(), "bow") == null, "弓に候補がある");
        helper.succeed();
    }
}
