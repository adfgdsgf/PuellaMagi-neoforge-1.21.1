// 文件路径: src/main/java/com/v2t/puellamagi/kekkai/client/传送面渲染器.java

package com.v2t.puellamagi.kekkai.client;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.v2t.puellamagi.PuellaMagi;
import com.v2t.puellamagi.kekkai.api.传送面;
import com.v2t.puellamagi.kekkai.api.结界快照;
import com.v2t.puellamagi.kekkai.config.结界配置;
import com.v2t.puellamagi.kekkai.system.入口面服务;
import com.v2t.puellamagi.kekkai.结界常量;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * 把{@linkplain 传送面 传送面}后面那个世界<b>画在面上</b>——「侵蚀」的观感由此完成。
 *
 * <h2>本类不画侵蚀，只画世界</h2>
 * 侵蚀的形状<b>不在这里</b>。哪些片存在由 {@code 面组装器} 按 {@code 侵蚀图样} 决定，
 * 本类拿到的已经是"此刻真实存在的那些片"，把目标世界透过它们显示出来。
 *
 * <p>于是斑块状的犬牙交错是<b>面集本身</b>的形状，不是任何贴图或后处理的产物。
 * 这也意味着渲染与判定用的是同一份面集：看得见的地方一定走得进去。</p>
 *
 * <h2>做法：一个结界画一次，所有片共享同一张图</h2>
 * 关键前提是<b>同一结界的全部窗口片共用同一个平移量</b>（见 {@code 面组装器}：
 * {@code 偏移} 在那里只算一次，六张面与它们切出的每一片都用它）。既然平移相同、
 * 投影也相同，那么"透过任意一片看到的景象"就是<b>同一张图</b>的不同区域。
 *
 * <p>于是每个结界只做两步：
 * <ol>
 *   <li>把结界维度按<b>平移后的摄像机</b>整帧渲染到离屏画布一次
 *       （{@code 客户端世界池#以离屏渲染}）。</li>
 *   <li>把每一片当作普通四边形画在主画布上，片元颜色取那张画布里
 *       <b>同一个屏幕坐标</b>的像素（{@code kekkai_window.fsh}）。</li>
 * </ol>
 * 片数从此只影响一次四边形绘制，与世界渲染次数无关——几十片与一片的代价几乎相同。</p>
 *
 * <h3>为什么不再用模板缓冲</h3>
 * 早先的做法是"把矩形写进 stencil，再在被标记的像素里渲染目标世界"。它有两处硬伤，
 * 第一处正是"窗口完全看不见"的直接原因：<b>原版主画布没有模板附件</b>，
 * 写进去的值无处落地，随后的 {@code GL_EQUAL} 测试永不通过，一个像素都画不出来，
 * 且不报任何错。第二处是开销与片数成正比——每片都要完整渲染目标世界一遍。
 * 详细对比见 {@code 结界窗口缓冲} 的类注释。
 *
 * <h3>按屏幕坐标采样为什么不是"贴了张图"</h3>
 * 离屏画布是用与主画面<b>完全相同的投影矩阵</b>、只把摄像机平移了 {@code 目标偏移}
 * 渲出来的，故它的像素 (x, y) 恰好就是"若那片是透明的，你在屏幕 (x, y) 会看到的东西"。
 * 逐片元按 {@code gl_FragCoord} 取样，透视关系与真的看过去逐像素一致。
 *
 * <h2>摄像机只平移不旋转</h2>
 * 因为 {@code 传送面} 的变换本身只允许纯平移（见其类注释）。摄像机跟着平移同一个量，
 * 两侧景象就自动连续——玩家穿过去的那一瞬间，画面里的东西恰好还在原来的屏幕位置上。
 * 若这里额外做了旋转，穿过去的瞬间视角会跳。
 *
 * <h2>失败时宁可不画</h2>
 * 目标世界可能还没建好（预热包尚未到达），着色器可能还没编译完，离屏画布可能申请失败。
 * 任何一样缺失就<b>什么都不画</b>，让那一片显示本地风景——观感是"侵蚀还没渗到这里"，
 * 玩家察觉不到异常。若改为画一片纯色或占位纹理，反而会暴露成一块明显的错误色块。
 */
public final class 传送面渲染器 {

    private 传送面渲染器() {
        throw new UnsupportedOperationException("工具类不可实例化");
    }

    /**
     * 渲染全部可窥视结界的窗口面。
     *
     * <p>由客户端渲染事件在 {@code RenderLevelStageEvent} 的<b>半透明之后</b>调用：
     * 此时不透明几何已经在深度缓冲里，故被墙挡住的窗口片不会穿墙显示。</p>
     *
     * <h3>三样前提缺一即整帧跳过</h3>
     * 目标世界、着色器、离屏画布。任何一样没有就直接返回，且<b>在开销最小的地方</b>返回——
     * 下面的求面集与排序都是每帧的实打实开销，而它们的结果在缺前提时不会被用到。
     *
     * @param 帧时间 当前帧时间，用于离屏渲染与侵蚀进度插值
     */
    public static void 渲染(Matrix4f 视图矩阵, Camera 摄像机, DeltaTracker 帧时间) {
        if (离屏渲染上下文.获取相机位() != null || !结界配置.是否启用窗口透视()) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        ClientLevel 当前世界 = mc.level;
        if (当前世界 == null) {
            return;
        }

        List<结界快照> 可窥视 = 客户端结界缓存.求可窥视结界(当前世界.dimension());
        if (可窥视.isEmpty()) {
            // 缓存里一个都没有，或全被三条筛选滤掉（阶段闭合 / 维度不符 / 是自己那个）。
            return;
        }

        ShaderInstance 着色器 = 结界窗口着色器.获取();
        if (着色器 == null) {
            // 着色器尚未注册或编译失败。绝不回落到原版着色器：
            // 那会按插值 UV 采样，画出一片拉伸的糊图，比看不见更难归因。
            return;
        }

        TextureTarget 画布 = 结界窗口缓冲.准备();
        if (画布 == null) {
            return;
        }

        for (结界快照 快照 : 可窥视) {
            渲染一个结界(mc, 视图矩阵, 摄像机, 快照, 着色器, 画布, 帧时间);
        }
    }

    /**
     * 渲染单个结界的窗口：先离屏画一次世界，再把全部可见片合成上去。
     *
     * <h3>面集从 {@code 入口面服务} 取，而不是自己拼</h3>
     * 那是"此刻的入口面是哪些"这个问题的<b>唯一</b>答案，服务端判穿越调的是同一个方法。
     * 早先这里自己拼装侵蚀设置（抄了服务端那几行），于是同一份逻辑存在两个副本——
     * 它们当时一致，但任何一侧改动都会静默破坏另一侧，而症状是
     * "看得见却穿不过去"，从画面上根本无法归因。
     *
     * <p>面集<b>现算</b>不缓存：侵蚀进度每 tick 都在变，缓存连一 tick 都活不过；
     * 且缓存要处理"宿主中心移动、阶段变、进度变"三种失效，漏一种就留下幽灵窗。</p>
     *
     * <h3>「目标世界就绪」为什么<b>逐结界</b>判，而不在循环外判一次</h3>
     * 每个结界看进去的是<b>它自己的</b>那个维度（见 {@code I结界#获取结界维度}）。
     * 循环外判一次意味着拿某一个维度的就绪状态代表全部——那在只有一个结界维度时
     * 恰好成立，多个时就成了错的：战斗领域那个维度还没预热好，
     * 会连带让已经就绪的口袋空间也整帧不画。
     *
     * <p>没就绪就<b>只跳过这一个</b>结界：它还在预热，此时不画比画错好
     * （理由见类注释）。</p>
     */
    private static void 渲染一个结界(Minecraft mc, Matrix4f 视图矩阵, Camera 摄像机,
                                     结界快照 快照, ShaderInstance 着色器,
                                     TextureTarget 画布, DeltaTracker 帧时间) {
        float 局部tick = 帧时间.getGameTimeDeltaPartialTick(false);
        ResourceKey<Level> 目标维度 = 快照.获取结界维度();
        if (客户端世界池.获取世界(目标维度) == null) {
            return;
        }

        // 用客户端自己的 gameTime：快照的阶段起始时刻也是收包时打的本地戳，
        // 两者必须同一时钟（见 结界快照 类注释）。
        List<传送面> 全部片 = 入口面服务.求入口面(快照, mc.level.getGameTime(), 局部tick);

        List<传送面> 可见片 = 求可见片(全部片, 摄像机.getPosition());
        if (可见片.isEmpty()) {
            // 一片都看不见时<b>绝不</b>做离屏渲染：那是本方案最贵的一步，
            // 而它的产物无人取用。绕到结界背面时这一条就省掉了整次世界渲染。
            return;
        }

        // 全部片共用同一个平移量（前提见类注释），故取第一片的即可代表整组。
        Vec3 目标相机位 = 摄像机.getPosition().add(可见片.get(0).目标偏移());

        if (!客户端世界池.以离屏渲染(目标维度, 画布, 目标相机位, 视图矩阵, 帧时间)) {
            return;
        }

        合成到主画布(摄像机, 可见片, 着色器, 画布);
    }

    /**
     * 挑出值得画的片：可透视、位于法向一侧、够近，然后按距离取前若干。
     *
     * <h3>判据只有一条，且它是通用的</h3>
     * {@code 法向·(摄像机 − 面中心) > 0}，即<b>摄像机站在面的法向那一侧</b>。
     * 这与 {@code 传送面#求穿越} 的单向约定是同一件事的两面：
     * 只有从法向侧走过去才会被传送，也只有从法向侧才看得见。
     * 于是「看得见的地方一定走得进去」不是靠两处逻辑对齐维持的，
     * 而是同源于法向这一个量。
     *
     * <h3>这里<b>不</b>假设法向朝外</h3>
     * 法向朝哪由 {@code I入口形态} 决定：环绕盒朝外（观察者在盒外）、
     * 内罩盒朝内（观察者在盒内）、门朝着施法者。本方法对三者一视同仁。
     *
     * <p>这一点曾经写错过，且代价很大：早先的注释与实现都默认"窗口面法向朝外"，
     * 于是施法者站在自己开的结界中心时六面皆背向、全被剔除，
     * <b>什么都看不见</b>。当时看起来像渲染缺陷，实际是把一种展开方式
     * 焊死进了几何（详见 {@code I入口形态} 的类注释）。</p>
     *
     * <h3>片数上限在本方案里意味着什么</h3>
     * 它不再限制世界渲染次数（那已固定为每结界一次），只限制四边形数量。
     * 故它的实际作用从"防卡死"降级为"防止远处密集小片造成的无谓绘制"，
     * 可以放得比模板方案宽松得多。
     *
     * <h3>为什么这里<b>不</b>需要"摄像机已在盒内"的例外</h3>
     * 曾经有过一个叫「入盒过渡」的旁路：判定发生在服务端、又要等几十 tick 的握手，
     * 那段时间里摄像机已经进了盒子而世界还没换，六张朝外的面全部背向摄像机，
     * 于是一片都不可见、窗口消失、宿主地形直接透出来——那就是"踏进去闪一下"。
     *
     * <p>现在穿越由客户端<b>在眼睛穿过面的那一帧</b>完成
     * （见 {@code 客户端穿越管理器}），"摄像机在盒内但世界还是宿主"这个状态
     * 不再存在。补丁随其成因一并删除，而不是留着当保险——留着它等于
     * 让一个永远为假的分支继续声称那种状态可能发生。</p>
     */
    private static List<传送面> 求可见片(List<传送面> 全部片, Vec3 摄像机位置) {
        // 两个上限都现读配置而不是写成常量：它们是<b>性能与观感的权衡</b>，
        // 平衡点取决于机器与结界尺度，没有一个放之四海皆准的值
        // （与 预推区块半径 同理，见 结界配置 类注释）。
        int 片数上限 = 结界配置.获取最大渲染片数();
        double 距离上限 = 结界配置.获取最大渲染距离();
        double 距离上限平方 = 距离上限 * 距离上限;

        List<传送面> 候选 = new ArrayList<>();
        for (传送面 片 : 全部片) {
            if (!片.可透视()) {
                continue;
            }
            Vec3 中心 = 片.求中心();
            Vec3 到摄像机 = 摄像机位置.subtract(中心);
            if (片.求法向().dot(到摄像机) <= 0.0D) {
                continue;
            }
            if (到摄像机.lengthSqr() > 距离上限平方) {
                continue;
            }
            候选.add(片);
        }
        // 近的优先：远处片在屏幕上极小，被裁掉几乎无感
        候选.sort((a, b) -> Double.compare(
                a.求中心().distanceToSqr(摄像机位置),
                b.求中心().distanceToSqr(摄像机位置)));
        if (候选.size() > 片数上限) {
            return 候选.subList(0, 片数上限);
        }
        return 候选;
    }

    /**
     * 把全部可见片作为四边形画到主画布上，片元取离屏画布同屏幕坐标的像素。
     *
     * <h3>为什么全部片<b>一次</b>上传</h3>
     * 它们共用同一个着色器、同一张纹理、同一个变换。分批绘制只会多出
     * 若干次状态切换与 draw call，而侵蚀片数正是几十这个量级。
     *
     * <h3>深度：测试开、写入也开</h3>
     * <ul>
     *   <li><b>测试开</b>：窗口片要被宿主世界的墙正确遮住。此时深度缓冲里
     *       已有本地不透明几何（本方法在半透明阶段被调用），故一张位于
     *       墙后的窗口片会被正常剔除——"隔着墙看见异世界"就此不会发生。</li>
     *   <li><b>写入开</b>：多张片可能在屏幕上重叠（相邻两个面的边缘）。
     *       写深度让它们按远近正确压盖；关掉的话后画的总会盖住先画的，
     *       表现为棱边处闪烁。</li>
     * </ul>
     *
     * <h3>为什么显式关混合</h3>
     * 窗口是<b>不透明</b>的——那一片就该完全是异世界的样子。若沿用调用时的
     * 混合状态（半透明阶段通常是开着的），窗口会与背后的本地景象叠加，
     * 呈现"半透明玻璃"感，而需求要的是真的看进另一个世界。
     */
    private static void 合成到主画布(Camera 摄像机,
                                     List<传送面> 可见片, ShaderInstance 着色器,
                                     TextureTarget 画布) {
        try {
            RenderSystem.disableBlend();
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.colorMask(true, true, true, true);

            // 合成网格绘制时，着色器的 apply() 会绑定这张纹理。
            着色器.setSampler("DiffuseSampler", 画布.getColorTextureId());
            RenderSystem.setShader(() -> 着色器);

            Vec3 相机位 = 摄像机.getPosition();
            // LevelRenderer 已将当前视图矩阵压入 RenderSystem，网格只提交相机相对坐标。

            BufferBuilder 缓冲 = Tesselator.getInstance()
                    .begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);

            for (传送面 片 : 可见片) {
                加一片(缓冲, 片, 相机位);
            }

            BufferUploader.drawWithShader(缓冲.buildOrThrow());
        } catch (Exception e) {
            // 渲染异常绝不能向上冒：那会打断整帧渲染，表现为画面卡死。
            PuellaMagi.LOGGER.error("[结界] 合成窗口片失败", e);
        } finally {
            // 采样器绑定必须解掉：着色器实例是复用的，留着一个已失效的纹理 ID
            // 会在下次 apply 时绑到别的东西上。
            着色器.clear();
        }
    }

    /**
     * 把一片矩形按世界坐标加进缓冲。
     *
     * <p>顶点顺序 {@code 原点 → +U → +U+V → +V} 保证是一个凸四边形；
     * 顺序错了会画成"蝴蝶结"，屏幕上留下两个三角形的怪形状。</p>
     *
     * <p>坐标要减去摄像机位置：MC 的世界渲染用的是<b>相对摄像机</b>的坐标系
     * （避免远离原点时的浮点精度损失）。忘了减会让窗口出现在离玩家极远的地方。</p>
     */
    private static void 加一片(BufferBuilder 缓冲,
                               传送面 片, Vec3 相机位) {
        Vec3 原点 = 片.原点().subtract(相机位);
        Vec3 u = 片.轴U();
        Vec3 v = 片.轴V();

        加顶点(缓冲, 原点);
        加顶点(缓冲, 原点.add(u));
        加顶点(缓冲, 原点.add(u).add(v));
        加顶点(缓冲, 原点.add(v));
    }

    private static void 加顶点(BufferBuilder 缓冲, Vec3 点) {
        缓冲.addVertex((float) 点.x, (float) 点.y, (float) 点.z);
    }
}
