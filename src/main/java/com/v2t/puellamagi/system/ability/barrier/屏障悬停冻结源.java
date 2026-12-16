// 文件路径: src/main/java/com/v2t/puellamagi/system/ability/barrier/屏障悬停冻结源.java

package com.v2t.puellamagi.system.ability.barrier;

import com.v2t.puellamagi.api.pickup.I冻结投射物源;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;

/**
 * 「被屏障顶在壳面上的投射物，顶住它的人可以取下」判定源。
 *
 * <h2>资格判据：顶住它的是谁的力场</h2>
 * 不是"谁能碰到就归谁"，而是<b>造成这个局面的人</b>才能取。理由不是权限，
 * 而是这件事在物理上说得通：那支箭之所以停在半空，完全是这面盾在顶着它；
 * 换个人过去，他手上并没有能让箭静止的东西可拿。
 *
 * <p>反过来若允许任何人取走，就出现了"A 用盾把一片箭雨顶住、B 站在旁边
 * 白捡一背包箭"这种代打局面，且 A 一旦收盾，B 手里的判定会突然失效——
 * 语义与实现都不自洽。</p>
 *
 * <h2>为什么销账必须实现</h2>
 * 悬停是<b>有记账的</b>状态（{@link 悬停登记表} 里有一条记录）。箭被取走后实体消失，
 * 记录若不销，守护下一 tick 会拿着一个查不到实体的 UUID 空跑一遍。虽然那里的
 * 空引用检查兜得住，但"谁记的账谁销"比"等别人扫掉"更不容易在将来出错。
 */
public final class 屏障悬停冻结源 implements I冻结投射物源 {

    /** 全局单例：判定完全委托给登记表，本类无状态。 */
    public static final 屏障悬停冻结源 INSTANCE = new 屏障悬停冻结源();

    private 屏障悬停冻结源() {
    }

    @Override
    public String 获取名称() {
        return "屏障悬停";
    }

    @Override
    public boolean 可被取走(Projectile 投射物, Player 玩家) {
        // 「是否冻住」与「是否有资格」在悬停这里是同一个问题：
        // 记录本身就带着持有者，故一次查询同时回答两者。
        return 悬停登记表.是否由此人托住(投射物, 玩家);
    }

    @Override
    public void 取走后(Projectile 投射物, Player 玩家) {
        // 只销账、不释放：实体已经被移除，给幽灵设速度与重力毫无意义
        悬停登记表.注销(投射物);
    }
}
