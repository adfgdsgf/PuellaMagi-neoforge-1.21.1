package com.v2t.puellamagi.mixin.epitaph.client;

import com.v2t.puellamagi.system.replay.client.客户端复刻管理器;
import com.v2t.puellamagi.system.replay.frame.实体帧数据;
import com.v2t.puellamagi.system.replay.frame.姿态语义;
import com.v2t.puellamagi.system.replay.input.玩家输入帧;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 客户端纯输入回放 — 移动+ 视角 + 射线补正
 *
 * 键盘/鼠标事件已经由客户端复刻管理器在tick开始时重放了
 * → KeyMapping状态已正确更新
 * → Screen已收到按键（ESC关箱子等）
 *
 * 这里只负责：
 * 1. 覆盖移动计算值（确保和录制时完全一致）
 * 2. 注入射线结果（确保放方块/交互位置完全一致）
 * 3. 设置冲刺/槽位/视角
 */
@Mixin(KeyboardInput.class)
public class EpitaphReplayKeyboardInputMixin extends Input {

    @Inject(method = "tick", at = @At("TAIL"))
    private void epitaph$replaceWithRecordedInput(boolean sneaking, float sneakSpeed, CallbackInfo ci) {
        // 【本体纯帧实验】本体不走输入回放、改纯帧 lerp 驱动 → 这里把移动输入全清零，
        // 让 LocalPlayer.aiStep 的"输入移动段"算出零移动，只剩"lerp段"平滑移向帧目标（精准不飘）。
        // 动作/朝向由 EpitaphReplayClientLevelMixin 本地玩家分支用帧驱动统一处理。
        if (客户端复刻管理器.是否本体纯帧实验() && 客户端复刻管理器.是否需要接管()) {
            this.forwardImpulse = 0;
            this.leftImpulse = 0;
            this.jumping = false;
            this.up = false;
            this.down = false;
            this.left = false;
            this.right = false;

            // ======== 潜行不能一起清零（治"本体不蹲下"）========
            // 清零的目的是<b>不让输入产生位移</b>。潜行不产生位移，它只是"身体是什么姿态"的载体，
            // 一起清掉就属于误伤——而且是<b>唯一</b>那条对本体真正生效的路径：
            //
            // 本体（LocalPlayer）回答"我是否在潜行"时，读的不是实体同步状态，而是<b>这个输入对象</b>；
            // 分身（RemotePlayer）读的才是实体同步状态。所以上一轮把姿态写进实体同步状态，
            // 分身立刻对了、本体毫无变化——不是没写进去，是<b>写在了本体不会去看的那个地方</b>。
            //
            // 故此处按帧把它填回：本体自己一问就是对的，原版随后自然推导出蹲下姿态，
            // 不必硬设姿态、也不必拦掉原版的姿态推导（那才是和原版抢）。
            // 与"缺口3 物理按键同步器"同一条教训：<b>该同步的东西不能用清空冒充</b>。
            this.shiftKeyDown = epitaph$取本帧潜行();
            return;
        }

        // §19 修正：分身回放期本体<b>照常</b>走输入回放（自己 tick、MC 推进动画），
        // 这样第一人称手臂（读本体动画姿态）流畅不抽。本体位置偏不偏无所谓——身体已被整体隐藏。
        if (!客户端复刻管理器.本地玩家是否输入回放中()) {
            return;
        }


        玩家输入帧 input = 客户端复刻管理器.获取本地玩家输入帧();
        if (input == null) {
            return;
        }

        this.forwardImpulse = input.获取前后输入();
        this.leftImpulse = input.获取左右输入();
        this.jumping = input.是否跳跃();
        this.shiftKeyDown = input.是否潜行();

        this.up = input.获取前后输入() > 0.001f;
        this.down = input.获取前后输入() < -0.001f;
        this.left = input.获取左右输入() > 0.001f;
        this.right = input.获取左右输入() < -0.001f;Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) return;

        player.setSprinting(input.是否冲刺());
        // 合成帧不改变选中槽位（只有朝向数据有效）
        if (!input.是否合成帧()) {
            player.getInventory().selected = input.获取选中槽位();
        }
        player.setYRot(input.获取YRot());
        player.setXRot(input.获取XRot());
    }

    /**
     * 取本帧的潜行状态（纯帧回放期本体专用）
     *
     * <p>数据源仍是唯一那条姿态通道（{@code 姿态语义}）——本方法只负责把它<b>送到本体会去读的地方</b>，
     * 不自行判断潜行与否，故不构成第二处判据。</p>
     *
     * <p>为什么不写在 {@code 姿态语义} 里：那个类要在服务端采集时也用到，
     * 而输入对象是纯客户端类型，塞进去会让专用服务端加载不到。</p>
     *
     * @return 本帧是否潜行；无帧可用时按不潜行处理（与清零时的行为一致，不会突然站起）
     */
    private static boolean epitaph$取本帧潜行() {
        LocalPlayer 本体 = Minecraft.getInstance().player;
        if (本体 == null) {
            return false;
        }

        实体帧数据 当前帧 = 客户端复刻管理器.获取当前帧(本体.getUUID());
        if (当前帧 == null) {
            return false;
        }

        姿态语义 姿态 = 当前帧.获取姿态语义();
        return 姿态 != null && 姿态.是否潜行();
    }
}
