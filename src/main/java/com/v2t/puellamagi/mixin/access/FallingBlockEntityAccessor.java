// 文件路径: src/main/java/com/v2t/puellamagi/mixin/access/FallingBlockEntityAccessor.java

package com.v2t.puellamagi.mixin.access;

import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * FallingBlockEntity 访问器
 *
 * 暴露两个私有成员供灾厄系统的"导向坠物"使用：
 * - cancelDrop：设为 true 后，落地时既不放置方块、也不掉落为物品（纯砸击 + 伤害，无残留）
 * - blockState：自定义下落方块实体需要设置自身的方块外观（如铁砧）
 */
@Mixin(FallingBlockEntity.class)
public interface FallingBlockEntityAccessor {

    @Accessor("cancelDrop")
    void puellamagi$setCancelDrop(boolean value);

    @Accessor("blockState")
    void puellamagi$setBlockState(BlockState state);
}
