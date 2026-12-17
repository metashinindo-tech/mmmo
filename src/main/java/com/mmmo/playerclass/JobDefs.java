package com.mmmo.playerclass;

import com.mmmo.Mmmo;
import com.mmmo.core.data.RpgJsonLoader;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/**
 * 上級職の定義の一覧(data/mmmo/rpg/jobs/)。壊れたファイルは読み飛ばし、下の既定値へ戻す。
 * P2b は名前と系統だけ(スキル・必殺技・転職試練は P4)。基本職が入るたびに、その 2 系統を足す。
 */
public final class JobDefs {

    public static final RpgJsonLoader<JobDef> LOADER = new RpgJsonLoader<>("jobs", JobDef.CODEC, defaults());

    private JobDefs() {}

    private static Map<ResourceLocation, JobDef> defaults() {
        Map<ResourceLocation, JobDef> m = new LinkedHashMap<>();
        put(m, "dragoon", ClassDefs.WARRIOR);
        put(m, "heavy_lancer", ClassDefs.WARRIOR);
        put(m, "paladin", ClassDefs.KNIGHT);
        put(m, "bastion", ClassDefs.KNIGHT);
        put(m, "shadow_blade", ClassDefs.ASSASSIN);
        put(m, "venomancer", ClassDefs.ASSASSIN);
        put(m, "sniper", ClassDefs.ARCHER);
        put(m, "hunter", ClassDefs.ARCHER);
        put(m, "sage", ClassDefs.MAGE);
        put(m, "archmage", ClassDefs.MAGE);
        return m;
    }

    private static void put(Map<ResourceLocation, JobDef> m, String id, String base) {
        m.put(Mmmo.id(id), new JobDef(base, JobDef.ADVANCE_LEVEL, "", List.of(), ""));
    }

    /** 上級職があるか。 */
    public static boolean exists(String jobId) {
        return !jobId.isEmpty() && ResourceLocation.isValidPath(jobId) && LOADER.all().containsKey(Mmmo.id(jobId));
    }

    /** 上級職の定義。なし・無くなった上級職は JobDef.NONE(落とさない)。 */
    public static JobDef of(String jobId) {
        if (jobId.isEmpty() || !ResourceLocation.isValidPath(jobId)) return JobDef.NONE;
        return LOADER.getOr(Mmmo.id(jobId), JobDef.NONE);
    }
}
