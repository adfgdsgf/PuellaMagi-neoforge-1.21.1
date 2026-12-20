package com.v2t.puellamagi.system.heartseed;

import com.v2t.puellamagi.foundation.energy.能量截面;
import com.v2t.puellamagi.system.heartseed.cost.魔力观测;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import java.util.LinkedHashMap;
import com.v2t.puellamagi.foundation.energy.脉冲传播;
import com.v2t.puellamagi.foundation.geometry.球体扫掠;
import com.v2t.puellamagi.system.heartseed.weave.实线;
import com.v2t.puellamagi.system.magic.魔力接触;
import com.v2t.puellamagi.foundation.world.交互工具;
import net.minecraft.world.phys.Vec3;
import java.util.Optional;

/** 每次施放独立持有。扫掠结束后，同一刻落到同一目标的剩余份量只走一次原版受击流程。 */
final class 放出命中 {
    private final ServerPlayer 主人;
    private final double 单位威力;
    private final LinkedHashMap<LivingEntity,Double> 待结算=new LinkedHashMap<>();

    放出命中(ServerPlayer 主人,double 单位威力) {
        this.主人=主人;
        this.单位威力=单位威力;
    }
    double 威力(能量截面 截面) {return 单位威力*截面.份量();}
    void 命中(LivingEntity 目标,能量截面 截面) {
        待结算.merge(目标,威力(截面),Double::sum);
    }
    private Optional<脉冲传播.接触<LivingEntity>> 接触(实线.拦截批次 丝线,
                                                  球体扫掠 路径, 能量截面 当前) {
        var 硬阻挡 = 交互工具.截取弹道(主人, 路径, 目标 -> 魔力接触.可作用(主人, 目标));
        var 末端 = 硬阻挡.map(交互工具.阻挡::球心).orElse(路径.终点());
        double 威力 = 威力(当前);
        var 拦截 = 丝线.首层(路径.起点(), 末端, 路径.半径(), 威力);
        if (拦截.isPresent()) {
            var 结果 = 拦截.get();
            return Optional.of(new 脉冲传播.接触<>(结果.终点(), 结果.剩余() / 威力, null));
        }
        return 硬阻挡.map(阻挡 -> new 脉冲传播.接触<>(阻挡.球心(), 0, 阻挡.目标(), 阻挡.外法向()));
    }

    脉冲传播.结果<LivingEntity> 扫掠(Vec3 从, Vec3 到, 能量截面 初始) {
        try (var 丝线 = new 实线.拦截批次(主人.serverLevel())) {
            return 脉冲传播.推进(从, 到, 初始, (路径, 当前) -> 接触(丝线, 路径, 当前));
        }
    }

    void 提交() {
        if(待结算.isEmpty()) return;
        var 来源=主人.damageSources().indirectMagic(主人,主人);
        待结算.forEach((目标,伤害)->{
            if(目标.hurt(来源,伤害.floatValue()))
                魔力观测.记录(主人,魔力观测.指标.魔力弹命中,1);
        });
        待结算.clear();
    }
}
