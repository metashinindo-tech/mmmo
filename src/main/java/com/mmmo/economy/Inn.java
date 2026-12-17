package com.mmmo.economy;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.npc.NpcDef;
import com.mmmo.npc.NpcDefs;
import com.mmmo.playerclass.Progression;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.redspace.ironsspellbooks.api.registry.AttributeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.jetbrains.annotations.Nullable;

/**
 * 宿屋(依頼者の指示 2026-11-15)。宿屋の主人(NPC の役目 inn。tools/gen_inns.py)に泊まると、体力とマナが満タンになり、その宿が復活の場所になる
 * (DeathPenalty が近くの大都市より先に使う)。夜に泊まると朝になる(依頼者の指示 2026-11-17。下の「夜を越す」。昼は時間を進めない)。休まずに AWAKE_LIMIT 起きていると寝不足(移動の速さと攻撃・呪文が 1 割下がる)。
 * 起きている時間は遊んでいる間だけ数える(抜けている間は数えない)。部屋代 = 1 レベル分の稼ぎ × FEE(私の判断の初期値)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Inn {

    /** 寝不足になるまでの起きている時間(tick。ゲーム内の 3 日 = 現実の 60 分)、確かめる間隔、部屋代の割合。 */
    public static final long AWAKE_LIMIT = 24000L * 3;
    public static final int CHECK = 20;
    public static final double FEE = 0.02;
    /** 家で休んだ時の復活の場所の記録の頭("home:x,y,z"。economy/Estate)。 */
    public static final String HOME = "home:";

    /** @param respawn 復活の場所にした宿屋の主人(無ければ "")、@param awake 休んでから起きている tick */
    public record Data(String respawn, long awake) {
        public static final Data NEW = new Data("", 0);
        public static final Codec<Data> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.optionalFieldOf("respawn", "").forGetter(Data::respawn),
                Codec.LONG.optionalFieldOf("awake", 0L).forGetter(Data::awake)
        ).apply(i, Data::new));
    }

    private Inn() {}

    // ---- 夜を越す(依頼者の指示 2026-11-17)
    // 夜(バニラのベッドで寝られる時刻)に宿へ泊まると、次の朝になる。時刻は全員で 1 つなので、ほかに遊んでいる人が居る時は、
    // バニラの寝る決まり(ゲームルール playersSleepingPercentage。既定 100 = 全員)と同じ割合の人が、その夜に宿で休んだ時に朝になる。
    // ゲームルール doDaylightCycle が切ってあれば進めない。わが家で休む(restHome)は時間を進めない(前のまま)。

    /** 夜の始まりと終わり(1 日 24000 の中の時刻。バニラのベッドと同じ)。 */
    public static final long NIGHT_START = 12542, NIGHT_END = 23460, DAY = 24000;
    /** その夜に宿で休んだ人(プレイヤー → 休んだ日の番号)。メモリだけ。 */
    private static final java.util.Map<java.util.UUID, Long> RESTED = new java.util.HashMap<>();

    public static boolean isNight(long dayTime) {
        long t = Math.floorMod(dayTime, DAY);
        return t >= NIGHT_START && t < NIGHT_END;
    }

    /** 次の朝の時刻(バニラの寝た後と同じ: 次の日の 0)。 */
    public static long morningAfter(long dayTime) {
        long next = dayTime + DAY;
        return next - Math.floorMod(next, DAY);
    }

    /** 朝にするのに要る人数(バニラと同じ: 人数 × 割合 を切り上げ、1 人以上)。 */
    public static int needed(int online, int percent) {
        return Math.max(1, net.minecraft.util.Mth.ceil(online * percent / 100F));
    }

    /** 夜に宿で休んだ: 要る人数が揃えば朝にする。朝にしたら true。 */
    public static boolean passNight(ServerPlayer p) {
        net.minecraft.server.level.ServerLevel clock = p.server.overworld();   // 時刻はオーバーワールドの物を全部の次元が使う
        long now = clock.getDayTime();
        if (!isNight(now) || !clock.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DAYLIGHT)) return false;
        long day = Math.floorDiv(now, DAY);
        RESTED.values().removeIf(d -> d != day);
        RESTED.put(p.getUUID(), day);
        java.util.Set<java.util.UUID> online = new java.util.HashSet<>();
        for (ServerPlayer o : p.server.getPlayerList().getPlayers()) if (!o.isSpectator()) online.add(o.getUUID());
        online.add(p.getUUID());
        int rested = 0;
        for (java.util.UUID id : online) if (RESTED.containsKey(id)) rested++;
        int need = needed(online.size(), clock.getGameRules().getInt(net.minecraft.world.level.GameRules.RULE_PLAYERS_SLEEPING_PERCENTAGE));
        if (rested < need) {
            Component wait = Component.translatable("mmmo.inn.waiting", p.getDisplayName(), need - rested);
            for (ServerPlayer o : p.server.getPlayerList().getPlayers()) o.displayClientMessage(wait, false);
            return false;
        }
        clock.setDayTime(morningAfter(now));
        RESTED.clear();
        Component morning = Component.translatable("mmmo.inn.morning");
        for (ServerPlayer o : p.server.getPlayerList().getPlayers()) o.displayClientMessage(morning, false);
        if (!p.server.getPlayerList().getPlayers().contains(p)) p.displayClientMessage(morning, false);
        return true;
    }

    public static Data get(ServerPlayer p) {
        return p.getData(ModAttachments.INN);
    }

    public static long fee(int level) {
        return Math.max(1, Math.round(Baseline.levelIncome(Baseline.data(), level) * FEE));
    }

    public static boolean sleepy(long awake) {
        return awake >= AWAKE_LIMIT;
    }

    /** 泊まる。泊まれたら true。 */
    public static boolean rest(ServerPlayer p, String keeper) {
        NpcDef def = NpcDefs.LOADER.get(Mmmo.id(keeper));
        if (def == null || !"inn".equals(def.role())) return false;
        long fee = fee(Progression.get(p).level());
        if (Money.get(p) < fee) {
            p.displayClientMessage(Component.translatable("mmmo.inn.poor", fee), false);
            return false;
        }
        Money.spend(p, fee);
        refresh(p, keeper);
        p.displayClientMessage(Component.translatable("mmmo.inn.rested", fee), false);
        com.mmmo.quest.Secrets.onInnRest(p);   // 隠し依頼(宿の常連)
        passNight(p);   // 夜なら朝になる
        return true;
    }

    /** わが家で休む(無料。economy/Estate)。家の中でなければ false。 */
    public static boolean restHome(ServerPlayer p) {
        if (!Estate.atHome(p)) return false;
        BlockPos at = p.blockPosition();
        refresh(p, HOME + at.getX() + "," + at.getY() + "," + at.getZ());
        p.displayClientMessage(Component.translatable("mmmo.estate.rested"), false);
        return true;
    }

    /** 休んだ: 体力とマナが満タン、寝不足が解け、復活の場所を respawn にする。 */
    private static void refresh(ServerPlayer p, String respawn) {
        p.setHealth(p.getMaxHealth());
        com.mmmo.loot.GearIds.addMana(p, p.getAttributeValue(AttributeRegistry.MAX_MANA));
        p.removeEffect(ModEffects.SLEEPY);
        p.setData(ModAttachments.INN, new Data(respawn, 0));
    }

    /** 復活の足元(宿屋の主人の立つ所)。宿で休んでいなければ null。 */
    @Nullable
    public static BlockPos respawnPos(ServerPlayer p) {
        BlockPos home = home(p);
        if (home != null) return home;
        NpcDef def = keeper(p);
        return def == null ? null : new BlockPos(def.x(), def.y(), def.z());
    }

    public static float respawnYaw(ServerPlayer p) {
        NpcDef def = keeper(p);
        return def == null ? 180F : def.yaw() + 180F;
    }

    /** 家で休んだ所(家を手放していれば null)。 */
    @Nullable
    private static BlockPos home(ServerPlayer p) {
        String r = get(p).respawn();
        if (!r.startsWith(HOME) || Estate.homeOf(p) == null) return null;
        try {
            String[] s = r.substring(HOME.length()).split(",");
            return new BlockPos(Integer.parseInt(s[0]), Integer.parseInt(s[1]), Integer.parseInt(s[2]));
        } catch (RuntimeException e) {
            return null;
        }
    }

    @Nullable
    private static NpcDef keeper(ServerPlayer p) {
        String id = get(p).respawn();
        // 家で休んだ記録("home:x,y,z")は宿屋の主人ではない(名前に使えない文字が入るので Mmmo.id に渡すと落ちる。2026-11-22 の落ちた報告)
        if (id.isEmpty() || id.startsWith(HOME)) return null;
        net.minecraft.resources.ResourceLocation rl = net.minecraft.resources.ResourceLocation.tryBuild(Mmmo.MOD_ID, id);
        if (rl == null) return null;
        NpcDef def = NpcDefs.LOADER.get(rl);
        return def != null && "inn".equals(def.role()) ? def : null;
    }

    /** 起きている時間を進め、寝不足を付ける・外す(入る経路と解く経路: 起きている時間が上限を超える ↔ 宿で休む)。 */
    public static void tick(ServerPlayer p, long ticks) {
        Data d = get(p);
        long awake = Math.min(AWAKE_LIMIT * 2, d.awake() + ticks);
        if (awake != d.awake()) p.setData(ModAttachments.INN, new Data(d.respawn(), awake));
        if (sleepy(awake)) {
            if (!p.hasEffect(ModEffects.SLEEPY)) p.displayClientMessage(Component.translatable("mmmo.inn.sleepy"), false);
            p.addEffect(new MobEffectInstance(ModEffects.SLEEPY, CHECK * 3, 0, false, false, true));
        } else if (p.hasEffect(ModEffects.SLEEPY)) p.removeEffect(ModEffects.SLEEPY);
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer p && !(p instanceof net.neoforged.neoforge.common.util.FakePlayer) && p.tickCount % CHECK == 0) tick(p, CHECK);
    }
}
