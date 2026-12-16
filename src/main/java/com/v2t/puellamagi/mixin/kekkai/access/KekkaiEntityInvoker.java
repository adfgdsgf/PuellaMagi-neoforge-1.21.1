package com.v2t.puellamagi.mixin.kekkai.access;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * 访问 {@link Entity} 上两个受保护成员——把玩家实体从一个客户端世界搬到另一个。
 *
 * <h2>为什么需要手动搬运，而不是让原版去做</h2>
 * 原版把"实体换世界"这件事完全绑在服务端的 {@code changeDimension} 与客户端的
 * {@code Minecraft#setLevel} 上，后者会重建整个客户端世界（含加载屏）。
 * 无缝切换绕开了那条路径，于是"玩家现在属于哪个世界"这件事就得自己维护。
 *
 * <h2>不维护会怎样</h2>
 * {@code Entity#level} 是实体做<b>碰撞检测、方块查询、光照采样</b>时的世界来源。
 * 若只换了 {@code mc.level} 而玩家自己的 level 引用还指向旧世界，
 * 玩家会在新地形里穿墙，同时被旧世界那些看不见的方块卡住——
 * 这种"视觉与物理属于两个世界"的状态没有任何报错，只会让人觉得操作诡异。
 *
 * <h2>为什么用 Invoker 而不是把方法改成 public</h2>
 * 这两个方法受保护是原版有意为之（它们只该在换维度流程里被调用）。
 * 用 Invoker 精确开一个口子，比用 AccessTransformer 全局放开可见性更克制，
 * 也让"谁在动这件事"在代码里留有痕迹。
 */
@Mixin(Entity.class)
public interface KekkaiEntityInvoker {

    /**
     * 清除 removed 标记。
     *
     * <p>必须在从旧世界摘除之后、加入新世界之前调用：{@code removeEntity} 会打上
     * removed 标记，而新世界在 tick 时看到这个标记会立刻把他<b>再摘一次</b>，
     * 结果是玩家实体在两个世界里都不存在。</p>
     */
    @Invoker("unsetRemoved")
    void puellamagi$unsetRemoved();

    /**
     * 改写实体持有的世界引用。
     */
    @Invoker("setLevel")
    void puellamagi$setLevel(Level 世界);
}
