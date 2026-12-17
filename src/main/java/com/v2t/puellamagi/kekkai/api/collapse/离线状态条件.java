// 文件路径: src/main/java/com/v2t/puellamagi/kekkai/api/collapse/离线状态条件.java

package com.v2t.puellamagi.kekkai.api.collapse;

import com.v2t.puellamagi.kekkai.api.I收束条件;
import com.v2t.puellamagi.kekkai.api.收束上下文;
import com.v2t.puellamagi.kekkai.api.收束条件类型;
import com.v2t.puellamagi.foundation.data.资源工具;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

import java.util.UUID;

/**
 * 「展开者离线就收」。
 *
 * <h2>与 {@link 存活状态条件} 是两条独立的条件</h2>
 * 死亡与离线在玩法上是两件事：死亡是打输了，离线是"人不见了"。
 * 两者是否触发收束由<b>调用方</b>决定——把哪一条（或两条都）放进判据，
 * 那个结界就按哪条规则收。生存用的驻留结界可以只带死亡、不带本条件，
 * 主人下线时里面的人就不会被踢出来。
 *
 * <h2>为什么需要这一条</h2>
 * 施法者离线后，结界仍在闭合中维持：里面的人出不来，外面也没有人能收它。
 * 若结界还有战斗内容（打里面的人），就出现"被关进去只能挨打、施法者人都不在"
 * 的场面。判据带上这一条，那种状态最多存在一个 tick。
 *
 * <p>代价是"主人一断线，名下结界立即收束"——对战斗用结界这正是想要的，
 * 对想要常驻的结界（口袋空间）则由调用方不选这条来表达。</p>
 *
 * <h2>无主结界（命令生成）永不满足这一条</h2>
 * 没有拥有者就没有"他在不在线"可谈。返回 false 与 {@link 存活状态条件}
 * 的无主语义一致：调试用结界要的就是"待在那儿别动"。
 *
 * <h2>为什么判在线不在线而不是挂登出事件</h2>
 * 理由同 {@link 存活状态条件}：挂事件要维护"哪个玩家对应哪些结界"的
 * 反向索引，而那份索引与 {@code 结界实例.拥有者} 是同一份信息的第二个副本。
 * 轮询的代价是每 tick 一次玩家表查询——结界数量是个位数，不值得引入
 * 一份可能失同步的索引。
 */
public final class 离线状态条件 implements I收束条件 {

    public static final ResourceLocation 类型ID = 资源工具.本mod("owner_offline");

    /** 唯一实例（无状态，理由见类注释）。 */
    public static final 离线状态条件 实例 = new 离线状态条件();

    /** 本类型。参数为空，故读取函数直接返回单例。 */
    public static final 收束条件类型 类型 = new 收束条件类型(类型ID, tag -> 实例);

    private 离线状态条件() {
    }

    @Override
    public 收束条件类型 获取类型() {
        return 类型;
    }

    @Override
    public boolean 是否满足(收束上下文 上下文) {
        UUID 拥有者 = 上下文.结界().获取拥有者();
        if (拥有者 == null) {
            // 无主：无从判断，见类注释。
            return false;
        }
        // 有主但查无在线玩家 = 离线。死亡的玩家仍留在玩家表里（直到重生），
        // 故死亡不落入这一条，归 存活状态条件 管。
        return 上下文.求拥有者玩家() == null;
    }

    @Override
    public void 写入NBT(CompoundTag tag) {
        // 无参数。刻意留空而不是不实现：外层仍会为这一条写下类型 ID。
    }

    @Override
    public String 描述() {
        return "展开者离线";
    }
}
