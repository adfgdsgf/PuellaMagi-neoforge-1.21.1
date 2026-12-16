package com.v2t.puellamagi.client.keybind;

import com.v2t.puellamagi.api.I技能;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * 技能剧本归属 — 「按下这个物理键的动作，该不该进剧本」
 *
 * <p>纯判定，判据完全交给技能自己（{@link I技能#是否入剧本()}）：本类不认技能ID、
 * 不写任何针对具体技能的分支。新技能只要自我声明，本类一行不改。</p>
 *
 * <h3>为什么这个判断必须在客户端</h3>
 * <p>"不进剧本"要落实成两件事——<b>不被录进录像</b>、<b>回放期不被录像锁住</b>。
 * 而"这一次按键是真人按的还是回放注入的"只有客户端知道
 * （服务端看到的两者是同一玩家发来的同一个包）。故判定与执行都在客户端，
 * 由 {@code 输入闸门} 在录制/回放分叉<b>之前</b>调用。</p>
 *
 * <h3>与 {@link 技能按键授权} 的区别（两个不同的问题）</h3>
 * <ul>
 *   <li>本类：这个动作<b>属不属于剧本</b>。不属于 → 不录、不拦，与按 ESC 同待遇。</li>
 *   <li>授权：属于剧本的动作里，能力层是否<b>额外放行</b>。</li>
 * </ul>
 */
@OnlyIn(Dist.CLIENT)
public final class 技能剧本归属 {

    private 技能剧本归属() {}

    /**
     * 这个物理键上是否绑着一个「不入剧本」的技能
     *
     * @param key      GLFW 按键码
     * @param scanCode GLFW 扫描码
     * @return true = 该键的动作不属于剧本（应当不录、不拦）；无绑定时为 false
     */
    public static boolean 是否绑定不入剧本技能(int key, int scanCode) {
        return 技能键解析器.解析(key, scanCode)
                .map(技能 -> !技能.是否入剧本())
                .orElse(false);
    }
}
