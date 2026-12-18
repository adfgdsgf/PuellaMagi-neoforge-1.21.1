package com.v2t.puellamagi.client.input;

import com.v2t.puellamagi.client.heartseed.workspace.魔力开发空间;
import com.v2t.puellamagi.client.keybind.技能按键授权;
import com.v2t.puellamagi.client.keybind.技能剧本归属;
import com.v2t.puellamagi.system.replay.client.客户端复刻管理器;
import com.v2t.puellamagi.system.replay.input.输入归属;
import com.v2t.puellamagi.system.replay.input.输入归属判定器;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * 输入闸门 — 一次物理输入"是否放行"的<b>唯一决策处</b>（录制期与回放期共用同一条流程）
 *
 * <h3>为什么录制与回放必须共用一处判定</h3>
 * <p>物理本质只有一句：<b>戏外输入不在"戏"这套机制的管辖范围内</b>。
 * 不在管辖范围，就同时意味着两件事——<b>不该被录进剧本</b>、<b>也不该被剧本锁住</b>。
 * 二者是同一个前提推出的两个结论，而非两条独立规则。</p>
 *
 * <p>故本类把归属判定放在<b>录制/回放分叉之前</b>：戏外输入在分叉前就已离场，
 * 后面的录制、回放两条路都不会再见到它。若把判定分别写进两条分支，
 * 同一概念便有了两处实现 → 日后必然"改一处漏一处"（此前 F2/F3/F11 白名单同时兼管
 * "不录"与"不拦"、删掉后录制侧留洞，正是该病灶的实例）。</p>
 *
 * <h3>职责边界</h3>
 * <p>本类是<b>编排</b>：调 {@link 输入归属判定器}（纯判定，不知录制回放）与
 * {@link 技能按键授权}（纯授权，不知输入来源），据其返回值决定放行与录制。
 * 判定与授权都不在本类实现，本类也不为任何单一按键写特判。</p>
 *
 * <p>键鼠按键由本类决定是否放行。指向位移由指向输入在原版计算灵敏度后分发。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class 输入闸门 {

    private 输入闸门() {}

    /**
     * 键盘按键是否放行（同时完成"该录则录"）
     *
     * <p>流程（顺序即语义）：
     * <ol>
     *   <li>系统自己重放的事件 → 放行（否则回放注入的按键会被自己拦掉）。</li>
     *   <li><b>戏外 → 放行且不录</b>。玩家操作客户端软件，与角色无关，
     *       不进剧本、也不受剧本约束。录制期反复开关菜单不会污染录像；
     *       回放期 ESC/聊天/玩家列表随时可用。</li>
     *   <li><b>不入剧本的技能键 → 同戏外待遇</b>（见下）。</li>
     *   <li>录制中 → 录入队列并放行（此刻必为戏内，因前两步已把非剧本输入放走）。</li>
     *   <li>回放中 → 戏内动作归剧本，除非能力层授权（绑了当下可用的技能）。</li>
     * </ol></p>
     *
     * @param key      GLFW 按键码
     * @param scanCode GLFW 扫描码
     * @param action   GLFW 动作（按下/松开/重复）
     * @param modifiers GLFW 修饰键位掩码
     * @return true=放行交由 MC 正常处理；false=调用方应 cancel
     */
    public static boolean 键盘是否放行(int key, int scanCode, int action, int modifiers) {
        if (客户端复刻管理器.是否正在重放事件()) {
            return true;
        }

        if (魔力开发空间.键盘(key,action)) return false;

        // 戏外输入在录制/回放分叉之前离场：不录、也不拦
        if (输入归属判定器.判定键盘(key, scanCode) == 输入归属.戏外) {
            return true;
        }

        // 不入剧本的技能键（预知/时删）与戏外同待遇，且同样必须在分叉之前离场。
        //
        // 【为什么不能只在回放侧放行】它们是"操作这段回放本身"的键，若被录进剧本，
        // 回放播到那一帧会替玩家再按一次 → 自我指涉（按时删=剧本里写着"此处按时删"，
        // 于是自动进时删；按时停则二次触发）。判据交给技能自己声明，见 技能剧本归属。
        //
        // 【为什么判定必须在客户端】"这一下是真人按的还是回放注入的"只有客户端知道
        // （服务端看到的两者是同一玩家的同一个包）→ 在服务端跳过会连真人现按一起废掉。
        if (技能剧本归属.是否绑定不入剧本技能(key, scanCode)) {
            return true;
        }

        if (客户端复刻管理器.是否录制中()) {
            客户端复刻管理器.添加键盘事件(key, scanCode, action, modifiers);
            return true;
        }

        // 走到此处即"回放期的戏内输入"。时删玩家已挣脱命运，本地玩家是否输入回放中()
        // 内部已对时删返回 false，故无需在此另判时删（避免同一状态两处判断）。
        if (客户端复刻管理器.本地玩家是否输入回放中()) {
            // 放行权归技能自己（可以使用()），管理器不认"是哪个技能"
            return 技能按键授权.是否有可用技能绑定(key, scanCode);
        }

        return true;
    }

    /**
     * 鼠标按键是否放行（同时完成"该录则录"）
     *
     * <p>与键盘同一条流程；差异仅在归属判定入口与录制内容（鼠标需带事件发生时刻的光标坐标，
     * 容器点击位置才能精确还原）。修饰点击在录制前由已开启的技能处理。</p>
     *
     * @param button    GLFW 鼠标按钮编号（0=左 1=右 2=中）
     * @param action    GLFW 动作（按下/松开）
     * @param modifiers GLFW 修饰键位掩码
     * @return true=放行交由 MC 正常处理；false=调用方应 cancel
     */
    public static boolean 鼠标是否放行(int button, int action, int modifiers) {
        if (客户端复刻管理器.是否正在重放事件()) {
            return true;
        }

        if (输入归属判定器.判定鼠标(button) == 输入归属.戏外) {
            return true;
        }

        if (魔力开发空间.鼠标(button,action)) return false;

        // 已由持续技能接管的点击不能再被录成普通攻击或物品使用。
        if (!客户端复刻管理器.本地玩家是否输入回放中() && 技能交互输入.尝试处理(button, action)) return false;

        if (客户端复刻管理器.是否录制中()) {
            Minecraft mc = Minecraft.getInstance();
            double 光标X = mc.mouseHandler.xpos();
            double 光标Y = mc.mouseHandler.ypos();

            客户端复刻管理器.添加鼠标事件(button, action, modifiers, 光标X, 光标Y);
            return true;
        }

        return !客户端复刻管理器.本地玩家是否输入回放中();
    }
}
