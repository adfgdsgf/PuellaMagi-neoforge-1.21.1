// 文件路径: src/main/java/com/v2t/puellamagi/kekkai/api/collapse/存活状态条件.java

package com.v2t.puellamagi.kekkai.api.collapse;

import com.v2t.puellamagi.kekkai.api.I收束条件;
import com.v2t.puellamagi.kekkai.api.收束上下文;
import com.v2t.puellamagi.kekkai.api.收束条件类型;
import com.v2t.puellamagi.foundation.data.资源工具;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * 「展开者死了就收」。
 *
 * <h2>无参数，故只需一个实例</h2>
 * 单例而不是每次 new：它会被每个战斗结界持有，而它没有任何状态。
 * 造出成千上万个等价对象只是给 GC 添活。
 *
 * <h2>拥有者离线算不算「不存活」——不算，但那是另一条条件</h2>
 * 死亡与离线在玩法上是两件事：死亡是打输了，离线是"人不见了"。
 * 要不要"断线即收"由调用方决定：需要就再把 {@link 离线状态条件}
 * 放进判据，不需要就不放。生存用的驻留结界多半只带本条件，
 * 主人下线时里面的人不会被踢出来。
 *
 * <h2>无主结界（命令生成）永不满足这一条</h2>
 * 没有拥有者就没有"他的存活状态"可谈。返回 false 而不是 true：
 * 后者会让 {@code /kekkai expand} 开出来的结界在下一 tick 就自己收掉，
 * 而调试时最需要的恰恰是"它就待在那儿别动"。
 *
 * <h2>为什么判 isDeadOrDying 而不是挂死亡事件</h2>
 * 挂事件要维护"哪个玩家对应哪些结界"的反向索引，而那份索引与
 * {@code 结界实例.拥有者} 是同一份信息的第二个副本。轮询的代价是每 tick
 * 一次字段读取——结界数量是个位数，这不值得为它引入一份可能失同步的索引。
 *
 * <p>原版在玩家点"重生"之前会把死亡的 {@code ServerPlayer} 留在世界里，
 * 故这个状态至少存在数十 tick，轮询不会错过。</p>
 */
public final class 存活状态条件 implements I收束条件 {

    public static final ResourceLocation 类型ID = 资源工具.本mod("owner_alive");

    /** 唯一实例（无状态，理由见类注释）。 */
    public static final 存活状态条件 实例 = new 存活状态条件();

    /** 本类型。参数为空，故读取函数直接返回单例。 */
    public static final 收束条件类型 类型 = new 收束条件类型(类型ID, tag -> 实例);

    private 存活状态条件() {
    }

    @Override
    public 收束条件类型 获取类型() {
        return 类型;
    }

    @Override
    public boolean 是否满足(收束上下文 上下文) {
        ServerPlayer 主人 = 上下文.求拥有者玩家();
        if (主人 == null) {
            // 无主，或拥有者当前离线：死亡无从谈起。离线不归本条件管
            // （那是 离线状态条件 的事），故同样返回 false。
            return false;
        }
        return 主人.isDeadOrDying();
    }

    @Override
    public void 写入NBT(CompoundTag tag) {
        // 无参数。刻意留空而不是不实现：外层仍会为这一条写下类型 ID，
        // 那就够把它读回来了。
    }

    @Override
    public String 描述() {
        return "展开者死亡";
    }
}
