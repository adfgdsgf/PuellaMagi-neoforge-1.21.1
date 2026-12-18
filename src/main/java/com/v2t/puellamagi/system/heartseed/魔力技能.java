package com.v2t.puellamagi.system.heartseed;

import com.v2t.puellamagi.api.实时开关;
import com.v2t.puellamagi.api.可定制技能;
import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.foundation.data.资源工具;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.system.heartseed.flow.星光运转;
import com.v2t.puellamagi.system.heartseed.flow.星图册;
import com.v2t.puellamagi.system.heartseed.flow.星路;
import com.v2t.puellamagi.foundation.energy.能量预算;
import com.v2t.puellamagi.system.heartseed.cost.魔力掌控;
import com.v2t.puellamagi.system.heartseed.growth.心之种成长;
import com.v2t.puellamagi.system.resource.出力管理器;
import com.v2t.puellamagi.system.resource.impl.魔力值;
import com.v2t.puellamagi.system.resource.资源管理器;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.Optional;

/** 只负责开关、资源和施放生命周期。 */
public enum 魔力技能 implements 可定制技能, 实时开关 {
    INSTANCE;
    private final ResourceLocation id = 资源工具.本mod("mana_flow");

    @Override public java.util.Map<ResourceLocation,String> 变体(Player p) { return p == null ? java.util.Map.of() : 星图册.读取(p).名册(); }
    @Override public ResourceLocation 当前变体(Player p) { return p == null ? id : 星图册.当前(p); }
    @Override public boolean 基础跟随选用() { return true; }
    @Override public boolean 可选用(ServerPlayer p,ResourceLocation 编号) {
        if (星图册.读取(p).构型(编号).路().可用()) return true;
        p.displayClientMessage(Component.translatable("flow.blank"),true);
        return false;
    }

    @Override public void 选用(ServerPlayer p,ResourceLocation 编号) {
        var 新路 = 星图册.读取(p).构型(编号).路();
        if (!新路.可用()) return;
        p.setData(模组附件.使用星图,编号);
        p.getExistingData(模组附件.魔力运行).flatMap(v -> v).ifPresent(运行 -> 运行.换路(新路));
    }

    private 星路 选中(Player p) { return 星图册.读取(p).构型(当前变体(p)).路(); }

    @Override public ResourceLocation 获取ID() { return id; }
    @Override public Component 获取名称() { return Component.translatable(id.toLanguageKey("skill")); }
    @Override public Component 获取描述() { return Component.translatable(id.toLanguageKey("skill")+".desc"); }
    @Override public ResourceLocation 获取图标() { return 资源工具.技能图标(id.getPath()); }
    @Override public 按键类型 获取按键类型() { return 按键类型.切换; }
    @Override public Component 面板启动名称() { return Component.translatable("flow.cast"); }
    @Override public int 获取冷却时间() { return 0; }
    @Override public Optional<ResourceLocation> 获取施法资源(Player 玩家) { return Optional.of(魔力值.ID); }
    @Override public 消耗时机 获取消耗时机() { return 消耗时机.持续_每秒; }
    @Override public boolean 回放重演时跳过执行() { return true; }
    @Override public void 执行(Player 玩家, Level 世界) {}

    @Override public boolean 运行中重按(ServerPlayer 玩家) {
        return 玩家.getData(模组附件.魔力运行).map(星光运转::重按).orElse(false);
    }
    @Override public void 运行中松开(ServerPlayer 玩家) {
        玩家.getData(模组附件.魔力运行).ifPresent(星光运转::松开);
    }

    @Override public boolean 是否开启(Player 玩家) {
        return 玩家.hasData(模组附件.魔力显现);
    }

    private 能量预算 预算() {
        return 心之种配置.魔力流率().持续(心之种配置.星图.出力().get());
    }

    @Override public float 获取激活消耗(Player 玩家) {
        return 魔力掌控.基础计量(玩家).消耗(预算().总量());
    }

    @Override public float 获取持续消耗(Player 玩家) { return 获取激活消耗(玩家); }

    private int 占用(Player 玩家) { return 魔力掌控.基础计量(玩家).占用(预算().出力()); }

    @Override public boolean 可以使用(Player 玩家) {
        if (玩家.level().isClientSide() || 是否开启(玩家)) return true;
        return 选中(玩家).可用()
                && 出力管理器.分配(玩家).可容纳(id, 占用(玩家), 出力管理器.上限(玩家), 玩家.level().getGameTime())
                && 资源管理器.是否足够(玩家, 魔力值.ID, 获取激活消耗(玩家));
    }

    @Override public Component 获取不可用提示(Player 玩家) {
        if (!选中(玩家).可用()) return Component.translatable("flow.blank");
        return Component.translatable(资源管理器.是否足够(玩家, 魔力值.ID, 获取激活消耗(玩家))
                ? "heart.output_low" : "heart.mana_low");
    }

    @Override public 瞬发方案 准备开启(ServerPlayer 玩家) {
        var 路 = 选中(玩家);
        return new 瞬发方案(获取激活消耗(玩家), () -> 路.可用() && 出力管理器.分配(玩家).调整(id,
                () -> 占用(玩家), 出力管理器.上限(玩家), 玩家.level().getGameTime(), () -> {
                    玩家.removeData(模组附件.魔力运行);
                    玩家.removeData(模组附件.魔力显现);
                }), () -> {
            玩家.setData(模组附件.魔力运行, Optional.of(new 星光运转(玩家, 路)));
            出力管理器.更新(玩家);
        });
    }

    @Override public void 开启tick(Player 玩家, Level 世界) {
        if (!(玩家 instanceof ServerPlayer 主体)) return;
        var 运行 = 主体.getData(模组附件.魔力运行);
        if (运行.isEmpty() || !运行.get().推进(主体)) {
            关闭时(玩家, 世界);
            return;
        }
        var 过程 = 心之种成长.受载(主体);
        if (过程 != null) {
            var 供给 = 预算();
            心之种成长.负荷.计算(供给.总量(), 供给.出力()).提交基础(过程, id.getPath());
        }
    }

    @Override public void 关闭时(Player 玩家, Level 世界) {
        if (玩家 instanceof ServerPlayer 主体) {
            出力管理器.分配(主体).释放(id);
            出力管理器.更新(主体);
        }
    }
}
