// 文件路径: src/main/java/com/v2t/puellamagi/client/客户端技能开启缓存.java

package com.v2t.puellamagi.client;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 客户端技能开启缓存 —— 服务端权威"开启中技能集合"在客户端的镜像
 *
 * <p><b>存在意义</b>：技能的"是否开启"是服务端权威状态（时停管理器 / 预知状态管理 / 技能自有静态表）。
 * 客户端不得直接调 {@code I技能.是否开启()}——那会读到客户端那份永远空着的副本，
 * 在客机上恒返回 false（主机因同 JVM 恰好能读到服务端表，掩盖了此问题）。
 * 客户端一切"这技能开着吗"的查询都必须走本缓存。</p>
 *
 * <p><b>唯一写入口</b>：{@link com.v2t.puellamagi.core.network.packets.s2c.技能开启状态同步包}。
 * <b>唯一读出口</b>：{@link 蓄力状态管理#槽位技能是否开启}（HUD 与蓄力判断都经由它，不各自读缓存）。</p>
 *
 * <p>纯运行时状态，不持久化；按玩家 UUID 存放，为日后队友 HUD 等需求预留（当前只同步本人）。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class 客户端技能开启缓存 {

    /** 玩家UUID → 该玩家当前开启中的技能ID集合 */
    private static final Map<UUID, Set<ResourceLocation>> 开启表 = new HashMap<>();

    private 客户端技能开启缓存() {}

    /**
     * 整体替换某玩家的开启集合（收到同步包时调用）
     *
     * <p>整体替换而非增量：服务端每次发的都是完整快照，避免增量丢包导致状态残留。</p>
     */
    public static void 更新(UUID 玩家UUID, Set<ResourceLocation> 开启技能集合) {
        if (开启技能集合 == null || 开启技能集合.isEmpty()) {
            开启表.remove(玩家UUID);
            return;
        }
        开启表.put(玩家UUID, new HashSet<>(开启技能集合));
    }

    /**
     * 查询某玩家的某技能是否开启中
     *
     * @param 玩家UUID 目标玩家
     * @param 技能ID   技能标识
     * @return true=开启中；无记录一律 false
     */
    public static boolean 是否开启(UUID 玩家UUID, ResourceLocation 技能ID) {
        if (技能ID == null) return false;
        Set<ResourceLocation> 集合 = 开启表.get(玩家UUID);
        return 集合 != null && 集合.contains(技能ID);
    }

    /**
     * 查询某玩家全部开启中的技能（只读视图，供调试/扩展用）
     */
    public static Set<ResourceLocation> 获取开启集合(UUID 玩家UUID) {
        Set<ResourceLocation> 集合 = 开启表.get(玩家UUID);
        return 集合 == null ? Collections.emptySet() : Collections.unmodifiableSet(集合);
    }

    /**
     * 清除全部（断开连接时调用，防止换服后状态残留）
     */
    public static void 清除全部() {
        开启表.clear();
    }
}
