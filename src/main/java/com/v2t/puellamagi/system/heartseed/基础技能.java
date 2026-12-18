package com.v2t.puellamagi.system.heartseed;

import com.v2t.puellamagi.foundation.growth.修习记录;
import com.v2t.puellamagi.system.heartseed.growth.心之种成长;
import com.v2t.puellamagi.system.heartseed.cost.施法计量;
import com.v2t.puellamagi.foundation.energy.能量掌控;
import com.v2t.puellamagi.foundation.energy.能量预算;
import com.v2t.puellamagi.foundation.energy.转换效率;
import com.v2t.puellamagi.system.heartseed.cost.魔力掌控;
import com.v2t.puellamagi.api.I技能;
import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.system.heartseed.cost.投入选择;
import com.v2t.puellamagi.system.resource.出力管理器;
import com.v2t.puellamagi.system.resource.impl.魔力值;
import com.v2t.puellamagi.system.resource.资源管理器;
import com.v2t.puellamagi.foundation.data.本地化工具;
import com.v2t.puellamagi.foundation.data.资源工具;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.Optional;

/** 只保存技能定义。玩家选择的档位随变身数据保存，实际占用由出力分配表持有。 */
public enum 基础技能 implements 投入选择 {
    飞行("flight", 心之种配置.飞行, 按键类型.切换, false) {
        @Override void 生效(ServerPlayer p, int level) { 身体能力.飞行(p, true); }
        @Override void 结束(ServerPlayer p) { 身体能力.飞行(p, false); }
        @Override public boolean 需要开启tick() { return true; }
        @Override public void 开启tick(Player 玩家, Level 世界) {
            if (玩家 instanceof ServerPlayer 主体 && 主体.getAbilities().flying) 反馈(主体,1);
        }
    },
    身体强化("enhancement", 心之种配置.强化, 按键类型.切换, true) {
        @Override void 生效(ServerPlayer p, int level) { 身体能力.强化(p, level); }
        @Override void 结束(ServerPlayer p) { 身体能力.强化(p, 0); }
        @Override public boolean 需要开启tick() { return true; }
        @Override public void 开启tick(Player 玩家, Level 世界) {
            if (玩家 instanceof ServerPlayer 主体 && 主体.walkDist > 主体.walkDistO)
                反馈(主体, 获取投入档位(主体));
        }
    },
    魔力放出("mana_burst", 心之种配置.放出, 按键类型.瞬发, true) {
        @Override void 生效(ServerPlayer p, int level) { 魔力弹场.放出(p, level); }
    },
    魔力感知("mana_sense", 心之种配置.感知, 按键类型.切换, false) {
        @Override void 生效(ServerPlayer p, int level) { 魔力运用.感知(p, true); }
        @Override public boolean 需要开启tick() { return true; }
        @Override public void 开启tick(Player player, Level world) {
            if (player instanceof ServerPlayer p && p.tickCount % 20 == 0) 魔力运用.感知(p, false);
        }
    };

    public static final List<I技能> 全部 = List.of(values());
    private final ResourceLocation id;
    private final 心之种配置.费用 费用;
    private final 按键类型 按键;
    private final boolean 可调;

    基础技能(String key, 心之种配置.费用 cost, 按键类型 input, boolean adjustable) {
        id = 资源工具.本mod(key);
        费用 = cost;
        按键 = input;
        可调 = adjustable;
    }

    abstract void 生效(ServerPlayer p, int level);
    void 结束(ServerPlayer p) {}

    @Override public ResourceLocation 获取ID() { return id; }
    @Override public Component 获取名称() { return 本地化工具.技能名(id.getPath()); }
    @Override public Component 获取描述() { return Component.translatable(id.toLanguageKey("skill") + ".desc"); }
    @Override public String 获取简记() { return Component.translatable(id.toLanguageKey("skill") + ".short").getString(); }
    @Override public ResourceLocation 获取图标() { return 资源工具.技能图标(id.getPath()); }
    @Override public 按键类型 获取按键类型() { return 按键; }
    @Override public int 获取冷却时间() { return 费用.冷却().get(); }
    @Override public boolean 支持修饰键() { return 可调; }
    @Override public boolean 回放重演时跳过执行() { return true; }
    @Override public Optional<ResourceLocation> 获取施法资源(Player p) { return Optional.of(魔力值.ID); }
    @Override public 消耗时机 获取消耗时机() { return 支持开关状态() ? 消耗时机.持续_每秒 : 消耗时机.释放时; }
    @Override public float 获取激活消耗(Player p) { return 试算(p,档位(p)).消耗(); }
    @Override public float 获取持续消耗(Player p) { return 支持开关状态() ? 获取激活消耗(p) : 0; }

    private int 档位(Player p) {
        return Math.max(1, 获取投入档位(p));
    }

    private 转换效率.运用<基础技能> 试算(Player p, int level) {
        return 试算(魔力掌控.读取(p),魔力掌控.修习(p),level);
    }

    private 能量预算 标称(int 档位) {
        return new 能量预算(费用.魔力().get() * 档位, 费用.出力().get() * 档位);
    }

    public 转换效率.运用<基础技能> 试算(能量掌控 基准, 修习记录 成长, int 档位) {
        String 专项 = id.getPath();
        return 施法计量.计算(基准.效率(专项), 成长, 专项).试算(this, 标称(档位));
    }

    void 反馈(ServerPlayer 玩家, int 档位) {
        var 过程 = 心之种成长.受载(玩家);
        if (过程 == null) return;
        var 需求 = 标称(档位);
        心之种成长.负荷.计算(需求.总量(), 需求.出力()).提交(过程,id.getPath(),id.getPath());
    }

    @Override public boolean 是否开启(Player p) {
        return p.hasData(模组附件.出力分配表) && 出力管理器.分配(p).已占用(id);
    }

    private boolean 出力足够(Player p, int level) {
        return 出力管理器.分配(p).可容纳(id, 试算(p,level).占用(), 出力管理器.上限(p), p.level().getGameTime());
    }

    @Override public boolean 可以使用(Player p) {
        return p.level().isClientSide() || 是否开启(p) || (出力足够(p, 档位(p))
                && 资源管理器.是否足够(p, 魔力值.ID, 获取激活消耗(p)));
    }

    @Override public Component 获取不可用提示(Player p) {
        return Component.translatable(出力足够(p, 档位(p)) ? "heart.mana_low" : "heart.output_low");
    }

    @Override public Optional<Component> 应用投入(ServerPlayer p, int next) {
        var quote = 试算(p,next);
        if (是否开启(p)) {
            if (!出力足够(p, next)) return Optional.of(Component.translatable("heart.output_low"));
            float extra = quote.消耗() - 获取持续消耗(p);
            if (extra > 0 && !资源管理器.尝试消耗(p, 魔力值.ID, extra)) {
                return Optional.of(Component.translatable("heart.mana_low"));
            }
            维持(p, next);
        }
        String key = 支持开关状态() ? "heart.invest_rate" : "heart.invest";
        p.displayClientMessage(Component.translatable(key, 获取名称(), quote.占用(), quote.消耗()), true);
        return Optional.empty();
    }

    private void 维持(ServerPlayer p, int level) {
        if (出力管理器.分配(p).调整(id, () -> 试算(p,level).占用(), 出力管理器.上限(p), p.level().getGameTime(), () -> 结束(p))) {
            生效(p, level);
            出力管理器.更新(p);
        }
    }

    @Override public void 开启时(Player player, Level world) {
        if (player instanceof ServerPlayer p) 维持(p, 档位(p));
    }

    @Override public void 关闭时(Player player, Level world) {
        if (player instanceof ServerPlayer p) {
            出力管理器.分配(p).释放(id);
            出力管理器.更新(p);
        }
    }

    @Override public void 执行(Player player, Level world) {
        if (!(player instanceof ServerPlayer p) || 支持开关状态()) return;
        int level = 档位(p);
        if (出力管理器.分配(p).瞬发(试算(p,level).占用(), 出力管理器.上限(p), world.getGameTime())) {
            生效(p, level);
            // 瞬发只在出力实际成立的这一刻参与调动，弹道命中多少目标不改变这次付出。
            反馈(p, level);
            出力管理器.更新(p);
        }
    }
}
