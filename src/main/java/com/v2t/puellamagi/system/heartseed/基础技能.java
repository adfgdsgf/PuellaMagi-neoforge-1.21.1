package com.v2t.puellamagi.system.heartseed;

import com.v2t.puellamagi.system.skill.技能管理器;
import com.v2t.puellamagi.core.network.packets.s2c.魔力回馈包;
import com.v2t.puellamagi.foundation.growth.修习记录;
import com.v2t.puellamagi.system.heartseed.growth.心之种成长;
import com.v2t.puellamagi.system.heartseed.cost.施法计量;
import com.v2t.puellamagi.foundation.energy.能量掌控;
import com.v2t.puellamagi.foundation.energy.能量预算;
import com.v2t.puellamagi.foundation.energy.转换效率;
import com.v2t.puellamagi.system.heartseed.cost.魔力掌控;
import com.v2t.puellamagi.api.I技能;
import com.v2t.puellamagi.api.可定制技能;
import com.v2t.puellamagi.system.development.玩家方案库;
import com.v2t.puellamagi.system.heartseed.enhance.强化方案;
import com.v2t.puellamagi.system.heartseed.enhance.强化状态;
import com.v2t.puellamagi.system.heartseed.enhance.强化分配.部位;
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
import java.util.function.DoubleConsumer;

/** 只保存技能定义。玩家选择的档位随变身数据保存，实际占用由出力分配表持有。 */
public enum 基础技能 implements 投入选择, 可定制技能 {
    飞行("flight", 心之种配置.飞行, 按键类型.切换, false) {
        @Override void 生效(ServerPlayer p, int level) { 身体能力.飞行(p, true); }
        @Override void 结束(ServerPlayer p) { 身体能力.飞行(p, false); }
        @Override public boolean 需要开启tick() { return true; }
        @Override public void 开启tick(Player 玩家, Level 世界) {
            if (玩家 instanceof ServerPlayer 主体 && 主体.getAbilities().flying) 反馈(主体,1);
        }
    },
    身体强化("enhancement", 心之种配置.强化, 按键类型.切换, true) {
        @Override 玩家方案库<?> 方案库() {return 强化方案.方案库;}
        @Override public Component 变体描述(Player p,ResourceLocation id,Component 槽位) {
            if(id.equals(获取ID())) return 获取描述(槽位);
            var 分配=强化方案.方案库.查询(p,id);
            return 分配.名称().copy().withStyle(net.minecraft.ChatFormatting.AQUA)
                    .append("\n").append(分配.指点());
        }
        @Override void 选用后(ServerPlayer p) {刷新强化(p);}
        @Override void 生效(ServerPlayer p, int level) { 身体能力.强化(p, level); }
        @Override void 结束(ServerPlayer p) { 身体能力.强化(p, 0); }
        @Override public boolean 需要开启tick() { return true; }
        @Override public void 开启tick(Player 玩家, Level 世界) {
            if (玩家 instanceof ServerPlayer 主体 && 主体.walkDist > 主体.walkDistO && !主体.getAbilities().flying)
                记录发力(主体,部位.双腿);
        }
    },
    魔力放出("mana_burst", 心之种配置.放出, 按键类型.瞬发, true) {
        @Override 玩家方案库<?> 方案库() {return 魔力放出器.方案库;}
        @Override public Component 变体描述(Player p,ResourceLocation id,Component 槽位) {
            if(id.equals(获取ID())) return 获取描述(槽位);
            var 图=魔力放出器.方案库.查询(p,id);
            var 规则=图.节奏();
            var 说明=规则.说明().copy();
            if(规则.每道弹数()>1) 说明.append("\n").append(Component.translatable("burst.flow.volley.hint"));
            else if(图.各点().size()>1) 说明.append("\n").append(Component.translatable("burst.pattern.desc",图.各点().size()));
            else {
                String 提示=规则.持续()?(规则.要蓄力()?"beam_charge":"form"):规则.要蓄力()?(规则.次数()>1?"share":"charge"):
                        规则.弹射()>0?"bounce":规则.延迟()>0?"delay":规则.触发().getSerializedName();
                说明.append("\n").append(Component.translatable("burst.flow."+提示+".hint"));
            }
            return 说明;
        }
        @Override int 供能刻数() { return 放出供给.即发.刻数(); }
        @Override 能量预算 起手需求(Player 玩家,double 投入) {
            var 规则=魔力放出器.方案库.当前(玩家).节奏();
            var 需求=放出供给.每刻(玩家).起手(规则);
            return 标称(需求.所需出力(标称出力(投入),规则),需求.刻数());
        }
        @Override public boolean 正在施放(ServerPlayer 玩家) { return 魔力放出器.正在凝聚(玩家); }

        @Override public 施放过程 创建施放过程(ServerPlayer 玩家) {
            return 魔力放出器.开始(玩家,获取投入档位(玩家));
        }
        @Override public 瞬发方案 准备瞬发(ServerPlayer 玩家) {
            var 图=魔力放出器.方案库.当前(玩家);
            return 放出供能(玩家,获取投入档位(玩家),图.节奏(),放出供给.普通弹(图.节奏()),
                    份量 -> 魔力放出器.放出(玩家,图,份量));
        }
    },
    魔力感知("mana_sense", 心之种配置.感知, 按键类型.切换, false) {
        @Override void 生效(ServerPlayer p, int level) { 魔力感知器.感知(p, true); }
        @Override void 结束(ServerPlayer p) { 魔力感知器.关闭(p); }
        @Override public boolean 需要开启tick() { return true; }
        @Override public void 开启tick(Player player, Level world) {
            if (player instanceof ServerPlayer p && p.tickCount % 魔力回馈包.感知间隔 == 0) 魔力感知器.感知(p, false);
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

    玩家方案库<?> 方案库() {return null;}
    void 选用后(ServerPlayer p) {}
    @Override public java.util.Map<ResourceLocation,String> 变体(Player p) {
        return 方案库()==null?java.util.Map.of():方案库().读取(p).名册();
    }
    @Override public ResourceLocation 当前变体(Player p) {
        return 方案库()==null?id:方案库().读取(p).当前();
    }
    @Override public void 选用(ServerPlayer p,ResourceLocation id) {
        if(方案库()!=null && 方案库().选用(p,id)) 选用后(p);
    }
    /** 活跃技能只重分配原有投入，不重复开启或结算。 */
    public void 刷新强化(ServerPlayer p) {
        if(this==身体强化 && 是否开启(p)) 生效(p,档位(p));
    }

    /** 只记实际参与动作的份额。沿用已有修习过程的同源峰值，不再按击中目标数累加。 */
    public static void 记录发力(ServerPlayer p,部位 区域) {
        var 状态=p.getExistingData(模组附件.强化显现).orElse(null);
        if(状态==null || !状态.分配().包含(区域)) return;
        记录强化负荷(p,状态,状态.分配().份额(区域));
    }

    public static void 记录强化负荷(ServerPlayer p,强化状态 状态,double 份额) {
        身体强化.反馈(p,身体强化.标称(状态.投入()).分摊(份额));
    }

    int 供能刻数() { return net.minecraft.SharedConstants.TICKS_PER_SECOND; }
    void 生效(ServerPlayer p, int level) {}
    void 结束(ServerPlayer p) {}

    @Override public ResourceLocation 获取ID() { return id; }
    @Override public Component 获取名称() { return 本地化工具.技能名(id.getPath()); }
    @Override public Component 获取描述() { return Component.translatable(id.toLanguageKey("skill") + ".desc"); }
    @Override public ResourceLocation 获取图标() { return 资源工具.技能图标(id.getPath()); }
    @Override public 按键类型 获取按键类型() { return 按键; }
    @Override public int 获取冷却时间() { return 0; }
    @Override public boolean 支持修饰键() { return 可调; }
    @Override public boolean 回放重演时跳过执行() { return true; }
    @Override public Optional<ResourceLocation> 获取施法资源(Player p) { return Optional.of(魔力值.ID); }
    @Override public 消耗时机 获取消耗时机() { return 支持开关状态() ? 消耗时机.持续_每秒 : 消耗时机.释放时; }
    @Override public float 获取激活消耗(Player p) {
        return !支持开关状态() && p instanceof ServerPlayer
                ? 供给(p, 档位(p)).消耗() : 试算(p, 档位(p)).消耗();
    }
    @Override public float 获取持续消耗(Player p) { return 支持开关状态() ? 获取激活消耗(p) : 0; }

    private int 档位(Player p) {
        return Math.max(1, 获取投入档位(p));
    }

    private 转换效率.运用<基础技能> 试算(Player p, double 投入) {
        return 魔力掌控.计量(p,id.getPath()).试算(this,起手需求(p,投入));
    }

    double 标称出力(double 投入) { return 费用.出力().get() * 投入; }

    private static 能量预算 标称(double 出力, int 刻数) {
        return 心之种配置.魔力流率().供给(出力, (double)刻数 / net.minecraft.SharedConstants.TICKS_PER_SECOND);
    }

    能量预算 起手需求(Player 玩家,double 投入) {return 标称(投入);}

    private 能量预算 标称(double 投入) { return 标称(标称出力(投入), 供能刻数()); }

    public 转换效率.运用<基础技能> 试算(能量掌控 基准, 修习记录 成长, double 投入) {
        String 专项 = id.getPath();
        return 施法计量.计算(基准.效率(专项), 成长, 专项).试算(this, 标称(投入));
    }

    瞬发方案 放出供能(ServerPlayer 玩家,int 档位,放出节奏 规则,放出供给 需求,DoubleConsumer 接收) {
        return 脉冲(玩家,需求.所需出力(标称出力(档位),规则),需求.刻数(),Float.POSITIVE_INFINITY,
                比例->接收.accept(比例*档位*需求.份量()));
    }

    /** 一次性供能只使用尚未预留的出力。预算不足时，只有明确允许缩放的调用才裁剪魔耗。 */
    瞬发方案 脉冲(ServerPlayer 玩家, double 出力, int 刻数, float 魔力预算, DoubleConsumer 作用) {
        var 需求 = 标称(出力, 刻数);
        var 分配 = 出力管理器.分配(玩家);
        long 时刻 = 玩家.level().getGameTime();
        float 上限 = 出力管理器.上限(玩家);
        var 报价 = 魔力掌控.计量(玩家, id.getPath()).试算(this, 需求);
        var 实际 = 报价.按余量供给(分配.空余(null, 上限, 时刻), 魔力预算);
        return new 瞬发方案(实际.消耗(), () -> 分配.脉冲(实际.占用(), 上限, 时刻, 刻数), () -> {
            作用.accept(实际.比例());
            反馈(玩家, new 能量预算(需求.总量() * 实际.比例(), 需求.出力() * 实际.比例()));
            出力管理器.更新(玩家);
        });
    }

    void 反馈(ServerPlayer 玩家, double 投入) { 反馈(玩家, 标称(投入)); }

    private void 反馈(ServerPlayer 玩家, 能量预算 需求) {
        var 过程 = 心之种成长.受载(玩家);
        if (过程 == null) return;
        心之种成长.负荷.计算(需求.总量(), 需求.出力()).提交(过程,id.getPath(),id.getPath());
    }

    @Override public boolean 是否开启(Player p) {
        return p.hasData(模组附件.出力分配表) && 出力管理器.分配(p).已占用(id);
    }

    转换效率.供给 供给(Player 玩家, double 投入) {
        int 余量 = 出力管理器.分配(玩家).空余(id, 出力管理器.上限(玩家), 玩家.level().getGameTime());
        return 试算(玩家, 投入).按余量供给(余量);
    }

    private boolean 出力足够(转换效率.供给 供给) {
        return 支持开关状态() ? 供给.比例() == 1 : 供给.占用() > 0;
    }

    @Override public boolean 可以使用(Player p) {
        if (p.level().isClientSide() || 是否开启(p)) return true;
        var 供给 = 供给(p, 档位(p));
        return 出力足够(供给) && 资源管理器.是否足够(p, 魔力值.ID, 供给.消耗());
    }

    @Override public Component 获取不可用提示(Player p) {
        return Component.translatable(出力足够(供给(p, 档位(p))) ? "heart.mana_low" : "heart.output_low");
    }

    @Override public Optional<Component> 应用投入(ServerPlayer p, int next) {
        var quote = 试算(p,next);
        if (是否开启(p)) {
            if (!出力足够(供给(p, next))) return Optional.of(Component.translatable("heart.output_low"));
            if (!技能管理器.调整持续消耗(p, this, quote.消耗(), () -> 预留(p, next)))
                return Optional.of(Component.translatable("heart.mana_low"));
            维持(p, next);
        }
        String key = 支持开关状态() ? "heart.invest_rate" : "heart.invest";
        p.displayClientMessage(Component.translatable(key, 获取名称(), quote.占用(), quote.消耗()), true);
        return Optional.empty();
    }

    private boolean 预留(ServerPlayer 玩家, int 档位) {
        return 出力管理器.分配(玩家).调整(id, () -> 试算(玩家,档位).占用(), 出力管理器.上限(玩家),
                玩家.level().getGameTime(), () -> 结束(玩家));
    }

    private void 维持(ServerPlayer 玩家, int 档位) {
        生效(玩家, 档位);
        出力管理器.更新(玩家);
    }

    @Override public void 开启时(Player player, Level world) {
        if (player instanceof ServerPlayer p && 预留(p, 档位(p))) 维持(p, 档位(p));
    }

    @Override public void 关闭时(Player player, Level world) {
        if (player instanceof ServerPlayer p) {
            出力管理器.分配(p).释放(id);
            出力管理器.更新(p);
        }
    }

    // 切换由开启时驱动，瞬发使用已结算的方案。
    @Override public void 执行(Player 玩家, Level 世界) {}
}
