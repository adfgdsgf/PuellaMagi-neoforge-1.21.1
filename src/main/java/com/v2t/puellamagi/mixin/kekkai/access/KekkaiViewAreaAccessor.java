package com.v2t.puellamagi.mixin.kekkai.access;

import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** 按方块坐标访问 ViewArea 中供同步可见性检测使用的渲染区段。 */
@Mixin(ViewArea.class)
public interface KekkaiViewAreaAccessor {

    /** 水平坐标按网格尺寸取模，调用方须核对返回区段的原点。 */
    @Nullable
    @Invoker("getRenderSectionAt")
    SectionRenderDispatcher.RenderSection puellamagi$取渲染块(BlockPos 方块位置);
}
