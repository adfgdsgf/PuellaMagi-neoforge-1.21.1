package com.v2t.puellamagi.system.adaptation.content.darkness;

import com.v2t.puellamagi.api.adaptation.*;
import com.v2t.puellamagi.system.adaptation.探索型适应内容;
import com.v2t.puellamagi.常量;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import com.v2t.puellamagi.system.adaptation.适应轮次;
import net.minecraft.world.level.block.LightBlock;

public final class 黑暗适应内容 extends 探索型适应内容 {
    public static final ResourceLocation 现象ID = 适应事实键.来源_黑暗;

    private static final List<I适应成果> 全部解法 = List.of(解法.values());

    public 黑暗适应内容() {
        super(new 适应现象描述(现象ID, 1, Set.of(适应事实键.来源_黑暗), new CompoundTag()),
                适应特征条件.后果与来源(Set.of(适应事实键.后果_视觉受限), Set.of(适应事实键.来源_黑暗)),
                全部解法);
    }

    public static int 照明亮度(适应快照 状态) {
        var 照明 = 解法.随身照明;
        double 出力 = 状态.实际出力(照明.获取ID(), 照明.获取进度(状态));
        return 出力 == 0 ? 0 : Math.max(1, (int) Math.round(LightBlock.MAX_LEVEL * 出力));
    }

    public static void 维护效果(ServerPlayer 玩家, 适应快照 状态) {
        for (I适应成果 成果 : 全部解法) {
            if (状态.成果已启用(成果.获取ID())) 成果.应用(玩家, 状态);
        }
    }

    public static void 释放表现(ServerPlayer 玩家) {
        for (解法 成果 : 解法.values()) 成果.撤回.accept(玩家);
    }

    /** 声明顺序就是探索顺序。同步操作幂等，仅在光源位置或夜视来源变化时更新表现。 */
    public enum 解法 implements I适应成果 {
        夜视("night_vision", 自身夜视::撤回) {
            @Override void 同步(ServerPlayer 玩家, 适应快照 状态) { 自身夜视.同步(玩家); }
        },
        随身照明("personal_light", 玩家 -> 随身光源.撤回(玩家.getUUID())) {
            @Override void 同步(ServerPlayer 玩家, 适应快照 状态) {
                随身光源.跟随(玩家, 照明亮度(状态));
            }

            @Override public boolean 逐轮增强() { return true; }

            @Override public double 获取进度(适应快照 状态) {
                return 适应轮次.进度(状态.完成轮数(获取ID()));
            }
        };

        private final ResourceLocation id;
        abstract void 同步(ServerPlayer 玩家, 适应快照 状态);
        private final Consumer<ServerPlayer> 撤回;

        解法(String 路径, Consumer<ServerPlayer> 撤回) {
            id = ResourceLocation.fromNamespaceAndPath(常量.MOD_ID, 路径);
            this.撤回 = 撤回;
        }

        @Override public ResourceLocation 获取ID() { return id; }

        @Override public void 应用(Player 玩家, 适应快照 状态) {
            if (玩家 instanceof ServerPlayer 本人) 同步(本人, 状态);
        }

        @Override public void 更新(Player 玩家, 适应快照 旧状态, 适应快照 新状态) {
            应用(玩家, 新状态);
        }

        @Override public void 移除(Player 玩家, 适应快照 状态) {
            if (玩家 instanceof ServerPlayer 本人) 撤回.accept(本人);
        }
    }
}
