// 文件路径: src/main/java/com/v2t/puellamagi/system/ability/time/timestop/时停冻结源.java

package com.v2t.puellamagi.system.ability.time.timestop;

import com.v2t.puellamagi.api.access.IProjectileAccess;
import com.v2t.puellamagi.api.pickup.I冻结投射物源;
import com.v2t.puellamagi.api.timestop.时停;
import com.v2t.puellamagi.core.config.时停配置;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;

/**
 * 「时停中静止的投射物，时停者可以取下」判定源。
 *
 * <h2>这段判定原本写在拾取包里</h2>
 * 迁到这里不是为了分文件，而是因为它与"怎么把箭放进背包"是<b>两件事</b>：
 * 前者随能力而变（时停有时停的判据、悬停有悬停的判据），后者对所有能力
 * 完全一样。混在一处的结果是每加一种冻结能力，就要在拾取包里加一个分支，
 * 而入包逻辑被复制进每个分支各自维护。
 *
 * <h2>判据：在范围内、且已经停下</h2>
 * <ul>
 *   <li><b>时停者本人</b>：时间对别人是停的，只有他能动手；</li>
 *   <li><b>在时停范围内</b>：范围外的箭照常飞，抓它等于凭空取物；</li>
 *   <li><b>已经静止</b>：时停中新生成的箭会带着惯性飞完一段（速度倍率 &gt; 阈值），
 *       那段期间它是在<b>运动</b>的，不该能被捡。非时停生成的箭一进范围就是静的，
 *       故只对"时停内生成"的做这一条限制。</li>
 * </ul>
 */
public final class 时停冻结源 implements I冻结投射物源 {

    /** 全局单例：判定全部由世界状态导出，本类无状态。 */
    public static final 时停冻结源 INSTANCE = new 时停冻结源();

    private 时停冻结源() {
    }

    @Override
    public String 获取名称() {
        return "时停";
    }

    @Override
    public boolean 可被取走(Projectile 投射物, Player 玩家) {
        if (!(玩家.level() instanceof 时停 时停)) {
            return false;
        }

        // 只有时停者动得了手
        if (!时停.puellamagi$isTimeStopper(玩家)) {
            return false;
        }

        // 范围外的照常飞，不算被冻住
        if (!时停.puellamagi$inTimeStopRange(投射物)) {
            return false;
        }

        // 时停内生成的箭有一段惯性飞行期，那期间它在运动，不该能被捡
        if (投射物 instanceof IProjectileAccess access
                && access.puellamagi$isTimeStopCreated()
                && access.puellamagi$getSpeedMultiplier() > 时停配置.获取静止阈值()) {
            return false;
        }

        return true;
    }

    // 不实现 取走后：时停不为单个投射物记账，判定完全由世界状态导出，
    // 实体消失后判定自然不再成立，没有账可销。
}
