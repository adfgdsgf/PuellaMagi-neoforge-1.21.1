package com.v2t.puellamagi.system.adaptation;

import com.v2t.puellamagi.api.adaptation.适应事实快照;
import com.v2t.puellamagi.api.adaptation.适应事实键;
import com.v2t.puellamagi.system.skill.技能管理器;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** 适应条件事实的服务端采集与只读分发。 */
public final class 适应事实管理器 {
    private static final Map<UUID, Map<ResourceLocation, Object>> 当前事实 = new HashMap<>();
    private static final Map<UUID, 生物群系停留> 生物群系停留表 = new HashMap<>();

    private 适应事实管理器() {}

    public static void 采集玩家状态(ServerPlayer 玩家) {
        Map<ResourceLocation, Object> 值 = 当前事实.computeIfAbsent(玩家.getUUID(), ignored -> new LinkedHashMap<>());
        值.remove(适应事实键.数值_最大生命伤害比例);
        值.put(适应事实键.数值_饥饿值, 玩家.getFoodData().getFoodLevel());
        值.put(适应事实键.集合_开启技能, 技能管理器.获取开启技能(玩家));
        更新生物群系停留(玩家, 值);
    }

    public static void 记录伤害比例(ServerPlayer 玩家, float 伤害量) {
        float 最大生命 = 玩家.getMaxHealth();
        if (!Float.isFinite(伤害量) || 伤害量 < 0.0F || !Float.isFinite(最大生命) || 最大生命 <= 0.0F) return;
        当前事实.computeIfAbsent(玩家.getUUID(), ignored -> new LinkedHashMap<>())
                .put(适应事实键.数值_最大生命伤害比例, 伤害量 / 最大生命);
    }

    public static 适应事实快照 获取快照(ServerPlayer 玩家) {
        Map<ResourceLocation, Object> 值 = 当前事实.get(玩家.getUUID());
        return 值 == null ? 适应事实快照.空() : new 适应事实快照(值);
    }

    public static void 清理玩家(UUID 玩家UUID) {
        当前事实.remove(玩家UUID);
        生物群系停留表.remove(玩家UUID);
    }

    public static void 清理全部() {
        当前事实.clear();
        生物群系停留表.clear();
    }

    private static void 更新生物群系停留(ServerPlayer 玩家, Map<ResourceLocation, Object> 值) {
        ResourceLocation 生物群系 = 玩家.level().getBiome(玩家.blockPosition()).unwrapKey()
                .map(key -> key.location()).orElse(null);
        生物群系停留 旧状态 = 生物群系停留表.get(玩家.getUUID());
        long 当前tick = 玩家.level().getGameTime();
        if (旧状态 == null || !java.util.Objects.equals(旧状态.生物群系(), 生物群系)) {
            旧状态 = new 生物群系停留(生物群系, 当前tick);
            生物群系停留表.put(玩家.getUUID(), 旧状态);
        }
        if (生物群系 != null) {
            值.put(适应事实键.标识_当前生物群系, 生物群系);
            值.put(适应事实键.数值_当前生物群系停留tick, Math.max(0L, 当前tick - 旧状态.进入tick()));
        } else {
            值.remove(适应事实键.标识_当前生物群系);
            值.remove(适应事实键.数值_当前生物群系停留tick);
        }
    }

    private record 生物群系停留(ResourceLocation 生物群系, long 进入tick) {}
}
