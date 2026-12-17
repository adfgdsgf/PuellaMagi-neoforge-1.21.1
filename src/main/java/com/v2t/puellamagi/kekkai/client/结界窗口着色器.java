// 文件路径: src/main/java/com/v2t/puellamagi/kekkai/client/结界窗口着色器.java

package com.v2t.puellamagi.kekkai.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.v2t.puellamagi.PuellaMagi;
import com.v2t.puellamagi.foundation.data.资源工具;
import net.minecraft.client.renderer.ShaderInstance;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;

/**
 * 窗口合成用的那一支着色器（{@code kekkai_window}）的持有者。
 *
 * <h2>为什么需要自定义着色器，原版的不够用</h2>
 * 窗口片要做的事是「取<b>本片元自己的屏幕坐标</b>，去离屏缓冲里采同一个位置」。
 * 原版着色器全都按顶点插值出来的 UV 采样，那等于把一张图<b>拉伸</b>贴到矩形上——
 * 走近或斜看立刻露馅（详细对比见 {@code kekkai_window.fsh} 的注释）。
 * 按屏幕坐标采样是这条方案成立的关键，而它必须写在片元着色器里。
 *
 * <h2>为什么要一个持有者类，而不是每次 new</h2>
 * {@code ShaderInstance} 的构造会读取资源、编译 GLSL、申请 GL 程序对象。
 * 那是<b>一次性</b>开销，且必须在资源重载的时机做——原版为此提供了
 * {@link RegisterShadersEvent}，在那里注册的着色器会随 F3+T 一起重新编译。
 *
 * <p>若在渲染循环里 new，一是每帧编译一次直接卡死，二是资源包切换后
 * 旧程序对象会泄漏。故这里只存引用，生命周期完全交给原版。</p>
 *
 * <h2>取不到时怎么办</h2>
 * {@link #获取()} 可能返回 {@code null}：注册失败（着色器 JSON 缺失或
 * GLSL 编译不过）或尚未注册（资源加载完成之前就渲染）。调用方一律
 * <b>整帧跳过窗口渲染</b>而不是回落到别的着色器——用错的着色器采样
 * 会画出一片拉伸的糊图，那比"看不见窗口"更难判断问题在哪。
 */
public final class 结界窗口着色器 {

    private 结界窗口着色器() {
        throw new UnsupportedOperationException("工具类不可实例化");
    }

    /**
     * 着色器名。必须与 {@code assets/puellamagi/shaders/core/} 下那三个文件同名
     * （{@code .json / .vsh / .fsh}），原版按这个名字去找它们。
     */
    private static final String 名称 = "kekkai_window";

    @Nullable
    private static ShaderInstance 实例;

    /**
     * 在 {@link RegisterShadersEvent} 里注册。
     *
     * <p>顶点格式取 {@code POSITION}：窗口片不需要 UV（采样靠屏幕坐标）、
     * 不需要颜色、不需要法线。用最小的格式，四边形上传的字节数也最少。</p>
     *
     * <p>注册失败只记日志、不抛：抛出去会中断整个着色器注册流程，
     * 把"窗口画不出来"升级成"所有自定义着色器都没了"。</p>
     */
    public static void 注册(RegisterShadersEvent event) {
        try {
            event.registerShader(
                    new ShaderInstance(
                            event.getResourceProvider(),
                            资源工具.本mod(名称),
                            DefaultVertexFormat.POSITION),
                    着色器 -> 实例 = 着色器);
        } catch (IOException e) {
            PuellaMagi.LOGGER.error("[结界] 窗口着色器 {} 注册失败，窗口透视将不可用", 名称, e);
        }
    }

    /** @return 着色器；尚未注册或注册失败时返回 {@code null}（调用方应跳过窗口渲染） */
    @Nullable
    public static ShaderInstance 获取() {
        return 实例;
    }
}
