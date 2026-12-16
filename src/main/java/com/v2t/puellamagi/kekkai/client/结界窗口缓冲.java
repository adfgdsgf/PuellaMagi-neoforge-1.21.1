// 文件路径: src/main/java/com/v2t/puellamagi/kekkai/client/结界窗口缓冲.java

package com.v2t.puellamagi.kekkai.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.v2t.puellamagi.PuellaMagi;
import net.minecraft.client.Minecraft;
import org.jetbrains.annotations.Nullable;

/**
 * 窗口渲染用的<b>离屏画布</b>：结界维度先整帧画在这里，再被各个侵蚀片取用。
 *
 * <h2>为什么要多一张画布——为什么不直接用模板缓冲</h2>
 * 模板方案（先把矩形写进 stencil，再在被标记的像素里渲染目标世界）有两处硬伤：
 * <ul>
 *   <li><b>原版主画布没有模板附件</b>。{@code RenderTarget} 只申请了颜色与深度，
 *       于是 {@code glStencilOp} 写出去的值无处落地，随后的
 *       {@code glStencilFunc(GL_EQUAL, 1, ...)} 永不通过——<b>一个像素都不会画出来</b>，
 *       而且不报任何错。这正是早先"窗口完全看不见"的直接原因：
 *       代码逻辑是对的，只是写进了一块不存在的缓冲。<br>
 *       要修就得把主画布重建成带模板的，那会牵动所有依赖主画布格式的模组
 *       （光影、后处理），代价与风险都不属于本系统该承担的。</li>
 *   <li><b>开销与片数成正比</b>。模板方案里每一片侵蚀窗都要<b>完整渲染目标世界一遍</b>。
 *       侵蚀是斑块状的，一个结界几十片是常态，那就是几十次 {@code renderLevel}。</li>
 * </ul>
 *
 * <h2>本方案：一个结界画一次，所有片共享</h2>
 * 关键前提是<b>同一结界的全部窗口片共用同一个平移量</b>（见 {@code 面组装器}：
 * {@code 偏移} 在那里只算一次，六张面与它们切出的每一片都用它）。
 * 既然平移相同、投影相同，那么"透过任意一片看到的景象"就是<b>同一张图</b>的不同区域。
 *
 * <p>于是：把结界维度按平移后的摄像机渲染<b>一次</b>到本缓冲，再把每一片当作一块
 * 普通四边形画到主画布上，片元颜色取本缓冲里<b>同一个屏幕坐标</b>的像素
 * （见 {@code kekkai_window.fsh}）。片数从此只影响一次四边形绘制，
 * 与世界渲染次数无关——几十片和一片的代价几乎相同。</p>
 *
 * <h3>为什么按屏幕坐标取样是正确的，而不是"贴了张图"</h3>
 * 本缓冲是用<b>与主画面完全相同的投影矩阵</b>、只把摄像机平移了 {@code 目标偏移} 渲染出来的。
 * 故它的像素 (x, y) 恰好就是"若那一片是透明的，你在屏幕 (x, y) 处会看到的东西"。
 * 逐片元按 {@code gl_FragCoord} 取样，得到的透视关系与真正看过去<b>逐像素一致</b>，
 * 不存在贴图那种"走近就露馅"的问题。
 *
 * <h2>尺寸永远跟随主画布</h2>
 * 上一条成立的前提是两者<b>同尺寸</b>：{@code gl_FragCoord} 是主画布的窗口坐标，
 * 拿它去索引本缓冲，只有尺寸一致时才对得上。故每帧校一次尺寸
 * （见 {@link #准备}），窗口缩放与全屏切换都能自愈。
 *
 * <h2>为什么带深度附件</h2>
 * 渲染目标世界时需要深度测试，否则远处的山会盖住近处的塔。
 * 这份深度<b>不</b>参与最终合成——合成时用的是窗口片自己的深度
 * （那才是"这块窗户在宿主世界里有多远"），所以宿主世界的墙能正确遮住窗口。
 */
public final class 结界窗口缓冲 {

    private 结界窗口缓冲() {
        throw new UnsupportedOperationException("工具类不可实例化");
    }

    /**
     * 唯一一张缓冲，全部结界轮流使用。
     *
     * <p>不按结界各备一张：同一帧里画完一个结界的全部片之后，这张图就没用了。
     * 按结界分配只会让显存占用随结界数线性增长，而复用的代价是零——
     * 一个结界的"画一次 + 用若干片"是<b>连续</b>完成的，中间没人会来抢。</p>
     */
    @Nullable
    private static TextureTarget 缓冲;

    /** 离屏画布的清屏色。 */
    private static final float[] 清屏色 = { 0.0F, 0.0F, 0.0F };

    /**
     * 取清屏色，供离屏渲染那一遍自己发清屏命令时使用。
     *
     * <h3>为什么离屏那边不能自己写一份颜色值</h3>
     * 那一遍<b>必须</b>绕开 {@code RenderTarget#clear}（它末尾的 {@code unbindWrite}
     * 会把画布解绑，理由见 {@code 客户端世界池#以离屏渲染}），于是清屏色得由调用方
     * 亲手交给 {@code GlStateManager._clearColor}。若在那边另写一组字面量，
     * 这个颜色就有了两个出处：改这里而忘了那边，画面上出现的将是
     * "洋红本该消失却仍在"或"变成别的颜色"，而两者都会被当成渲染故障去查，
     * 没人会想到是两处常量不同步。故此处是唯一出处。
     *
     * <p>返回拷贝而非数组本身：调用方拿到的是值，不是能改的引用。
     * 数组常量最阴的地方就是 {@code final} 只锁引用不锁内容。</p>
     */
    public static float[] 取清屏色() {
        return 清屏色.clone();
    }

    /**
     * 确保缓冲存在且与主画布同尺寸。
     *
     * @return 可用的缓冲；创建失败时返回 {@code null}（调用方应当整帧跳过窗口渲染）
     */
    @Nullable
    public static TextureTarget 准备() {
        Minecraft mc = Minecraft.getInstance();
        RenderTarget 主画布 = mc.getMainRenderTarget();
        int 宽 = 主画布.width;
        int 高 = 主画布.height;
        if (宽 <= 0 || 高 <= 0) {
            // 窗口最小化时会出现 0 尺寸。此时申请纹理会失败，且本来也没人看得见。
            return null;
        }

        try {
            if (缓冲 == null) {
                // true = 带深度附件（理由见类注释）
                缓冲 = new TextureTarget(宽, 高, true, Minecraft.ON_OSX);
                缓冲.setClearColor(清屏色[0], 清屏色[1], 清屏色[2], 1.0F);
                PuellaMagi.LOGGER.info("[结界] 窗口缓冲已建立 {}x{}", 宽, 高);
            } else if (缓冲.width != 宽 || 缓冲.height != 高) {
                // 尺寸必须跟着主画布走，否则按屏幕坐标取样会整体错位
                // （表现为窗口里的景象平移/缩放了一截）。
                缓冲.resize(宽, 高, Minecraft.ON_OSX);
                PuellaMagi.LOGGER.debug("[结界] 窗口缓冲已改尺寸 {}x{}", 宽, 高);
            }
        } catch (Exception e) {
            // 显存不足或驱动拒绝。宁可不画窗口，也不要让整帧渲染崩掉。
            PuellaMagi.LOGGER.error("[结界] 窗口缓冲准备失败，本帧不画窗口", e);
            释放();
            return null;
        }
        return 缓冲;
    }

    /**
     * 释放显存。
     *
     * <p>必须在断开连接时调用：一张全屏 RGBA + 深度纹理是数 MB 级别，
     * 而玩家可能整局都不再进结界。留着它并不会出错，只是白占。</p>
     */
    public static void 释放() {
        if (缓冲 == null) {
            return;
        }
        try {
            缓冲.destroyBuffers();
        } catch (Exception e) {
            PuellaMagi.LOGGER.error("[结界] 释放窗口缓冲失败", e);
        }
        缓冲 = null;
        PuellaMagi.LOGGER.info("[结界] 窗口缓冲已释放");
    }
}
