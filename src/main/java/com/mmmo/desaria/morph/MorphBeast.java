package com.mmmo.desaria.morph;

import com.mmmo.mob.GaitController;
import com.mmmo.mob.Gaits;
import java.util.List;
import java.util.Map;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * 変身型デザリアの獣の見た目(依頼者の指示 2026-11-23: 理論書の通りに作り直す)。クライアントだけで作り、変身した人の代わりに描く(client/fx/MorphRender)。
 * 世界には出さない。形・絵・動きは tools/gen_mobs.py の morph_&lt;獣&gt;。歩容は持ち主の速さで選ぶ(mob/Gaits)。
 * 技の動きはサーバーの合図(MorphAnimPayload)で始める。
 */
public class MorphBeast extends LivingEntity implements GeoEntity {
    /** 獣ごとの、技の名前 → 動きの名前(通常攻撃は "attack")。 */
    public static final Map<MorphKind, Map<String, String>> ANIMS = Map.of(
            MorphKind.WOLF, Map.of("attack", "bite", "pounce", "lunge", "maul", "maul", "howl", "howl", "pack", "pack"),
            MorphKind.APE, Map.of("attack", "punch", "grab", "grab", "leap", "leap", "rock", "hurl", "beat", "beat"),
            MorphKind.SPIDER, Map.of("attack", "bite", "leap", "swing", "web", "web", "fang", "bite", "miasma", "rain"),
            MorphKind.RAVAGER, Map.of("attack", "gore", "charge", "charge", "gore", "gore", "bellow", "bellow", "stomp", "stomp"));

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private MorphKind kind = MorphKind.WOLF;
    /** 持ち主の水平の速さ(ブロック/秒。なめらかにした値)。 */
    private double gaitSpeed;
    private Gaits.Gait gait;
    private int color = 0xFFFFFF;

    public MorphBeast(EntityType<? extends MorphBeast> type, Level level) {
        super(type, level);
    }

    /** 動きの名前(無ければ null)。 */
    public static String anim(MorphKind kind, String move) {
        Map<String, String> m = ANIMS.get(kind);
        return m == null ? null : m.get(move);
    }

    public static String model(MorphKind kind) {
        return "morph_" + kind.id;
    }

    public void setKind(MorphKind kind) {
        this.kind = kind;
    }

    public MorphKind kind() {
        return kind;
    }

    public int color() {
        return color;
    }

    public void setColor(int color) {
        this.color = color;
    }

    /** 持ち主の速さを写す(毎フレーム。ブロック/秒)。 */
    public void feedSpeed(double speed) {
        gaitSpeed += (speed - gaitSpeed) * 0.3;
    }

    /** 技の動きを始める(サーバーの合図)。 */
    public void play(String move) {
        String a = anim(kind, move);
        if (a != null) triggerAnim("action", a);
    }

    private RawAnimation raw(String name, boolean loop) {
        String full = "animation." + model(kind) + "." + name;
        return loop ? RawAnimation.begin().thenLoop(full) : RawAnimation.begin().thenPlay(full);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        RawAnimation idle = raw("idle", true);
        List<Gaits.Gait> gaits = Gaits.of(model(kind));
        Map<String, RawAnimation> loops = new java.util.HashMap<>();
        // 歩容は速さで選び、再生の速さを実際の移動の速さに合わせる(MmmoMob と同じ)
        controllers.add(new GaitController<>(this, "move", 5, state -> {
            GaitController<MorphBeast> ctl = (GaitController<MorphBeast>) state.getController();
            if (gaits.isEmpty() || gaitSpeed < Gaits.STOP_SPEED) {
                gait = null;
                ctl.rate(1.0);
                return state.setAndContinue(idle);
            }
            gait = Gaits.pick(gaits, gaitSpeed, gait);
            ctl.rate(Gaits.rate(gait, gaitSpeed));
            return state.setAndContinue(loops.computeIfAbsent(gait.anim(), n -> raw(n, true)));
        }));
        AnimationController<MorphBeast> action = new AnimationController<>(this, "action", 2, state -> PlayState.STOP);
        Map<String, String> moves = ANIMS.getOrDefault(kind, Map.of());
        for (String n : new java.util.LinkedHashSet<>(moves.values())) action.triggerableAnim(n, raw(n, false));
        controllers.add(action);
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    @Override
    public Iterable<ItemStack> getArmorSlots() {
        return List.of();
    }

    @Override
    public ItemStack getItemBySlot(EquipmentSlot slot) {
        return ItemStack.EMPTY;
    }

    @Override
    public void setItemSlot(EquipmentSlot slot, ItemStack stack) {
    }

    @Override
    public HumanoidArm getMainArm() {
        return HumanoidArm.RIGHT;
    }
}
