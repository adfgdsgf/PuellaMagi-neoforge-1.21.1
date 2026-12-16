// 文件路径: src/main/java/com/v2t/puellamagi/system/ability/barrier/拦截计费表.java

package com.v2t.puellamagi.system.ability.barrier;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;

import java.lang.ref.WeakReference;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 拦截计费表 —— 记住"这一发投射物对这面盾的代价已经付过了"。
 *
 * <h2>它解决的问题：一支箭磨爆一面盾</h2>
 * 耐久损耗原本挂在<b>每次接触</b>上，而"接触几次"是几何决定的、可以任意多次：
 * <ul>
 *   <li>悬停被托住 → 玩家走开 → 投射物脱离范围被放行 → 又飘回盾面 → 再收一次费；</li>
 *   <li>反弹出去的投射物撞上墙壁弹回来，再收一次费；</li>
 *   <li>玩家追着一支已经被挡下的箭走，反复进出它所在的位置。</li>
 * </ul>
 * 于是<b>一发</b>攻击能被收<b>几十次</b>费，盾被凭空磨爆，最后打到人身上。
 *
 * <h2>判据：一发攻击 = 一次代价</h2>
 * 耐久表达的是"这面盾还能扛多少<b>攻击</b>"，而一支箭无论被同一面盾拦几次，
 * 都只是<b>同一次攻击</b>——它的动能在第一次接触时就已经被吃掉了，
 * 后续接触是几何巧合，不是新的伤害。故本表以（持有者, 投射物）为键记一笔账：
 * 首次接触照常结算（扣耐久、可能崩解、亮受击光斑），之后的接触<b>照样拦</b>、
 * 照样荡涟漪，但一分钱不再收。
 *
 * <p>这样修的是<b>结构</b>而不是症状：不需要"同一投射物 N tick 内不重复计费"
 * 这类冷却，也不必去逐一堵住"哪些几何路径会导致重复接触"——重复接触本来就
 * 允许发生，它只是不再花钱。</p>
 *
 * <h2>为什么键要带持有者</h2>
 * 两名玩家各自开盾、同一支箭先撞 A 再撞 B，对 A、B 各是一次真实攻击，
 * 各该付一次。只按投射物记账会让第二面盾白白免单。
 *
 * <h2>为什么用弱引用而不是靠 tick 清理</h2>
 * 表里存的是"已付账"这一事实，它的有效期正好等于<b>投射物还活着</b>。
 * 若用 UUID + 定时扫描，就得每隔一段时间遍历所有维度按 UUID 查实体，
 * 既有开销又要引入一个清理周期常量。改持弱引用后，投射物被移除/卸载时
 * 引用自然失效，顺手在写入时清掉即可。
 *
 * <p>清理不及时也无害：残留一条"某个已经消失的投射物已付账"的记录，
 * 既不影响判定（那个投射物再也不会接触任何盾），也只占几十字节。
 * 即正确性不依赖清理时机，清理纯属内存卫生。</p>
 */
public final class 拦截计费表 {

    private 拦截计费表() {
        throw new UnsupportedOperationException("工具类不可实例化");
    }

    /**
     * 一发投射物的账目。
     *
     * @param 引用     指向投射物本体的弱引用（判它是否还活着，见类注释）
     * @param 已付持有者 已经为这一发付过账的屏障持有者集合
     */
    private record 账目(WeakReference<Projectile> 引用, Set<UUID> 已付持有者) {

        /** 这一发是否已经不存在了（可回收）。 */
        boolean 已失效() {
            Projectile 本体 = 引用.get();
            return 本体 == null || 本体.isRemoved();
        }
    }

    /** 投射物UUID → 账目。 */
    private static final Map<UUID, 账目> 账表 = new ConcurrentHashMap<>();

    /**
     * 这面盾是否已经为这一发付过耐久。
     *
     * @return {@code true} = 已付过，本次接触应当免费（照样拦，只是不扣耐久）
     */
    public static boolean 是否已付(LivingEntity 持有者, Projectile 投射物) {
        if (持有者 == null || 投射物 == null) {
            return false;
        }
        账目 账 = 账表.get(投射物.getUUID());
        return 账 != null && 账.已付持有者().contains(持有者.getUUID());
    }

    /**
     * 记一笔"这面盾已为这一发付过账"。
     *
     * <p>顺手回收已失效的账目：这里是唯一会让表变大的入口，在此清理，
     * 表就不会随游玩时间无界增长，也无需额外的 tick 驱动。</p>
     */
    public static void 记账(LivingEntity 持有者, Projectile 投射物) {
        if (持有者 == null || 投射物 == null) {
            return;
        }

        清理失效();

        账表.compute(投射物.getUUID(), (id, 旧) -> {
            账目 账 = (旧 == null || 旧.已失效())
                    ? new 账目(new WeakReference<>(投射物), new HashSet<>())
                    : 旧;
            账.已付持有者().add(持有者.getUUID());
            return 账;
        });
    }

    /** 服务器关闭时清空（账目是运行时状态，不持久化）。 */
    public static void 清理全部() {
        账表.clear();
    }

    // ==================== 内部 ====================

    private static void 清理失效() {
        Iterator<Map.Entry<UUID, 账目>> 迭代 = 账表.entrySet().iterator();
        while (迭代.hasNext()) {
            if (迭代.next().getValue().已失效()) {
                迭代.remove();
            }
        }
    }
}
