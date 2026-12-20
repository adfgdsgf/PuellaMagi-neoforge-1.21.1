package com.v2t.puellamagi.foundation.rope;

import com.v2t.puellamagi.foundation.geometry.碰撞场景;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** 每根实线持有一份材料历史。绷紧与实体侧压由承力路径约束，释放后从当时的形状继续运动。 */
public final class 柔索运动 {
    private 柔索动力 动力;
    private List<Vec3> 位置=List.of();
    private List<Integer> 铺向=List.of();
    private 绳材 材料;
    private double 静长;
    private int 静止,休眠;

    private List<Vec3> 完整;
    public List<Vec3> 点列() { return 完整==null ? 位置 : 完整; }

    public void 清空() {
        恢复(List.of());
        铺向=List.of();
    }

    public void 恢复(List<Vec3> points) {
        完整=null;
        位置=List.copyOf(points);
        静长=points.isEmpty()?0:new 弧长路径(points).长度();
        动力=null;
        材料=null;
        静止=休眠=0;
    }

    public 受载路径 推进(受载路径 path,double rest,绳材 material,碰撞场景 world,垂度.帧 fall) {
        完整=null;
        var a=path.起点();
        var b=path.终点();
        double span=绕线路径.长度(a,b,path.支点());
        if(rest<=span+1e-6) {
            if(!位置.isEmpty()) 清空();
            静长=rest;
            return path;
        }
        // 法向承力弧是实际的支撑约束。由它生成释放瞬间的初形，不再在无载阶段每刻重铺。
        if(位置.isEmpty() || !path.受力().isEmpty() ||
                a.distanceTo(位置.getFirst())>rest || b.distanceTo(位置.getLast())>rest)
            return 初形(path,rest,material,world,fall);
        // 已有材料不会因端点靠近被吞掉。尚未释放的余量按同一个重力时钟逐步进入链条。
        rest=Math.min(rest,Math.max(静长,fall.展开长度(span,rest,1)));
        if(动力==null) 动力=new 柔索动力(位置,静长>0?静长:rest);
        if(静止>=10 && 位置.size()>=path.支点().size()+2 && rest==静长 && material.equals(材料)
                && a.equals(位置.getFirst()) && b.equals(位置.getLast()) && ++休眠<20)
            return 按里程分跨(path,位置);
        休眠=0;
        材料=material;
        静长=rest;
        动力=动力.收放(rest);
        动力.推进(a,b,material,world);
        var result=动力.位置();
        var inside=result.subList(1,result.size()-1);
        var safe=绕线路径.补齐(a,b,inside,world,material.半径()).orElse(null);
        if(safe==null || result.size()<path.支点().size()+2)
            return 初形(path,rest,material,world,fall);
        if(safe!=inside) {
            result=List.copyOf(path.点列(safe));
            动力=new 柔索动力(result,rest);
        }
        静止=平稳(位置,result) ? 静止+1 : 0;
        位置=result;
        return 按里程分跨(path,位置);
    }

    /** 张力沿支撑切线计，材料实际经过的弧线供后续扫掠、击断和显示共用。 */
    public 受载路径 推进(附着跨度 span,double rest,绳材 material,碰撞场景 terrain,碰撞场景 world,垂度.帧 fall,double tension) {
        var path=求解跨段(span,rest,material,terrain,world,fall);
        var raw=点列().isEmpty() ? path.点列() : 点列();
        var contour=柔索轮廓.弯曲(raw,material,tension,world);
        if(raw==contour) return path;
        完整=contour;
        return 按里程分跨(span.完整(),contour);
    }

    /** 松垂的材料保留自身里程。随体折点只约束当前接触区，不把转角换边的位移当成端点速度。 */
    private 受载路径 求解跨段(附着跨度 span,double rest,绳材 material,碰撞场景 terrain,碰撞场景 world,垂度.帧 fall) {
        var path=span.完整();
        if(terrain==world || !path.受力().isEmpty()) return 推进(path,rest,material,world,fall);
        var a=path.起点();
        var b=path.终点();
        var fixed=span.自由().支点();
        double tight=绕线路径.长度(a,b,path.支点());
        double chord=绕线路径.长度(a,b,fixed);
        // 先扣除绕过身体多用的里程。自由段按同一重力时钟积分，只继承真实的地形支点。
        var base=fixed==path.支点() ? path : 受载路径.空载(a,b,fixed);
        推进(base,chord+(rest-tight),material,terrain,fall);
        if(位置.isEmpty()) return path;
        var inside=new ArrayList<Vec3>();
        for(int i=1;i+1<位置.size();i++) {
            var point=位置.get(i);
            if(world.空闲(point)) inside.add(point);
        }
        var safe=绕线路径.补齐(a,b,inside,world,material.半径()).orElse(null);
        if(safe==null || safe.size()<path.支点().size()) {
            完整=List.of();
            return path;
        }
        完整=List.copyOf(path.点列(safe));
        return 按里程分跨(path,完整);
    }

    private 受载路径 初形(受载路径 path,double rest,绳材 material,碰撞场景 world,垂度.帧 fall) {
        var shape=悬链线.求解(path.起点(),path.终点(),path.支点(),rest,material.半径(),world,fall,1,铺向);
        铺向=shape.铺向();
        double available=静长;
        恢复(path.点列(shape.内点()));
        静长=Math.min(rest,Math.max(available,静长));
        return path.铺设(位置,shape.经过());
    }

    private static boolean 平稳(List<Vec3> a,List<Vec3> b) {
        if(a.size()!=b.size()) return false;
        for(int i=0;i<a.size();i++) if(a.get(i).distanceToSqr(b.get(i))>1e-8) return false;
        return true;
    }

    /** 地形支点给出材料顺序。松弛时相应节点可以离开棱边，不把它钉回绷直时的坐标。 */
    private static 受载路径 按里程分跨(受载路径 path,List<Vec3> points) {
        if(path.支点().isEmpty()) return path.铺设(points,List.of());
        var taut=new 弧长路径(path.点列());
        var curve=new 弧长路径(points);
        var turns=new ArrayList<Integer>();
        int prev=0;
        for(int i=1;i<=path.支点().size();i++) {
            double s=taut.里程(i)/taut.长度()*curve.长度();
            int last=points.size()-2-(path.支点().size()-i);
            prev=Math.clamp((int)Math.round(curve.坐标(s)),prev+1,last);
            turns.add(prev);
        }
        return path.铺设(points,turns);
    }
}
