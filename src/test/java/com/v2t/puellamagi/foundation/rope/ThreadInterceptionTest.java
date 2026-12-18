package com.v2t.puellamagi.foundation.rope;

import com.v2t.puellamagi.foundation.physics.受拉材料;
import net.minecraft.world.phys.Vec3;
import com.v2t.puellamagi.foundation.physics.弹性碰撞;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static com.v2t.puellamagi.foundation.rope.RopeFixtures.rope;
import static org.junit.Assert.*;

public class ThreadInterceptionTest {
    private final 拦截场<String> field = new 拦截场<>();
    private final List<String> broken = new ArrayList<>();
    private static final Vec3 A = new Vec3(-1,0,0), B = new Vec3(1,0,0);
    private static final Vec3 from = new Vec3(0,0,-5), to = new Vec3(0,0,5);

    private static 承力线 line(List<Vec3> path, double tension) {
        return new 承力线(path,rope(.8),tension);
    }

    private double shoot(double strength) {
        return field.扫过(from,to,.1,strength,5,(id,hit) -> broken.add(id)).剩余();
    }

    private 拦截场.飞行结果 fire(Vec3 velocity,double mass) {
        return field.碰撞(from,to,velocity,.1,mass,(id,hit) -> broken.add(id)).orElseThrow();
    }

    private static 承力线 材料线(double strength,double modulus,double restitution) {
        var material = new 绳材(new 受拉材料.截面(new 受拉材料(strength),1),
                .025,modulus,.04,.35,new 弹性碰撞(restitution));
        return new 承力线(List.of(A,B),material,0);
    }

    @Test public void 弱线先断后强线只反弹剩余动能() {
        // 单位质量以速度 1 正撞，弱线吸收 .09，强线余功 1。
        for (boolean reverse : List.of(true,false)) {
            field.设置("first",材料线(reverse ? 1 : .3,1,1));
            field.设置("last",材料线(reverse ? .3 : 1,1,1));
            var response = fire(new Vec3(0,0,1),1);
            assertFalse(response.穿透());
            assertEquals(List.of(reverse ? "last" : "first"),broken);
            assertEquals(-Math.sqrt(2*.41*(1-.41)),response.速度().z,1e-9);
            assertEquals(0,shoot(3),0);
            field.移除("first");
            field.移除("last");
            broken.clear();
        }
    }

    @Test public void 不同刚度按承担的功混合回弹且与登记顺序无关() {
        var soft = 材料线(1,1,0);
        var hard = 材料线(1,3,1);
        var v = new Vec3(0,0,.5);
        for (boolean reverse : List.of(true,false)) {
            field.设置("a",reverse ? soft : hard);
            field.设置("b",reverse ? hard : soft);
            assertEquals(-.5*Math.sqrt(.75*(1-.125/(1+1.0/3))),fire(v,1).速度().z,1e-8);
            assertTrue(broken.isEmpty());
        }
    }

    @Test public void 同一伸长时刚度大的线先达到同一强度极限() {
        field.设置("soft",材料线(1,1,.8));
        field.设置("hard",材料线(1,3,.8));
        assertEquals(0,shoot(7),0);
        assertEquals(List.of("hard"),broken);
    }

    @Test public void 静线在最高恢复系数下也不放大正撞或斜撞速度() {
        for (double e : List.of(.0,.75,.9375,1.0)) {
            field.设置("line",材料线(1,1,e));
            for (double normal : List.of(.01,.3,.8,1.4)) {
                for (double side : List.of(0.,.25)) {
                    var start = new Vec3(0,0,-.126);
                    var v = new Vec3(side,0,normal);
                    var result = field.碰撞(start,start.add(v),v,.1,1,(id,hit)->fail()).orElseThrow();
                    assertFalse(result.穿透());
                    assertEquals(side,result.速度().x,1e-8);
                    assertTrue(result.速度().z <= 0 && -result.速度().z < normal);
                    assertTrue(result.速度().lengthSqr()<v.lengthSqr());
                }
            }
        }
    }

    @Test public void 正撞越接近极限回弹比例越低() {
        field.设置("a",line(List.of(A,B),0));
        double slow = fire(new Vec3(0,0,.4),1).速度().z;
        double fast = fire(new Vec3(0,0,1.2),1).速度().z;
        assertTrue(slow < 0 && fast < 0 && -fast/1.2 < -slow/.4);
        assertTrue(broken.isEmpty());
    }

    @Test public void 斜入射保留切向速度且不产生额外动能() {
        field.设置("a",line(List.of(A,B),0));
        var start = new Vec3(-.8,0,-1);
        var v = new Vec3(1.6,0,2);
        var result=field.碰撞(start,start.add(v),v,.1,.1,(id,hit)->fail()).orElseThrow();
        assertFalse(result.穿透());
        assertEquals(v.x,result.速度().x,1e-7);
        assertTrue(result.速度().z < 0);
        assertTrue(result.速度().lengthSqr() < v.lengthSqr());
    }

    @Test public void 穿断只消耗法向能量且不提前击断后方线() {
        var front = line(List.of(A,B),0);
        field.设置("front",front);
        field.设置("back",line(List.of(A.add(0,0,1),B.add(0,0,1)),0));
        var result=fire(new Vec3(0,0,2),1);
        assertTrue(result.穿透());
        assertEquals(List.of("front"),broken);
        assertTrue(result.速度().z>0);
        assertEquals(2-front.剩余功(front.截取(new Vec3(0,0,-.125),.1)),result.速度().lengthSqr()/2,1e-8);
    }

    @Test public void 同一速度时轻重目标的结局取决于线材和叠放() {
        var v=new Vec3(0,0,1.5);
        field.设置("a",line(List.of(A,B),0));
        assertFalse(fire(v,.125).穿透());
        assertTrue(fire(v,1).穿透());
        field.设置("b",line(List.of(A,B),0));
        field.设置("c",line(List.of(B,A),0));
        var stacked=fire(v,1);
        assertFalse(stacked.穿透());
        field.移除("b");
        field.设置("c",line(List.of(A,B,A),0));
        assertEquals(stacked.速度().z,fire(v,1).速度().z,1e-7);
    }

    @Test public void 连续扫掠只认真实线段并给出断点里程() {
        var thread=line(List.of(A,B),0);
        assertFalse(thread.相交(from.add(0,.2,0),to.add(0,.2,0),.1).isPresent());
        var hit=thread.相交(from,to,.1).orElseThrow();
        assertEquals(1,hit.里程(),1e-8);
        assertEquals(-.125,hit.位置().z,1e-8);
        assertTrue(thread.相交(from.add(1.1,0,0),to.add(1.1,0,0),.1).isPresent());
        assertTrue(thread.相交(from,from,.1).isEmpty());
    }

    @Test public void 反弹离开不再命中() {
        var thread=line(List.of(A,B),0);
        assertTrue(thread.相交(new Vec3(0,0,-.12),from,.1).isEmpty());
        assertEquals(0,thread.相交(new Vec3(0,0,-.12),to,.1).orElseThrow().时刻(),0);
    }

    @Test public void 既有张力占用承载余量() {
        field.设置("taut",line(List.of(A,B),.6));
        assertEquals(1,shoot(2),1e-8);
        assertEquals(List.of("taut"),broken);
        assertTrue(field.空());
    }

    @Test public void 同点并行分担与登记顺序无关() {
        for (var names : List.of(List.of("a","b"),List.of("b","a"))) {
            for (var name : names) field.设置(name,line(List.of(A,B),0));
            assertEquals(0,shoot(6),0);
            assertTrue(broken.isEmpty());
            assertEquals(1,shoot(9),1e-8);
            assertEquals(2,broken.size());
            assertTrue(field.空());
            broken.clear();
        }
    }

    @Test public void 较弱股提前断裂后只转交余力() {
        field.设置("strong",line(List.of(A,B),0));
        field.设置("weak",line(List.of(B,A),.6));
        assertEquals(0,shoot(4),0);
        assertEquals(List.of("weak"),broken);
        assertEquals(2,shoot(6),1e-8);
        assertEquals(List.of("weak","strong"),broken);
    }

    @Test public void 同一根线绕回原处也形成并股() {
        var folded=line(List.of(A,B,A),0);
        field.设置("fold",folded);
        assertEquals(0,shoot(7),0);
        assertTrue(broken.isEmpty());
        assertEquals(1,shoot(9),1e-8);
        assertEquals(List.of("fold"),broken);
    }

    @Test public void 细分和闭合接缝不会放大承力() {
        var p = new Vec3(0,0,-.125);
        var many=line(List.of(A,new Vec3(-.01,0,0),Vec3.ZERO,new Vec3(.01,0,0),B),0);
        assertEquals(1,接触跨度.测量(many.路径(),p,.125).股数());
        assertEquals(1,接触跨度.测量(List.of(Vec3.ZERO,A,new Vec3(0,1,0),B,Vec3.ZERO),p,.125).股数());
    }

    @Test public void 分开架设时按行进顺序独立断裂() {
        field.设置("far",line(List.of(A.add(0,0,1),B.add(0,0,1)),0));
        field.设置("near",line(List.of(A,B),0));
        assertEquals(0,shoot(6),0);
        assertEquals(List.of("near"),broken);
        assertEquals(1,shoot(5),1e-8);
        assertEquals(List.of("near","far"),broken);
    }

    @Test public void 等长的线折回撞击点才分担() {
        var local=line(List.of(A,B,A),0);
        var remote=line(List.of(A,B,B.add(0,2,0)),0);
        var v=new Vec3(0,0,1.5);
        field.设置("one",local);
        assertFalse(fire(v,1).穿透());
        field.设置("one",remote);
        assertTrue(fire(v,1).穿透());
    }

    @Test public void 绕同一圆周多次接缝和任意角度都按层数累计() {
        for (int n : List.of(1,2,5)) {
            var points=new ArrayList<Vec3>();
            for (int i=0;i<=64*n;i++) {
                double t=Math.TAU*i/64;
                points.add(new Vec3(Math.cos(t),0,Math.sin(t)));
            }
            for (int i : List.of(0,7,16,41)) {
                var at=points.get(i).scale(1.125);
                var load=接触跨度.测量(points,at,.125);
                assertEquals(n,load.股数());
                assertEquals(n*2,load.合计(),.01*n);
            }
        }
    }

    @Test public void 碰撞塑性功不参与反弹且只改变受击的实线() {
        var section = new 受拉材料.截面(new 受拉材料(2,.5,.5),1);
        var rope = new 绳材(section,.025,4,.04,.35,new 弹性碰撞(1));
        var history = new com.v2t.puellamagi.foundation.physics.拉伸曲线.历史();
        var live = new 承力线(List.of(A,B),rope,0,history);
        var untouched = new 承力线(List.of(A,B),rope,0);
        var contact = live.截取(Vec3.ZERO,.1);
        double initial = live.剩余功(contact);
        double energy = initial*.5;
        var field = new 拦截场<Integer>();
        field.设置(1,live);
        var velocity = new Vec3(0,0,Math.sqrt(2*energy));
        var result = field.碰撞(from,to,velocity,.1,1,(k,h)->fail("subcritical")).orElseThrow();
        assertFalse(result.穿透());
        assertTrue(history.永久应变()>0);
        double lost = initial-live.剩余功(contact);
        assertTrue(lost>0);
        assertTrue(.5*result.速度().lengthSqr()<=energy-lost+1e-9);
        assertEquals(initial,untouched.剩余功(contact),1e-10);
        assertEquals(initial-lost,new 承力线(List.of(A,B),rope,0,history).剩余功(contact),1e-10);
    }
}
