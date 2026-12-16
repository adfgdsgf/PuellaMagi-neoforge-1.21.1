package com.v2t.puellamagi.client.input;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.lwjgl.glfw.GLFW;

/**
 * 物理按键同步器 —— 回答「这个按键此刻在<b>物理上</b>是否真的被按住」
 *
 * <h3>治的是什么病</h3>
 * <p>回放/时删交接时，旧做法是把所有 {@link KeyMapping} 一律 {@code setDown(false)}。
 * 那段代码<b>想</b>做的事是「让游戏认为的按键状态与玩家手上的真实状态一致」，
 * 而「全部清零」只在玩家恰好没按任何键时才等价于这件事——本质是
 * <b>用「清空」冒充「同步」</b>，判据错位。</p>
 *
 * <p>为什么错了之后不会自己好：GLFW 只在按键<b>状态变化</b>时投递事件。玩家一直按着前进键，
 * 清零之后不会再有任何事件来纠正它 → 那个键在游戏里永远停在「未按下」，
 * 直到玩家松手再按一次。症状即「交接后人不走了，得松开重按」。</p>
 *
 * <h3>治法：把猜换成问</h3>
 * <p>GLFW 除推送事件外还支持<b>主动查询</b>物理键当前状态
 * （{@link GLFW#glfwGetKey} / {@link GLFW#glfwGetMouseButton}）。
 * 交接时逐键查询真值再写回，判据从「假设玩家没按」变成「实际按着什么」，
 * 无论交接瞬间玩家手上按着什么都正确。</p>
 *
 * <h3>为什么做成「逐键查询」而非「整表重建」</h3>
 * <p>调用方本就在遍历全部 KeyMapping（原先在循环里逐个清零）。做成逐键返回值，
 * 调用点只需把 {@code false} 换成本方法的返回值即可——<b>控制流一行不动</b>，
 * 改动面最小、也不会与调用方的其它清理动作（如 clickCount 清零）互相干扰。</p>
 *
 * <h3>已知角落（有意降级，非遗漏）</h3>
 * <p>绑定类型为 {@code SCANCODE} 的键无法被 GLFW 反查（扫描码没有查询接口），
 * 这类键返回 false，即退化为旧行为。默认绑定与玩家手动改键几乎都是 KEYSYM/MOUSE，
 * 实际很少触及；且降级只影响该键本身，不影响其余键的正确同步。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class 物理按键同步器 {

    private 物理按键同步器() {}

    /**
     * 查询某个按键绑定的物理键此刻是否真的被按住
     *
     * @param 按键 要查询的按键映射
     * @return 物理上是否按住；无法查询（无窗口 / 未绑定 / SCANCODE）时返回 false（降级为旧行为）
     */
    public static boolean 物理是否按下(KeyMapping 按键) {
        if (按键 == null) {
            return false;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc.getWindow() == null) {
            return false;
        }
        long 窗口句柄 = mc.getWindow().getWindow();

        InputConstants.Key 绑定 = 按键.getKey();
        if (绑定 == null) {
            return false;
        }

        int 键值 = 绑定.getValue();
        if (键值 < 0) {
            // 未绑定（UNKNOWN）
            return false;
        }

        return switch (绑定.getType()) {
            case KEYSYM -> GLFW.glfwGetKey(窗口句柄, 键值) == GLFW.GLFW_PRESS;
            case MOUSE -> GLFW.glfwGetMouseButton(窗口句柄, 键值) == GLFW.GLFW_PRESS;
            // SCANCODE 无查询接口 → 降级为旧行为
            default -> false;
        };
    }
}
