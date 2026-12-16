package com.v2t.puellamagi.system.adaptation.content.survival;

import com.v2t.puellamagi.api.adaptation.*;
import com.v2t.puellamagi.core.config.适应配置;
import com.v2t.puellamagi.system.adaptation.抽象适应内容;
import com.v2t.puellamagi.system.adaptation.适应轮次;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/** 生存现象的适应内容。 */
public final class 生存适应内容 extends 抽象适应内容 {
    public static final ResourceLocation 现象ID = ResourceLocation.fromNamespaceAndPath("puellamagi", "survival");
    public static final ResourceLocation 成果_生命恢复 = ResourceLocation.fromNamespaceAndPath("puellamagi", "universal_recovery");
    private static final String 状态_生命恢复进度 = "universalRecoveryProgress";

    private static final int 现象等级 = 1;

    public 生存适应内容() {
        super(new 适应现象描述(现象ID, 现象等级, Set.of(), new CompoundTag()),
                适应特征条件.后果与来源(Set.of(适应事实键.后果_实际扣血), Set.of()),
                List.of(new 生存路线()), List.of(new 生存成果()));
    }

    private static final class 生存路线 implements I适应路线 {
        @Override public ResourceLocation 获取ID() { return 成果_生命恢复; }
        @Override public int 方向等级() { return 0; }
        @Override public boolean 仍有可适应内容(Player 玩家, 适应快照 状态, I适应证据 证据) {
            return true;
        }
        @Override public Optional<适应推进结果> 处理遭遇(Player 玩家, 适应快照 状态, I适应证据 证据) {
            if (状态.是否进行中(成果_生命恢复)) return Optional.empty();
            return Optional.of(new 适应推进结果(成果_生命恢复, false,
                    状态.已完成成果状态(), new CompoundTag(), Set.of(),
                    适应配置.获取适应时长tick(现象等级), 0));
        }
        @Override public Optional<适应推进结果> 持续解析(Player 玩家, 适应快照 状态) {
            var 路线状态 = 状态.进行中路线().get(成果_生命恢复);
            if (路线状态 == null || !路线状态.本轮时间已满()) return Optional.empty();
            return Optional.of(new 适应推进结果(成果_生命恢复, true,
                    状态.已完成成果状态(), new CompoundTag(), Set.of(), 0, 0));
        }
    }

    private static final class 生存成果 implements I适应成果 {
        @Override public ResourceLocation 获取ID() { return 成果_生命恢复; }
        @Override public int 方向等级() { return 0; }
        @Override public boolean 逐轮增强() { return true; }
        @Override public double 获取进度(适应快照 状态) {
            return 适应轮次.渐进进度(状态, 状态_生命恢复进度);
        }
        @Override public Optional<适应数值贡献> 获取数值贡献(Player 玩家, 适应快照 状态) {
            double 进度 = 状态.实际出力(获取ID(), 获取进度(状态));
            return Optional.of(new 适应数值贡献(成果_生命恢复,
                    状态.已提交最高DPS() * 适应配置.获取生命恢复最大倍率() * 进度));
        }
        @Override public void 应用(Player 玩家, 适应快照 状态) {}
        @Override public void 移除(Player 玩家, 适应快照 状态) {}
        @Override public void 更新(Player 玩家, 适应快照 旧状态, 适应快照 新状态) {}
    }
}
