// 文件路径: src/main/java/com/v2t/puellamagi/api/I技能.java

package com.v2t.puellamagi.api;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * 可释放技能的接口
 *
 * 设计：行为驱动 + 枚举模板
 * - 按键类型枚举作为"快捷模板"，提供行为方法的默认实现
 * - 管理器只调用行为声明方法，不使用switch(类型)
 * - 技能可覆写任何行为方法来定制行为
 *
 * 架构层次：
 *   I技能（本接口） → 抽象基类技能 → 具体技能实现
 *
 * @see com.v2t.puellamagi.foundation.skill.抽象基类技能
 */
public interface I技能 {

    // ==================== 类型枚举（快捷模板） ====================

    /**
     * 技能按键类型
     * 作为快捷模板使用，行为方法的默认实现基于此枚举
     * 技能可以覆写行为方法来脱离模板约束
     */
    enum 按键类型 {
        瞬发,        // 按下即释放
        引导,        // 按住持续释放，松开停止
        蓄力,        // 按住蓄力，松开释放
        切换,        // 按一次开启，再按一次关闭
        蓄力切换,    // 蓄力完成后进入切换状态（如时停）
        召唤,        // 召唤持续存在的实体/效果
        连击,        // 短时间内多次按下触发连击
        充能,        // 有多层充能，每次使用消耗一层
        被动,        // 满足条件自动触发
        组合,        // 需要按特定按键组合释放
        瞄准         // 需要先瞄准再释放
    }

    /**
     * 施法资源消耗时机
     */
    enum 消耗时机 {
        无,          // 不消耗资源
        释放时,      // 释放/开启时一次性消耗
        持续_每秒,   // 开启/引导期间每秒消耗
        持续_每tick,  // 开启/引导期间每tick消耗（高消耗）
        蓄力完成时,  // 蓄力完成释放时消耗
        按蓄力比例,  // 根据蓄力时间比例消耗
        每段连击     // 连击每段消耗
    }

    /**
     * 召唤类技能的消耗模式
     */
    enum 召唤消耗模式 {
        一次性,      // 召唤时消耗一次
        持续消耗     // 存在期间持续消耗
    }

    // ==================== 基础信息 ====================

    /** 获取技能唯一标识 */
    ResourceLocation 获取ID();

    /** 获取技能显示名称（已本地化） */
    Component 获取名称();

    /** 获取技能描述（已本地化） */
    default Component 获取描述() {
        return Component.empty();
    }

    default Component 获取描述(Component slot) { return 获取描述(); }

    /** 开启后槽位可用作编辑操作，此时主动关闭交给面板。 */
    default boolean 槽位可关闭() { return true; }

    /** 获取技能图标资源路径 */
    ResourceLocation 获取图标();

    /** 获取技能按键类型（快捷模板） */
    按键类型 获取按键类型();

    /**
     * 获取<b>标称</b>冷却时间（tick）。20tick = 1秒。
     *
     * <p>这是技能<b>类型</b>的固有属性，用于技能说明这类"介绍它一般要等多久"的场合。
     * 真正写进冷却表的值请用 {@link #求本次冷却(Player)}——对 CD 会随局势变化的技能，
     * 两者并不相等。</p>
     */
    int 获取冷却时间();

    /**
     * 求<b>这一次</b>该吃多久的冷却（tick）。
     *
     * <h3>为什么冷却时长必须能"按次"决定</h3>
     * {@link #获取冷却时间()} 表达的是类型属性，它隐含假设"同一个技能每次 CD 都一样"。
     * 但这个假设对一整类技能并不成立——凡是<b>结束方式本身就有优劣</b>的技能都需要
     * 按结束时的状态定价：护盾满盾收手 vs 被打爆、引导类技能提前中断 vs 完整放完、
     * 将来的资源型技能按实际投入量结算。
     *
     * <p>若强行用常量表达，只有两个都错的选择：取短值 → 最重的那次惩罚被覆盖掉，
     * 玩家可以靠"赶在崩盘前自己收手"用小代价免掉大代价；取长值 → 每一次都吃满额，
     * 最轻的情形也被重罚。<b>动态 CD 因此不是某个技能的特殊需求，而是"冷却"这个
     * 概念本来就该有的自由度</b>，故落在通用接口上，而不是让个别技能绕开冷却系统
     * 自己去写冷却表（那会让冷却出现第二个写入者，两边迟早互相覆盖）。
     *
     * <p>默认取标称值，故绝大多数"CD 是个常量"的技能什么都不用做。</p>
     *
     * @param player 使用者（动态 CD 通常要读他此刻的状态）
     * @return 本次冷却 tick；≤0 表示本次不进冷却
     */
    default int 求本次冷却(Player player) {
        return 获取冷却时间();
    }

    // ==================== 行为声明方法 ====================
    // 管理器通过这些方法了解技能的行为，不再用switch(类型)
    // 默认实现基于按键类型枚举，技能可覆写来定制行为

    /**
     * 这个技能的按键<b>是否属于剧本</b>（预知录制期间是否该被录进剧本）
     *
     * <h3>判据：这个动作作用于谁</h3>
     * <ul>
     *   <li><b>作用于世界</b>（斩击、时停、灾厄标记、任何攻击/位移/召唤）→ true。
     *       这是角色在世界里做的事，本来就该被录、回放时该重现。</li>
     *   <li><b>作用于回放机制本身</b>（预知、时删）→ false。
     *       它们是"操作这段回放"的动作，把它录进剧本等于
     *       <b>自我指涉</b>——就像把"按暂停"录进录像、播到那一秒再替你按一次暂停。</li>
     * </ul>
     *
     * <h3>为什么不能用 {@link #回放重演时跳过执行()} 代替</h3>
     * <p>那个钩子在<b>服务端</b>生效，而服务端分不清一次技能请求是"回放注入的"
     * 还是"真人此刻按的"——两者都是同一玩家在回放期发来的同一个包。若让时删声明它，
     * 真人在回放期按时删也会被一并跳过 → 时删功能直接废掉。
     * 故本声明的消费方在<b>客户端</b>（唯一持有"是否正在重放事件"标记的一侧）：
     * 不入剧本的键<b>压根不录</b>，从源头消除二次触发，而真人现按照常放行。</p>
     *
     * <p>默认 true：他 mod 的按键与本 mod 绝大多数技能都照旧录制+重演，
     * 这是有意保留的通用路径（我们看不懂他 mod 的语义，重按物理键是唯一能拿到其结果的办法）。</p>
     */
    default boolean 是否入剧本() {
        return true;
    }

    /**
     * 回放重演时是否跳过执行（预知复刻期间）
     *
     * <p><b>背景</b>：预知复刻对使用者本人是"纯输入回放"——录制期间按的键会被重新注入、再触发一次技能。
     * 对于"切换/改持久世界状态"的技能（如灾厄标记：同键打/取消），录制时已真实改过世界状态且状态保留至今，
     * 回放重演那次按键会把状态<b>再翻转一次</b>（打→取消），导致错乱。</p>
     *
     * <p><b>声明 true 的技能</b>：回放重演到它时，{@code 技能管理器} 统一跳过执行（不重复改世界）——
     * 状态本就保留正确，无需重放。这是行为声明、非特判：任何"切换/持久世界状态"技能自挂此标即免疫。
     * 默认 false（瞬发攻击等无持久副作用的技能照常重演，动画/音效才正常）。</p>
     */
    default boolean 回放重演时跳过执行() {
        return false;
    }

    /**
     * 是否响应按键按下事件
     * 返回false的技能在按下时不做任何处理
     * 默认：被动类不响应
     */
    default boolean 响应按键按下() {
        return 获取按键类型() != 按键类型.被动;
    }

    /**
     * 是否需要按键状态追踪
     * 返回true的技能在按下后进入持续追踪，每tick更新
     * 默认：蓄力、引导、蓄力切换需要追踪
     */
    default boolean 需要按键追踪() {
        return switch (获取按键类型()) {
            case 蓄力, 引导, 蓄力切换 -> true;
            default -> false;
        };
    }

    /**
     * 是否支持开关状态
     * 返回true的技能有"开启/关闭"概念
     * 默认：切换、蓄力切换支持
     */
    default boolean 支持开关状态() {
        return switch (获取按键类型()) {
            case 切换, 蓄力切换 -> true;
            default -> false;
        };
    }

    /**
     * 是否支持蓄力
     * 返回true的技能在按键追踪期间执行蓄力逻辑
     * 默认：蓄力、蓄力切换支持
     */
    default boolean 支持蓄力() {
        return switch (获取按键类型()) {
            case 蓄力, 蓄力切换 -> true;
            default -> false;
        };
    }

    /**
     * 是否支持充能
     * 返回true的技能在按下时检查并消耗充能层数
     * 默认：充能类支持
     */
    default boolean 支持充能() {
        return 获取按键类型() == 按键类型.充能;
    }

    /**
     * 是否需要tick驱动
     * 返回true的技能在开启/激活期间每tick调用开启tick()
     * 默认：切换、蓄力切换需要
     */
    default boolean 需要开启tick() {
        return 支持开关状态();
    }

    /**
     * 是否支持修饰键操作
     * 返回true的技能在修饰键+技能键按下时调用修饰键按下时()
     * 只有实现了独立操作的技能声明支持。
     */
    default boolean 支持修饰键() { return false; }

    default Component 面板启动名称() { return Component.translatable("gui.puellamagi.skill.enable"); }

    /** 单次点击可完成的开关。多阶段技能可自行关闭此入口。 */
    default boolean 支持面板开关() { return 支持开关状态() && !需要按键追踪(); }

    /** 与普通开关独立，例如瞬发攻击可以在面板调档，但不能从面板射击。 */
    default boolean 支持面板修饰() { return 支持修饰键() && !需要按键追踪(); }

    // ==================== 条件判断 ====================

    /**
     * 判断技能是否可以使用
     * 检查前置条件（变身状态、冷却、资源等）
     */
    boolean 可以使用(Player player);

    /** 上一次释放动作还未完成时，忽略重复起手。由实际动作提供状态，独立于冷却。 */
    default boolean 正在施放(ServerPlayer 玩家) { return false; }

    default Component 获取不可用提示(Player player) {
        return Component.translatable("message.puellamagi.skill_fail_cannot_use");
    }

    /** 实际结算允许按玩家的当前投入求值。固定费用技能沿用原声明。 */
    default float 起手消耗(Player 玩家) {
        return 获取消耗时机() == 消耗时机.无 ? 0 : 获取激活消耗(玩家);
    }

    /** 需要在松手后完成一轮的施法。每次输入独立持有进程，强制中断不触发松手效果。 */
    interface 施放过程 {
        /** 返回是否仍需追踪。 */
        boolean 推进(boolean 松开);
        void 结束();
    }
    @Nullable default 施放过程 创建施放过程(ServerPlayer 玩家) {return null;}

    /** 同一次释放的消耗、额外资源预留与效果共享一个快照。 */
    record 瞬发方案(float 消耗, @Nullable java.util.function.BooleanSupplier 附加支付, Runnable 生效) {}

    default 瞬发方案 准备瞬发(ServerPlayer 玩家) {
        return new 瞬发方案(起手消耗(玩家), null, () -> 执行(玩家, 玩家.level()));
    }

    default float 获取激活消耗(Player player) { return 获取激活消耗(); }
    default float 获取持续消耗(Player player) { return 获取持续消耗(); }

    /** 可调整的投入量，0 表示无需显示档位。 */
    default int 获取投入档位(Player player) { return 0; }
    default int 获取投入上限() { return 0; }

    /** 直接指定目标投入，不触发技能释放或开关。 */
    default void 设置投入档位(ServerPlayer player, int target) {}

    /** 没有正式图标时的槽位标识。 */
    default String 获取简记() {
        String 键 = 获取ID().toLanguageKey("skill") + ".short";
        String 简记 = net.minecraft.locale.Language.getInstance().getOrDefault(键, "");
        if (!简记.isBlank()) return 简记;
        String 名称 = 获取名称().getString().strip();
        return 名称.isEmpty() ? "?" : 名称.substring(0, 名称.offsetByCodePoints(0, 1));
    }

    // ==================== 通用执行方法 ====================

    /**
     * 执行技能效果
     * 仅在服务端调用
     */
    void 执行(Player player, Level level);

    // ==================== 按键生命周期 ====================

    /**
     * 按键按下时调用
     */
    default void 按下时(Player player, Level level) {}

    /**
     * 按键松开时调用
     * @param 已按住时间 按住的tick数
     */
    default void 松开时(Player player, Level level, int 已按住时间) {}

    /**
     * 按住期间每tick调用
     * @param 已按住时间 已经按住的tick数
     */
    default void 按住tick(Player player, Level level, int 已按住时间) {}

    /**
     * 修饰键+技能键按下时调用
     */
    default void 修饰键按下时(Player player, Level level) {}

    // ==================== 开关状态 ====================

    /**
     * 是否处于开启状态
     * 仅 支持开关状态()=true 的技能使用
     */
    default boolean 是否开启(Player player) {
        return false;
    }

    /** 与瞬发共用资源事务，持续技能将起手费用作为首期预付。 */
    default 瞬发方案 准备开启(ServerPlayer 玩家) {
        return new 瞬发方案(起手消耗(玩家), null, () -> {
            开启时(玩家, 玩家.level());
            执行(玩家, 玩家.level());
        });
    }

    /** 开启时调用 */
    default void 开启时(Player player, Level level) {}

    /** 仅声明不会关闭技能的例外原因；未列出的原因默认允许关闭。 */
    default java.util.Set<技能关闭原因> 获取关闭豁免原因() { return java.util.Set.of(); }

    default boolean 允许关闭(技能关闭原因 原因) {
        return !获取关闭豁免原因().contains(java.util.Objects.requireNonNull(原因, "关闭原因"));
    }

    /** 所有新的关闭请求通过此入口，强制效果也有明确原因。 */
    default boolean 请求关闭(Player player, Level level, 技能关闭原因 原因) {
        if (!允许关闭(原因)) return false;
        关闭时(player, level);
        return true;
    }

    /** 关闭时调用 */
    default void 关闭时(Player player, Level level) {}

    /** 开启期间每tick调用 */
    default void 开启tick(Player player, Level level) {}

    // ==================== 蓄力相关 ====================

    /**
     * 获取最大蓄力时间（tick）
     */
    default int 获取最大蓄力时间() {
        return 40;
    }

    /**
     * 获取实际蓄力时间（考虑玩家状态，如创造模式）
     * @param player 玩家
     * @return 实际蓄力时间，0表示瞬发
     */
    default int 获取实际蓄力时间(Player player) {
        return 获取最大蓄力时间();
    }

    /**
     * 获取最小蓄力时间（tick）
     * 未达到此时间松开则取消技能
     */
    default int 获取最小蓄力时间() {
        return 0;
    }

    /**
     * 根据蓄力时间计算效果倍率
     */
    default float 计算蓄力倍率(int 蓄力时间) {
        int 最大时间 = 获取最大蓄力时间();
        if (最大时间 <= 0) return 1.0f;
        return 1.0f + (float) Math.min(蓄力时间, 最大时间) / 最大时间;
    }

    /**
     * 蓄力满后是否自动释放
     */
    default boolean 蓄满自动释放() {
        return true;
    }

    /** 蓄力被取消时调用 */
    default void 蓄力取消时(Player player, Level level) {}

    // ==================== 蓄力切换专用 ====================

    /**
     * 蓄力完成后自动激活时调用
     * 进入保护期之前调用
     */
    default void 蓄力完成激活时(Player player, Level level) {}

    /** 是否处于保护期 */
    default boolean 是否保护期中(Player player) {
        return false;
    }

    /** 进入保护期 */
    default void 进入保护期(Player player) {}

    /** 退出保护期 */
    default void 退出保护期(Player player) {}

    /**
     * 获取蓄力语音列表
     * 返回null或空列表表示无语音
     */
    @Nullable
    default ResourceLocation[] 获取蓄力语音列表() {
        return null;
    }

    /**
     * 获取语音保护冷却（毫秒）
     */
    default long 获取语音保护冷却() {
        return 500;
    }

    // ==================== 引导相关 ====================

    /**
     * 获取最大引导时间（tick）
     * -1 表示无限制
     */
    default int 获取最大引导时间() {
        return -1;
    }

    /** 引导被打断时调用 */
    default void 引导打断时(Player player, Level level) {}

    // ==================== 施法资源消耗 ====================

    /**
     * 获取施法资源消耗时机
     */
    default 消耗时机 获取消耗时机() {
        return 消耗时机.释放时;
    }

    /**
     * 获取激活时施法资源消耗量
     */
    default float 获取激活消耗() {
        return 0f;
    }

    /**
     * 获取持续施法资源消耗量
     */
    default float 获取持续消耗() {
        return 0f;
    }

    /**
     * 根据蓄力时间计算施法资源消耗
     */
    default float 计算蓄力消耗(int 蓄力时间) {
        int 最大时间 = 获取最大蓄力时间();
        if (最大时间 <= 0) return 获取激活消耗();
        float 比例 = Math.max(0.0f, Math.min(1.0f, (float) 蓄力时间 / 最大时间));
        return 获取激活消耗() * 比例;
    }

    /**
     * 声明本次施法使用的资源；无声明且费用大于0时支付失败，不默认为免费。
     */
    default java.util.Optional<ResourceLocation> 获取施法资源(Player player) {
        return java.util.Optional.empty();
    }

    /** 多阶段技能可声明只在其中部分阶段持续支付。 */
    default boolean 需要持续支付(Player player) { return 是否开启(player); }

    // ==================== 充能相关 ====================

    /** 获取最大充能层数 */
    default int 获取最大充能层数() {
        return 3;
    }

    /** 获取当前充能层数 */
    default int 获取当前充能层数(Player player) {
        return 0;
    }

    /** 获取充能恢复时间（tick） */
    default int 获取充能恢复时间() {
        return 100;
    }

    /**
     * 消耗一层充能。返回false必须不改变充能，不得在此执行技能效果或扣除施法资源。
     * @return 是否成功消耗
     */
    default boolean 消耗充能(Player player) {
        return false;
    }

    // ==================== 被动相关 ====================

    /** 被动技能触发条件检查 */
    default boolean 检查被动触发条件(Player player) {
        return false;
    }

    /** 被动技能触发时调用 */
    default void 被动触发时(Player player, Level level) {}

    /** 被动技能每tick调用 */
    default void 被动tick(Player player, Level level) {}

    // ==================== 召唤相关 ====================

    /** 获取召唤消耗模式 */
    default 召唤消耗模式 获取召唤消耗模式() {
        return 召唤消耗模式.一次性;
    }

    /** 获取最大召唤数量 */
    default int 获取最大召唤数量() {
        return 1;
    }

    /** 获取召唤物持续时间（tick），-1表示永久 */
    default int 获取召唤持续时间() {
        return -1;
    }

    // ==================== 连击相关 ====================

    /** 是否按连击窗口和段数调度；管理器不识别具体技能。 */
    default boolean 支持连击() { return 获取按键类型() == 按键类型.连击; }

    /** 获取连击段数 */
    default int 获取连击段数() {
        return 3;
    }

    /** 获取连击窗口时间（tick） */
    default int 获取连击窗口时间() {
        return 20;
    }

    /**
     * 执行连击某一段
     * @param 当前段数 从1开始
     */
    default void 执行连击(Player player, Level level, int 当前段数) {}

    // ==================== 组合相关 ====================

    /** 获取按键组合序列 */
    default String[] 获取按键组合() {
        return new String[0];
    }

    /** 获取组合输入窗口时间（tick） */
    default int 获取组合窗口时间() {
        return 40;
    }

    /**
     * 检查按键组合是否匹配
     * @param 输入序列 玩家的输入序列
     */
    default boolean 检查组合匹配(String[] 输入序列) {
        String[] 目标组合 = 获取按键组合();
        if (输入序列.length < 目标组合.length) return false;

        int offset = 输入序列.length - 目标组合.length;
        for (int i = 0; i < 目标组合.length; i++) {
            if (!目标组合[i].equals(输入序列[offset + i])) {
                return false;
            }
        }
        return true;
    }

    // ==================== 瞄准相关 ====================

    /** 是否处于瞄准模式 */
    default boolean 是否瞄准中(Player player) {
        return false;
    }

    /** 进入瞄准模式 */
    default void 进入瞄准模式(Player player) {}

    /** 退出瞄准模式 */
    default void 退出瞄准模式(Player player) {}

    /** 瞄准模式每tick调用 */
    default void 瞄准tick(Player player, Level level) {}

    /**
     * 确认瞄准位置并释放技能
     * @param 目标位置 瞄准的位置，可为null表示取消
     */
    default void 确认瞄准(Player player, Level level, @Nullable Vec3 目标位置) {}

    /** 获取最大瞄准距离（方块数） */
    default double 获取最大瞄准距离() {
        return 32.0;
    }

    /** 是否需要瞄准实体（而非位置） */
    default boolean 是否瞄准实体() {
        return false;
    }
}
