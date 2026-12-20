package com.v2t.puellamagi.system.magic;

import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.foundation.world.移动表面;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;

/** 在场体的可接触边界。玩家也能踩到自己的魔力。投射物保留原有的弹道与干涉求解。 */
public final class 魔力表面 {
    private 魔力表面() {}

    public static Iterable<? extends net.minecraft.world.entity.player.Player> 显示来源(Level 世界) {
        if (!世界.hasData(模组附件.远处造物)) return 世界.players();
        return com.google.common.collect.Iterables.concat(世界.players(),世界.getData(模组附件.远处造物).values());
    }

    public static boolean 参与碰撞(Entity e) {
        return e!=null && e.isAlive() && !e.noPhysics && !e.isSpectator() && !e.isPassenger()
                && !(e instanceof Projectile);
    }

    /** 查询实际足底，沿用同一组碰撞面与接触判定。 */
    public static boolean 脚下有支撑(Entity e) {
        if(!参与碰撞(e)) return false;
        var 盒=e.getBoundingBox();
        for(var 形:合并(e.level(),e,盒.expandTowards(0,-移动表面.探距,0),List.of()))
            if(new 移动表面(形).接住(盒)) return true;
        return false;
    }

    public static List<VoxelShape> 合并(Level 世界,Entity 实体,AABB 盒,List<VoxelShape> 原有) {
        if(!参与碰撞(实体) || 盒.getSize()<1e-7) return 原有;
        if(世界 instanceof ServerLevel 服务端) return 魔力场.收集表面(服务端,实体,盒,原有);
        List<VoxelShape> 结果=原有;
        // 本机预测读取服务端已提交的快照，渲染插值不参与碰撞。
        for(var 人:显示来源(世界)) {
            if(!人.hasData(模组附件.魔力显现) || !人.isAlive() || 人.isSpectator()) continue;
            for(var 项:人.getData(模组附件.魔力显现).各团().values()) {
                if(!项.作用().实体化()) continue;
                var 体=项.雾();
                var 面=体.接触面(人,实体,盒);
                if(面==null) continue;
                if(结果==原有) 结果=new ArrayList<>(原有);
                面.追加(盒,结果,实体,体.平移参照());
            }
        }
        return 结果;
    }
}
