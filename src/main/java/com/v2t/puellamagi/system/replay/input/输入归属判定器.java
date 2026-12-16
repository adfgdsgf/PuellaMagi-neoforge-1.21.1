package com.v2t.puellamagi.system.replay.input;

import com.v2t.puellamagi.mixin.access.KeyMappingAccessor;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.Set;

/**
 * 输入归属判定器 — 判定一次输入是戏内还是戏外（{@link 输入归属} 的唯一收口）
 *
 * <p>纯判定、无副作用。所有输入闸门（键盘/鼠标 Mixin）只许调本类，
 * 禁止自行维护"排除的键"之类白名单——那正是"发现一个漏一个就往集合里加一个"的补丁循环起点。</p>
 *
 * <h3>两条规则（按序）</h3>
 * <ol>
 *   <li><b>界面优先</b>：当前开着界面时，输入物理上是送给界面、而非送给世界，
 *       故按<b>界面性质</b>统一定归属，界面期间所有输入同归属：
 *       <ul>
 *         <li>容器类界面（背包/箱子/工作台，结构判据 {@link AbstractContainerScreen}）= 戏内。
 *             它承载角色整理物品这一行为，且回放期该界面本身就是戏的一部分，玩家不得干预
 *             （含不得关闭，否则会发出容器操作包污染回放一致性）。</li>
 *         <li>其余界面（聊天/暂停/设置/进度）= 戏外，整个界面期间键鼠全放行。
 *             这条顺带解决"聊天框里打不出 W"——此时 W 是给聊天框的字符，不是移动指令。</li>
 *       </ul></li>
 *   <li><b>按键分类</b>：无界面时按 MC 自己给每个按键标的分类判定（见 {@link #戏内分类}/{@link #戏外分类}）。
 *       分类是 MC/Forge 的原生元数据，别的 mod 注册新按键时也会自带分类 → <b>自动归类，无需回来改代码</b>。</li>
 * </ol>
 *
 * <h3>清单驱动而非硬编码</h3>
 * <p>两个分类集合是<b>数据表</b>：判断逻辑只有一处（分类 ∈ 哪个集合），
 * 对具体按键一视同仁、按分类归类，不为任何单一按键写特判。与 C2S 闸门的"改世界包类型"同范式。</p>
 *
 * <h3>未知分类的默认值 = 戏内（保守）</h3>
 * <p>他 mod 的自定义分类不在两表内时归<b>戏内</b>（锁）。因为两种误判的代价不对称：
 * 误锁 = 某键在几秒回放期内失效（轻微）；误放 = 玩家插手改了世界/状态 → 回放与命运不一致（严重）。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class 输入归属判定器 {

    /**
     * 戏内分类表 —— 参与"角色在世界里行动"的原生分类
     *
     * <p>movement 移动跳跃潜行、gameplay 攻击/使用/拾取方块、inventory 物品栏与快捷栏、
     * creative 创造模式飞行等。这些都是角色行为，回放期由录像决定。</p>
     */
    private static final Set<String> 戏内分类 = Set.of(
            "key.categories.movement",
            "key.categories.gameplay",
            "key.categories.inventory",
            "key.categories.creative"
    );

    /**
     * 戏外分类表 —— 玩家对客户端软件的操作，与角色无关
     *
     * <p>multiplayer 聊天/命令/玩家列表/社交、ui 进度等界面、misc 截图/全屏/切视角/隐藏HUD。</p>
     */
    private static final Set<String> 戏外分类 = Set.of(
            "key.categories.multiplayer",
            "key.categories.ui",
            "key.categories.misc"
    );

    private 输入归属判定器() {}

    /**
     * 判定一次键盘按键的归属
     *
     * @param key      GLFW 按键码
     * @param scanCode GLFW 扫描码（无按键码的键靠它匹配）
     * @return 该输入的归属；调用方据此决定放行或拦截
     */
    public static 输入归属 判定键盘(int key, int scanCode) {
        输入归属 界面归属 = 判定当前界面();
        if (界面归属 != null) {
            return 界面归属;
        }
        return 按分类判定(key, scanCode);
    }

    /**
     * 判定一次鼠标点击的归属
     *
     * <p>无界面时鼠标点击必然是世界交互（攻击/使用/拾取方块）→ 一律戏内。
     * 他 mod 绑到侧键的功能在回放期一并锁住，同"未知默认戏内"的保守取向。</p>
     *
     * @param button GLFW 鼠标按钮编号（0=左 1=右 2=中）
     */
    public static 输入归属 判定鼠标(int button) {
        输入归属 界面归属 = 判定当前界面();
        if (界面归属 != null) {
            return 界面归属;
        }
        return 输入归属.戏内;
    }

    /**
     * 规则1：按当前界面性质定归属
     *
     * @return 有界面时返回该界面对应归属；无界面返回 null（交由规则2按按键分类判定）
     */
    @Nullable
    private static 输入归属 判定当前界面() {
        Screen 界面 = Minecraft.getInstance().screen;
        if (界面 == null) {
            return null;
        }
        // 结构判据：容器界面承载角色物品操作 = 戏内；其余界面纯客户端交互 = 戏外
        return (界面 instanceof AbstractContainerScreen<?>) ? 输入归属.戏内 : 输入归属.戏外;
    }

    /**
     * 规则2：按 MC 原生按键分类定归属
     *
     * <p>同一物理键可能被多个映射绑定（原版键 + mod 键冲突共存）。
     * 只要其中<b>任一</b>是戏内分类就判戏内——按下它就会触发那个角色行为，宁锁不漏。</p>
     *
     * @return 戏内/戏外；无任何映射命中的裸键（ESC、F3组合等纯客户端功能）判戏外
     */
    private static 输入归属 按分类判定(int key, int scanCode) {
        Map<String, KeyMapping> 全部映射 = KeyMappingAccessor.puellamagi$getAll();

        boolean 命中过映射 = false;
        boolean 全部命中都是戏外 = true;

        for (KeyMapping 映射 : 全部映射.values()) {
            if (!映射.matches(key, scanCode)) continue;

            命中过映射 = true;
            String 分类 = 映射.getCategory();

            if (戏内分类.contains(分类)) {
                return 输入归属.戏内;
            }
            if (!戏外分类.contains(分类)) {
                // 未知分类（他 mod 自定义）→ 不敢判戏外，保守留待收尾判戏内
                全部命中都是戏外 = false;
            }
        }

        if (!命中过映射) {
            // 没有任何按键映射绑定它 → 不可能触发角色行为，只能是纯客户端功能键（ESC/F3组合/调试组合）
            return 输入归属.戏外;
        }
        return 全部命中都是戏外 ? 输入归属.戏外 : 输入归属.戏内;
    }
}
