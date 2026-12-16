// 文件路径: src/main/java/com/v2t/puellamagi/kekkai/client/客户端世界池.java

package com.v2t.puellamagi.kekkai.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.v2t.puellamagi.PuellaMagi;
import com.v2t.puellamagi.mixin.kekkai.access.KekkaiCameraInvoker;
import com.v2t.puellamagi.mixin.kekkai.access.KekkaiClientPlayerAccessor;
import com.v2t.puellamagi.mixin.kekkai.access.KekkaiConnectionAccessor;
import com.v2t.puellamagi.mixin.kekkai.access.KekkaiGameRendererAccessor;
import com.v2t.puellamagi.mixin.kekkai.access.KekkaiEntityInvoker;
import com.v2t.puellamagi.mixin.kekkai.access.KekkaiLevelRendererAccessor;
import com.v2t.puellamagi.mixin.kekkai.access.KekkaiMainTargetAccessor;
import com.v2t.puellamagi.mixin.kekkai.access.KekkaiMinecraftAccessor;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL11;

import java.util.HashMap;
import java.util.Map;

/**
 * 客户端<b>同时持有多个世界</b>的池子——「不看见加载地形」这件事的根本所在。
 *
 * <h2>原版为什么一定会有加载屏</h2>
 * 原版换维度走 {@code ClientboundRespawnPacket} → {@code ClientPacketListener#handleRespawn}，
 * 那个方法会<b>丢弃旧的 ClientLevel 并新建一个</b>，随后 {@code Minecraft#setLevel}
 * 弹出 {@code ReceivingLevelScreen}（就是那个"正在加载地形"）。
 * 回来时同样再建一次。只要走这条路，无缝就不可能。
 *
 * <h2>本池的做法（与沉浸式传送门同源）</h2>
 * 每个维度各自持有一份 {@code ClientLevel} <b>和一份 {@code LevelRenderer}</b>，
 * 一旦建好就常驻。切换只是把 {@code Minecraft} 上的几个指针换过去，
 * 于是两边的区块网格都还在显存里，来回穿梭都是<b>零重建</b>。
 *
 * <h3>为什么渲染器也必须一份一个，不能共用</h3>
 * 这是整件事最容易做错的地方。{@code LevelRenderer} 里存着整个世界编译好的
 * 区块网格。共用一个渲染器的话，切换时就不得不调
 * {@code levelRenderer.setLevel(新世界)}——而它内部会调用 {@code allChanged()}，
 * 把<b>全部区块网格清空重编译</b>。那正是用户明确不要的"看到地形在加载"。
 *
 * <p>所以本类有一条硬规矩：<b>{@code setLevel} 只在创建时调用一次</b>
 * （见 {@link #新建世界}），{@link #切换到} 里绝不出现它。这条规矩若被破坏，
 * 症状不是报错而是"切进结界时卡一下、地形一块块冒出来"——功能看似正常，
 * 卖点已经没了。
 *
 * <h2>代价</h2>
 * 每个常驻世界多占一份区块网格显存。这是沉浸式传送门付的同一笔账，
 * 也是"无缝"的必要成本。结界维度是空维度，实际网格量远小于主世界。
 */
public final class 客户端世界池 {

    private 客户端世界池() {
        throw new UnsupportedOperationException("工具类不可实例化");
    }

    /**
     * 维度 → 该维度的世界与渲染器。
     *
     * <p>纯主线程访问（收包后的 {@code enqueueWork} 与渲染前的切换都在主线程），
     * 故用普通 HashMap。此处若用并发容器反而会掩盖"某处在别的线程动了世界"这种
     * 真正需要暴露的错误。</p>
     */
    private static final Map<ResourceKey<Level>, 世界条目> 池 = new HashMap<>();

    /**
     * 一个维度的客户端侧全套家当。
     *
     * @param 世界   该维度的 ClientLevel
     * @param 渲染器 <b>专属</b>渲染器（不与其他维度共用，理由见类注释）
     * @param 光照表 <b>专属</b>光照贴图。见下方"为什么它也必须一份一个"。
     * @param 渲染器自建 <b>渲染器</b>是否由本池创建。宿主维度那一份来自原版，
     *               <b>其所有权不属于我们</b>——见 {@link #丢弃} 与 {@link #清除全部}：
     *               把原版那份 close 掉会让玩家在退出结界后彻底失去画面，
     *               且崩栈指向渲染线程深处，完全看不出是这里干的。
     *
     *               <p>此标志<b>只</b>描述渲染器。光照表一律由本池自建、
     *               一律由本池释放（理由见下）——早先用同一个标志兼管两者，
     *               那正是"宿主天黑时窗口也跟着黑"的成因。</p>
     *
     * <h3>为什么光照表也必须一份一个</h3>
     * {@code LightTexture} 是一张 16×16 的<b>查表纹理</b>：横轴方块光、纵轴天空光，
     * 每个像素是"这两个光级合起来该是什么颜色"。它的内容由
     * {@code updateLightTexture} 按 <b>{@code mc.level}</b> 的
     * {@code dimensionType().ambientLight()} 与 {@code getSkyDarken()} 现烤出来。
     *
     * <p>于是拿宿主世界那一份去画结界，查到的是<b>另一个维度的光照曲线</b>。
     * 本例中主世界 {@code ambient_light=0}、结界 {@code 0.25} 且
     * {@code has_skylight=false}（地形天光恒为 0）——用主世界的表查"天光 0"，
     * 落在"洞穴深处"那一档，窗口里的地形几乎全黑；而玩家真正走进去之后，
     * 同一个 {@code LightTexture} 对象被按结界世界重烤，亮度立刻正常。
     * <b>"外面看比里面看暗得多"就是这么来的</b>，并非窗口渲染缺了什么。</p>
     *
     * <p>沉浸式传送门同样给每个维度单备一份（{@code DimensionRenderHelper}），
     * 且只 tick / close 自己造的那一份。这是这类方案的固有形状。</p>
     *
     * <h3>为什么"宿主那份直接别名到 gameRenderer 的表"是错的</h3>
     * 那个例外曾经看起来无害甚至更优（少一份显存、内容天然正确）。但它把
     * <b>一张表</b>同时当成两件事用：既是"原版每帧按 {@code mc.level} 重烤的当前世界表"，
     * 又是"池内某个条目的专属表"。两者在玩家<b>不在</b>那个维度时必然冲突。
     *
     * <p>具体的失败：在结界内登录时，被 {@link #登记当前世界} 记进池的是
     * <b>结界</b>维度，于是"结界的专属表"成了原版那张共享表。玩家出来之后站在
     * 宿主世界看窗口，{@link #以离屏渲染} 拿它去烤——而原版在本帧开头刚按宿主世界
     * 烤过、脏标记已被消耗，{@code updateLightTexture} 第一行就返回。
     * 结果是结界地形被<b>宿主的昼夜曲线</b>照亮：宿主入夜，窗口就跟着黑。</p>
     *
     * <p>反向污染同样存在：若某帧脏标记恰好还在，我们就把结界那条曲线烤进了
     * 原版那张表，本帧余下的<b>主画面</b>渲染全部跟着用它——症状是宿主世界光影
     * 忽然不对，且时有时无（取决于帧与 tick 的相对位置）。这类"有时对有时错"
     * 是最难归因的一种。</p>
     *
     * <p>故不再有例外：<b>每个条目一律持有自己的光照表</b>。代价是一张
     * 16×16 纹理，换来的是"谁的亮度由谁的表决定"这条不变式没有缺口。</p>
     */
    private record 世界条目(ClientLevel 世界,
                            LevelRenderer 渲染器,
                            LightTexture 光照表,
                            boolean 渲染器自建) {
    }

    // ==================== 建立与查询 ====================

    /**
     * 取某维度的世界，没有就建。
     *
     * <p>幂等：重复调用只会建一次。故服务端可以在展开阶段反复推送
     * "请准备好这个维度"而不必自己记状态。</p>
     *
     * @param 维度       目标维度键
     * @param 维度类型ID 该维度的 {@code DimensionType} 注册名。<b>随包下发而不是写死</b>：
     *                   结界维度的类型 ID 将来可能改名，也可能有多种结界维度，
     *                   客户端不该对此有内置知识。
     * @param 是平坦     影响天空渲染（{@code isFlat} 决定有没有虚空雾）
     * @param 生物群系种子 生物群系缩放种子，必须与服务端一致，否则群系边界会错位
     * @return 该维度的 ClientLevel；连接不可用时返回 {@code null}
     */
    @Nullable
    public static ClientLevel 确保世界(ResourceKey<Level> 维度,
                                       ResourceLocation 维度类型ID,
                                       boolean 是平坦,
                                       long 生物群系种子) {
        世界条目 已有 = 池.get(维度);
        if (已有 != null) {
            return 已有.世界();
        }

        Minecraft mc = Minecraft.getInstance();
        ClientPacketListener 连接 = mc.getConnection();
        if (连接 == null) {
            // 尚未进入世界（或正在断开）。返回 null 让调用方跳过，
            // 不抛异常：这种时序完全可能自然发生（登录途中收到结界包）。
            return null;
        }

        // ---- 关键：若要"预热"的正是玩家当前所在的世界，登记它，绝不新建 ----
        //
        // 这是本类最容易致命的一处。原版已经为当前维度建好了 ClientLevel，
        // 里面装着服务端一路推来的全部区块；而服务端<b>不会</b>重发它们
        // （它认为客户端早就有了）。此时若新建一个同维度的空世界并切过去，
        // 那些区块就永久丢失，画面只剩天空盒——而且无法自愈，只能重连。
        //
        // 送出结界时目标恰恰就是宿主维度，故这条分支是"回得去"的唯一保证。
        // 顺带也让池子对"当前维度"始终有条目，使 切换到 永远有路可走。
        if (mc.level != null && mc.level.dimension().equals(维度)) {
            登记当前世界();
            return mc.level;
        }

        Holder<DimensionType> 类型 = 解析维度类型(连接, 维度类型ID);
        if (类型 == null) {
            PuellaMagi.LOGGER.warn("[结界] 客户端找不到维度类型 {}，无法建立世界 {}",
                    维度类型ID, 维度.location());
            return null;
        }

        世界条目 条目 = 新建世界(mc, 连接, 维度, 类型, 是平坦, 生物群系种子);
        池.put(维度, 条目);
        PuellaMagi.LOGGER.info("[结界] 客户端已建立常驻世界 {}（池内共 {} 个）",
                维度.location(), 池.size());
        return 条目.世界();
    }

    /**
     * 把<b>玩家此刻所在的那个世界</b>连同原版的渲染器与光照表登记进池。
     *
     * <h3>为什么这件事必须能被单独调用</h3>
     * 它是「出得去」的唯一保证，而它<b>只有在人还在那个世界时才能做</b>：
     * 登记的内容是 {@code mc.level} 与 {@code mc.levelRenderer} 这两个<b>当前</b>指针，
     * 一旦切走，它们指向的就是别的世界了。
     *
     * <p>早先这段逻辑埋在 {@link #确保世界} 里，靠"要预热的维度恰好等于当前维度"
     * 这个条件命中，而触发它的是服务端在 {@code 卷入} 里发来的预热包。那套时序
     * 依赖一个隐含前提：<b>预热包先到，切换后发生</b>。</p>
     *
     * <p>穿越改由客户端当帧完成之后，这个前提被打破了——切换在本地立即发生，
     * 服务端的预热包晚一个 RTT 才到，那时 {@code mc.level} 已经是结界世界，
     * 于是 {@code 确保世界} 走到"新建"分支，造出一个<b>空的</b>宿主世界顶替掉
     * 原来那个装满区块的。症状是回去只剩天空盒、且无法自愈（服务端认为
     * 客户端早有宿主区块，不会重发），只能重进游戏——而重进之后人还在
     * 结界维度，于是黑屏。<b>把顺序的正确性交给网络是这次故障的成因</b>。</p>
     *
     * <p>故做成显式方法，由<b>切换的发起方</b>在切换前自己调用。谁要切走，
     * 谁负责先把退路记下来——这条不变式从此不依赖任何包的到达顺序。</p>
     *
     * <p>幂等：池里已有条目就什么都不做。重复调用无害，也<b>不会</b>用当前指针
     * 覆盖已有条目（那反而会在异常时序下把结界世界记成宿主世界）。</p>
     *
     * @return 是否登记成功（玩家不在任何世界时为 false）
     */
    public static boolean 登记当前世界() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel 当前世界 = mc.level;
        if (当前世界 == null) {
            return false;
        }
        ResourceKey<Level> 维度 = 当前世界.dimension();
        if (池.containsKey(维度)) {
            return true;
        }

        // 光照表<b>另造一份</b>，绝不别名到 mc.gameRenderer.lightTexture()。
        //
        // 别名看起来更省（少一份显存、内容还天然正确），但那是把一张表当两件事用，
        // 在玩家不在这个维度时必然冲突 —— 完整因果见 世界条目#光照表 的注释。
        // 一句话：那正是"宿主天黑时窗口跟着黑"与"宿主光影时好时坏"的共同成因。
        //
        // 这里 new 出来的这份内容初始为全零（纯黑），要等 推进池内世界 tick 它、
        // 再由 以离屏渲染 在正确的 mc.level 下烤过才有内容。故立刻 tick 一次，
        // 免得"登记之后第一次窥视"用到一张还没烤过的黑表（理由同 新建世界）。
        LightTexture 光照表 = new LightTexture(mc.gameRenderer, mc);
        光照表.tick();

        世界条目 条目 = new 世界条目(
                当前世界,
                ((KekkaiMinecraftAccessor) mc).puellamagi$getLevelRenderer(),
                光照表,
                // 渲染器是原版的家当，不归我们释放；光照表是我们造的，一律归我们释放。
                false);
        池.put(维度, 条目);
        return true;
    }

    /**
     * 真正的构造过程。
     *
     * <p><b>{@code setLevel} 只在这里调用</b>，且只调一次。它会触发 {@code allChanged()}
     * 做首次区块编译——那次编译是不可避免的（世界刚建立，本来什么都没有），
     * 但它发生在<b>展开阶段的预热期间</b>，此时玩家还在外面看窥视窗口，
     * 察觉不到。切换那一刻则一次编译都不会发生。</p>
     *
     * <h3>为什么必须手工触发一次资源重载</h3>
     * {@code LevelRenderer} 实现了 {@code ResourceManagerReloadListener}，
     * 而原版那一份是在 {@code Minecraft} 构造时<b>注册进资源重载链</b>的，
     * 因此它的实体描边 target、半透明链、天空与云的顶点缓冲都在重载回调里建好。
     *
     * <p>我们 {@code new} 出来的这一份不在那条链上，谁也不会给它发回调。
     * 于是它带着一堆 {@code null} 就被拿去 {@code renderLevel}——最好的情况是
     * 画不出东西（纯黑），差一点是 NPE 在渲染线程里。<b>这正是"进去全黑"的直接原因。</b></p>
     *
     * <p>补的办法是自己调一次它的重载入口。这比"把它注册进原版重载链"更合适：
     * 注册进去意味着它会活到下一次 F3+T，而它的生命周期本该由本池掌握
     * （结界收束就该释放），两套生命周期混在一起迟早出现"已 close 的渲染器收到重载"。</p>
     */
    private static 世界条目 新建世界(Minecraft mc,
                                     ClientPacketListener 连接,
                                     ResourceKey<Level> 维度,
                                     Holder<DimensionType> 类型,
                                     boolean 是平坦,
                                     long 生物群系种子) {
        // 难度/硬核沿用当前世界：这两个值只影响 HUD 与死亡行为，
        // 结界维度不该有自己的一套（玩家不会因为进了结界就变成硬核）。
        ClientLevel 当前 = mc.level;
        Difficulty 难度 = 当前 != null ? 当前.getDifficulty() : Difficulty.NORMAL;
        boolean 硬核 = 当前 != null && 当前.getLevelData().isHardcore();

        ClientLevel.ClientLevelData 世界数据 =
                new ClientLevel.ClientLevelData(难度, 硬核, 是平坦);

        LevelRenderer 渲染器 = new LevelRenderer(
                mc,
                mc.getEntityRenderDispatcher(),
                mc.getBlockEntityRenderDispatcher(),
                mc.renderBuffers());

        ClientLevel 世界 = new ClientLevel(
                连接,
                世界数据,
                维度,
                类型,
                mc.options.getEffectiveRenderDistance(),
                mc.options.simulationDistance().get(),
                mc::getProfiler,
                渲染器,
                false,
                生物群系种子);

        // 唯一一次：建立渲染器与世界的绑定并做首次编译。
        渲染器.setLevel(世界);

        // 补上原版会经由重载链发出的那一次初始化（理由见方法注释）。
        // 失败不致命：宁可让这个世界画不出来，也不要连带打断预热流程——
        // 那会让玩家卡在"结界开了但进不去"，比画面异常更难恢复。
        try {
            渲染器.onResourceManagerReload(mc.getResourceManager());
        } catch (Exception e) {
            PuellaMagi.LOGGER.error("[结界] 初始化维度 {} 的渲染器失败", 维度.location(), e);
        }

        // 专属光照表（理由见 世界条目#光照表）。
        LightTexture 光照表 = new LightTexture(mc.gameRenderer, mc);

        // 立刻 tick 一次：tick() 的作用只是<b>置一个"下次该重烤了"的标志</b>，
        // 真正烤是 updateLightTexture 干的，而后者<b>没有标志就直接返回</b>。
        // 刚 new 出来的 LightTexture 其像素是全零（纯黑），若第一次离屏渲染
        // 发生在任何一次客户端 tick 之前，用的就是那张全黑表——症状与
        // "光照算错了"一模一样，但成因只是"还没烤过"。
        光照表.tick();

        return new 世界条目(世界, 渲染器, 光照表, true);
    }

    @Nullable
    public static ClientLevel 获取世界(ResourceKey<Level> 维度) {
        世界条目 条目 = 池.get(维度);
        return 条目 != null ? 条目.世界() : null;
    }

    /**
     * 取某维度<b>专属</b>的渲染器。
     *
     * <p>暴露它是为了让传送面渲染器能"用目标维度自己那份渲染器去画目标维度"。
     * 这是零区块重建的前提：那份渲染器里已经有编译好的网格，
     * 而拿当前维度的渲染器去画别的世界必须先 {@code setLevel}，
     * 那会每帧清空重编译（理由见类注释）。</p>
     */
    @Nullable
    public static LevelRenderer 获取渲染器(ResourceKey<Level> 维度) {
        世界条目 条目 = 池.get(维度);
        return 条目 != null ? 条目.渲染器() : null;
    }

    public static boolean 含有(ResourceKey<Level> 维度) {
        return 池.containsKey(维度);
    }

    public static int 获取数量() {
        return 池.size();
    }

    // ==================== 切换 ====================

    /**
     * 把客户端的"当前世界"换成池里的另一个。<b>零区块重建。</b>
     *
     * <p>要换的指针一共五处，缺一处都会出问题，故全部收在这一个方法里：</p>
     * <ol>
     *   <li>{@code mc.level} —— 逻辑与渲染的世界来源</li>
     *   <li>{@code mc.levelRenderer} —— 换成目标维度<b>自己那份</b>（关键，见类注释）</li>
     *   <li>玩家实体的 level 引用 —— 不换的话玩家还在旧世界里做碰撞检测，
     *       表现为"人在新地形里穿墙、却被看不见的旧方块卡住"</li>
     *   <li>{@code entityRenderDispatcher} 的 level —— 不换会让实体渲染
     *       用旧世界的光照查询，实体忽明忽暗</li>
     *   <li>{@code blockEntityRenderDispatcher} 的 level —— 同理，针对方块实体</li>
     * </ol>
     *
     * <p><b>不</b>调用 {@code mc.setLevel}：那是原版的整套重建流程（含加载屏）。</p>
     *
     * <h3>为什么整段要能回滚</h3>
     * 这几步里任何一步抛异常（玩家实体迁移、某个 dispatcher 的 setLevel、
     * 其他模组挂在这些调用上的钩子），留下的都是<b>半切换状态</b>：
     * 世界换了但玩家实体还在旧世界的实体表里，或者渲染器与世界不配对。
     * 那不是一次失败，而是一个从此每帧都错的客户端——玩家只能重连。
     *
     * <p>故失败时把所有动过的指针一并还原（见 {@link #回滚到}）。
     * 还原之后玩家留在宿主世界，与服务端不一致；但不一致是可以靠
     * 服务端下一次同步纠正的，坏指针不能。</p>
     *
     * @return 是否成功切换
     */
    public static boolean 切换到(ResourceKey<Level> 维度) {
        世界条目 条目 = 池.get(维度);
        if (条目 == null) {
            PuellaMagi.LOGGER.warn("[结界] 试图切换到未建立的世界 {}，已忽略", 维度.location());
            return false;
        }

        Minecraft mc = Minecraft.getInstance();
        ClientLevel 目标 = 条目.世界();
        ClientLevel 旧世界 = mc.level;
        if (旧世界 == 目标) {
            return true;
        }

        // 先把"回得去"所需的东西抓在手里，再动任何全局状态。
        LevelRenderer 旧渲染器 =
                ((KekkaiMinecraftAccessor) mc).puellamagi$getLevelRenderer();

        try {
            // ---- 玩家实体迁移 ----
            // 顺序要紧：先从旧世界摘掉，再改 level 引用，最后加入新世界。
            // 若先改引用，旧世界的实体表里会留下一个"自称属于别处"的玩家，
            // 之后旧世界 tick 到他时会用新世界的坐标做旧世界的碰撞。
            if (mc.player != null) {
                if (旧世界 != null) {
                    旧世界.removeEntity(mc.player.getId(), Entity.RemovalReason.CHANGED_DIMENSION);
                }
                // unsetRemoved / setLevel 在 Entity 上是受保护的，经 Invoker 精确开口调用
                // （理由见 KekkaiEntityInvoker 类注释）。
                KekkaiEntityInvoker 玩家访问 = (KekkaiEntityInvoker) mc.player;
                // removeEntity 打了 removed 标记，必须清掉否则新世界会立刻把他再摘一次
                玩家访问.puellamagi$unsetRemoved();
                玩家访问.puellamagi$setLevel(目标);
                // 1.21.1 直接从实体读取网络 ID。
                目标.addEntity(mc.player);

                // 客户端玩家身上还有<b>第二个</b>世界引用：AbstractClientPlayer#clientLevel。
                // 它被皮肤/披风查询与若干"我在哪个世界"的判断使用。只换 Entity#level
                // 会留下一个"逻辑上在结界、查询时用宿主"的玩家——症状零散且不致命，
                // 恰恰因此难以被注意到（理由见 KekkaiClientPlayerAccessor）。
                ((KekkaiClientPlayerAccessor) mc.player).puellamagi$setClientLevel(目标);
            }

            // ---- 指针 ----
            mc.level = 目标;
            ((KekkaiMinecraftAccessor) mc).puellamagi$setLevelRenderer(条目.渲染器());

            // 连接自己那份 level 必须同步换。它是<b>收包的落点</b>：
            // 切过去之后服务端按常规追踪继续推来的区块、光照、方块更新，
            // 全都由 ClientPacketListener 写进 this.level。不换的话那些数据
            // 会一直落进宿主世界，结界世界只有预热时那几十个区块，
            // 走出预热范围就是虚空，且再也不会补上。
            ClientPacketListener 连接 = mc.getConnection();
            if (连接 != null) {
                ((KekkaiConnectionAccessor) 连接).puellamagi$setLevel(目标);
            }

            mc.getEntityRenderDispatcher().setLevel(目标);
            mc.getBlockEntityRenderDispatcher().setLevel(目标);

            // 粒子引擎必须跟着换：它按世界持有粒子列表，不换会让旧世界的粒子
            // 继续画在新世界的坐标上。setLevel 会清空粒子，这是可接受的代价
            // （切换瞬间的粒子本来也该消失）。
            mc.particleEngine.setLevel(目标);

            // ---- 光照表必须在<b>本帧</b>重烤 ----
            //
            // {@code LightTexture} 是按 {@code mc.level} 的维度参数烤出来的一张查表纹理
            // （横轴方块光、纵轴天空光，理由见 世界条目#光照表）。而 updateLightTexture
            // <b>只在脏标记为真时才真的重烤</b>，那个标记由 LightTexture#tick 在
            // 每个<b>客户端 tick</b> 置一次。
            //
            // 我们的切换发生在渲染帧的开头（见 客户端穿越管理器#每帧判定），不是 tick
            // 边界。于是切过去的那一帧极可能沿用<b>上一个世界</b>那条曲线：宿主是主世界
            // （ambient_light=0、有天光），结界是 0.25 且 has_skylight=false ——
            // 结界地形的天光恒为 0，拿主世界的表去查"天光 0"落在洞穴最深那一档，
            // <b>整片地形几乎全黑</b>。
            //
            // 这就是「进去之后短暂黑一下」的成因：不是地形没加载（网格早在窥视阶段
            // 就编译好了），而是地形被按错误的光照曲线画了最多一个 tick（50ms）。
            // 它与「切换后地形接管」修的是两件不同的事——那个补的是"要画哪些区块"，
            // 这个补的是"用什么亮度画"，两者缺任何一个都表现为一闪。
            //
            // 主动置脏即可让重烤发生在本帧稍后的 renderLevel 里（那里会调
            // updateLightTexture）。代价是一次 16×16 纹理上传。
            mc.gameRenderer.lightTexture().tick();
        } catch (Exception e) {
            PuellaMagi.LOGGER.error("[结界] 切换到 {} 失败，正在回滚", 维度.location(), e);
            回滚到(mc, 旧世界, 旧渲染器);
            return false;
        }

        // 维度重新激活时，服务端会按新的追踪范围重新发送实体。上次离开后，
        // 缓存里的实体可能已经卸载再生成，UUID 不变但网络 ID 已变。仅复用地形，
        // 清掉这批旧的服务端实体，保留刚迁入的玩家和使用负 ID 的本地表现实体。
        // 先做快照，避免 removeEntity 改动正在遍历的实体表。
        var 旧实体 = new java.util.ArrayList<Entity>();
        for (Entity 实体 : 目标.entitiesForRendering()) {
            if (实体 != mc.player && 实体.getId() > 0) 旧实体.add(实体);
        }
        for (Entity 实体 : 旧实体) {
            目标.removeEntity(实体.getId(), Entity.RemovalReason.UNLOADED_TO_CHUNK);
        }

        // 请求主画面接管头几帧的可见区块发现。
        //
        // 换指针本身是完备的：两边的区块网格都在，不需要重编译。但每份渲染器
        // 还各自持有一张<b>不能靠换指针带过来</b>的表 visibleSections
        // （本帧要画哪些区块），而 1.20.1 填这张表的过程是异步的——
        // 切过去的第一帧，新渲染器手里那张还是上次留下的（新建的话就是空的）。
        //
        // 于是「踏进结界闪一下」与「退出后主世界地形整体重载一遍」是同一个根因，
        // 而这里是进、出两条路径唯一的交汇点，一处请求即可覆盖两种情形
        // （详细因果与 IP 的对应机制见 切换后地形接管 类注释）。
        切换后地形接管.请求接管(条目.渲染器());

        PuellaMagi.LOGGER.debug("[结界] 客户端世界指针已切至 {}", 维度.location());
        return true;
    }

    /**
     * 把 {@link #切换到} 动过的一切还原到指定世界。
     *
     * <h3>为什么它自己也要吞异常</h3>
     * 它是<b>错误路径上的最后一道</b>。若这里再抛，异常会盖掉真正的原因
     * （切换失败的那一个），排查时看到的是回滚的堆栈，指向的却不是病根。
     * 逐步 try/catch 也是为此：前一步还不回去，不该妨碍后一步还回去——
     * 还回去几样就少错几样。
     *
     * @param 旧世界   切换前的世界，可能为 {@code null}（尚未进入任何世界）
     * @param 旧渲染器 切换前那份渲染器
     */
    private static void 回滚到(Minecraft mc,
                               @Nullable ClientLevel 旧世界,
                               LevelRenderer 旧渲染器) {
        try {
            mc.level = 旧世界;
            ((KekkaiMinecraftAccessor) mc).puellamagi$setLevelRenderer(旧渲染器);
            ClientPacketListener 连接 = mc.getConnection();
            if (连接 != null) {
                ((KekkaiConnectionAccessor) 连接).puellamagi$setLevel(旧世界);
            }
        } catch (Exception e) {
            PuellaMagi.LOGGER.error("[结界] 回滚世界指针失败", e);
        }
        try {
            mc.getEntityRenderDispatcher().setLevel(旧世界);
            mc.getBlockEntityRenderDispatcher().setLevel(旧世界);
            mc.particleEngine.setLevel(旧世界);
        } catch (Exception e) {
            PuellaMagi.LOGGER.error("[结界] 回滚渲染分发器失败", e);
        }
        // 玩家实体要放回旧世界的实体表。他可能已经被摘掉、也可能已被加进目标世界，
        // 两种情况下这一段都是对的：先无条件清 removed 标记，再指回旧世界并加入。
        try {
            if (mc.player != null && 旧世界 != null) {
                KekkaiEntityInvoker 玩家访问 = (KekkaiEntityInvoker) mc.player;
                玩家访问.puellamagi$unsetRemoved();
                玩家访问.puellamagi$setLevel(旧世界);
                旧世界.addEntity(mc.player);
                ((KekkaiClientPlayerAccessor) mc.player).puellamagi$setClientLevel(旧世界);
            }
        } catch (Exception e) {
            PuellaMagi.LOGGER.error("[结界] 回滚玩家实体归属失败", e);
        }
    }

    /**
     * 在<b>指定维度的上下文</b>里跑一段逻辑，结束后无条件恢复。
     *
     * <h3>为什么需要这么个东西</h3>
     * 服务端会推送"别的维度的区块"给客户端（预热用）。而原版处理区块包的那套代码
     * （{@code ClientPacketListener#handleLevelChunkWithLight} 等）全都写死了操作
     * {@code mc.level}——它从没设想过同时有多个世界。
     *
     * <p>两个选择：把原版那套逻辑<b>抄一遍</b>改成接受 level 参数，或者
     * 临时把 {@code mc.level} 指过去、复用原版逻辑。抄一遍的代价是
     * 区块反序列化、光照、方块实体这三件事各有一份平行实现，
     * 而原版这块每个小版本都在变——两份实现迟早分叉，症状是
     * "预热的区块与真正进去之后看到的不一样"。</p>
     *
     * <p>故选择临时换指针。这里<b>只换 {@code mc.level}</b>而不动渲染器：
     * 区块数据落在 {@code ClientLevel} 的区块缓存里，渲染器会在它自己
     * 那份世界上按需编译，与当前显示的是哪个世界无关。</p>
     *
     * <p>用 try/finally 保证异常也能恢复——中途抛异常却没恢复指针，
     * 会让玩家的客户端从此显示错误的世界，只能重连。</p>
     */
    public static void 在维度上下文中执行(ResourceKey<Level> 维度, Runnable 逻辑) {
        世界条目 条目 = 池.get(维度);
        if (条目 == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel 目标 = 条目.世界();
        ClientLevel 原世界 = mc.level;
        if (原世界 == 目标) {
            逻辑.run();
            return;
        }

        // 渲染器<b>必须</b>一起借。原版收到区块包后会调
        // {@code mc.levelRenderer.setSectionDirty(...)} 之类的方法把新区块标脏，
        // 那是"这块地形需要编译"的唯一通知途径。若只借世界不借渲染器，
        // 区块数据进了目标世界的缓存，而<b>目标那份渲染器从不知道有区块到达</b>，
        // 一个 section 都不会被编译——玩家切进去看到的就是纯黑。
        //
        // 这也是"预热时借用上下文"这个做法必须成对的原因：谁接收数据，
        // 就得让谁的渲染器同时在位。
        LevelRenderer 原渲染器 =
                ((KekkaiMinecraftAccessor) mc).puellamagi$getLevelRenderer();

        // 区块与光照包处理器读取连接持有的世界，故连接必须同时指向目标维度。
        ClientPacketListener 连接 = mc.getConnection();
        ClientLevel 原连接世界 = 连接 != null
                ? ((KekkaiConnectionAccessor) 连接).puellamagi$getLevel()
                : null;

        mc.level = 目标;
        ((KekkaiMinecraftAccessor) mc).puellamagi$setLevelRenderer(条目.渲染器());
        if (连接 != null) {
            ((KekkaiConnectionAccessor) 连接).puellamagi$setLevel(目标);
        }
        try {
            逻辑.run();
        } catch (Exception e) {
            PuellaMagi.LOGGER.error("[结界] 在维度 {} 上下文中执行失败", 维度.location(), e);
        } finally {
            // 三样一起还，顺序无所谓，一样都不能少
            if (连接 != null) {
                ((KekkaiConnectionAccessor) 连接).puellamagi$setLevel(原连接世界);
            }
            ((KekkaiMinecraftAccessor) mc).puellamagi$setLevelRenderer(原渲染器);
            mc.level = 原世界;
        }
    }

    // ==================== 推进 ====================

    /**
     * 推进池内<b>非当前</b>世界的一 tick。
     *
     * <h3>为什么必须手工推进</h3>
     * 原版 {@code Minecraft#tick} 只 tick {@code mc.level} 那一个世界——
     * 它的世界观里玩家只可能在一个维度。于是池里其余世界完全静止：
     * 方块实体不动、实体不插值、时间不走。视觉上最明显的是
     * 透过窗口看到的另一个世界像一张<b>静止照片</b>。
     *
     * <p>只推进"非当前"的那些：当前世界已由原版推进，再推一次等于双倍速，
     * 表现为所有动画播放速度翻倍。</p>
     *
     * <h3>为什么整段包在 try/catch 里</h3>
     * 被推进的世界里可能有任何模组的方块实体。它们的 tick 代码大多假设
     * "我在当前世界里"，抛异常并不罕见。若让异常冒出去，会打断客户端的
     * 整个 tick 循环——一个无关模组的小毛病会变成本系统的崩溃报告。
     * 吞掉并记录，是这里唯一可接受的处理。
     */
    public static void 推进池内世界() {
        if (池.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel 当前 = mc.level;
        if (当前 == null) {
            return;
        }
        for (Map.Entry<ResourceKey<Level>, 世界条目> 项 : 池.entrySet()) {
            ClientLevel 世界 = 项.getValue().世界();
            LevelRenderer 渲染器 = 项.getValue().渲染器();
            if (世界 == 当前) {
                continue;
            }
            // 借上下文再 tick：世界内部与方块实体都可能读 mc.level
            在维度上下文中执行(项.getKey(), () -> {
                世界.tickEntities();
                世界.tick(() -> true);
            });

            // 渲染器维护自己的动画时钟与破坏进度。
            if (渲染器 != null && 渲染器 != mc.levelRenderer) {
                渲染器.tick();
            }

            // 光照表同理：tick() 置"该重烤了"标志，否则昼夜/雷暗变化永远不进窗口。
            //
            // 无条件 tick：池内每个条目现在都持有<b>自己</b>那份表
            // （见 世界条目#光照表），不存在"这份其实是原版共享的那张"这种情形。
            // 早先那个 != mc.gameRenderer.lightTexture() 的判断正是为别名而设的，
            // 而别名本身是个 bug —— 判断留着只会让人以为例外仍然存在。
            LightTexture 光照表 = 项.getValue().光照表();
            if (光照表 != null) {
                光照表.tick();
            }
        }
    }

    /** 与 GameRenderer 一样，从相机四元数得到世界渲染用的视图矩阵。 */
    private static Matrix4f 造视图姿态(Camera 摄像机) {
        return new Matrix4f().rotation(摄像机.rotation().conjugate(new Quaternionf()));
    }

    /**
     * 补上原版 {@code GameRenderer} 替 {@code LevelRenderer} 做的那一步：准备剔除视锥。
     *
     * <h3>不补就必崩</h3>
     * {@code LevelRenderer#renderLevel} 把自己的 {@code cullingFrustum} 字段直接交给
     * {@code setupRender}，而<b>填那个字段的人不是它自己</b>——原版是
     * {@code GameRenderer#renderLevel} 在调用前先跑一次 {@code prepareCullFrustum}。
     * 本类绕过 GameRenderer 直接调 renderLevel，这一步就被跳过，于是字段是 {@code null}，
     * 剔除阶段在 {@code new Frustum(null, ...)} 处抛 NPE。
     *
     * <p>这个症状极具误导性：堆栈顶端是原版 {@code Frustum} 的构造器，
     * 看不出"少调了一个准备方法"，只能看出"渲染那个世界失败了"。
     * 而每个借来的渲染器都有<b>自己</b>的 cullingFrustum，故每次借用都得补一次，
     * 不能指望主画面那次准备的结果。</p>
     *
     * @param 视图 同时用于剔除与绘制的视图矩阵
     */
    private static void 准备剔除视锥(LevelRenderer 目标渲染器, Matrix4f 视图, Vec3 目标相机位) {
        目标渲染器.prepareCullFrustum(目标相机位, 视图, RenderSystem.getProjectionMatrix());
    }

    /** 离屏渲染异常是否已经报过（见 {@link #报一次离屏异常}）。 */
    private static boolean 已报离屏异常 = false;

    /**
     * 报告离屏渲染异常——<b>整个会话只打一次带堆栈的</b>。
     *
     * <p>这里的异常几乎必然每帧复现同一个：它来自渲染管线的前置条件不满足，
     * 与具体某一帧无关。而每帧一份完整堆栈会在几十秒内把日志顶到几十兆，
     * 真正有用的第一条被埋在几万行重复里，反倒更难查——这已经发生过一次。</p>
     */
    private static void 报一次离屏异常(ResourceKey<Level> 维度, Exception e) {
        if (已报离屏异常) {
            return;
        }
        已报离屏异常 = true;
        PuellaMagi.LOGGER.error("[结界] 离屏渲染维度 {} 失败（后续同类异常不再重复打印）",
                维度.location(), e);
    }

    /**
     * 借用<b>另一个维度的世界与渲染器</b>，把摄像机平移一段之后渲染它一遍。
     *
     * <h3>为什么这件事必须住在世界池里</h3>
     * 它要动的三样东西——{@code mc.level}、{@code mc.levelRenderer}、摄像机位置——
     * 都是全局状态，且<b>必须成组换、成组还</b>。若让渲染器自己去改，
     * 那么"换了几样、还了几样"这份知识就散在调用点上；漏还任何一样的后果
     * 都不是报错，而是从下一帧起画面持续错乱（世界错、网格错、或光照错），
     * 且症状离原因很远。收在这里则借与还严格配对，只有一处需要看对。
     *
     * <h3>摄像机为什么只平移不旋转</h3>
     * {@code 传送面} 的变换本身只允许纯平移（见其类注释）。摄像机跟着平移同一个量，
     * 窗口内外的景象就自动接得上；一旦这里额外旋转，穿过去的瞬间视角会跳。
     *
     * <h3>为什么复用当前帧的投影矩阵</h3>
     * 视野、宽高比、近远裁剪面都该与主画面完全一致——窗口是"同一只眼睛看到的
     * 另一个地方"，不是一块另设镜头的显示屏。自己另算一份投影会让窗口里的
     * 透视与窗口外微妙地不同，观感就变回"贴了张图"。
     *
     * @param 维度       要渲染哪个维度（须已在池内）
     * @param 目标渲染器 该维度<b>专属</b>的渲染器（由 {@link #获取渲染器} 取得）
     * @param 目标相机位 平移之后的摄像机位置
     * @param 帧时间     当前帧的渲染时间
     */
    public static void 以借用摄像机渲染(ResourceKey<Level> 维度,
                                        LevelRenderer 目标渲染器,
                                        Vec3 目标相机位,
                                        DeltaTracker 帧时间) {
        世界条目 条目 = 池.get(维度);
        if (条目 == null) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        Camera 摄像机 = mc.gameRenderer.getMainCamera();

        ClientLevel 原世界 = mc.level;
        LevelRenderer 原渲染器 = ((KekkaiMinecraftAccessor) mc).puellamagi$getLevelRenderer();
        Vec3 原相机位 = 摄像机.getPosition();

        try {
            mc.level = 条目.世界();
            ((KekkaiMinecraftAccessor) mc).puellamagi$setLevelRenderer(目标渲染器);
            // 走原版 setPosition 而不是直接写字段：它会同步 blockPosition/worldPosition，
            // 那两个值是区块定位与光照查询的依据（理由见 KekkaiCameraInvoker）。
            ((KekkaiCameraInvoker) 摄像机).puellamagi$setPosition(目标相机位);

            // 摄像机朝向只能经 Matrix4f 传入，且必须与剔除视锥同源
            // （理由见 造视图姿态）。
            Matrix4f 视图 = 造视图姿态(摄像机);

            // 借来的渲染器还没有视锥，必须先补（理由见 准备剔除视锥）。
            准备剔除视锥(目标渲染器, 视图, 目标相机位);

            // renderBlockOutline 传 false：准星高亮属于"玩家能操作的那个世界"，
            // 画在窗口里会让人以为能隔着窗挖到对面的方块。
            目标渲染器.renderLevel(
                    帧时间,
                    false,
                    摄像机,
                    mc.gameRenderer,
                    条目.光照表(),
                    视图,
                    RenderSystem.getProjectionMatrix());
        } catch (Exception e) {
            PuellaMagi.LOGGER.error("[结界] 借用渲染维度 {} 失败", 维度.location(), e);
        } finally {
            // 三样一起还。顺序无所谓，但一样都不能少。
            ((KekkaiCameraInvoker) 摄像机).puellamagi$setPosition(原相机位);
            ((KekkaiMinecraftAccessor) mc).puellamagi$setLevelRenderer(原渲染器);
            mc.level = 原世界;
        }
    }

    /**
     * 把某维度<b>整帧</b>渲染到一张离屏画布上（摄像机平移，朝向不变）。
     *
     * <h3>与 {@link #以借用摄像机渲染} 的分工</h3>
     * 那一个直接画在当前画布上，适合"模板已经限定了范围"的场景；
     * 本方法把输出<b>改道</b>到离屏画布，供之后按屏幕坐标采样合成
     * （见 {@code 结界窗口缓冲} 与 {@code kekkai_window.fsh}）。
     *
     * <p>改道之所以要换 {@code mc.mainRenderTarget} 而不是只 {@code bindWrite}：
     * {@code renderLevel} 内部自己会去问 {@code getMainRenderTarget()} 并重新绑定
     * （理由见 {@code KekkaiMainTargetAccessor}）。只绑不换的话，渲染进行到一半
     * 输出就被它自己切回主画布，结界地形会糊满整个屏幕。</p>
     *
     * <h3>为什么要摘掉半透明后处理链</h3>
     * 「绚丽」画质下那条链会做一次<b>全屏</b>合成并写死指向主画布
     * （理由见 {@code KekkaiLevelRendererAccessor}）。留着它，窗口里就是一片糊，
     * 且尺寸校验失败时会直接在渲染线程抛异常。
     *
     * <h3>五样东西必须成组换、成组还</h3>
     * 主画布、世界指针、渲染器指针、后处理链、摄像机位置。任何一样漏还，
     * 后果都不是报错而是从下一帧起画面持续错乱——最狠的是漏还主画布：
     * 此后整个游戏（含 GUI）都画进那张离屏纹理，屏幕上什么都不剩。
     * 故全部收在这一个方法的 try/finally 里，只有一处需要看对。
     *
     * @param 维度       要渲染哪个维度（须已在池内）
     * @param 目标画布   渲染结果写到哪（由 {@code 结界窗口缓冲#准备} 提供）
     * @param 目标相机位 平移之后的摄像机位置
     * @param 帧时间     当前帧的渲染时间
     * @return 是否成功渲染（维度不在池内、或中途异常时为 {@code false}）
     */
    public static boolean 以离屏渲染(ResourceKey<Level> 维度,
                                     RenderTarget 目标画布,
                                     Vec3 目标相机位,
                                     Matrix4f 视图姿态,
                                     DeltaTracker 帧时间) {
        世界条目 条目 = 池.get(维度);
        if (条目 == null) {
            return false;
        }

        Minecraft mc = Minecraft.getInstance();
        Camera 摄像机 = mc.gameRenderer.getMainCamera();
        LevelRenderer 目标渲染器 = 条目.渲染器();

        RenderTarget 原画布 = mc.getMainRenderTarget();
        ClientLevel 原世界 = mc.level;
        LevelRenderer 原渲染器 = ((KekkaiMinecraftAccessor) mc).puellamagi$getLevelRenderer();
        Vec3 原相机位 = 摄像机.getPosition();
        PostChain 原链 = ((KekkaiLevelRendererAccessor) 目标渲染器)
                .puellamagi$getTransparencyChain();

        // 结界区块的光照任务在 renderLevel 开头执行，任务执行时才读取连接当前的世界。
        // 临时切换连接的世界可将光照写进目标区块的光照引擎，供 compileSections 检查。
        ClientPacketListener 连接 = mc.getConnection();
        ClientLevel 原连接世界 = 连接 != null
                ? ((KekkaiConnectionAccessor) 连接).puellamagi$getLevel()
                : null;

        // GameRenderer 自己那份 lightTexture 字段 —— 「窗口比里面暗一大截」的真正根因。
        //
        // 直觉上，renderLevel 的签名里既然有 LightTexture 参数，传专属那份就该生效。
        // <b>不是的</b>。方法体内那个参数只被转给 renderSnowAndRain（雨雪），
        // 与地形亮度毫无关系。真正把贴图绑到 2 号纹理槽的是
        // LightTexture#turnOnLightLayer，而它的调用者读的是
        // <b>GameRenderer 自己的 lightTexture 字段</b>，根本不看我们传了什么。
        //
        // 于是「建了专属表 + 烤好了内容 + 传进了 renderLevel」这三步全部做对，
        // 地形采样的却仍是宿主世界那一份 —— 症状与「压根没换成专属表」完全同貌，
        // 极易误判为上一步改动没生效（我们已经在这上面白走了两轮）。
        //
        // 沉浸式传送门同样不靠传参：MyGameRenderer 换世界时调
        // ieGameRenderer.setLightmapTextureManager(helper.lightmapTexture)
        // 直接改字段，并为此在 MixinGameRenderer 里把该字段 @Mutable 掉。
        // 我们照同一形状，把它列为成组借还的第八样。
        LightTexture 原光照表 = mc.gameRenderer.lightTexture();

        // 告诉 setupRender：这一遍要按<b>摄像机</b>而不是玩家摆区块网格。
        //
        // 这不是优化而是能否画出东西的前提：那个方法读的是 minecraft.player 的坐标
        // （原版永远成立，玩家就在摄像机旁），而窥视时玩家还在宿主世界、
        // 摄像机已被平移到结界那一格，相距上万格。不改的话网格中心落在宿主坐标上，
        // 结界摄像机周围该画的区块全不在网格里，这一遍渲染什么都不画——
        // 表现为窗口是一整块清屏色（详见 离屏渲染上下文 类注释）。
        //
        // 与下面那五样一起，都由本方法的 try/finally 成对借还。
        Vec3 原离屏位 = 离屏渲染上下文.进入(目标相机位);

        boolean 成功 = false;
        try {
            ((KekkaiMainTargetAccessor) mc).puellamagi$setMainRenderTarget(目标画布);
            mc.level = 条目.世界();
            ((KekkaiMinecraftAccessor) mc).puellamagi$setLevelRenderer(目标渲染器);
            if (连接 != null) {
                ((KekkaiConnectionAccessor) 连接).puellamagi$setLevel(条目.世界());
            }
            ((KekkaiLevelRendererAccessor) 目标渲染器).puellamagi$setTransparencyChain(null);
            // 走原版 setPosition 而不是写字段：它会同步 blockPosition/worldPosition，
            // 那两个值是区块定位与光照查询的依据（见 KekkaiCameraInvoker）。
            ((KekkaiCameraInvoker) 摄像机).puellamagi$setPosition(目标相机位);

            // 亲手烤一遍光照表——<b>必须</b>在上面那几个指针换完之后。
            //
            // LightTexture 把职责分成了两半，只做前一半是无效的：
            //
            //   tick()                 → 仅仅置一个"该重烤了"的布尔标志
            //   updateLightTexture(pt) → 真正逐像素算出内容并上传到 GPU；
            //                            <b>标志没置就直接 return</b>
            //
            // 原版的 updateLightTexture 调用点在 GameRenderer 每帧渲染前，而它只认
            // gameRenderer 自己持有的那一份。我们给结界另造了一份专属光照表，
            // 于是<b>没有任何人</b>去烤它——内容永远停在初始状态，画出来比正确亮度
            // 暗一大截。这个症状与"根本没换成专属表"几乎无法区分：两者都表现为
            // "窗口里比走进去之后暗"，很容易误判成上一步改动没生效。
            //
            // 为什么必须在换指针之后：updateLightTexture 体内读的是
            // minecraft.level 的 ambientLight() 与 getSkyDarken()。早一步调，
            // 烤出来的仍是宿主世界那条光照曲线，等于白烤。
            //
            // 传 0 而不是 局部tick：这张表是按"光级 → 颜色"的静态查表，
            // 帧内插值只影响闪电那种瞬时效果，窗口里不值得为此引入差异。
            // 沉浸式传送门在 MyGameRenderer 同一位置也是传 0。
            //
            // 每帧调用不浪费：标志没置时它第一行就返回，真正重烤只发生在
            // 推进池内世界() tick 过它之后的那一帧。
            条目.光照表().updateLightTexture(0.0F);

            // 把 GameRenderer 自己那份 lightTexture 换成专属表 —— 真正决定
            // 地形亮度的一步（理由见上方 原光照表 处的长注释）。
            // 必须在 updateLightTexture 之后：先烤好内容，再挂上去。
            ((KekkaiGameRendererAccessor) mc.gameRenderer)
                    .puellamagi$setLightTexture(条目.光照表());

            // 清屏<b>必须</b>用裸 GL 调用，绝不能用 RenderTarget#clear。
            //
            // 原版那个方法的最后一行是 unbindWrite()：
            //
            //     public void clear(boolean clearError) {
            //         this.bindWrite(true);
            //         GlStateManager._clearColor(...);
            //         GlStateManager._clear(i, clearError);
            //         this.unbindWrite();      // ← glBindFramebuffer(GL_FRAMEBUFFER, 0)
            //     }
            //
            // 它绑回的是 <b>0 号帧缓冲</b>，也就是窗口默认缓冲。于是
            // "bindWrite 紧跟 clear" 这个看起来最自然的写法，净效果是
            // <b>把刚绑好的离屏画布解绑了</b>——随后那一整遍 renderLevel
            // 全部画到默认缓冲上，再被主世界渲染覆盖掉。
            //
            // 症状极具误导性：画布上只剩清屏色，与"一个区块都没编译"
            // 完全同貌，但数字完全不同（C 已经到 20、pU/aB 都归零，
            // 说明网格既编译好也上传了）。而且<b>连天空盒都看不到</b>——
            // 这正是关键线索：若只是剔除方向错了，天空仍会画出来。
            //
            // 平时看不出问题是因为原版每次 clear 之后总有别的代码重新绑定
            // （"绚丽"画质那条半透明链会去 getMainRenderTarget().bindWrite()），
            // 而我们把 transparencyChain 设成 null 了，没人替我们绑回来。
            //
            // 沉浸式传送门在 RendererUsingFrameBuffer#doRenderPortal 里
            // 同样刻意绕开 clear()，直接发三条裸 GL 命令，清屏色也同样是洋红。
            目标画布.bindWrite(true);
            float[] 清屏色 = 结界窗口缓冲.取清屏色();
            GlStateManager._clearColor(清屏色[0], 清屏色[1], 清屏色[2], 1.0F);
            GlStateManager._clearDepth(1.0);
            GlStateManager._clear(
                    GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT,
                    Minecraft.ON_OSX);

            // 借来的渲染器还没有视锥，必须先补（理由见 准备剔除视锥）。
            // 漏了这一步的表现是每帧在 Frustum 构造器里抛 NPE，什么都画不出来。
            准备剔除视锥(目标渲染器, 视图姿态, 目标相机位);

            // renderBlockOutline 传 false：准星高亮属于"玩家能操作的那个世界"，
            // 画进窗口会让人以为能隔着窗挖到对面的方块。
            //
            // 投影矩阵复用当前帧那一份：窗口是"同一只眼睛看到的另一个地方"，
            // 视野与宽高比必须与主画面完全一致，另算一份会让透视微妙不同。
            // 这个 LightTexture 参数只影响雨雪（renderSnowAndRain），
            // 地形亮度由上面换掉的 GameRenderer 字段决定。仍然传专属那份，
            // 是为了让窗口里的雨雪与地形用同一条光照曲线。
            // 外层 LevelRenderer 已推入主视图矩阵。离屏渲染内部会再次推入自己的视图。
            RenderSystem.getModelViewStack().pushMatrix().identity();
            RenderSystem.applyModelViewMatrix();
            try {
                目标渲染器.renderLevel(
                        帧时间,
                        false,
                        摄像机,
                        mc.gameRenderer,
                        条目.光照表(),
                        视图姿态,
                        RenderSystem.getProjectionMatrix());
            } finally {
                RenderSystem.getModelViewStack().popMatrix();
                RenderSystem.applyModelViewMatrix();
            }

            成功 = true;

        } catch (Exception e) {
            报一次离屏异常(维度, e);
        } finally {
            // 八样一起还。顺序无所谓，一样都不能少。
            // 离屏标志必须还：留着它会让<b>主画面</b>的 setupRender 也按一个
            // 早已过期的摄像机位摆网格，症状是整个世界的区块开始随机消失。
            // 连接那份 level 更要还：漏还会让此后所有区块包都落进结界世界，
            // 玩家的主世界从此不再加载任何新区块。
            离屏渲染上下文.退出(原离屏位);
            // 光照表要还：漏还会让<b>主画面</b>此后一直用结界那条光照曲线，
            // 症状是走出结界后整个主世界的亮度都不对，且不会自愈。
            ((KekkaiGameRendererAccessor) mc.gameRenderer)
                    .puellamagi$setLightTexture(原光照表);
            ((KekkaiCameraInvoker) 摄像机).puellamagi$setPosition(原相机位);
            ((KekkaiLevelRendererAccessor) 目标渲染器).puellamagi$setTransparencyChain(原链);
            if (连接 != null) {
                ((KekkaiConnectionAccessor) 连接).puellamagi$setLevel(原连接世界);
            }
            ((KekkaiMinecraftAccessor) mc).puellamagi$setLevelRenderer(原渲染器);
            mc.level = 原世界;
            ((KekkaiMainTargetAccessor) mc).puellamagi$setMainRenderTarget(原画布);
            // 重新绑回主画布：后续的窗口片合成与本阶段其余渲染都要写在它上面。
            原画布.bindWrite(true);
        }
        return 成功;
    }

    // ==================== 清理 ====================

    /**
     * 丢弃某个维度的常驻世界。
     *
     * <p>结界收束后调用，释放它那份区块网格显存。<b>绝不能丢掉当前正在显示的世界</b>，
     * 故这里显式挡住——真丢了会让 {@code mc.level} 指向一个已释放渲染器的世界，
     * 下一帧崩在渲染线程里，堆栈完全看不出是这里的问题。</p>
     */
    public static void 丢弃(ResourceKey<Level> 维度) {
        Minecraft mc = Minecraft.getInstance();
        世界条目 条目 = 池.get(维度);
        if (条目 == null) {
            return;
        }
        if (mc.level == 条目.世界()) {
            PuellaMagi.LOGGER.warn("[结界] 拒绝丢弃当前正在显示的世界 {}", 维度.location());
            return;
        }
        池.remove(维度);
        // 渲染器只 close 自己造的那份：宿主维度那份是原版的家当，
        // close 它等于把玩家的主世界画面拆了（理由见 世界条目#渲染器自建）。
        if (条目.渲染器自建()) {
            条目.渲染器().close();
        }
        // 光照表一律 close：它<b>总是</b>本池造的（连宿主那份也是，
        // 理由见 世界条目#光照表）。漏掉就是每次收束泄漏一张纹理。
        if (条目.光照表() != null) {
            条目.光照表().close();
        }
        PuellaMagi.LOGGER.info("[结界] 已丢弃客户端世界 {}", 维度.location());
    }

    /**
     * 清空整个池。
     *
     * <p><b>必须在断开连接时调用。</b>不清的话，下次连到别的服务器时
     * 池里还留着上一个服务器的世界与渲染器——它们持有失效的
     * {@code ClientPacketListener}，且会把上个存档的地形画进新世界。</p>
     *
     * <p>此处<b>不</b>跳过当前世界：断开时 {@code mc.level} 本来就要被原版清掉。</p>
     */
    public static void 清除全部() {
        if (池.isEmpty()) {
            return;
        }
        // 顺序不可颠倒：必须<b>先</b>把 mc.levelRenderer 还给原版那一份，再 close 我们的。
        // 理由见 还原原版渲染器 —— 颠倒的后果是下一局整个游戏黑屏。
        还原原版渲染器();
        for (世界条目 条目 : 池.values()) {
            // 渲染器与光照表的所有权<b>不同</b>，故分开处理：
            // 渲染器可能是原版的（不能关），光照表一律是我们造的（必须关）。
            // 两者各自 try：前一个失败不该妨碍后一个释放。
            if (条目.渲染器自建()) {
                try {
                    条目.渲染器().close();
                } catch (Exception e) {
                    // 关一个失败不该阻止清理其余条目：漏掉一个会一直泄漏显存
                    PuellaMagi.LOGGER.error("[结界] 关闭渲染器失败", e);
                }
            }
            if (条目.光照表() != null) {
                try {
                    条目.光照表().close();
                } catch (Exception e) {
                    PuellaMagi.LOGGER.error("[结界] 关闭光照表失败", e);
                }
            }
        }
        int 数量 = 池.size();
        池.clear();
        PuellaMagi.LOGGER.info("[结界] 已清空客户端世界池（{} 个）", 数量);
    }

    /**
     * 把 {@code mc.levelRenderer} 还给<b>原版那一份</b>。
     *
     * <h3>不还的后果：下一局整个游戏黑屏</h3>
     * {@link #切换到} 会用 {@code puellamagi$setLevelRenderer} 把这个字段换成结界那份
     * <b>自建</b>渲染器，而它是有生命周期的——{@link #清除全部} 会 {@code close()} 它，
     * 连同它内部那一串帧缓冲（实体描边、半透明链、天气、云……）一起销毁。
     *
     * <p>若在结界里断开连接，此刻 {@code mc.levelRenderer} 正指向那一份。关掉它之后
     * 这个字段就成了<b>悬垂引用</b>：原版并不知道发生了什么，下一次登录仍然拿它去画每一帧，
     * 于是每帧都在绑已被 {@code glDeleteFramebuffers} 掉的 FBO。</p>
     *
     * <p>症状是<b>纯黑屏 + 日志里每帧刷</b>
     * {@code GL_INVALID_OPERATION ... Framebuffer name must be generated before being bound}。
     * 这个症状极具误导性：它与"结界渲染有问题"看起来一模一样，但此时结界渲染
     * 根本没参与（日志里同时能看到窗口渲染在 {@code 无可窥视结界} 就提前返回了）——
     * <b>坏掉的是主画面本身</b>。</p>
     *
     * <p>它还解释了为什么"有时黑屏有时正常"：取决于断开那一刻玩家在哪个世界。
     * 在宿主世界断开时该字段是原版那份，不会被关，下一局毫无异常；
     * 只有在结界里断开才触发。这种"看似随机"的复现条件是最难归因的一类。</p>
     *
     * <h3>为什么原版那一份从池里取，而不另存一个字段</h3>
     * 它就在池里——{@code 自建=false} 的那个条目持有的正是它
     * （见 {@link #登记当前世界}）。另存一份就有了第二个出处，两处不同步时
     * 会还回一个更早的、可能已经无效的渲染器，而那种错误同样表现为黑屏。
     *
     * <p>找不到 {@code 自建=false} 的条目时<b>不</b>关闭当前正在用的那一份：
     * 宁可泄漏一份显存，也不能留下悬垂引用——前者是可测量的浪费，
     * 后者是必然的黑屏。</p>
     */
    private static void 还原原版渲染器() {
        Minecraft mc = Minecraft.getInstance();
        LevelRenderer 当前 = ((KekkaiMinecraftAccessor) mc).puellamagi$getLevelRenderer();

        boolean 当前是自建的 = false;
        LevelRenderer 原版的 = null;
        for (世界条目 条目 : 池.values()) {
            if (条目.渲染器自建()) {
                if (条目.渲染器() == 当前) {
                    当前是自建的 = true;
                }
            } else if (原版的 == null) {
                原版的 = 条目.渲染器();
            }
        }

        if (!当前是自建的) {
            // 本来就是原版那份（在宿主世界里断开的情形）。什么都不用做。
            return;
        }

        if (原版的 == null) {
            // 理论上到不了这里：能切到自建渲染器，说明切换发起方已经先
            // 登记过当前世界（见 登记当前世界 那条不变式）。真到了就说明
            // 那条不变式在某条新路径上被破坏了，记一笔以便定位。
            PuellaMagi.LOGGER.error(
                    "[结界] 池内找不到原版渲染器，无法还原 mc.levelRenderer；"
                            + "为避免悬垂引用，将保留当前渲染器不予关闭");
            return;
        }

        ((KekkaiMinecraftAccessor) mc).puellamagi$setLevelRenderer(原版的);
        PuellaMagi.LOGGER.info("[结界] 已把 mc.levelRenderer 还原为原版那一份");
    }

    // ==================== 内部 ====================

    /**
     * 由注册名取 {@code DimensionType} 的 Holder。
     *
     * <p>必须从<b>连接自带的</b> registryAccess 取，而不是从客户端静态注册表：
     * 维度类型是数据包内容，由服务端在登录时同步过来。用本地注册表会在
     * "服务端改了维度类型定义"时读到过期数据。</p>
     */
    @Nullable
    private static Holder<DimensionType> 解析维度类型(ClientPacketListener 连接,
                                                     ResourceLocation 维度类型ID) {
        ResourceKey<DimensionType> 键 = ResourceKey.create(Registries.DIMENSION_TYPE, 维度类型ID);
        return 连接.registryAccess()
                .registryOrThrow(Registries.DIMENSION_TYPE)
                .getHolder(键)
                .orElse(null);
    }
}
