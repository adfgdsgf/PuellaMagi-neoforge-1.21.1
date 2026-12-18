package com.v2t.puellamagi.system.heartseed.weave.physics;

import com.v2t.puellamagi.foundation.rope.线体接触;
import com.v2t.puellamagi.foundation.rope.绳材;
import com.v2t.puellamagi.foundation.world.实体动力;
import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.core.config.通用配置;
import com.v2t.puellamagi.foundation.geometry.切割带;
import com.v2t.puellamagi.foundation.geometry.区间;
import com.v2t.puellamagi.foundation.geometry.接触面;
import com.v2t.puellamagi.system.destruction.切割结算;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/** 沿实际接触点的切线、压入方向与切入深度构造有限刀面。 */
public final class 丝线切入 {
    private 丝线切入() {}

    public static void 结算(ServerPlayer owner,LivingEntity body,线体接触 contact,绳材 rope) {
        var impact = contact.切入(rope,心之种配置.切入阻力.get(),实体动力.逆质量(body));
        if (impact.功()<=0) return;
        var at = contact.位置();
        var tangent = contact.点().切向();
        var normal = contact.点().方向();
        double radius = rope.半径();
        if (tangent.cross(normal).lengthSqr()<1e-12) return;
        var box = body.getBoundingBox();
        double depth = Math.min(impact.深度(),2*接触面.投影半径(box,normal));
        if (!(depth>0)) return;
        var edge = new 切割带(at.subtract(normal.scale(depth*.5)),tangent,normal,depth*.5+radius,radius);
        double span = 接触面.投影半径(box,tangent);
        if (!(span>0)) return;
        var region = edge.扫过(box,new 区间(-span,span));
        if (region.isEmpty()) return;
        var cut = new 切割结算(body,edge,"thread");
        cut.命中(owner,(float)(impact.功()*通用配置.单位冲击伤害.get()),java.util.List.of(region.get()));
    }
}
