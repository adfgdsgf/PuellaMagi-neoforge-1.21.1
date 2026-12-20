package com.v2t.puellamagi.system.magic;

import com.v2t.puellamagi.api.access.I玩家位移;
import com.v2t.puellamagi.system.heartseed.flow.雾群快照;
import com.v2t.puellamagi.foundation.geometry.扫过时长;
import com.v2t.puellamagi.foundation.physics.环境动力;
import com.v2t.puellamagi.foundation.physics.环境动力.引导;
import com.v2t.puellamagi.foundation.physics.坠落制动;
import com.v2t.puellamagi.foundation.world.实体动力;
import com.v2t.puellamagi.foundation.world.移动表面;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import java.util.HashSet;
import java.util.ArrayList;
import java.util.List;

/** 以目标为单位统一结算。技能负责布置，世界中的运动负责触发。 */
public final class 场内运动 {
    private 场内运动() {}

    private static boolean 参与(Entity 物) {
        return 物.isAlive() && !物.isSpectator() && !物.noPhysics && !物.isPassenger()
                && (物 instanceof LivingEntity || 物 instanceof ItemEntity || 物 instanceof FallingBlockEntity
                || 物 instanceof Projectile);
    }

    /** 在实体走完后读取实际轨迹，避免把被墙截住的预测路径当成经过。 */
    static void 观察(ServerLevel 世界,Entity 物,Iterable<维持体> 各体) {
        if(!参与(物)) return;
        var 步=物 instanceof ServerPlayer 人?I玩家位移.读取(人):物.position().subtract(物.getPosition(0));
        if(物 instanceof Projectile && 步.lengthSqr()==0) return;
        var 盒=物.getBoundingBox().move(步.reverse());
        for(var 体:各体) {
            var 感应=体.感应器();
            if(感应==null || !体.有效(世界)) continue;
            var 过=扫过时长.扫过(体.接触轮廓(),体.位置(),盒,步,体.实体化()?移动表面.探距:0);
            if(过.时长()<=0 || !允许(体.来源(),物)) continue;
            var 碰=盒.getCenter().add(步.scale(过.首入()));
            感应.记录(世界.getGameTime(),物.getId(),体.感应位置(碰),步.length()*过.时长(),体.截面().半径());
        }
    }

    /** 原版客户端会独立积分掉落物的重力。用同步轮廓只预测约束自由度，
     *  不在客户端重发施力、阻滞、撞击或权限事件。生物插值和玩家控制由各自的同步路径处理。 */
    static void 预测(Entity 物) {
        if(!(物 instanceof ItemEntity || 物 instanceof FallingBlockEntity) || !参与(物)) return;
        预测(物,Vec3.ZERO,null);
    }

    /** 玩家执行移动的这一刻才有真实按键与惯性。服务端仅决定哪些约束有效。 */
    public static void 玩家移动(Player 人,Vec3 行走) {
        var 区=受约束区域.读取(人);
        if(区.各项().isEmpty() || !参与(人)) return;
        预测(人,行走,区);
    }

    private static void 预测(Entity 物,Vec3 行走,受约束区域 区) {
        var 速度=物.getDeltaMovement();
        ArrayList<引导> 各约束=null;
        for(var 人:魔力表面.显示来源(物.level())) {
            if(!人.isAlive() || 人.isSpectator()) continue;
            for(var 项:雾群快照.读取(人).各团().values()) {
                var 场=项.约束();
                if(场==null) continue;
                var 体=项.雾();
                if(区!=null && !区.各项().contains(new 受约束区域.标识(人.getUUID(),项.编号()))) continue;
                var 形=体.轮廓();
                double 时长=扫过时长.测量(形,体.位置(),物.getBoundingBox(),速度,项.作用().实体化()?移动表面.探距:0);
                var 规则=场.取样(物,速度,形,体.位置(),时长,
                        中心->体.姿态().接触路径(形,体.位置(),中心));
                if(规则==null) continue;
                if(各约束==null) 各约束=new ArrayList<>();
                各约束.add(规则);
            }
        }
        if(各约束==null || 实体动力.逆质量(物)==0) return;
        var 结果=环境动力.空.求速(速度,实体动力.质量(物),0,物.getBoundingBox().getCenter(),各约束,行走);
        // 脚下已经有支撑且约束没有抬升时，让原版的向下探步继续报告着地。
        // 清零这一步会让下一刻误用空中摩擦和空中加速度。
        if(物 instanceof Player && 速度.y<0 && 结果.y<=移动表面.探距
                && (物.onGround() || !物.level().noCollision(物,物.getBoundingBox().move(0,-移动表面.探距,0))))
            结果=结果.with(net.minecraft.core.Direction.Axis.Y,Math.min(速度.y,结果.y));
        物.setDeltaMovement(结果);
        if(物 instanceof Player) 折算落差(物,速度,结果);
    }

    static void 推进(ServerLevel 世界,Entity 物,Iterable<维持体> 各体) {
        if(!参与(物)) {
            if(物 instanceof ServerPlayer 人) 受约束区域.同步(人,null);
            return;
        }
        var 速度=物 instanceof ServerPlayer 人?I玩家位移.读取(人):物.getDeltaMovement();
        if(物 instanceof Projectile && 速度.lengthSqr()==0) return;
        if(物.onGround() && 速度.y<0) 速度=速度.multiply(1,0,1);
        var 盒=物.getBoundingBox();
        var 合成=环境动力.空;
        维持体 来源=null;
        ArrayList<引导> 各约束=null;
        HashSet<受约束区域.标识> 接触=null;
        double 限速=0,最强=0;
        for(var 体:各体) {
            if(!体.有效(世界)) continue;
            double 时长=扫过时长.测量(体.接触轮廓(),体.位置(),盒,速度,体.实体化()?移动表面.探距:0);
            var 场=体.约束场();
            var 规则=场==null?null:场.取样(物,速度,体.接触轮廓(),体.位置(),时长,
                    体::接触路径);
            if((时长<=0 && 规则==null) || !允许(体.来源(),物)) continue;
            if(规则!=null) {
                if(各约束==null) 各约束=new ArrayList<>();
                各约束.add(规则);
                if(物 instanceof ServerPlayer) {
                    if(接触==null) 接触=new HashSet<>();
                    接触.add(new 受约束区域.标识(体.来源().getUUID(),体.约束编号()));
                }
            }
            if(时长<=0) {
                if(来源==null) 来源=体;
                continue;
            }
            var 动力=体.动力();
            合成=合成.合并(动力,时长);
            限速=Math.max(限速,体.巡航速度());
            double 强度=动力.推进冲量().lengthSqr();
            if(来源==null || 强度>最强) {来源=体;最强=强度;}
        }
        if(物 instanceof ServerPlayer 人) 受约束区域.同步(人,接触);
        if(来源==null || 实体动力.逆质量(物)==0) return;
        double 质量=实体动力.质量(物);
        var 引导组=各约束==null?List.<引导>of():各约束;
        boolean 本地移动=物 instanceof ServerPlayer && !引导组.isEmpty();
        // 本地玩家自己积分约束。服务端只下发其余外力，不能把上一刻位移反复写回。
        var 目标=合成.求速(速度,质量,限速,盒.getCenter(),本地移动?List.of():引导组);
        if(本地移动 && 速度.y<0 && 物.fallDistance>0)
            折算落差(物,速度,合成.求速(速度,质量,限速,盒.getCenter(),引导组));
        var 差=目标.subtract(速度);
        if(差.lengthSqr()<1e-8) return;
        var 主=来源.来源();
        var 原=物.getDeltaMovement();
        if(物 instanceof ServerPlayer) 物.setDeltaMovement(速度);
        实体动力.施加增速(主,物,差,()->允许(主,物));
        if(物 instanceof ServerPlayer && 物.getDeltaMovement().equals(速度)) {
            物.setDeltaMovement(原);
            return;
        }
        if(!本地移动) 折算落差(物,速度,物.getDeltaMovement());
    }

    private static void 折算落差(Entity 物,Vec3 速度,Vec3 结果) {
        if(速度.y<0 && 物.fallDistance>0)
            物.fallDistance=(float)坠落制动.按余速(物.fallDistance,-速度.y,-结果.y);
    }

    private static boolean 允许(ServerPlayer 主,Entity 物) {
        return 主==物 || !(物 instanceof LivingEntity 生物) || 魔力接触.可作用(主,生物);
    }
}
