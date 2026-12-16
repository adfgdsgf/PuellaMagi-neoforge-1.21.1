package com.v2t.puellamagi.mixin.kekkai.access;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 访问离屏渲染同步发现可见区段所需的原版渲染状态。 */
@Mixin(LevelRenderer.class)
public interface KekkaiRenderChunksAccessor {

    @Accessor("visibleSections")
    ObjectArrayList<SectionRenderDispatcher.RenderSection> puellamagi$取可见区块表();

    @Accessor("viewArea")
    ViewArea puellamagi$取视区();
}
