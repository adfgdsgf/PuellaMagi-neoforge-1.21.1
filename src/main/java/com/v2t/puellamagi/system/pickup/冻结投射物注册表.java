// 文件路径: src/main/java/com/v2t/puellamagi/system/pickup/冻结投射物注册表.java

package com.v2t.puellamagi.system.pickup;

import com.v2t.puellamagi.api.pickup.I冻结投射物源;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;

import java.util.ArrayList;
import java.util.List;

/**
 * 冻结投射物源的注册表 —— "谁把这发投射物冻住了"的唯一查询入口。
 *
 * <h2>为什么需要它</h2>
 * "右键取下一发被冻住的投射物"这件事，判定分两半：
 * <ul>
 *   <li><b>通用的一半</b>：射线命中了什么、够不够得到、这类投射物能不能变回物品、
 *       放进背包、移除实体。这些与"因何冻住"完全无关。</li>
 *   <li><b>专属的一半</b>：它此刻究竟是不是被冻住的、以及<b>这个人</b>有没有资格取。
 *       时停看的是速度乘子与时停者身份，屏障悬停看的是登记表与持有者身份。</li>
 * </ul>
 *
 * <p>把专属的一半收进 {@link I冻结投射物源}，通用的一半只认这个注册表，于是
 * 拾取流程<b>一处都不认识</b>时停或护盾。将来任何新能力想让投射物可取下，
 * 只需注册一个源——不必改拾取包、不必改客户端交互、不必加 {@code if}。</p>
 *
 * <h2>为什么是"任一成立"而非"全部成立"</h2>
 * 冻结理由之间是<b>并列</b>关系：一发箭可能同时处在时停范围内又被盾顶着，
 * 只要有<b>任何</b>一个源承认"我冻的，且你有资格"，就该允许取下。
 * 要求全部成立会让两种能力叠加时反而谁都取不了。
 *
 * <h2>为什么用列表而不是 Map</h2>
 * 源没有天然的键（"时停"这个名字对判定毫无用处），且数量是个位数、
 * 每次拾取只遍历一遍。用列表最直白，也保证了注册顺序即判定顺序。
 */
public final class 冻结投射物注册表 {

    private 冻结投射物注册表() {
        throw new UnsupportedOperationException("工具类不可实例化");
    }

    /**
     * 已注册的冻结源。
     *
     * <p>在模组初始化时一次性注册完毕、之后只读，故不需要并发容器。
     * 用 {@link ArrayList} 而非不可变列表是为了允许其他 mod 后续追加。</p>
     */
    private static final List<I冻结投射物源> 源表 = new ArrayList<>();

    /**
     * 注册一个冻结源（模组初始化阶段调用）。
     *
     * <p>幂等：同一个实例重复注册只保留一份，避免热重载或重复初始化时
     * 同一判定被跑两遍。</p>
     */
    public static void 注册(I冻结投射物源 源) {
        if (源 != null && !源表.contains(源)) {
            源表.add(源);
        }
    }

    /**
     * 这发投射物此刻是否被<b>某个</b>源冻住，且该源允许这名玩家取下。
     *
     * @return {@code true} = 至少有一个源承认（见类注释"任一成立"）
     */
    public static boolean 可被取下(Projectile 投射物, Player 玩家) {
        if (投射物 == null || 玩家 == null) {
            return false;
        }
        for (I冻结投射物源 源 : 源表) {
            if (源.可被取走(投射物, 玩家)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 通知所有源"这发投射物已经被取走了"。
     *
     * <p>广播给全部而不是只通知刚才判定通过的那个：同一发可能被多个源各自登记
     * （时停 + 悬停），只销一处会留下悬空记录。各源的销账都应当是幂等的，
     * 收到与自己无关的通知直接忽略即可。</p>
     */
    public static void 通知已取走(Projectile 投射物, Player 玩家) {
        if (投射物 == null) {
            return;
        }
        for (I冻结投射物源 源 : 源表) {
            源.取走后(投射物, 玩家);
        }
    }

    /** 是否有任何源已注册（客户端快速退出判据）。 */
    public static boolean 是否有源() {
        return !源表.isEmpty();
    }
}
