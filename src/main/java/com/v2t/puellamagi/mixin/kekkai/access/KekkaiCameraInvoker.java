package com.v2t.puellamagi.mixin.kekkai.access;

import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * 让 {@code Camera#setPosition} 可被调用——把摄像机临时挪到传送面的另一侧。
 *
 * <h2>为什么要挪现有摄像机，而不是新建一个</h2>
 * {@code Camera} 里除了位置还有<b>朝向的四元数、eyeHeight、是否detached、
 * 所处流体</b>等一整套状态，而 {@code LevelRenderer#renderLevel} 会全部用到。
 * 新建一个再逐项抄过去，等于把原版每个小版本都可能改动的初始化流程复制一遍；
 * 抄漏一项的症状是"窗口里的画面角度对不上"或雾效不同，很难定位到是这里。
 *
 * <p>而窗口渲染需要的差异<b>只有位置</b>（传送面的变换是纯平移，见 {@code 传送面}）。
 * 故只改这一项、用完立刻改回，是改动面最小的做法。</p>
 *
 * <h2>为什么是 Invoker 而不是 Accessor</h2>
 * {@code setPosition} 内部除了写 {@code position} 还会同步更新
 * {@code blockPosition} 与 {@code worldPosition}（区块定位与光照查询用它们）。
 * 直接用 Accessor 只写 {@code position} 会让这三者不一致，
 * 表现为窗口里的地形按<b>旧位置</b>取光照——画面明暗完全错乱。
 * 走原版方法则三者天然同步。
 */
@Mixin(Camera.class)
public interface KekkaiCameraInvoker {

    @Invoker("setPosition")
    void puellamagi$setPosition(Vec3 位置);
}
