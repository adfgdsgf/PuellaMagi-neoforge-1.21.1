package com.v2t.puellamagi.system.heartseed;

import com.v2t.puellamagi.foundation.energy.能量截面;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import java.util.Set;
import java.util.HashSet;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import java.util.LinkedHashMap;
import com.v2t.puellamagi.foundation.energy.脉冲传播;
import com.v2t.puellamagi.foundation.geometry.球体扫掠;
import com.v2t.puellamagi.system.heartseed.weave.实线;
import com.v2t.puellamagi.system.magic.魔力接触;
import com.v2t.puellamagi.system.skill.技能武器;
import com.v2t.puellamagi.foundation.world.交互工具;
import net.minecraft.world.phys.Vec3;
import java.util.Optional;

/** 只处理这一发真实碰到的介质。送达的威力交给受击窗口，已消散的弹体无需继续 tick。 */
final class 放出命中 {
    /** 齐射弹在相邻物理步触及同一目标时，给先到达的分支留出 0.1 秒。 */
    private static final int 齐射窗口=net.minecraft.SharedConstants.TICKS_PER_SECOND/10;
    private final ServerPlayer 主人;
    private final 放出结算.来源 来源;
    private final int 合并刻数;

    放出命中(ServerPlayer 主人,double 单位威力) {this(主人,单位威力,1);}
    放出命中(ServerPlayer 主人,double 单位威力,int 支数) {
        this.主人=主人;
        this.来源=new 放出结算.来源(主人,单位威力,技能武器.取用(主人));
        this.合并刻数=支数>1?齐射窗口:0;
    }
    double 威力(能量截面 截面) {return 来源.基础伤害(截面.份量());}

    private void 交付(LivingEntity 目标,double 份量) {
        放出结算.送达(来源,目标,份量,false,合并刻数);
    }

    /** 直击目标也参与同一次分配，不会再叠加一份直击伤害。 */
    double 撞击(脉冲传播.接触<LivingEntity> 接触,能量截面 截面) {
        var 直击=接触.对象();
        // 丝线全额吸收、未加载区域或起点陷入方块时，不能在阻挡之后重新产生扩散。
        if(直击==null && 接触.外法向()==null) return 0;
        double 半径=放出分布.扩散半径(截面.份量());
        if(半径<=0) {
            if(直击!=null) 交付(直击,截面.份量());
            return 0;
        }
        var 权重=new LinkedHashMap<LivingEntity,Double>();
        if(直击!=null) 权重.put(直击,1.);
        var 中心=接触.球心();
        var 世界=主人.serverLevel();
        var 区域=new net.minecraft.world.phys.AABB(中心,中心).inflate(半径);
        for(var 部件:世界.getEntities(主人,区域,e->e.isPickable() && !e.isSpectator())) {
            var 生物=交互工具.解析为生物(部件);
            if(生物==null || 生物==直击 || !生物.isAlive() || !魔力接触.可作用(主人,生物)) continue;
            var 差=球体扫掠.离盒向量(中心,部件.getBoundingBox());
            double 权=放出分布.权重(差.lengthSqr(),半径);
            if(权<=0) continue;
            if(差.lengthSqr()>0 && 世界.clip(new ClipContext(中心,中心.subtract(差),ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE,主人)).getType()!=HitResult.Type.MISS) continue;
            权重.merge(生物,权,Math::max);
        }
        放出分布.分配(权重,截面.份量(),this::交付);
        return 半径;
    }

    private Optional<脉冲传播.接触<LivingEntity>> 接触(实线.拦截批次 丝线,
                                                  球体扫掠 路径, 能量截面 当前,Set<LivingEntity> 已过) {
        var 硬阻挡 = 交互工具.截取弹道(主人, 路径, 目标 -> !已过.contains(目标) && 魔力接触.可作用(主人, 目标));
        var 末端 = 硬阻挡.map(交互工具.阻挡::球心).orElse(路径.终点());
        double 威力 = 威力(当前);
        if(威力>0) {
            var 拦截 = 丝线.首层(路径.起点(), 末端, 路径.半径(), 威力);
            if (拦截.isPresent()) {
                var 结果 = 拦截.get();
                return Optional.of(new 脉冲传播.接触<>(结果.终点(), 结果.剩余() / 威力, null));
            }
        }
        return 硬阻挡.map(阻挡 -> new 脉冲传播.接触<>(阻挡.球心(), 0, 阻挡.目标(), 阻挡.外法向()));
    }

    脉冲传播.结果<LivingEntity> 扫掠(Vec3 从, Vec3 到, 能量截面 初始) {
        try (var 丝线 = new 实线.拦截批次(主人.serverLevel())) {
            return 脉冲传播.推进(从, 到, 初始, (路径, 当前) -> 接触(丝线, 路径, 当前, Set.of()));
        }
    }

    /** 每道独立记录已经穿过的生物，多部件目标同样只拦截一次。方块与丝线共用弹体的最近碰撞。 */
    脉冲传播.结果<LivingEntity> 光束(Vec3 从,Vec3 到,能量截面 初始,double 透过率) {
        var 已过=new HashSet<LivingEntity>();
        try(var 丝线=new 实线.拦截批次(主人.serverLevel())) {
            return 脉冲传播.推进(从,到,初始,(路径,当前)->接触(丝线,路径,当前,已过).map(碰撞->{
                var 目标=碰撞.对象();
                if(目标==null) return 碰撞;
                已过.add(目标);
                double 保留=当前.份量()*透过率<Float.MIN_NORMAL?0:透过率;
                放出结算.送达(来源,目标,当前.份量()*(1-保留),true,0);
                return new 脉冲传播.接触<>(碰撞.球心(),保留,目标);
            }),忽略->初始.半径());
        }
    }
}
