package com.v2t.puellamagi.system.soulgem.effect;

import com.v2t.puellamagi.PuellaMagi;
import com.v2t.puellamagi.core.config.假死环境保护配置;
import com.v2t.puellamagi.system.soulgem.data.假死环境保护数据;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.player.Player;
import org.slf4j.Logger;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 假死状态下的环境伤害保护管理器。
 *
 * <p>这是灵魂宝石功能的具体齿轮，不属于通用适应核心。</p>
 * <p>本类负责来源判定、状态索引和保护时长计算；状态本身由
 * {@link 假死环境保护数据}保存。</p>
 */
public final class 假死环境保护管理器 {

    private static final Logger LOGGER = PuellaMagi.LOGGER;
    private static final Map<UUID, Map<ResourceKey<DamageType>, 假死环境保护数据>> 玩家数据 = new ConcurrentHashMap<>();

    private 假死环境保护管理器() {}

    /**
     * 记录一次环境伤害遭遇。
     *
     * @return 是否成功记录
     */
    public static boolean 记录环境伤害(Player 玩家, DamageSource 来源) {
        if (玩家 == null || 来源 == null || !假死环境保护配置.是否启用() || !是否环境伤害(来源)) {
            return false;
        }

        ResourceKey<DamageType> 伤害类型 = 来源.typeHolder().unwrapKey().orElse(null);
        if (伤害类型 == null) {
            return false;
        }

        long 当前时间 = 玩家.level().getGameTime();
        Map<ResourceKey<DamageType>, 假死环境保护数据> 玩家保护 = 玩家数据.computeIfAbsent(
                玩家.getUUID(), ignored -> new ConcurrentHashMap<>());
        假死环境保护数据 数据 = 玩家保护.computeIfAbsent(伤害类型, 假死环境保护数据::new);

        int 连续次数 = 数据.记录触发(当前时间, 假死环境保护配置.获取连续判定窗口());
        long 保护时长 = 计算保护时长(连续次数);
        数据.设置保护结束时间(当前时间 + 保护时长);

        LOGGER.debug("玩家 {} 记录假死环境伤害保护: {}（第{}次，保护{}秒）",
                玩家.getName().getString(),
                伤害类型.location(),
                连续次数,
                保护时长 / 20);
        return true;
    }

    /**
     * 查询当前伤害是否受到假死环境保护。
     */
    public static boolean 是否保护(Player 玩家, DamageSource 来源) {
        if (玩家 == null || 来源 == null || !假死环境保护配置.是否启用()) {
            return false;
        }

        ResourceKey<DamageType> 伤害类型 = 来源.typeHolder().unwrapKey().orElse(null);
        if (伤害类型 == null) {
            return false;
        }

        Map<ResourceKey<DamageType>, 假死环境保护数据> 玩家保护 = 玩家数据.get(玩家.getUUID());
        if (玩家保护 == null) {
            return false;
        }

        假死环境保护数据 数据 = 玩家保护.get(伤害类型);
        return 数据 != null && 数据.是否保护中(玩家.level().getGameTime());
    }

    public static void 玩家下线(UUID 玩家UUID) {
        if (玩家UUID != null) {
            玩家数据.remove(玩家UUID);
        }
    }

    public static void 清理全部() {
        玩家数据.clear();
    }

    private static long 计算保护时长(int 连续次数) {
        int 次数 = Math.max(1, 连续次数);
        long 基础时长 = 假死环境保护配置.获取基础保护时长();
        double 倍率 = 假死环境保护配置.获取连续保护倍率();
        long 计算时长 = (long) (基础时长 * Math.pow(倍率, 次数 - 1));
        return Math.min(计算时长, 假死环境保护配置.获取最大保护时长());
    }

    private static boolean 是否环境伤害(DamageSource 来源) {
        return 来源.getEntity() == null && 来源.getDirectEntity() == null;
    }
}
