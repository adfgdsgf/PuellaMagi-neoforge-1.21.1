package com.v2t.puellamagi.mixin.epitaph.client;

import com.v2t.puellamagi.system.replay.client.客户端复刻管理器;
import com.v2t.puellamagi.system.replay.frame.实体帧数据;
import com.v2t.puellamagi.system.replay.frame.姿态语义;
import com.v2t.puellamagi.system.replay.input.移动语义还原器;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 墓志铭回放·本体精确帧驱动 — 在 aiStep TAIL 接管本体位置/朝向/动作（尝试I·定稿）
 *
 * <p><b>为什么是 aiStep 的 TAIL，而不是 tick 之前（如 guardEntityTick）</b>：</p>
 * <p>MC 客户端一个 tick 的固定顺序是：①tick前把位置/朝向旧值刷成当前值 → ②aiStep（本地玩家 lerpSteps=0、然后 travel 移动）
 * → ③tick末用"当前值−旧值"算走路动画。三次实测失败都由这个顺序解释：</p>
 * <ul>
 *   <li>cancel 整 tick（尝试H）：③走路动画不跑 → 顿。</li>
 *   <li>tick 前手动设旧值（I初版）：①立刻把旧值覆盖成当前值 → 旧值=当前值 → 镜头不插值 → 掉帧。</li>
 *   <li>喂 lerp（I-lerp）：②对本地控制实体 lerpSteps=0，lerp 目标当帧被清 → 本体纹丝不动。</li>
 * </ul>
 *
 * <p>本 Mixin 注入 {@link LocalPlayer#aiStep()} 的 <b>TAIL</b>：此刻 travel 已被 {@link EpitaphReplayTravelMixin} 挡掉、
 * 输入已清零，本体这一 tick 的位置/朝向还没被改过，{@code getX()} 仍是上一 tick 设的"当前帧"=上一帧。
 * 由 {@link 实体帧数据#驱动本体精确} 在此<b>成对</b>设旧值（=getX，即上一帧）与当前值（=本帧目标），
 * self-contained，不依赖 MC 别处何时维护旧值 → 渲染插值"上一帧→当前帧"=平滑、当帧直达=精确。</p>
 *
 * <p>判定与 {@link EpitaphReplayClientLevelMixin} 本体分支一致：①本体纯帧实验 ②该实体被帧控制。
 * （this 必为 LocalPlayer，即本地玩家本体，无需再判类型。）</p>
 */
@Mixin(LocalPlayer.class)
public abstract class EpitaphReplayLocalPlayerMixin {

    @Inject(method = "aiStep", at = @At("TAIL"))
    private void epitaph$driveBodyExactAtAiStepTail(CallbackInfo ci) {
        LocalPlayer self = (LocalPlayer) (Object) this;

        if (!客户端复刻管理器.本体是否纯帧回放中(self.getUUID())) return;

        实体帧数据 当前帧 = 客户端复刻管理器.获取当前帧(self.getUUID());
        if (当前帧 == null) return;
        // 上一帧：动作边沿检测用（与分身同源，传上一 tick 动作判翻转）
        实体帧数据 上一帧 = 客户端复刻管理器.获取上一帧(self.getUUID());

        // 位置 + 判定朝向(xRot/yRot)：精确成对设(旧值=实体当前值、当前值=本帧目标)。
        // 身体/头朝向不在此硬设(I-h 回退：会破坏第一人称手臂连续性)，交回 MC 原生维护。
        // 上一帧：差分 load 判定用（本帧状态 vs 上一帧状态，仅变化帧 load → 不白屏）。
        当前帧.驱动本体精确(self, 上一帧);
        // 动作：暂回退到边沿触发（与分身同源）。
        //   上次改"精确驱动(每帧 startUsingItem+setUseItemRemaining)"未修好且现象扩大到"拿任何东西晃镜头都抽"，
        //   疑为每帧硬操作引入的回归 / 或根因在渲染层而非 tick 层。回退以二分定位，待测试结果再定方向。
        当前帧.驱动动作边沿(self, 上一帧);

        // ======== 过程量还原（治"贴地平移"与"不蹲下"：同一病灶的两个面）========
        // 帧回放只还原了<b>结果</b>（位置被精确硬设），没还原<b>过程</b>：
        //   · "他在往哪边移动" → 移动分量被清零（travel 整段挡掉、输入清零）
        //   · "他的身体是什么姿态" → 潜行/冲刺/姿态是 SynchedEntityData，NBT 存不下、load 恢复不出
        // 动画mod靠这两者选动画，缺了就播站立 → 贴地滑 + 不蹲下。
        //
        // 时机必须在此(aiStep TAIL)：原版已用完输入，此刻写入不会触发自动疾跑(改FOV)/起跳等副作用，
        // 纯属展示信息。两条通道的判据实现各自只有一处，三载体共用。
        移动语义还原器.还原(self, 当前帧, 上一帧);

        姿态语义 姿态 = 当前帧.获取姿态语义();
        if (姿态 != null) {
            姿态.应用到活体(self);
        }

        // ======== yBob 坐标系折叠（根治·从源头防止累积，非下游补救）========
        // 【真正根因】yBob 是<b>无界累加器</b>（可为 688、-300），回放 yRot 是 <b>±180 循环值</b>。
        //   原版 serverAiStep 公式 yBob += (getYRot()−yBob)×0.5 在 yRot 穿越 ±180（如 178°→−179°）时，
        //   算出 ~−357° 巨差，把 yBob 推到 yRot 的"另一个圈"上；来回穿越越积越偏 → 诊断里的 290/688 垃圾值。
        //   ⇒ 病根是 yBob 与 yRot <b>不在同一角度圈</b>，不是公式漏了某一步。
        //
        // 【最上层修复】每帧把 yBob/yBobO 折回 yRot 所在的圈：base + wrapDegrees(值 − base)。
        //   · 保留"值相对 yRot 的偏移"=摆动量不变；只把绝对值拉回 yRot 附近、消除圈差。
        //   · 折后 yBob 紧贴 yRot → 下一帧 (getYRot−yBob) 恒为小值 → <b>永不再累积（自我维持）</b>。
        //   · yBobO 折回<b>同一 base</b> → 渲染 lerp(yBobO,yBob) 起点终点同圈、相对差不变 → 插值平滑、摆动保留。
        //
        // 【yBobO 配对尝试·已回退】曾改"yBobO 保持折叠前与 yBob 的旧跨度（不独立折）"想修穿圈残余甩，
        //   实测【反向更甩】——旧跨度在穿圈帧本身就是被污染的大数（±300），固化它反而放大错误。
        //   回退到"各自折回当前圈"：这是用户实测认可的稳定基线（甩好了不少、仅极快穿圈有残余）。
        //   穿圈残余甩是回放 20fps 离散数据穿越 ±180 的固有难题，多次尝试(四连败+本次)均未根治，暂留残余。
        //   【与三连败的本质区别】此前是"重跑平滑公式"打架；本方案只做纯几何折叠，不破坏插值。pitch 侧 xBob 不环绕、不动。
        float bobBase = self.getYRot();
        self.yBob = bobBase + Mth.wrapDegrees(self.yBob - bobBase);
        self.yBobO = bobBase + Mth.wrapDegrees(self.yBobO - bobBase);

        // ======== 极快转镜头残余·补追（方案B·只用原版0.5、不引入魔法数字）========
        // 折叠对齐后，用原版同一个 0.5 公式让 yBob 朝当前 yRot 再追一次 → 极快时收敛更短、甩幅减小。
        self.yBob += (bobBase - self.yBob) * 0.5F;
    }
}
