// 文件路径: src/main/java/com/v2t/puellamagi/system/pickup/冻结投射物拾取.java

package com.v2t.puellamagi.system.pickup;

import com.v2t.puellamagi.mixin.access.AbstractArrowAccessor;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;

/**
 * 把「被某种能力冻住的投射物」取进背包 —— 全模组唯一的一处实现。
 *
 * <h2>为什么"怎么取"必须与"凭什么能取"分开</h2>
 * 时停与屏障悬停对"凭什么能取"的回答完全不同（一个看时停范围与时停者身份，
 * 一个看是谁的力场顶着它），但对"怎么取"的要求<b>一模一样</b>：
 * 校验距离、看 pickup 模式、处理创造模式、往背包里放、播拾取动作、移除实体。
 *
 * <p>若不分开，这段与能力无关的入包逻辑会被复制进每个能力的分支里各自维护——
 * 将来"箭矢入包"的规则一改（例如支持袋类容器），就得记得同时改好几处。
 * 现在判定由 {@link 冻结投射物注册表} 汇总，执行只有本类一处。</p>
 *
 * <h2>为什么只处理箭类</h2>
 * "取走"要求它<b>能变回一个物品</b>。箭矢自带 {@code pickupItem}（原版就支持捡回），
 * 而火球、末影珍珠、药水瓶等没有"取回原物"的语义——凭空给玩家一颗火球
 * 既不合理也无处取得那个 ItemStack。故这里按<b>能力</b>（是否具备可拾取物品）
 * 而非按能力名单来判断：将来若有别的自带 pickupItem 的投射物，自动就支持了。
 */
public final class 冻结投射物拾取 {

    private 冻结投射物拾取() {
        throw new UnsupportedOperationException("工具类不可实例化");
    }

    /**
     * 拾取距离的下限（方块）。
     *
     * <p>玩家的实体触及距离属性在近战为 3 左右，但停在盾面上的投射物可能
     * 恰好在触及边缘，取 max(属性, 3) 保证"看得见就点得到"。
     * 这个下限与 {@code 客户端交互事件} 的射线检测口径一致——两端必须同源，
     * 否则会出现客户端点得到、服务端判超距而无响应。</p>
     */
    public static final double 最小拾取距离 = 3.0;

    /**
     * 服务端校验距离的额外宽容（方块）。
     *
     * <p>客户端发包与服务端处理之间隔着网络延迟，这期间玩家可能又走了一点。
     * 不留宽容会让"点的时候明明在范围内"的拾取无声失败。</p>
     */
    private static final double 距离宽容 = 1.0;

    /**
     * 尝试取走一发被冻结的投射物。
     *
     * <p><b>顺序要紧</b>：先判定资格与距离，再入包，最后销账 + 移除实体。
     * 若先移除实体，背包满了就会把这发投射物凭空吃掉。</p>
     *
     * @param player 发起拾取的玩家（服务端）
     * @param 实体   目标实体（可能不是投射物，本方法负责甄别）
     * @return 是否真的取走了
     */
    public static boolean 尝试取走(ServerPlayer player, Entity 实体) {
        if (player == null || !(实体 instanceof Projectile 投射物) || 投射物.isRemoved()) {
            return false;
        }

        if (!在可及范围内(player, 投射物)) {
            return false;
        }

        // 凭什么能取：交给各能力自己回答（见 冻结投射物注册表）
        if (!冻结投射物注册表.可被取下(投射物, player)) {
            return false;
        }

        if (!(投射物 instanceof AbstractArrow 箭)) {
            return false; // 没有"取回原物"的语义（见类注释）
        }

        return 取走箭矢(player, 箭);
    }

    // ==================== 内部 ====================

    private static boolean 在可及范围内(ServerPlayer player, Projectile 投射物) {
        double 可及 = Math.max(
                player.entityInteractionRange(),
                最小拾取距离);
        return player.distanceTo(投射物) <= 可及 + 距离宽容;
    }

    /**
     * 按原版的 pickup 语义把箭收进背包。
     *
     * <p>三种模式各自的处理与原版 {@code AbstractArrow.playerTouch} 保持一致：
     * 允许拾取的正常入包；仅创造模式可拾取的只有创造玩家能取（且不入包，
     * 因为创造模式本来就能无限取用，塞进背包只会占格子）；禁止拾取的取不走。</p>
     */
    private static boolean 取走箭矢(ServerPlayer player, AbstractArrow 箭) {
        switch (箭.pickup) {
            case ALLOWED -> {
                ItemStack 物品 = ((AbstractArrowAccessor) 箭).puellamagi$getPickupItem();
                if (物品.isEmpty() || !player.getInventory().add(物品)) {
                    return false; // 背包满：留着它，别凭空吃掉
                }
                player.take(箭, 1);
                完成取走(player, 箭);
                return true;
            }
            case CREATIVE_ONLY -> {
                if (!player.isCreative()) {
                    return false;
                }
                player.take(箭, 1);
                完成取走(player, 箭);
                return true;
            }
            default -> {
                return false; // DISALLOWED：这发本来就捡不起来
            }
        }
    }

    /**
     * 销账 + 移除实体。
     *
     * <p>销账必须在 {@code discard()} <b>之前</b>：各源的销账实现可能要读实体
     * （如按 UUID 查表），移除后 {@code isRemoved()} 为真，某些查询会失败。</p>
     */
    private static void 完成取走(ServerPlayer player, AbstractArrow 箭) {
        冻结投射物注册表.通知已取走(箭, player);
        箭.discard();
    }
}
