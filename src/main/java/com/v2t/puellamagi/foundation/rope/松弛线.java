package com.v2t.puellamagi.foundation.rope;

import com.v2t.puellamagi.foundation.geometry.碰撞场景;
import com.v2t.puellamagi.foundation.geometry.滑移碰撞;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** 断后只保留材料的长度约束。首点可固定，其余点按惯性运动。每次推进一游戏刻。 */
public final class 松弛线 {
    private static final int 子步 = 2, 迭代 = 5;
    private static final double 采样间距 = .14, 重力 = .08, 阻尼 = .96;
    private final Vec3[] 上帧, 当前位置, 前位置;
    private final int 末;
    private final double 间距, 半径;
    public enum 首端 { 挂点, 自由, 断口 }
    private final boolean 固定;
    private int 静止, 休眠;
    private boolean 触地, 已定位;
    private static final int 入眠刻数 = 10, 复查间隔 = 20;

    public boolean 已触地() { return 触地; }

    public 松弛线(List<Vec3> points, double length, 首端 start, 断裂运动 release) {
        this(points,length,start,release,0);
    }

    public 松弛线(List<Vec3> points, double length, 首端 start, 断裂运动 release, double radius) {
        半径 = radius;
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

    /** 断裂快照与渲染挂点可能位于同一碰撞体内外。先绕到原线离开该体的地方，
     * 再按材料里程重新布点；这次坐标变换不产生速度。 */
    private void 转接(Vec3 anchor, 碰撞场景 world) {
        if (!固定 || anchor.equals(当前位置[0])) return;
        var outside = new 滑移碰撞(world,半径).出口(anchor);
        var blocker = world.首个(outside,当前位置[0]).orElse(null);
        if (blocker == null || !blocker.contains(当前位置[0])) return;
        var bounds = blocker.inflate(半径);
        if (bounds.contains(outside)) return;
        int exit = 1;
        while (exit <= 末 && bounds.contains(当前位置[exit])) exit++;
        if (exit > 末) return;
        var bends = 绕线路径.求解(outside,当前位置[exit],List.of(),world.包含(bounds)).orElse(null);
        if (bends == null) return;
        var nodes = new ArrayList<Vec3>();
        nodes.add(anchor);
        if (!outside.equals(anchor)) nodes.add(outside);
        nodes.addAll(bends);
        for (int i=exit;i<=末;i++) nodes.add(当前位置[i]);
        var curve = new 弧长路径(nodes);
        double step = Math.min(间距,curve.长度()/末);
        for (int i=0;i<=末;i++) {
            var pos = curve.位置(step*i);
            前位置[i] = pos.add(前位置[i].subtract(当前位置[i]));
            当前位置[i] = pos;
        }
    }

    /** 首次绘制可能早于第一次物理步进，接地修正要同时作用于前后两帧。 */
    public void 定位(Vec3 anchor, 碰撞场景 world) {
        if (已定位) return;
        转接(anchor,world);
        var collision = new 滑移碰撞(world,半径);
        for (int i=固定 ? 1 : 0; i<=末; i++) {
            var position = collision.出口(当前位置[i]);
            if (i>0) position = collision.接续(当前位置[i-1],position,间距);
            前位置[i] = position.add(前位置[i].subtract(当前位置[i]));
            当前位置[i] = position;
        }
        System.arraycopy(当前位置,0,上帧,0,末+1);
        已定位 = true;
    }

    public void 推进(Vec3 anchor, 碰撞场景 world) {
        定位(anchor,world);
        // 挂点移动时立即唤醒。静止时偶尔复查支撑物是否被移走。
        if (固定 && 静止 >= 入眠刻数 && 当前位置[0].distanceToSqr(anchor)<1e-8) {
            if (++休眠 < 复查间隔) return;
        }
        休眠 = 0;
        var collision = new 滑移碰撞(world,半径);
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
                var next = 当前位置[i];
                // 既约束节点的运动轨迹，也约束这一刻相邻两点的连线，防止从拐角抄近路。
                var clipped = collision.滑动(old,next);
                if (clipped != next) 前位置[i] = clipped;
                if (i>0) clipped = collision.接续(当前位置[i-1],clipped,间距);
                当前位置[i] = clipped;
            }
        }
        触地 |= collision.已触地();
        for (int i=0; i<=末; i++) {
            if (上帧[i].distanceToSqr(当前位置[i])>1e-7) {
                静止=0;
                return;
            }
        }
        静止 = Math.min(入眠刻数,静止+1);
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

    public List<Vec3> 插值(double t) { return 插值(t,null); }

    /** 第一人称手部和旋转中的挂点按渲染帧采样，仍须遵守与整刻求解相同的长度约束。 */
    public List<Vec3> 插值(double t,Vec3 anchor) {
        var points = new ArrayList<Vec3>(末+1);
        points.add(固定 && anchor!=null ? anchor : 上帧[0].lerp(当前位置[0],t));
        for (int i=1; i<=末; i++) points.add(滑移碰撞.限长(points.getLast(),上帧[i].lerp(当前位置[i],t),间距));
        return points;
    }
}
