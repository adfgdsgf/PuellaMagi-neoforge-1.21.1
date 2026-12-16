package com.v2t.puellamagi.system.adaptation.content.explosion;

import com.v2t.puellamagi.api.adaptation.*;
import com.v2t.puellamagi.core.config.适应配置;
import com.v2t.puellamagi.system.adaptation.抽象适应内容;
import com.v2t.puellamagi.system.adaptation.适应轮次;
import com.v2t.puellamagi.system.adaptation.适应时长规则;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/** 爆炸现象的统一转动路线和两个适应方向。 */
public final class 爆炸适应内容 extends 抽象适应内容 {
    public static final ResourceLocation 现象ID = ResourceLocation.fromNamespaceAndPath("puellamagi", "explosion");
    public static final ResourceLocation 成果_伤害减弱 = ResourceLocation.fromNamespaceAndPath("puellamagi", "explosion_damage_softening");
    public static final ResourceLocation 成果_强制位移减弱 = ResourceLocation.fromNamespaceAndPath("puellamagi", "explosion_forced_displacement_softening");
    private static final int 现象等级 = 1;
    private static final ResourceLocation 路线_爆炸适应 = ResourceLocation.fromNamespaceAndPath("puellamagi", "explosion_adaptation");
    private static final String 状态_伤害进度 = "explosionDamageProgress";
    private static final String 状态_强制位移进度 = "explosionForcedDisplacementProgress";

    public 爆炸适应内容() {
        super(new 适应现象描述(现象ID, 现象等级, Set.of(适应事实键.来源_爆炸), new CompoundTag()),
                适应特征条件.后果与来源(Set.of(适应事实键.后果_生命损失), Set.of(适应事实键.来源_爆炸)),
                List.of(new 爆炸路线()),
                List.of(new 爆炸成果(成果_伤害减弱, 状态_伤害进度),
                        new 爆炸成果(成果_强制位移减弱, 状态_强制位移进度)));
    }

    @Override public boolean 是否由专用事件接管() { return true; }
    public static double 获取爆炸伤害进度(适应快照 状态) {
        return 状态.实际出力(成果_伤害减弱, 适应轮次.渐进进度(状态, 状态_伤害进度));
    }
    public static boolean 爆炸伤害是否无效(Player 玩家) {
        if (!(玩家 instanceof net.minecraft.server.level.ServerPlayer 服务端玩家)) return false;
        return com.v2t.puellamagi.system.adaptation.适应管理器.判定结果(
                服务端玩家, new 适应结算上下文(现象ID, new CompoundTag())).是否完全无效();
    }
    public static float 计算爆炸伤害(Player 玩家, 适应快照 状态, float 原始伤害) {
        if (原始伤害 < 0.0F || !Float.isFinite(原始伤害)) throw new IllegalArgumentException("爆炸伤害参数无效");
        return 原始伤害 * (float) 适应时长规则.计算伤害剩余比例(获取爆炸伤害进度(状态));
    }
    public static double 获取强制位移进度(适应快照 状态) {
        return 状态.实际出力(成果_强制位移减弱, 适应轮次.渐进进度(状态, 状态_强制位移进度));
    }

    private static final class 爆炸路线 implements I适应路线 {
        @Override public ResourceLocation 获取ID() { return 路线_爆炸适应; }
        @Override public int 方向等级() { return 0; }
        @Override public boolean 仍有可适应内容(Player 玩家, 适应快照 状态, I适应证据 证据) { return true; }
        @Override public Optional<适应推进结果> 处理遭遇(Player 玩家, 适应快照 状态, I适应证据 证据) {
            if (状态.是否进行中(路线_爆炸适应)) return Optional.empty();
            return Optional.of(new 适应推进结果(路线_爆炸适应, false,
                    状态.已完成成果状态(), new CompoundTag(), Set.of(),
                    适应配置.获取适应时长tick(现象等级), 0));
        }
        @Override public Optional<适应推进结果> 持续解析(Player 玩家, 适应快照 状态) {
            var 路线状态 = 状态.进行中路线().get(路线_爆炸适应);
            if (路线状态 == null || !路线状态.本轮时间已满()) return Optional.empty();
            return Optional.of(new 适应推进结果(路线_爆炸适应, true,
                    状态.已完成成果状态(), new CompoundTag(), Set.of(), 0, 0));
        }
    }

    private static final class 爆炸成果 implements I适应成果 {
        private final ResourceLocation ID; private final String 状态键;
        private 爆炸成果(ResourceLocation ID, String 状态键) { this.ID = ID; this.状态键 = 状态键; }
        @Override public ResourceLocation 获取ID() { return ID; }
        @Override public int 方向等级() { return 0; }
        @Override public boolean 逐轮增强() { return true; }
        @Override public double 获取进度(适应快照 状态) { return 适应轮次.渐进进度(状态, 状态键); }
        @Override public void 应用(Player 玩家, 适应快照 状态) {}
        @Override public void 移除(Player 玩家, 适应快照 状态) {}
        @Override public void 更新(Player 玩家, 适应快照 旧状态, 适应快照 新状态) {}
        @Override public boolean 结果有效(Player 玩家, 适应结算上下文 上下文, 适应快照 状态) {
            return !ID.equals(成果_伤害减弱) || !适应时长规则.伤害是否完全无效(状态.实际出力(ID, 获取进度(状态)));
        }
    }
}
