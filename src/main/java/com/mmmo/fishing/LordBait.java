package com.mmmo.fishing;

import com.mmmo.Mmmo;
import com.mmmo.world.Continent;
import com.mmmo.world.FishPonds;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.loot.LootModifier;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.jetbrains.annotations.Nullable;

/**
 * 主の餌(依頼者の決定 2026-12-13: 主の池で主の餌を付けると、条件の時に主が必ず掛かる。運の下限は見ない。主は池の外と餌の無い時は出ない)。
 * Hands-On Fishing は釣りの落とし物の表(minecraft:gameplay/fishing)を竿(TOOL)と浮きの場所(ORIGIN)で引くので、
 * その表に掛ける本作の落とし物の差し替え(この Global Loot Modifier)で、竿の餌の枠と場所と条件を見て主に差し替える。
 * Tide は「バニラの魚」だけを引き直すので、ここで出した主はそのまま掛かる(Hands-On 1.21.1 版の CatchRoll と Tide の繋ぎで確かめた)。
 */
public final class LordBait extends LootModifier {

    /** 地域 → 主が掛かる条件(tools/gen_fishing.py の LORDS と同じ。緩めた後の条件)。 */
    public enum When { NIGHT, RAIN_OR_NIGHT, MORNING }

    public static final Map<String, When> WHEN = Map.of("riefe", When.NIGHT, "elda", When.RAIN_OR_NIGHT, "calm", When.MORNING, "glacie", When.NIGHT, "nocte", When.RAIN_OR_NIGHT);
    /** 夜 = 13000〜23000、朝 = 23000〜翌 5000(5 時〜11 時)。 */
    public static final int NIGHT_FROM = 13000, NIGHT_TO = 23000, MORNING_TO = 5000;

    public static final DeferredRegister<MapCodec<? extends IGlobalLootModifier>> SERIALIZERS = DeferredRegister.create(NeoForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, Mmmo.MOD_ID);
    public static final MapCodec<LordBait> CODEC = RecordCodecBuilder.mapCodec(i -> codecStart(i).apply(i, LordBait::new));

    static {
        SERIALIZERS.register("lord_bait", () -> CODEC);
    }

    public LordBait(LootItemCondition[] conditions) {
        super(conditions);
    }

    @Override
    public MapCodec<? extends IGlobalLootModifier> codec() {
        return CODEC;
    }

    /** 餌の地域(主の餌 mmmo:lord_bait_&lt;地域&gt; でなければ null)。 */
    @Nullable
    public static String baitRegion(ItemStack bait) {
        if (bait.isEmpty()) return null;
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(bait.getItem());
        if (!id.getNamespace().equals(Mmmo.MOD_ID) || !id.getPath().startsWith("lord_bait_")) return null;
        String r = id.getPath().substring("lord_bait_".length());
        return WHEN.containsKey(r) ? r : null;
    }

    /** 主が掛かる条件か(時刻 dayTime、雨)。 */
    public static boolean timeOk(When w, long dayTime, boolean rain) {
        long t = Math.floorMod(dayTime, 24000L);
        boolean night = t >= NIGHT_FROM && t < NIGHT_TO;
        return switch (w) {
            case NIGHT -> night;
            case RAIN_OR_NIGHT -> night || rain;
            case MORNING -> t >= NIGHT_TO || t < MORNING_TO;
        };
    }

    /** 竿・場所・時刻で主が掛かるなら、その主の品(無ければ空)。 */
    public static ItemStack lordFor(ServerLevel level, ItemStack rod, Vec3 at) {
        String region = baitRegion(HandsOn.tackle(rod, HandsOn.BAIT));
        if (region == null) return ItemStack.EMPTY;
        FishPonds.Pond pond = FishPonds.at(at.x, at.z);
        if (pond == null || !Fishing.key(pond.region()).equals(region)) return ItemStack.EMPTY;
        if (!timeOk(WHEN.get(region), level.getDayTime(), level.isRaining())) return ItemStack.EMPTY;
        FishRegionDef def = Fishing.region(region);
        if (def == null) return ItemStack.EMPTY;
        Item lord = BuiltInRegistries.ITEM.get(ResourceLocation.parse(def.lord()));
        return lord == Items.AIR ? ItemStack.EMPTY : new ItemStack(lord);
    }

    @Override
    protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> loot, LootContext ctx) {
        ItemStack rod = ctx.getParamOrNull(LootContextParams.TOOL);
        Vec3 at = ctx.getParamOrNull(LootContextParams.ORIGIN);
        if (rod == null || at == null || !HandsOn.isRod(rod)) return loot;
        ItemStack lord = lordFor(ctx.getLevel(), rod, at);
        if (lord.isEmpty()) return loot;
        ObjectArrayList<ItemStack> out = new ObjectArrayList<>();
        out.add(lord);
        return out;
    }

    /** 地域の主の池に居るか(Continent の地域で見る)。 */
    public static boolean inPondOf(double x, double z, Continent.Region r) {
        FishPonds.Pond p = FishPonds.at(x, z);
        return p != null && p.region() == r;
    }
}
