package com.mmmo.combat.mana;

import com.mmmo.Mmmo;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.registry.AttributeRegistry;
import io.redspace.ironsspellbooks.network.SyncManaPacket;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import yesman.epicfight.registry.entries.EpicFightAttributes;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * マナの統合(サーバー)。毎 tick、プレイヤーごとに Epic Fight のスタミナと Iron's Spells のマナを突き合わせる(計算は ManaBridge)。
 * 状態はその場限り(WeakHashMap)。ログアウト・死亡で消えても、次の tick に写し直すだけで済む。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class ManaBridgeEvents {

    /** Epic Fight のスタミナ回復を止める補正の ID。 */
    public static final ResourceLocation NO_STAMINA_REGEN = Mmmo.id("unified_mana_no_stamina_regen");

    private record Last(float stamina, float maxStamina) {}

    private static final Map<ServerPlayer, Last> LAST = new WeakHashMap<>();

    private ManaBridgeEvents() {}

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player) sync(player);
    }

    /** 1人ぶんの突き合わせ。Epic Fight の体か最大マナが無ければ何もしない(false)。 */
    public static boolean sync(ServerPlayer player) {
        fillFirstTime(player);
        ServerPlayerPatch patch = EpicFightCapabilities.getEntityPatch(player, ServerPlayerPatch.class);
        AttributeInstance maxManaAttr = player.getAttribute(AttributeRegistry.MAX_MANA);
        if (patch == null || maxManaAttr == null) return false;
        stopStaminaRegen(player);

        MagicData magic = MagicData.getPlayerMagicData(player);
        float maxStamina = patch.getMaxStamina();
        float stamina = patch.getStamina();
        float maxMana = (float) maxManaAttr.getValue();
        float mana = magic.getMana();

        Last last = LAST.get(player);
        float expected = last != null && last.maxStamina() == maxStamina ? last.stamina() : Float.NaN;
        // 減りの補正は足し算(2026-11-25)。鎧装型の「マナが半分」は決まり(掛け算の 0.5。依頼者の指示 2026-11-25 で 0 → 半分)
        boolean guarding = com.mmmo.combat.weapon.Shield.guarding(patch);
        ManaBridge.Result r = ManaBridge.reconcile(expected, stamina, maxStamina, mana, maxMana, com.mmmo.desaria.Desarias.guardScale(player, guarding)
                * (float) Math.max(0.1, com.mmmo.combat.DamageSum.sum(com.mmmo.skill.RareSkills.dodgeScale(player, guarding),   // 超加速(レアスキル): 回避のマナ
                        com.mmmo.playerclass.ClassTraits.guardScale(player, guarding),   // 騎士: ガードのマナ −30%
                        com.mmmo.playerclass.ClassTraits.dodgeScale(player, guarding),   // 暗殺者の身軽: 回避のマナ −30%
                        1 - com.mmmo.passive.Passives.special(player, guarding ? "guard_mana" : "dodge_mana"))));   // 盾の手入れ・身軽(パッシブ)

        if (Math.abs(r.mana() - mana) > ManaBridge.EPSILON) {
            magic.setMana(r.mana());
            // Iron's Spells は回復の時しかマナを送らない。こちらで変えた分は自分で送る
            if (player.connection != null) PacketDistributor.sendToPlayer(player, new SyncManaPacket(magic));
        }
        if (Math.abs(r.stamina() - stamina) > ManaBridge.EPSILON) patch.setStamina(r.stamina());
        if (last == null)
            Mmmo.LOGGER.info("マナ統合を開始: {} マナ {}/{} → スタミナ {}/{}", player.getGameProfile().getName(), r.mana(), maxMana, patch.getStamina(), maxStamina);
        LAST.put(player, new Last(patch.getStamina(), maxStamina));
        return true;
    }

    /**
     * Epic Fight 自身のスタミナ回復を止める(回復量の能力値をちょうど 0 にする)。
     * 中途半端に小さい値にしない: Epic Fight は回復量が 0 より大きいと 30×回復量 の整数で割るので、小さい値は 0 除算で落ちる。
     * 補正は保存しない(transient)。入り直し・復活の後は、次の tick にここで付け直す。
     */
    private static void stopStaminaRegen(ServerPlayer player) {
        AttributeInstance regen = player.getAttribute(EpicFightAttributes.STAMINA_REGEN);
        if (regen != null && !regen.hasModifier(NO_STAMINA_REGEN)) regen.addTransientModifier(noStaminaRegen());
    }

    /** 初めての満タンを済ませたかの印(死んでも残るプレイヤーの情報 PERSISTED_NBT_TAG の下)。 */
    public static final String MANA_FILLED = "mmmo_mana_filled";

    /**
     * 新規プレイヤーのマナを1回だけ満タンにする(Iron's Spells は新規のマナが 0。依頼者の決定 2026-11-11: 初回だけ満タン)。
     * 満タンにしたら true。2回目からは何もしない。最大マナが無ければ何もしない(印も付けない)。
     */
    public static boolean fillFirstTime(ServerPlayer player) {
        CompoundTag root = player.getPersistentData();
        if (!root.contains(Player.PERSISTED_NBT_TAG)) root.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        CompoundTag kept = root.getCompound(Player.PERSISTED_NBT_TAG);
        AttributeInstance maxManaAttr = player.getAttribute(AttributeRegistry.MAX_MANA);
        if (kept.getBoolean(MANA_FILLED) || maxManaAttr == null) return false;
        MagicData magic = MagicData.getPlayerMagicData(player);
        magic.setMana((float) maxManaAttr.getValue());
        if (player.connection != null) PacketDistributor.sendToPlayer(player, new SyncManaPacket(magic));
        kept.putBoolean(MANA_FILLED, true);
        return true;
    }

    /** 回復量を 0 にする補正(最後に 0 倍する)。 */
    public static AttributeModifier noStaminaRegen() {
        return new AttributeModifier(NO_STAMINA_REGEN, -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    }
}
