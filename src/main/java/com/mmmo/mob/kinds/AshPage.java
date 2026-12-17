package com.mmmo.mob.kinds;

import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.MobFx;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * 燃えさしの頁(依頼者の指示 2026-11-20: 灰の不死鳥が倒れると周りに刺さる頁。全部壊すと本当に倒れる。残った頁の分だけ蘇る)。
 * 動かず、攻撃しない。体力は持ち主(AshPhoenix)が決める。持ち主が居なくなるか、持ち主が蘇ると消える。保存しない(持ち主の灰の山と一緒に置き直さない)。
 */
public class AshPage extends MmmoMob {

    public static final String ID = "ash_page";
    public static final int COLOR = 0xFF8828;

    @Nullable
    private UUID owner;

    public AshPage(EntityType<? extends AshPage> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return COLOR;
    }

    public void setOwner(UUID id) {
        owner = id;
    }

    @Override
    protected List<Move> buildMoves() {
        return List.of();
    }

    @Override
    public boolean canAct() {
        return false;
    }

    @Override
    protected boolean isImmobile() {
        return true;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide || tickCount % 10 != 0) return;
        Entity o = owner == null ? null : ((ServerLevel) level()).getEntity(owner);
        if (!(o instanceof AshPhoenix p) || !p.isAlive() || !p.ashen()) discard();
    }

    /** 壊れた: 燃え尽きて消える(落とし物・経験値なし)。 */
    @Override
    public void die(DamageSource source) {
        if (!level().isClientSide) {
            Moves.fx(this, MobFx.Kind.BURST, position().add(0, 1.0, 0), 1.8, COLOR);
            Moves.sound(this, SoundEvents.FIRE_EXTINGUISH, 1.2F, 0.8F);
            discard();
            return;
        }
        super.die(source);
    }

    /** ボスの取り巻きでも少し素材を落とす(2026-12-14)。 */
    @Override
    protected boolean dropsWhenSummoned() {
        return true;
    }
}
