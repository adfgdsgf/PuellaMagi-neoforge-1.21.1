package com.v2t.puellamagi.core.event.client;

import com.v2t.puellamagi.client.animation.手势动画;
import com.v2t.puellamagi.client.animation.手势镜头;
import com.v2t.puellamagi.client.timestop.时停灰度效果;
import com.v2t.puellamagi.client.选中目标追踪器;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.foundation.client.render.投影工具;
import com.v2t.puellamagi.foundation.rope.弹射行程;
import com.v2t.puellamagi.kekkai.client.传送面渲染器;
import com.v2t.puellamagi.kekkai.client.离屏渲染上下文;
import com.v2t.puellamagi.system.heartseed.weave.牵引选取;
import com.v2t.puellamagi.system.replay.client.客户端复刻管理器;
import com.v2t.puellamagi.常量;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Matrix4f;

/**
 * 客户端渲染事件处理
 */
@EventBusSubscriber(modid = 常量.MOD_ID, value = Dist.CLIENT)
public class 客户端渲染事件 {

    @SubscribeEvent
    public static void 移动输入(MovementInputUpdateEvent event) {
        var p = event.getEntity();
        var input = event.getInput();
        var group = p.getExistingData(模组附件.丝线显现).orElse(null);
        if (group == null || group.拉弓阻力().lengthSqr() == 0) return;
        var front = Vec3.directionFromRotation(0,p.getYRot());
        var left = new Vec3(front.z,0,-front.x);
        var axis = group.拉弓阻力();
        var motion = 弹射行程.限制(
                new Vec3(input.leftImpulse,input.forwardImpulse,0),
                new Vec3(left.dot(axis),front.dot(axis),0));
        input.leftImpulse = (float)motion.x;
        input.forwardImpulse = (float)motion.y;
    }

    @SubscribeEvent
    public static void 渲染帧开始(RenderFrameEvent.Pre event) {
        // 结界穿越（必须排在本方法最前面）：
        // 客户端每帧用眼睛坐标判定是否撞穿了入口面，撞了就在<b>本帧渲染之前</b>把世界指针切过去。
        // 排最前面的理由：这一步会改变 mc.level 指向，后面所有逻辑都应该看到切换后的世界；
        // 而且一旦晚于渲染，本帧就会按旧世界画一遍，那一帧正是我们要消灭的"闪回"。
        com.v2t.puellamagi.kekkai.client.客户端穿越管理器.每帧判定(event.getPartialTick().getGameTimeDeltaPartialTick(false));

        时停灰度效果.onRenderTick();
        // 准星选中追踪：每渲染帧更新准星指向目标（供发光描边读取）
        var player = Minecraft.getInstance().player;
        选中目标追踪器.更新(player == null ? 0 : 牵引选取.距离(player));
        // 分身回放（§19）：每渲染帧按视角刷新相机绑定（响应 F5：第一人称回本体、第三人称锁分身）
        com.v2t.puellamagi.client.clone.分身驱动器.刷新相机();
        手势动画.更新();
        手势镜头.更新(event.getPartialTick().getGameTimeDeltaPartialTick(false));
        // 时删命运虚影：按缓存内容增删命运身载体（内部幂等，无虚影时零成本）
        com.v2t.puellamagi.client.phantom.命运身驱动器.同步命运身集合();
    }

    @SubscribeEvent
    public static void 渲染帧结束(RenderFrameEvent.Post event) {
        时停灰度效果.renderEffect(event.getPartialTick().getGameTimeDeltaPartialTick(false));
    }

    /**
     * 世界渲染阶段
     * - 缓存投影矩阵
     * - 渲染斩击拖影
     */
    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (离屏渲染上下文.获取相机位() != null) return;

        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
            投影工具.更新投影矩阵(new Matrix4f(event.getProjectionMatrix()));
        }

        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            com.v2t.puellamagi.client.heartseed.魔力光绘.绘制(event);
            com.v2t.puellamagi.client.heartseed.workspace.魔力团绘制.绘制(event);
            com.v2t.puellamagi.client.heartseed.workspace.魔力开发空间.绘制(event);
            com.v2t.puellamagi.client.heartseed.丝线光绘.绘制(event);
            // 肢体破坏诊断：把刀面/覆盖盒/身体中轴画进世界（默认关闭，零开销）
            com.v2t.puellamagi.client.destruction.破坏诊断渲染器.渲染(event);
            // 身体地图：每个区域的盒子按角色上色（蓝=支撑 白=主体 橙=末端 紫=中间）
            com.v2t.puellamagi.client.destruction.身体地图渲染器.渲染(event);
            // 命运方块虚影：纯渲染层画半透明方块（不进世界、不挡碰撞光照）
            com.v2t.puellamagi.client.phantom.命运方块虚影渲染器.渲染(event);
            // 力场护盾：程序化球面蜂巢，受击局部浮现/过热整体显形/崩坏逐块碎裂
            // 与虚影同阶段：都是半透明世界内容，需在不透明几何与深度就绪后叠加才会被墙正确遮挡
            com.v2t.puellamagi.client.barrier.护盾巢体渲染器.渲染(event);
            // 屏障接触涟漪：自绘环形（非粒子）。排在蜂巢之后，故涟漪叠加在盾面之上，
            // 与"冲击从接触点向外扩散"的语义一致；两者共用加法混合，观感统一。
            com.v2t.puellamagi.client.barrier.屏障波纹渲染器.渲染(event);

            // 结界窗口：把结界维度的景象画在那些"已开启"的传送面片上，
            // 于是异世界的地与天大片渗进本地风景——这就是侵蚀的观感。
            //
            // 排在本阶段<b>最后</b>，且必须在不透明几何之后：窗口渲染要用模板+清深度，
            // 若排在其它半透明内容之前，那些内容会被窗口清掉的深度影响而错乱。
            // 放在最后则模板已在自己的 finally 里复原，对后续帧无残留。
            传送面渲染器.渲染(event.getModelViewMatrix(), event.getCamera(), event.getPartialTick());
        }
    }

    /**
     * 墓志铭回放·本体相机<b>视线显示角度</b>补插值（定稿，第一/第三人称统一）。
     *
     * <p><b>职责（单一）</b>：只负责"相机看向哪个角度"。回放本体被帧驱动，朝向(xRot/yRot)每 tick(20Hz)
     * 才更新一次，相机视线角度不像位置那样自带渲染帧插值 → 不补则镜头每秒只转 20 下=掉帧感。
     * 这里用 Forge 官方事件 {@link ViewportEvent.ComputeCameraAngles}（相机算完角度后的专用钩子，
     * 必定触发、不拦 MC 内部方法），把角度改成 {@code rotLerp(partialTick, 旧朝向, 当前朝向)}。</p>
     *
     * <p><b>与 EpitaphReplayCameraMixin 的分工（互补、不重叠）</b>：
     * 第三人称相机要做两件事——①绕到玩家身后哪个<b>位置</b> ②看向哪个<b>角度</b>。
     * 本事件只能改②(相机算完角度后的钩子)；①在更早的 {@code Camera.setup} 内，
     * 由 {@code EpitaphReplayCameraMixin} 的 @Redirect 平滑。两者同源(同一对 yRotO→getYRot)，互补不冲突。</p>
     *
     * <p><b>不碰本体 xRot/yRot 字段本身</b> → 准星/坐标判定仍读精确当前值、零副作用。
     * 仅"本体纯帧实验 + 本体被帧控制"时介入；其他情况(正常游戏/分身)完全不动。</p>
     */
    @SubscribeEvent
    public static void onComputeCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        LocalPlayer 本体 = Minecraft.getInstance().player;
        if (本体 == null) return;
        if (!客户端复刻管理器.本体是否纯帧回放中(本体.getUUID())) return;

        float pt = (float) event.getPartialTick();
        // rotLerp 处理角度环绕；旧值/当前值由 aiStep TAIL 的 驱动本体精确 成对设好。
        // 第一人称视线靠此平滑(已验证)；第三人称相机绕身位置另由 EpitaphReplayCameraMixin 修(本事件够不到位置)。
        event.setYaw(Mth.rotLerp(pt, 本体.yRotO, 本体.getYRot()));
        event.setPitch(Mth.rotLerp(pt, 本体.xRotO, 本体.getXRot()));
    }
}
