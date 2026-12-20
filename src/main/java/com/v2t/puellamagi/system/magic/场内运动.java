package com.v2t.puellamagi.system.magic;

import com.v2t.puellamagi.api.access.I玩家位移;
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
import java.util.ArrayList;
import java.util.List;

/** 以目标为单位统一结算。技能负责布置，世界中的运动负责触发。 */
final class 场内运动 {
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
            感应.记录(世界.getGameTime(),物.getId(),体.路径().位置比例(碰),步.length()*过.时长(),体.截面().半径());
        }
    }

    static void 推进(ServerLevel 世界,Entity 物,Iterable<维持体> 各体) {
        if(!参与(物)) return;
        var 速度=物 instanceof ServerPlayer 人?I玩家位移.读取(人):物.getDeltaMovement();
        if(物 instanceof Projectile && 速度.lengthSqr()==0) return;
        if(物.onGround() && 速度.y<0) 速度=速度.multiply(1,0,1);
        var 盒=物.getBoundingBox();
        var 合成=环境动力.空;
        维持体 来源=null;
        ArrayList<引导> 各约束=null;
        double 限速=0,最强=0;
        for(var 体:各体) {
            if(!体.有效(世界)) continue;
            double 时长=扫过时长.测量(体.接触轮廓(),体.位置(),盒,速度,体.实体化()?移动表面.探距:0);
            if(时长<=0 || !允许(体.来源(),物)) continue;
            if(体.约束中()) {
                if(各约束==null) 各约束=new ArrayList<>();
                各约束.add(new 引导(体.路径(),体.驱动冲量(),体.巡航速度(),时长));
            }
            var 动力=体.动力();
            合成=合成.合并(动力,时长);
            限速=Math.max(限速,体.巡航速度());
            double 强度=动力.推进冲量().lengthSqr();
            if(来源==null || 强度>最强) {来源=体;最强=强度;}
        }
        if(来源==null || 实体动力.逆质量(物)==0) return;
        var 目标=合成.求速(速度,实体动力.质量(物),限速,盒.getCenter(),各约束==null?List.of():各约束);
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
        if(速度.y<0 && 物.fallDistance>0)
            物.fallDistance=(float)坠落制动.按余速(物.fallDistance,-速度.y,-物.getDeltaMovement().y);
    }

    private static boolean 允许(ServerPlayer 主,Entity 物) {
        return 主==物 || !(物 instanceof LivingEntity 生物) || 魔力接触.可作用(主,生物);
    }
}
