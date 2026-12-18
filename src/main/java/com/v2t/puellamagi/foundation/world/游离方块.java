package com.v2t.puellamagi.foundation.world;

import com.v2t.puellamagi.core.registry.ModEntities;
import com.v2t.puellamagi.foundation.physics.地面支撑;
import com.v2t.puellamagi.mixin.access.FallingBlockEntityAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;
import com.v2t.puellamagi.foundation.physics.质量属性;

/** 被外力从地形中移出的普通方块。受控时保留实体碰撞，失去约束后交给原版落地。 */
public final class 游离方块 extends FallingBlockEntity implements 质量属性.载体 {
    @Override public 质量属性 质量参数() { return 质量属性.标准方块; }

    private long 最后控制刻 = Long.MIN_VALUE;

    public 游离方块(EntityType<? extends FallingBlockEntity> type, Level level) { super(type, level); }

    public static boolean 可移动(Level level, BlockPos pos, BlockState state) {
        return !state.hasBlockEntity() && state.getFluidState().isEmpty()
                && state.getPistonPushReaction() == PushReaction.NORMAL
                && state.isCollisionShapeFullBlock(level,pos) && state.getDestroySpeed(level,pos) >= 0;
    }

    public static Optional<游离方块> 拔起(ServerPlayer owner, BlockPos pos, BlockState state, boolean enabled) {
        var level = owner.serverLevel();
        if (!可移动(level,pos,state) || !方块破坏工具.能力破坏(owner,pos,state,enabled,false)) return Optional.empty();
        var block = new 游离方块(ModEntities.LOOSE_BLOCK.get(),level);
        ((FallingBlockEntityAccessor)(FallingBlockEntity)block).puellamagi$setBlockState(state);
        block.setStartPos(pos);
        block.moveTo(Vec3.atBottomCenterOf(pos));
        block.维持();
        if (level.addFreshEntity(block)) return Optional.of(block);
        if (level.isEmptyBlock(pos)) level.setBlockAndUpdate(pos,state);
        return Optional.empty();
    }

    public void 维持() { 最后控制刻 = level().getGameTime(); }

    @Override public void tick() {
        // 兼容实体先于施法者更新。存档重载后未重新接续的块会自然落地。
        if (level().isClientSide() || 最后控制刻 >= level().getGameTime()-1) {
            baseTick();
            applyGravity();
            move(MoverType.SELF,getDeltaMovement());
            var v = getDeltaMovement();
            if (onGround() && v.horizontalDistanceSqr() > 0) {
                var pos = getBlockPosBelowThatAffectsMyMovement();
                double slip = level().getBlockState(pos).getFriction(level(),pos,this);
                v = 地面支撑.滑动(v,getGravity(),slip);
            }
            setDeltaMovement(v.scale(.98));
        } else super.tick();
    }
}
