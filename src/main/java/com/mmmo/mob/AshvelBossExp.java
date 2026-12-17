package com.mmmo.mob;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

/**
 * 灰都の主の経験値(依頼者の決定 2026-12-01「依頼とボスの経験値を厚く」。総点検で、灰都は狩場が無く Lv50 → 60 に上がる手段が少なかった)。
 * 灰都の主(浮き島の空の番人・焼けた記録庫の灰の不死鳥・火口の竜・灰に沈む王)は、倒すとそのレベルの次のレベルまでの経験値の SHARE 割を渡す
 * (雑魚の式 Baseline.mobExp の代わり。レベル差の減り・仲間の分配・補正は他の敵と同じに掛かる)。上限のレベル以上は上限の手前の量。
 * 終章の依頼の経験値の割合(tools/gen_story_ashvel.py)と合わせて、Lv50 → 60 の大半を依頼と主たちで賄う(依頼で約 4.5 割、主を 10 回ほど倒して約 4.5 割)。
 */
public final class AshvelBossExp {

    /** 主 1 体を倒した時の、次のレベルまでの経験値の割合。 */
    public static final double SHARE = 0.4;
    public static final Set<ResourceLocation> BOSSES = Set.of(Mmmo.id("sky_warden"), Mmmo.id("ash_phoenix"), Mmmo.id("crater_dragon"), Mmmo.id("sunken_ash_king"));

    private AshvelBossExp() {}

    /** その敵の経験値の元(レベル差の減り・分配・補正を掛ける前)。 */
    public static double baseExp(MmmoMob mob, MobDef d) {
        if (BOSSES.contains(BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()))) return exp(mob.mobLevel());
        return Baseline.mobExp(d.role(), mob.mobLevel());
    }

    /** 灰都の主 1 体の経験値(レベル level)。 */
    public static double exp(int level) {
        return Baseline.expBase(Math.min(level, Baseline.data().levelCap() - 1)) * SHARE;   // 後半の重さを掛けない(2026-12-18)
    }
}
