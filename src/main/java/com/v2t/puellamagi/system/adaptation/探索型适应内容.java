package com.v2t.puellamagi.system.adaptation;

import com.v2t.puellamagi.api.adaptation.*;
import com.v2t.puellamagi.core.config.适应配置;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * 一个现象对应一个待解决的问题。按声明顺序选择符合条件的未获得解法。
 * 每个解法独立累计路线轮次。锁定后连续转动，按成果的成长方式交付，等待下一次主动探索。
 * 首解由遭遇驱动，此后的每次探索都需要玩家主动发起。
 */
public class 探索型适应内容 extends 抽象适应内容 {
    public 探索型适应内容(适应现象描述 描述, 适应特征条件 条件, List<I适应成果> 解法) {
        super(描述, 条件, 解法.stream()
                .<I适应路线>map(成果 -> new 解析路线(成果.获取ID(), 描述.级别())).toList(), 解法);
    }

    @Override
    public final boolean 是否存在可继续转动(Player 玩家, 适应快照 状态) {
        return 下一解法(玩家, 状态).isPresent();
    }

    @Override
    public final List<I适应路线> 获取候选路线(Player 玩家, 适应快照 状态, I适应证据 证据) {
        for (var 路线 : 获取全部路线()) {
            if (!状态.是否进行中(路线.获取ID()) && 状态.完成轮数(路线.获取ID()) > 0
                    && 路线.仍有可适应内容(玩家, 状态, 证据)) {
                return List.of(路线);
            }
        }
        if (证据 == null || !状态.已获得成果().isEmpty()) return List.of();
        return 下一解法(玩家, 状态).stream().toList();
    }

    @Override
    public final Optional<I适应路线> 获取探索路线(Player 玩家, 适应快照 状态) {
        if (状态.已获得成果().isEmpty() || 状态.是否适应中()) return Optional.empty();
        if (!获取候选路线(玩家, 状态, null).isEmpty()) return Optional.empty();
        return 下一解法(玩家, 状态);
    }

    private Optional<I适应路线> 下一解法(Player 玩家, 适应快照 状态) {
        if (状态.是否适应中()) return Optional.empty();
        var 事实 = 玩家 instanceof ServerPlayer 服务端玩家
                ? 适应事实管理器.获取快照(服务端玩家) : 适应事实快照.空();
        return 获取全部路线().stream()
                .filter(路线 -> 路线.仍有可适应内容(玩家, 状态, null))
                .filter(路线 -> 可解锁(获取成果(路线.获取ID()).orElseThrow(), 玩家, 状态, 事实))
                .findFirst();
    }

    @Override
    public final List<I适应成果> 获取转动成果(Player 玩家, 适应快照 状态, 适应事实快照 事实,
                                          ResourceLocation 完成路线) {
        var 成果 = 获取成果(完成路线).orElseThrow();
        return 适应轮次.已形成(成果, 状态.完成轮数(完成路线)) ? List.of(成果) : List.of();
    }

    @Override public boolean 独立解法() { return true; }

    private record 解析路线(ResourceLocation 获取ID, int 级别) implements I适应路线 {
        @Override
        public boolean 仍有可适应内容(Player 玩家, 适应快照 状态, I适应证据 证据) {
            return 状态.完成轮数(获取ID) < 适应轮次.满轮数();
        }

        @Override
        public Optional<适应推进结果> 处理遭遇(Player 玩家, 适应快照 状态, I适应证据 证据) {
            if (状态.是否进行中(获取ID) || !仍有可适应内容(玩家, 状态, 证据)) return Optional.empty();
            long 时长 = 适应配置.获取适应时长tick(级别);
            return Optional.of(new 适应推进结果(获取ID, false, 状态.已完成成果状态(),
                    new CompoundTag(), Set.of(), 时长, 0));
        }

        @Override
        public Optional<适应推进结果> 持续解析(Player 玩家, 适应快照 状态) {
            var 进度 = 状态.进行中路线().get(获取ID);
            if (进度 == null || !进度.本轮时间已满()) return Optional.empty();
            return Optional.of(new 适应推进结果(获取ID, true, 状态.已完成成果状态(),
                    new CompoundTag(), Set.of(), 0, 0));
        }
    }
}
