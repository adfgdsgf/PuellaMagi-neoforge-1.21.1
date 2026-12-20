package com.v2t.puellamagi.system.magic;

import com.v2t.puellamagi.foundation.physics.压缩制动;
import com.v2t.puellamagi.foundation.physics.承压表面;
import com.v2t.puellamagi.foundation.physics.接触运动;
import com.v2t.puellamagi.foundation.world.实体动力;
import com.v2t.puellamagi.foundation.world.移动表面;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.List;

/** 在实际移动进入原版裁剪前处理接触。普通探测、寻路和渲染不会施力。 */
final class 表面受载 {
    private static final Vec3 向下=new Vec3(0,-1,0);
    private record 接触(维持体 体,承压表面.接触区 区) {}

    static Vec3 下降(ServerLevel 世界,Entity 物,Vec3 步,List<魔力场.载体> 活跃,boolean 已接地) {
        var 盒=物.getBoundingBox();
        if(已接地) 盒=盒.move(0,移动表面.探距,0);
        var 扫过=盒.expandTowards(0,步.y,0);
        List<接触> 支撑=null;
        double 最近=-步.y,下限=Double.POSITIVE_INFINITY;
        for(var 项:活跃) {
            if(!(项 instanceof 维持体 体) || !体.有效(世界) || 体.接触面(物,扫过)==null) continue;
            double 距=-体.表面().下落距离(盒,步.y);
            if(距<0 || 距>=-步.y) continue;
            if(距>最近+移动表面.探距) {
                下限=Math.min(下限,距);
                continue;
            }
            if(支撑==null) 支撑=new ArrayList<>();
            else if(距<最近-移动表面.探距) {
                下限=Math.min(下限,最近);
                支撑.clear();
            }
            最近=Math.min(最近,距);
            支撑.add(new 接触(体,体.测量承压(盒,盒.minY-距)));
        }
        if(支撑==null || 已接地 && 最近>2*移动表面.探距) return 步;
        // 先碰到的硬地面、下一层独立支撑都会限制这层材料实际可以压缩的行程。
        double 硬面=-Entity.collideBoundingBox(物,new Vec3(0,步.y,0),盒,世界,List.of()).y;
        double 行程=Math.min(下限,硬面)-最近;
        double 阻力=0;
        for(var 接:支撑) {
            行程=Math.min(行程,接.区.行程());
            阻力+=接.体.承压阻力()*接.区.正向占比();
        }
        if(行程<=移动表面.最小行程 || 阻力<=0) return 步;
        var 运动=接触运动.计算(步,Vec3.ZERO,向下);
        double 入速=运动.法向速度();
        var 解=new 压缩制动(阻力,行程).推进(运动,实体动力.质量(物),1-最近/入速);
        if(解.压入()<=0) return 步;
        // 尚有余速时保留求解精度以内的间隙，避免原版把中途减速当成已经落地。
        double 退让=解.压入()+(解.仍在压缩()?移动表面.探距:0);
        for(var 接:支撑) 接.体.压入(接.区,退让);
        物.fallDistance=(float)解.剩余落距(物.fallDistance,入速);
        if(已接地 || !解.仍在压缩()) return 步;
        var 速度=物.getDeltaMovement();
        物.setDeltaMovement(速度.x,-解.末速(),速度.z);
        return new Vec3(步.x,-最近-解.压入(),步.z);
    }
}
