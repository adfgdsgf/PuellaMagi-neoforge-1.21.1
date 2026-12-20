package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.foundation.geometry.碰撞场景;
import com.v2t.puellamagi.foundation.rope.受载路径;
import com.v2t.puellamagi.foundation.rope.附着跨度;
import com.v2t.puellamagi.foundation.rope.绕线路径;
import net.minecraft.world.entity.player.Player;
import java.util.List;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 挂在表面只确定最后一个点。途中仍须绕开两端所附着的物体，手持者本身不参与。 */
public record 线端场景(AABB 根,AABB 头,double 半径) {
    线端场景(AABB root,AABB end) { this(root,end,0); }
    /** 移动碰撞箱形成的折点只属于当刻。地形支点才参与下一刻的绕行历史。 */
    List<Vec3> 固定(List<Vec3> points) {
        if(points.isEmpty() || 根==null && 头==null) return points;
        return points.stream().filter(p -> !绕线路径.棱上(根,p,半径) && !绕线路径.棱上(头,p,半径)).toList();
    }

    /** 随同一物体移动的各段仍占线长，内部反力抵消，摆臂和牵引取离开物体的切线。 */
    附着跨度 分跨(受载路径 path) {
        var bends=path.支点();
        int from=0,to=bends.size();
        while(from<to && 绕线路径.棱上(根,bends.get(from),半径)) {
            from++;
        }
        while(to>from && 绕线路径.棱上(头,bends.get(to-1),半径)) {
            to--;
        }
        return 附着跨度.分开(path,from,bends.size()-to);
    }

    static AABB 箱(Player p,int id,float partial) {
        var e=id==0 ? null : p.level().getEntity(id);
        if(e==null) return null;
        return e.getBoundingBox().move(e.getPosition(partial).subtract(e.position()));
    }

    public 碰撞场景 加入(碰撞场景 terrain,Vec3 start,Vec3 end) {
        return 加入(加入(terrain,根,start,end),头,start,end);
    }

    private static 碰撞场景 加入(碰撞场景 world,AABB box,Vec3 a,Vec3 b) {
        if(box==null) return world;
        // 锚点在边界上时两种射线方向都允许贴面。端点重叠或旧档的体内挂点没有外部通路。
        var inner=box.deflate(1e-6);
        return inner.contains(a) || inner.contains(b) ? world : world.包含(inner);
    }
}
