package com.v2t.puellamagi.foundation.client.render;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * 半透明缓冲包装 —— 把「一次实体渲染中的所有绘制」统一改成半透明
 *
 * <h3>为什么要包在缓冲这一层（而不是改实体或改某个渲染层）</h3>
 * <p>一个玩家形态的实体，身上的东西来自<b>许多互不相识的地方</b>：原版基础模型、原版盔甲层、
 * 其它 mod 注册的渲染层（犄角、尾巴、饰品栏挂件……）。它们唯一的共同点是
 * <b>都要向同一个 {@link MultiBufferSource} 索要绘制缓冲</b>。</p>
 *
 * <p>所以「缓冲入口」是唯一能一网打尽的位置：在这里换掉每一次索要的结果，
 * 就等于对<b>所有层一视同仁</b>，不需要认识任何具体的层、更不需要为某个 mod 写适配。
 * 这正是禁硬编码原则要求的形态——行为差异由统一入口处理，而非逐个判断。</p>
 *
 * <h3>做两件事，缺一不可</h3>
 * <ol>
 *   <li><b>换渲染类型</b>（{@link 渲染类型工具#求半透明版}）：盔甲等层用的类型是「不吃透明度」的，
 *       混合被关掉、着色器只做二值丢弃，给它中间 alpha 毫无效果。必须换成开启混合的同贴图类型。</li>
 *   <li><b>覆盖顶点 alpha</b>（{@link 透明度覆盖顶点消费者}）：换了类型只是「允许」半透明，
 *       实际透明度仍由顶点颜色决定，故还要把 alpha 强制成目标值。</li>
 * </ol>
 *
 * <h3>施不施加 alpha，由工具明确告知，本类不猜</h3>
 * <p>曾经本类用「返回的类型对象是否和传入的不同」来判断能不能施加 alpha，
 * 结果<b>玩家身体不透明、只有手持物品半透明</b>：玩家基础模型的类型本就是
 * {@code entityTranslucent}，半透明化后仍是同一个对象，于是被误判成「换不成」而跳过了 alpha。</p>
 *
 * <p>那是拿「对象换没换」代替「alpha 生效没生效」，两者无关。现由
 * {@link 渲染类型工具.半透明结果#alpha有效()} 直接给出结论，本类只照做。
 * 结论为 false 时<b>必须不施加</b> alpha——那类类型做二值丢弃，
 * 给低 alpha 会让该层<b>整片消失</b>，比保持不透明更糟（优雅降级，其余层不受影响）。</p>
 *
 * <h3>可复用性</h3>
 * <p>与「命运虚影」无耦合。任何「把某个实体整体画成半透明、且要覆盖 mod 加的部件」的需求
 * （残影、预览、灵体、幻象）都可直接用。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class 半透明缓冲包装 implements MultiBufferSource {

    private final MultiBufferSource 委托;

    /** 目标透明度，0.0=全透明，1.0=不透明 */
    private final float 透明度;

    /**
     * @param 委托   真实的缓冲源（原版传进渲染方法的那个）
     * @param 透明度 0.0-1.0
     */
    public 半透明缓冲包装(MultiBufferSource 委托, float 透明度) {
        this.委托 = 委托;
        this.透明度 = 透明度;
    }

    /**
     * 每一次索要缓冲都在此被改写。
     *
     * @param 原类型 调用方（原版层或 mod 层）本来想用的渲染类型
     * @return 半透明化后的顶点消费者
     */
    @Override
    public VertexConsumer getBuffer(RenderType 原类型) {
        渲染类型工具.半透明结果 结果 = 渲染类型工具.求半透明版(原类型);
        VertexConsumer 消费者 = this.委托.getBuffer(结果.类型());

        // alpha 是否生效由工具判定，本类不做二次推断（理由见类注释）
        if (结果.alpha有效()) {
            return new 透明度覆盖顶点消费者(消费者, this.透明度);
        }
        return 消费者;
    }
}
