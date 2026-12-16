package com.v2t.puellamagi.system.replay.frame;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.player.Player;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * 帧装备同步器 —— 把「某一帧里这个玩家穿/拿着什么」披挂到任意玩家形态载体上
 *
 * <h3>为什么需要它（一次方向性错误的纠正）</h3>
 * <p>回放/虚影里的假玩家，装备曾是<b>每帧从活着的真实身 copy</b> 的。那是错的：
 * 真实身在时删发生后已被回滚到节点状态，它手上是「节点当时」那一件；
 * 而「命运里后来换成了斧头」这件事<b>只存在于命运帧的 NBT 里</b>，从真实身永远读不到。</p>
 *
 * <p>症状：录制时空手起步、中途换斧头 → 虚影全程空手。表面看像「手上东西没渲染出来」，
 * 实则是<b>数据来源选错了</b>——从一条已被抹掉的时间线上取当下值。</p>
 *
 * <h3>为什么不逐个槽位手写</h3>
 * <p>玩家形态实体的 {@code getItemBySlot} 本身就是读 {@code Inventory} + {@code selected}
 * （主手=选中格、副手=offhand 表、盔甲=armor 表）。故只要把帧里这两项<b>定向写回背包</b>，
 * 主手/副手/全部盔甲槽就<b>自动</b>全部正确，不需要枚举任何槽位。</p>
 *
 * <p>这也意味着：将来原版或任何 mod 增减了装备槽，只要它仍落在背包结构里，本类<b>不需要改</b>。
 * 反之若按槽位逐个 copy，每加一种槽位就得回来补一行——那正是禁硬编码原则要避免的形态。</p>
 *
 * <h3>为什么只写背包、不写别的</h3>
 * <p>帧 NBT 里还有血量/经验/capability 等，但那些是<b>本体</b>该同步的东西
 * （见 {@code 实体帧数据.同步玩家可见状态}）。虚影/分身只是渲染载体，写多了没有意义，
 * 还会引入不必要的副作用。职责就到装备为止。</p>
 *
 * <h3>脏检查</h3>
 * <p>{@code Inventory.load} 会清空重填全部槽位、逐个从 NBT 反序列化物品。
 * 每 tick 无条件跑一遍属于白烧——多数 tick 装备根本没变。
 * 故按载体记住「上次实际写进去的那份背包 NBT」，只在内容变化时才真正 load。</p>
 *
 * <p>用弱引用表：载体（虚影/分身）是会被回收的临时实体，键随之自动消失，不需要谁来主动清理。</p>
 */
public final class 帧装备同步器 {

    /** NBT 类型常量（MC 协议级固定值） */
    private static final int TAG_LIST = 9;
    private static final int TAG_COMPOUND = 10;

    private static final String 键_背包 = "Inventory";
    private static final String 键_选中槽位 = "SelectedItemSlot";

    /** 快捷栏格数（MC 协议级固定值） */
    private static final int 快捷栏格数 = 9;

    /**
     * 载体 → 上次实际写入的背包 NBT（脏检查基准）。
     *
     * <p>弱引用：载体被移除后条目自动消失。实体不重写 equals，故按对象身份索引，正是所需语义。</p>
     */
    private static final Map<Player, Tag> 已应用背包 = new WeakHashMap<>();

    private 帧装备同步器() {}

    /**
     * 把帧里的装备状态披挂到载体上。
     *
     * @param 帧   要重现的那一帧（其状态 NBT 为空时静默跳过）
     * @param 载体 玩家形态的渲染载体（虚影/分身）
     */
    public static void 同步装备(实体帧数据 帧, Player 载体) {
        CompoundTag 状态 = 帧.获取状态NBT();
        if (状态 == null) {
            return;
        }

        if (状态.contains(键_背包, TAG_LIST)) {
            ListTag 背包 = 状态.getList(键_背包, TAG_COMPOUND);

            // 脏检查：内容没变就不重填（理由见类注释）
            if (!背包.equals(已应用背包.get(载体))) {
                载体.getInventory().load(背包);
                已应用背包.put(载体, 背包.copy());
            }
        }

        // 选中槽位决定「主手是哪一格」，必须与背包一起给，否则手上拿的是另一格的东西
        if (状态.contains(键_选中槽位)) {
            int 槽位 = 状态.getInt(键_选中槽位);
            if (槽位 >= 0 && 槽位 < 快捷栏格数) {
                载体.getInventory().selected = 槽位;
            }
        }
    }
}
