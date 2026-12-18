// 文件路径: src/main/java/com/v2t/puellamagi/system/resource/资源管理器.java

package com.v2t.puellamagi.system.resource;

import com.v2t.puellamagi.system.contract.契约管理器;
import com.v2t.puellamagi.core.network.packets.s2c.资源同步包;
import com.v2t.puellamagi.foundation.network.网络工具;

import java.util.ArrayList;
import java.util.List;

import com.v2t.puellamagi.api.resource.I资源池;
import com.v2t.puellamagi.api.resource.资源极性;
import com.v2t.puellamagi.api.resource.I资源类型;
import com.v2t.puellamagi.core.registry.模组附件;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import java.util.Optional;

/**
 * 资源管理器 —— 通用资源的唯一业务入口（服务端权威）
 *
 * <h2>与资源池能力的分工</h2>
 * {@link 资源池能力} 只负责"存"（无条件读写 + 持久化），本类负责"怎么变"：
 * 消耗的合法性、恢复的节流、预留的建立与释放、消费豁免。任何业务代码
 * （技能、能力、护盾）都<b>只调本类</b>，绝不直接碰能力对象——否则那些
 * 精心设计的不变式就形同虚设。
 *
 * <h2>预留（出力档位）的模型：压上限，不预扣</h2>
 * "选择出力 = 暂时扣除对应的魔力值上限"这件事有两种实现方式，本类选择后者：
 * <ul>
 *     <li><b>预扣式</b>（错）：开启时立刻从当前值扣掉全部预算，取消时把没用完的加回来。
 *         这需要额外记账"预算里还剩多少没花"，且"加回来"这个动作本身就是白嫖的入口。</li>
 *     <li><b>压上限式</b>（本实现）：开启时只把<b>有效上限</b>压低相应额度，当前值超出部分被削掉；
 *         期间的实际消耗照常从当前值扣。取消时只把上限抬回来，<b>不给当前值加一分</b>。</li>
 * </ul>
 *
 * <p>压上限式天然满足用户的三条要求，且无需任何额外记账：</p>
 * <ul>
 *     <li><b>"暂时扣除对应消耗魔力值的最大上限"</b> → 就是压低有效上限本身。</li>
 *     <li><b>"取消技能后恢复上限"</b> → 释放预留，上限回升。</li>
 *     <li><b>"没用到的魔力值会直接返还"</b> → 没用到的部分<b>从未被扣走</b>，
 *         它一直躺在当前值里。所谓"返还"在本模型里是自动成立的，
 *         因为我们压根没有预先拿走它。</li>
 * </ul>
 *
 * <h2>防白嫖：三条不变式</h2>
 * <ol>
 *     <li><b>释放预留只抬上限、不加当前值</b>（由 {@link 资源数据#设置预留额度} 保证）。
 *         否则"低魔时开高出力 → 立刻降档"就能凭空回蓝。</li>
 *     <li><b>提高预留时当前值超出部分被削掉</b>（同上）。这让"先开高出力占住上限"
 *         无法作为储蓄手段。</li>
 *     <li><b>恢复不刷新消耗时刻</b>（由 {@link 资源数据} 的字段语义保证）。
 *         否则恢复会不断推迟自己的下一次恢复，形成自锁。</li>
 * </ol>
 *
 * <h3>一个残留的可乘之机，及其处理</h3>
 * <p>玩家可以"开高出力（上限被压低、当前值被削）→ 降档（上限回升）→ 等待自然恢复"。
 * 这并不是白嫖：被削掉的资源<b>真的损失了</b>，恢复走的是正常速率与延迟。
 * 反复升降档只会让他不断损失资源，是净亏行为，故无需额外防护。</p>
 */
public final class 资源管理器 {

    private 资源管理器() {}
    private static final int 自然恢复同步间隔 = 5;

    private static boolean 是否足够(资源数据 数据, 资源极性 极性, float 数量) {
        if (!Float.isFinite(数量) || 数量 < 0) return false;
        if (数量 == 0) return true;
        if (数据 == null || 极性 == null) return false;
        return 极性.是逆向()
                ? (double) 数据.获取当前值() + 数量 <= 数据.获取有效上限()
                : 数据.获取当前值() >= 数量;
    }

    private static boolean 支付(资源数据 数据, 资源极性 极性, float 数量, long 时刻) {
        if (!是否足够(数据, 极性, 数量)) return false;
        if (数量 == 0) return true;
        if (极性.是逆向()) 数据.增加(数量);
        else 数据.扣减(数量);
        数据.标记消耗时刻(时刻);
        return true;
    }

    private static float 恢复(资源数据 数据, 资源极性 极性, float 数量) {
        if (数据 == null || 极性 == null || !Float.isFinite(数量) || 数量 <= 0) return 0;
        return 极性.是逆向() ? 数据.扣减(数量) : 数据.增加(数量);
    }


    // ==================== 获取 ====================

    /** 取玩家的资源池能力。 */
    public static Optional<I资源池> 获取资源池(Player player) {
        return 获取资源池完整(player).map(pool -> pool);
    }

    public static Optional<资源池能力> 获取资源池完整(Player player) {
        return com.v2t.puellamagi.system.ability.玩家能力.获取资源池(player);
    }

    // ==================== 就绪 ====================

    /**
     * 确保某玩家的某资源已存在且上限已按其类型定义初始化。
     *
     * <p>任何要用某资源的能力都应先调本方法。这是"惰性拥有"的落地点：
     * 玩家只在真正需要时才获得该资源条目，而非一上线就被塞进所有已注册资源
     * （灵魂宝石系玩家不该有魔力值条目）。</p>
     *
     * @param player 玩家
     * @param 资源ID 资源类型ID
     * @return 是否就绪（资源类型未注册时返回 false）
     */
    public static boolean 确保资源就绪(Player player, ResourceLocation 资源ID) {
        Optional<I资源类型> 类型opt = 资源类型注册表.获取(资源ID);
        if (类型opt.isEmpty()) {
            return false;
        }
        I资源类型 类型 = 类型opt.get();

        return 获取资源池完整(player).map(池 -> {
            boolean 新建 = !池.是否有资源(资源ID);
            池.确保存在(资源ID);
            资源数据 数据 = 池.取数据(资源ID);
            if (数据 == null) {
                return false;
            }
            double 倍率 = 契约管理器.获取所属系列(player)
                    .map(系列 -> 系列.容量倍率(player, 资源ID)).orElse(1d);
            float 上限 = (float)(类型.求上限(player) * 倍率);
            if (新建) {
                // 首次建立：按类型的上限与初始比例填充
                数据.重置(上限, 类型.获取初始比例());
            } else {
                // 已存在：只刷新上限（上限可能随等级/装备变化），当前值由数据内部夹紧
                更新数值(player, 资源ID, 数据, 类型.获取极性(), data -> data.设置基础上限(上限));
            }
            return true;
        }).orElse(false);
    }

    // ==================== 查询 ====================

    /**
     * 玩家是否<b>拥有</b>该资源（池中有条目）。
     *
     * <p>与"当前值为 0"是不同的状态：不拥有意味着这名玩家的玩法压根不涉及这种资源
     * （非灵魂宝石系玩家没有污浊度），相关技能应表现为"不可用"而非"资源不足"。
     * 调试信息与 HUD 都要靠它决定"这一条要不要显示"。</p>
     */
    public static boolean 是否拥有资源(Player player, ResourceLocation 资源ID) {
        return 获取资源池(player).map(池 -> 池.是否有资源(资源ID)).orElse(false);
    }

    /** 当前值；无该资源返回 0。 */
    public static float 获取当前值(Player player, ResourceLocation 资源ID) {
        return 获取资源池(player).map(池 -> 池.获取当前值(资源ID)).orElse(0f);
    }

    /** 有效上限（已扣除预留）；无该资源返回 0。 */
    public static float 获取有效上限(Player player, ResourceLocation 资源ID) {
        return 获取资源池(player).map(池 -> 池.获取有效上限(资源ID)).orElse(0f);
    }

    /** 基础上限（未扣预留）；无该资源返回 0。这是"按最大魔力值百分比"类效果的基准。 */
    public static float 获取基础上限(Player player, ResourceLocation 资源ID) {
        return 获取资源池(player).map(池 -> 池.获取基础上限(资源ID)).orElse(0f);
    }

    /** 当前值占有效上限的比例 0~1。 */
    public static float 获取百分比(Player player, ResourceLocation 资源ID) {
        return 获取资源池(player).map(池 -> 池.获取百分比(资源ID)).orElse(0f);
    }

    /**
     * 取某资源的极性；资源类型未注册时按正向处理（最常见的情形）。
     *
     * <p>极性是"消耗往哪个方向走"的唯一判据，故所有涉及方向的操作都必须经过这里，
     * 而不是各自假定"消耗就是减少"。</p>
     */
    private static 资源极性 取极性(ResourceLocation 资源ID) {
        return 资源类型注册表.获取(资源ID)
                .map(I资源类型::获取极性)
                .orElse(资源极性.正向);
    }

    /**
     * 资源是否足够支付某个量。
     *
     * <h3>极性决定"足够"的含义</h3>
     * <ul>
     *     <li><b>正向</b>（魔力值）：手里的存货够不够花 → {@code 当前值 >= 需求量}。</li>
     *     <li><b>逆向</b>（污浊度）：<b>余量</b>够不够继续累积 → {@code 当前值 + 需求量 <= 有效上限}。
     *         逆向资源的"没钱了"是<b>攒到顶</b>而不是见底，判据必须整个反过来。</li>
     * </ul>
     *
     * <p>消费资源按创造模式和当前能力的豁免声明统一判定，
     * 故调用方无需自己判 isCreative。</p>
     */
    public static boolean 是否足够(Player player, ResourceLocation 资源ID, float 需求量) {
        if (player == null || 资源ID == null || !Float.isFinite(需求量) || 需求量 < 0f) return false;
        if (需求量 == 0f) return true;
        if (资源类型注册表.获取(资源ID).isEmpty()) return false;
        if (是否豁免资源消耗(player, 资源ID)) {
            return true;
        }
        return 获取资源池完整(player)
                .map(池 -> 是否足够(池.取数据(资源ID), 取极性(资源ID), 需求量))
                .orElse(false);
    }

    // ==================== 消耗 ====================

    /**
     * 尝试消耗资源（全额或不消耗，不允许部分扣减）。
     *
     * <p><b>为什么是"全额或不"</b>：技能释放是原子的——不存在"魔力只够一半、
     * 于是放出半个技能"。若允许部分扣减，调用方就得自己判断扣够了没有，
     * 一处漏判就变成"免费释放"。故本方法只有成功/失败两种结果。</p>
     *
     * <p><b>极性决定扣减方向</b>：正向资源"消耗"是当前值减少（花掉存货），
     * 逆向资源"消耗"是当前值<b>朝上限增加</b>（欠下更多负债）。
     * 调用方两种情况都只说"我要消耗多少"，方向由本方法按极性处理——
     * 这正是把反向语义收进底座的意义：调用方不必记得污浊度是反的。</p>
     *
     * @param player 玩家（须为服务端玩家；资源是服务端权威）
     * @param 资源ID 资源类型ID
     * @param 量     消耗量（零消耗成功，负数无效）
     * @return 是否成功消耗
     */
    public static boolean 尝试消耗(ServerPlayer player, ResourceLocation 资源ID, float 量) {
        return 提交支付(player,资源ID,量,null);
    }

    /**
     * 联合支付：附加支付只能扣除自身资源，不得改变本资源或执行技能效果。
     * 附加支付返回false时必须自身无副作用；本资源的余额与消耗时间会回滚。
     */
    public static boolean 尝试消耗(ServerPlayer player, ResourceLocation 资源ID, float 量,
                                 java.util.function.BooleanSupplier 附加支付) {
        return 提交支付(player,资源ID,量,java.util.Objects.requireNonNull(附加支付));
    }

    private static boolean 提交支付(ServerPlayer player,ResourceLocation id,float amount,
                                  java.util.function.BooleanSupplier extra) {
        if (player==null || !Float.isFinite(amount) || amount<0) return false;
        if (amount==0) return extra==null || extra.getAsBoolean();
        if (id==null || 资源类型注册表.获取(id).isEmpty()) return false;
        if (是否豁免资源消耗(player,id)) return extra==null || extra.getAsBoolean();
        return 获取资源池完整(player).map(pool -> {
            var data=pool.取数据(id);
            var polarity=取极性(id);
            if (!是否足够(data,polarity,amount)) return false;
            var previous=extra==null ? null : data.写入NBT();
            if (!支付(data,polarity,amount,player.level().getGameTime())) return false;
            if (extra!=null) {
                boolean committed=false;
                try {
                    committed=extra.getAsBoolean();
                    if (!committed) return false;
                } finally {
                    if (!committed) data.从NBT读取(previous);
                }
            }
            资源观测.已支付(player, id, amount);
            结算耗尽(player,id,data,polarity);
            return true;
        }).orElse(false);
    }

    private static boolean 调整资源(ServerPlayer player, ResourceLocation id,
                                    java.util.function.Consumer<资源数据> update) {
        if (player == null || id == null) return false;
        return 获取资源池完整(player).map(pool -> pool.取数据(id)).map(data -> {
            更新数值(player, id, data, 取极性(id), update);
            return true;
        }).orElse(false);
    }

    /** 余额、容量和预留都可能改变可用量。只在跨过耗尽边界时通知一次。 */
    private static void 更新数值(Player player, ResourceLocation id, 资源数据 data, 资源极性 polarity,
                                  java.util.function.Consumer<资源数据> update) {
        boolean exhausted = 已耗尽(data, polarity);
        update.accept(data);
        if (!exhausted && player instanceof ServerPlayer server) 结算耗尽(server, id, data, polarity);
    }

    private static void 结算耗尽(ServerPlayer player,ResourceLocation id,资源数据 data,资源极性 polarity) {
        if (已耗尽(data,polarity))
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new 资源耗尽事件(player,id));
    }

    private static boolean 已耗尽(资源数据 data,资源极性 polarity) {
        return polarity.是逆向() ? data.获取当前值()>=data.获取有效上限() : data.获取当前值()<=0;
    }

    /**
     * 直接补充资源（道具/技能效果）——把资源朝<b>静息端</b>推。
     *
     * <p>极性决定方向：正向资源补充是当前值增加（回蓝），
     * 逆向资源补充是当前值<b>朝 0 回落</b>（净化污浊）。两者语义一致——
     * 都是"让玩家状态变好"，只是数值方向相反。</p>
     *
     * <p>不更新消耗时刻：补充不是消耗，不该推迟自然恢复的启动。</p>
     *
     * @return 实际补充的量（受边界限制，可能小于请求量）
     */
    public static float 补充(ServerPlayer player, ResourceLocation 资源ID, float 量) {
        if (player == null || 资源ID == null || !Float.isFinite(量) || 量 <= 0f) return 0f;
        if (资源类型注册表.获取(资源ID).isEmpty()) return 0f;
        float actual = 获取资源池完整(player)
                .map(池 -> 恢复(池.取数据(资源ID), 取极性(资源ID), 量)).orElse(0f);
        if (actual > 0) 资源观测.已回流(player, 资源ID, actual);
        return actual;
    }

    // ==================== 预留（出力档位）====================

    /**
     * 设置某资源的预留额度（出力档位的落地操作）。
     *
     * <p>语义见类注释"压上限，不预扣"：本操作只改变有效上限，
     * 期间的实际消耗仍从当前值走。提高预留会削掉当前值的超出部分，
     * 降低预留只抬上限、不加当前值。</p>
     *
     * @param player 玩家
     * @param 资源ID 资源类型ID
     * @param 额度   要冻结的绝对量（会被夹到 [0, 基础上限]）
     * @return 是否成功设置
     */
    public static boolean 设置预留(ServerPlayer player, ResourceLocation 资源ID, float 额度) {
        return 调整资源(player, 资源ID, data -> data.设置预留额度(额度));
    }

    /**
     * 按"占基础上限的百分比"设置预留额度。
     *
     * <p>出力档位是按 ±5% 这样的百分比调节的，故提供这个重载让调用方
     * 无需自己乘上限——也避免各调用方对"百分比的基准是基础上限还是有效上限"
     * 各有理解（必须是基础上限，否则每次调档基准都在变，档位会漂移）。</p>
     *
     * @param 百分比 0~1
     */
    public static boolean 设置预留百分比(ServerPlayer player, ResourceLocation 资源ID, float 百分比) {
        float 基础 = 获取基础上限(player, 资源ID);
        float 比 = Math.max(0f, Math.min(1f, 百分比));
        return 设置预留(player, 资源ID, 基础 * 比);
    }

    /** 释放某资源的全部预留（技能关闭时调用）。 */
    public static boolean 清除预留(ServerPlayer player, ResourceLocation 资源ID) {
        return 设置预留(player, 资源ID, 0f);
    }

    // ==================== 极性无关的状态判定 ====================

    /**
     * 资源是否已<b>耗尽</b>（再也支付不出任何量）。
     *
     * <h3>为什么需要这个方法，而不是让调用方自己比较</h3>
     * "耗尽"在两种极性下是<b>相反的数值条件</b>：正向资源耗尽是当前值归零（魔力见底），
     * 逆向资源耗尽是当前值抵达上限（污浊度攒满）。若让调用方自己写比较，
     * 每个调用点都必须记得"这个资源是反的"——而这正是最容易漏的地方，
     * 且漏了不会报错、只会静默地把判据反过来。故收敛成一个方法。
     *
     * <p>对污浊度而言，本方法为 true 即"魔女化边缘"。</p>
     */
    public static boolean 是否耗尽(Player player, ResourceLocation 资源ID) {
        return 获取资源池完整(player).map(pool -> pool.取数据(资源ID))
                .map(value -> 已耗尽(value,取极性(资源ID))).orElse(true);
    }

    /**
     * 资源是否处于<b>最佳状态</b>（与 {@link #是否耗尽} 相对的另一端）。
     *
     * <p>正向：满值（魔力全满）。逆向：归零（完全纯净）。</p>
     */
    public static boolean 是否充盈(Player player, ResourceLocation 资源ID) {
        if (取极性(资源ID) == 资源极性.逆向) {
            return 获取当前值(player, 资源ID) <= 0f;
        }
        return 获取当前值(player, 资源ID) >= 获取有效上限(player, 资源ID);
    }

    /**
     * 强制把当前值设为指定数值（命令 / 调试 / 管理员操作）。
     *
     * <p><b>绕过一切业务判断</b>：不检查是否足够、不记消耗时刻、不管极性方向——
     * 因为它表达的是"我说了它现在就是这个数"，而非一次游戏内的资源变动。
     * 正常玩法路径请一律走 {@link #尝试消耗} 与 {@link #补充}，
     * 否则恢复延迟等机制会因为拿不到消耗时刻而失效。</p>
     *
     * @return 是否成功设置（无该资源条目时失败）
     */
    public static boolean 强制设置(ServerPlayer player, ResourceLocation 资源ID, float 值) {
        return 调整资源(player, 资源ID, data -> data.设置当前值(值));
    }

    // ==================== 每 tick 驱动 ====================

    /**
     * 推进一名玩家全部资源的自然恢复。
     *
     * <p><b>恢复延迟的判定</b>：距上次消耗不足 {@code 获取恢复延迟tick} 则本 tick 不恢复。
     * 延迟配置为 0 时该判定恒成立 → 边消耗边恢复，这正是用户要求的可配置行为。</p>
     *
     * <p>每 tick 按 1/20 秒的量恢复（而非每秒一次性跳一大格）：资源条平滑上涨，
     * HUD 不会一跳一跳。</p>
     *
     * @return 是否有任何资源发生变化，连续恢复的同步由本方法合并
     */
    public static boolean tick(ServerPlayer player) {
        if (player == null) {
            return false;
        }
        Optional<资源池能力> 池opt = 获取资源池完整(player);
        if (池opt.isEmpty()) {
            return false;
        }
        资源池能力 池 = 池opt.get();
        if (池.获取全部资源ID().isEmpty()) {
            return false;
        }

        long 当前时刻 = player.level().getGameTime();
        boolean 有变化 = false;
        boolean 到达上限 = false;

        // 复制一份 ID 集合再遍历：恢复过程不改结构，但防御未来有人在此加入"耗尽即移除"逻辑
        for (ResourceLocation 资源ID :池.获取全部资源ID().toArray(new ResourceLocation[0])) {
            Optional<I资源类型> 类型opt = 资源类型注册表.获取(资源ID);
            if (类型opt.isEmpty()) {
                continue; // 资源类型已被移除（版本变动），跳过而不崩
            }
            I资源类型 类型 = 类型opt.get();
            资源数据 数据 = 池.取数据(资源ID);
            if (数据 == null || (类型.获取极性().是逆向() ? 数据.获取当前值() <= 0f : 数据.是否已满())) {
                continue;
            }

            // 恢复延迟：距上次消耗够久了才开始回
            int 延迟 = Math.max(0, 类型.获取恢复延迟tick(player));
            if (延迟 > 0 && 数据.获取上次消耗时刻() != Long.MIN_VALUE
                    && 当前时刻 - 数据.获取上次消耗时刻() < 延迟) {
                continue;
            }

            float 每秒 = 类型.获取每秒恢复量(player);
            if (每秒 <= 0f) continue;
            double 回流倍率 = 契约管理器.获取所属系列(player).map(系列 -> 系列.回流倍率(player, 资源ID)).orElse(1d);
            float 实际增加 = 恢复(数据, 类型.获取极性(), (float)(每秒 * 回流倍率 / net.minecraft.SharedConstants.TICKS_PER_SECOND));
            if (实际增加 > 0f) {
                资源观测.已回流(player, 资源ID, 实际增加);
                有变化 = true;
                到达上限 |= 类型.获取极性().是逆向() ? 数据.是否为空() : 数据.是否已满();
            }
        }
        // 只合并自然恢复的连续变化，最后一次不足间隔的回满也立即送达。
        if (有变化 && (到达上限 || player.tickCount % 自然恢复同步间隔 == 0)) 同步(player);
        return 有变化;
    }

    // ==================== 同步 ====================

    /**
     * 把玩家的全部资源状态下发给他自己。
     *
     * <p>只发给本人——资源余额是私人信息（见 {@link 资源同步包} 的说明）。
     * 三个量（当前值/基础上限/有效上限）都要发，否则 HUD 无法表达
     * "上限被自己的出力档位冻结了一块"这件事，而那是玩家主动选择的结果、必须看得见。</p>
     *
     * <p>无资源池时发空列表：这不是多余——玩家可能刚从"有资源"变成"无资源"
     * （维度切换/重连），必须显式告知客户端清掉旧条目。</p>
     */
    public static void 同步(ServerPlayer player) {
        if (player == null) {
            return;
        }

        List<资源同步包.条目> 列表 = new ArrayList<>();
        获取资源池(player).ifPresent(池 -> {
            for (ResourceLocation 资源ID : 池.获取全部资源ID()) {
                列表.add(new 资源同步包.条目(
                        资源ID,
                        池.获取当前值(资源ID),
                        池.获取基础上限(资源ID),
                        池.获取有效上限(资源ID)
                ));
            }
        });

        网络工具.发送给玩家(player, new 资源同步包(列表));
    }

    /** 消费方向由资源极性决定。付费前、付费时与界面预览共用同一个豁免判据。 */
    public static boolean 是否豁免资源消耗(Player player, ResourceLocation id) {
        if (player == null || id == null) return false;
        return 资源类型注册表.获取(id).map(type -> 免耗(type,player.isCreative(),
                player.getExistingData(模组附件.能力免耗).orElse(false))).orElse(false);
    }

    static boolean 免耗(I资源类型 type, boolean creative, boolean abilityExempt) {
        return type.是否消费资源() && (creative || abilityExempt);
    }
}
