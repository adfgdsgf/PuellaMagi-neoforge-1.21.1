// 文件路径: src/main/java/com/v2t/puellamagi/api/settings/玩家设置项.java

package com.v2t.puellamagi.api.settings;

import com.v2t.puellamagi.api.barrier.投射物拦截策略;
import com.v2t.puellamagi.foundation.data.资源工具;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 玩家个人设置项的统一定义（单一事实来源）
 *
 * <h2>职责</h2>
 * 用枚举把"有哪些设置项、各自的 key、候选值、默认值、翻译键、对谁可见"集中声明在一处。
 * 载体（{@code 玩家设置能力}）、网络同步、UI 渲染都遍历本枚举，新增一项只改这里，
 * 全链路自动支持——这是"行为差异由数据驱动、禁止硬编码"的落地。
 *
 * <h2>取值模型：一切都是"从候选值里选一个"</h2>
 * 开关是候选值为 关/开 的两项选择，下拉是候选值为多项的选择——<b>同一个模型</b>。
 * 载体只存"选中了哪个选项 key"，{@code 获取布尔} 只是布尔项上的一层派生视图。
 * 这样不会出现"布尔一套通道、多选另一套通道"，而两套之间的差异
 * （谁支持同步、谁支持默认值回落）迟早会长成不一致的行为。
 *
 * <p>判据很简单：{@link #是否布尔()} 只影响<b>用哪个控件画</b>，
 * 不影响存储、同步、默认值回落中的任何一环。</p>
 *
 * <h2>可见性：一条规则，不给任何能力开特例</h2>
 * {@link #获取前提ID()} 声明"要拥有哪个能力/技能才看得到这一项"，{@code null} = 人人可见。
 * 判定时对照玩家契约类型能用到的<b>固有能力 + 派生技能</b>集合（见 {@code 玩家设置管理器.是否可见}）。
 *
 * <p>此前这里是一个 {@code 需要灾厄权限} 布尔——那是把"某个具体能力"写进了通用模型，
 * 于是每来一个有专属配置的能力就得再加一个布尔、UI 再加一个分支。改成前提 ID 后，
 * 灾厄项填能力 ID、护盾项填技能 ID，两者走的是同一条判定，UI 一行分支都不需要。</p>
 *
 * <p>注意：可见性只管"能不能在面板里看到并调整"。跨系统<b>读取</b>不受此限制——
 * 读到的是该玩家的真实取值（未设置则为默认值），调用方无需先判权限。</p>
 */
public enum 玩家设置项 {

    // ==================== 从队伍系统迁入的个人开关（人人可见）====================

    /** 自己攻击队友是否造成伤害（true=有伤害） */
    友伤("friendlyFire", false, null),

    /** 是否被时停中的队友唤醒（true=会被唤醒） */
    时停觉醒("timestopAwakening", true, null),

    /** 锁定系统是否跳过队友（true=跳过） */
    锁定跳过队友("lockOnSkipTeammate", true, null),

    /** 是否允许队友搜身自己（true=允许） */
    允许队友搜身("allowTeammateSearch", false, null),

    /** 是否显示队友头像 HUD（true=显示） */
    显示队友头像("showTeammateAvatar", true, null),

    // ==================== 通用视觉反馈（人人可见）====================

    变身运镜("cinematicTransformation", true, null),
    变身背景("transformationBackdrop", true, null),
    跳过变身动画("skipTransformation", false, null),
    准星发光("crosshairGlow", true, null),

    // ==================== 灾厄能力专属（须拥有灾厄能力）====================

    /** 是否显示灾厄标记 HUD（被自己标记的目标头顶的强度环/易损徽章） */
    灾厄标记HUD("calamityMarkHud", true, 资源工具.本mod("calamity")),

    /** 灾厄标记是否允许挂在队友身上（默认关，避免误标队友） */
    灾厄标记可挂队友("calamityMarkTeammate", false, 资源工具.本mod("calamity")),

    // ==================== 力场护盾专属（须拥有力场护盾技能）====================

    /**
     * 投射物撞上护盾后怎么处理（反弹 / 销毁 / 静止悬停）。
     *
     * <p>放进<b>个人设置</b>而不是服务器配置：这三种表现在强度上等价
     * （伤害一律被护盾吃掉），差别只在观感与副作用（反弹可能伤到队友）。
     * 这类"不影响平衡、只影响我自己怎么用"的取舍属于玩家偏好，
     * 不该由开服者替所有人一次性决定。</p>
     *
     * <p>候选值直接由 {@link 投射物拦截策略} 导出，本处不抄一份。</p>
     */
    护盾投射物拦截("shieldProjectileIntercept",
            投射物拦截策略.获取所有key(),
            投射物拦截策略.销毁.获取key(),
            资源工具.本mod("force_shield"));

    // ==================== 字段 ====================

    /** 网络/NBT/UI 通用的稳定键名（英文，跨版本不变） */
    private final String key;

    /** 候选值（选项 key 列表，顺序即 UI 顺序） */
    private final List<String> 候选值;

    /** 默认选中的选项 key */
    private final String 默认选项;

    /** 要拥有哪个能力/技能才在面板可见；null = 人人可见 */
    @Nullable
    private final ResourceLocation 前提ID;

    /**
     * 布尔项构造：候选值固定为 关/开。
     */
    玩家设置项(String key, boolean 默认值, @Nullable ResourceLocation 前提ID) {
        this(key, 布尔选项.候选, 布尔选项.由布尔(默认值), 前提ID);
    }

    /**
     * 多选项构造。
     */
    玩家设置项(String key, List<String> 候选值, String 默认选项, @Nullable ResourceLocation 前提ID) {
        this.key = key;
        this.候选值 = List.copyOf(候选值);
        this.默认选项 = 默认选项;
        this.前提ID = 前提ID;
    }

    // ==================== 访问 ====================

    public String 获取key() {
        return key;
    }

    /** 候选值（只读）。 */
    public List<String> 获取候选值() {
        return 候选值;
    }

    /** 默认选中的选项 key。 */
    public String 获取默认选项() {
        return 默认选项;
    }

    /** 默认值的布尔视图（仅布尔项有意义）。 */
    public boolean 获取默认布尔() {
        return 布尔选项.转布尔(默认选项);
    }

    /**
     * 要拥有哪个能力/技能才可见；{@code null} = 人人可见。
     */
    @Nullable
    public ResourceLocation 获取前提ID() {
        return 前提ID;
    }

    /**
     * 是否为布尔项（候选值恰好是 关/开）。
     *
     * <p><b>只影响用哪个控件画</b>：布尔用开关、多选用下拉。存储与同步不分两套。</p>
     */
    public boolean 是否布尔() {
        return 候选值.equals(布尔选项.候选);
    }

    /**
     * 校验某个选项 key 是否属于本项的候选值。
     */
    public boolean 是否合法选项(String 选项) {
        return 选项 != null && 候选值.contains(选项);
    }

    /**
     * 设置项名称的翻译键。
     */
    public String 获取翻译键() {
        return "gui.puellamagi.settings." + key;
    }

    /**
     * 某个选项的显示文本翻译键。
     *
     * <p>按<b>选项 key</b> 而非"设置项 + 选项"编址：{@code 开/关} 这类通用选项
     * 全项目共用一条翻译，不必给每个开关各写一遍"开""关"。</p>
     */
    public static String 获取选项翻译键(String 选项) {
        return "gui.puellamagi.settings.option." + 选项;
    }

    /**
     * 按 key 查枚举；找不到返回 null
     */
    public static 玩家设置项 按key查找(String key) {
        for (玩家设置项 项 : values()) {
            if (项.key.equals(key)) return 项;
        }
        return null;
    }
}
