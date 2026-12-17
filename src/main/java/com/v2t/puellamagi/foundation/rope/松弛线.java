package com.v2t.puellamagi.foundation.rope;

import com.v2t.puellamagi.foundation.geometry.碰撞场景;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** 断后只保留材料的长度约束。首点可固定，其余点按惯性运动。每次推进一游戏刻。 */
public final class 松弛线 {
    private static final int 子步 = 2, 迭代 = 5;
    private static final double 采样间距 = .14, 重力 = .08, 阻尼 = .96;
    private final Vec3[] 上帧, 当前位置, 前位置;
    private final int 末;
    private final double 间距;
    public enum 首端 { 挂点, 自由, 断口 }
    private final boolean 固定;
    private int 静止, 休眠;
    private boolean 触地;
    private static final int 入眠刻数 = 10, 复查间隔 = 20;

    public boolean 已触地() { return 触地; }

    public 松弛线(List<Vec3> points, double length, 首端 start, 断裂运动 release) {
        var path = new 弧长路径(points);
        固定 = start==首端.挂点;
        末 = Math.max(2,(int)Math.ceil(path.长度()/采样间距));
        间距 = Math.min(length,path.长度())/末;
        当前位置 = new Vec3[末+1];
        for (int i=0; i<=末; i++) 当前位置[i] = path.位置(path.长度()*i/末);
        上帧 = 当前位置.clone();
        前位置 = 当前位置.clone();
        // 自由端沿当地切线向内弹开，初速度随距断口的里程衰减。
        for (int i=固定 ? 1 : 0; i<=末; i++) {
            var v = 当前位置[Math.max(0,i-1)].subtract(当前位置[Math.min(末,i+1)]).normalize();
            double tail = release.影响((末-i)*间距);
            double head = start==首端.断口 ? release.影响(i*间距) : 0;
            var velocity = v.scale((tail-head)*release.回弹()).add(release.压入().scale(Math.max(head,tail)));
            前位置[i] = 当前位置[i].subtract(velocity.scale(1.0/子步));
        }
    }

    public void 推进(Vec3 anchor, 碰撞场景 world) {
        // 挂点移动时立即唤醒。静止时偶尔复查支撑物是否被移走。
        if (固定 && 静止 >= 入眠刻数 && 当前位置[0].distanceToSqr(anchor)<1e-8) {
            if (++休眠 < 复查间隔) return;
        }
        休眠 = 0;
        System.arraycopy(当前位置,0,上帧,0,末+1);
        int first = 固定 ? 1 : 0;
        for (int step=1; step<=子步; step++) {
            if (固定) 当前位置[0] = 上帧[0].lerp(anchor,(double)step/子步);
            for (int i=first; i<=末; i++) {
                var pos = 当前位置[i];
                var v = pos.subtract(前位置[i]).scale(阻尼);
                前位置[i] = pos;
                当前位置[i] = pos.add(v).add(0,-重力/(子步*子步),0);
            }
            for (int pass=0; pass<迭代; pass++) {
                for (int i=末; i>0; i--) 约束(i);
                for (int i=1; i<=末; i++) 约束(i);
            }
            for (int i=first; i<=末; i++) {
                var old = 前位置[i];
                var next = i>0 ? 限长(当前位置[i-1],当前位置[i]) : 当前位置[i];
                // 既约束节点的运动轨迹，也约束这一刻相邻两点的连线，防止从拐角抄近路。
                var clipped = 截止(world,old,next);
                if (i>0) {
                    var parent = 当前位置[i-1];
                    clipped = 截止(world,parent,限长(parent,clipped));
                }
                if (clipped != next) 前位置[i] = clipped;
                当前位置[i] = clipped;
            }
        }
        for (int i=0; i<=末; i++) {
            if (上帧[i].distanceToSqr(当前位置[i])>1e-7) {
                静止=0;
                return;
            }
        }
        静止 = Math.min(入眠刻数,静止+1);
    }

    private Vec3 截止(碰撞场景 world,Vec3 a,Vec3 b) {
        var box = world.首个(a,b).orElse(null);
        if (box == null) return b;
        var hit = box.clip(a,b).orElse(null);
        if (hit == null) return b;
        if (a.y>=box.maxY && Math.abs(hit.y-box.maxY)<1e-6) 触地 = true;
        var back = a.subtract(hit);
        double length = back.length();
        return length<=.002 ? a : hit.add(back.scale(.002/length));
    }

    private void 约束(int i) {
        var a = 当前位置[i-1];
        var b = 当前位置[i];
        var delta = b.subtract(a);
        double span = delta.length();
        if (span < 1e-8) return;
        boolean pin = i==1 && 固定;
        var move = delta.scale((1-间距/span)*(pin ? 1 : .5));
        if (!pin) 当前位置[i-1] = a.add(move);
        当前位置[i] = b.subtract(move);
    }

    private Vec3 限长(Vec3 parent,Vec3 point) {
        if (parent.distanceToSqr(point)<=间距*间距) return point;
        return parent.add(point.subtract(parent).normalize().scale(间距));
    }

    public List<Vec3> 插值(double t) { return 插值(t,null); }

    /** 第一人称手部和旋转中的挂点按渲染帧采样，仍须遵守与整刻求解相同的长度约束。 */
    public List<Vec3> 插值(double t,Vec3 anchor) {
        var points = new ArrayList<Vec3>(末+1);
        points.add(固定 && anchor!=null ? anchor : 上帧[0].lerp(当前位置[0],t));
        for (int i=1; i<=末; i++) points.add(限长(points.getLast(),上帧[i].lerp(当前位置[i],t)));
        return points;
    }
}
