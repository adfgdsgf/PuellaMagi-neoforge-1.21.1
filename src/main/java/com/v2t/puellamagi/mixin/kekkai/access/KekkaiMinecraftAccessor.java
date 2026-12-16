package com.v2t.puellamagi.mixin.kekkai.access;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * 让 {@code Minecraft#levelRenderer} 可写——无缝切换的核心开关之一。
 *
 * <h2>为什么必须换渲染器，而不是只换 Level</h2>
 * {@code LevelRenderer} 内部缓存着<b>整个世界的区块网格</b>（编译好的顶点缓冲）。
 * 若只换 {@code mc.level} 而复用同一个渲染器，就必须调用
 * {@code levelRenderer.setLevel(新世界)}，那会清空全部区块网格并重新编译——
 * 表现就是用户明确不想要的"看到地形在加载"。
 *
 * <p>每个维度配一个自己的渲染器后，切换只是换指针：两边的区块网格都还在，
 * 来回穿梭都是瞬间完成。代价是多一份渲染缓冲的显存占用，
 * 这正是沉浸式传送门付出的同一笔代价。</p>
 *
 * <h2>为什么用 {@code @Mutable}</h2>
 * 该字段是 {@code final} 的。{@code @Mutable} 让 Mixin 去掉 final 标记，
 * 使 setter 能通过字节码校验。这是标准做法，不涉及反射。
 */
@Mixin(Minecraft.class)
public interface KekkaiMinecraftAccessor {

    @Accessor("levelRenderer")
    LevelRenderer puellamagi$getLevelRenderer();

    @Mutable
    @Accessor("levelRenderer")
    void puellamagi$setLevelRenderer(LevelRenderer 渲染器);
}
