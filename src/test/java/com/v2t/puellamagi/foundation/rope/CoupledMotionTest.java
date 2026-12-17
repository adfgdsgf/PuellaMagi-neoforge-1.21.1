package com.v2t.puellamagi.foundation.rope;

import com.v2t.puellamagi.foundation.physics.受拉材料;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.*;

public class CoupledMotionTest {
    private static final double EPS = 1e-8;
    private static final Vec3 X = new Vec3(1,0,0);
    private static final Vec3 Y = new Vec3(0,1,0);
    private static final Vec3 Z = new Vec3(0,0,1);
    private static final 张力 SPRING = material(1,2);
    private static final 张力.端 A = end(1,Vec3.ZERO,1);
    private static final 张力.端 B = end(2,X.scale(2),1);
    private static final 张力.端 C = end(3,X.scale(4),1);

    private static 张力 material(double strands,double strength) {
        return new 张力(.84,.72,new 受拉材料.截面(new 受拉材料(strength,1),strands));
    }

    private static 张力.端 end(int id,Vec3 point,double inverseMass) {
        return new 张力.端(point,Vec3.ZERO,inverseMass,id);
    }

    private static 张力.约束 link(张力.端 a, 张力.端 b, double length) {
        return SPRING.采样(a,b,List.of(),length,List.of(),0,绳摆.静止);
    }

    // 手持线从上方甩动 A，水平输入与手持线的径向正交。
    private static 张力.约束 drive(Vec3 impulse) {
        return SPRING.采样(end(0,Y.scale(3),0),A,List.of(),3,List.of(),0,
                new 绳摆(impulse,impulse.length(),0,0));
    }

    private static Vec3 chain(boolean reverse, double slack) {
        var batch = new 联合张力();
        var lines = List.of(drive(X.scale(-.6)),link(A,B,2+slack),link(B,C,2));
        var tickets = (reverse ? lines.reversed() : lines).stream().map(l -> batch.登记(l,0)).toList();
        batch.求解();
        if (reverse) tickets = tickets.reversed();
        var head = tickets.getFirst().结果();
        var ab = tickets.get(1).结果();
        var bc = tickets.getLast().结果();
        return new Vec3(head.终点增速().x + ab.起点增速().x,
                ab.终点增速().x + bc.起点增速().x,bc.终点增速().x);
    }

    @Test public void 一端起甩同刻传到末端并且回馈起点() {
        var v = chain(false,0);
        assertTrue(v.toString(),v.x > -.6 && v.x < v.y && v.y < v.z && v.z < 0);
        assertEquals(-.6,v.x+v.y+v.z,EPS);
        assertTrue(v.lengthSqr() <= .36);
        assertEquals(0,v.distanceTo(chain(true,0)),EPS);
    }

    @Test public void 松线不提前拖动下一只() {
        assertEquals(new Vec3(-.6,0,0),chain(false,1));
    }

    @Test public void 只传伸长分量而且不能把后面生物推走() {
        for (var kick : List.of(X.scale(.5),Z.scale(.5))) {
            var batch = new 联合张力();
            batch.登记(drive(kick),0);
            var tail = batch.登记(link(A,B,2),0);
            batch.求解();
            assertEquals(0,tail.结果().终点增速().length(),EPS);
        }
    }

    @Test public void 末端越重则起点反作用越大() {
        double last = 0;
        for (double inv : new double[]{2,1,.25,0}) {
            var batch = new 联合张力();
            batch.登记(drive(X.scale(-.6)),0);
            var arm = batch.登记(link(A,end(2,B.位置(),inv),2),0);
            batch.求解();
            var pull = arm.结果();
            assertTrue(pull.起点增速().x > last);
            assertEquals(-inv*pull.起点增速().x,pull.终点增速().x,EPS);
            last = pull.起点增速().x;
        }
    }

    @Test public void 固定拐点改变传力方向() {
        var batch = new 联合张力();
        batch.登记(drive(X.scale(-.6)),0);
        var arm = batch.登记(SPRING.采样(A,end(2,X.add(Z),1),List.of(X),2,List.of(),0,绳摆.静止),0);
        batch.求解();
        assertTrue(arm.结果().终点增速().z<0);
        assertEquals(0,arm.结果().终点增速().x,EPS);
        assertEquals(arm.结果().起点增速().x,-arm.结果().终点增速().z,EPS);
    }

    @Test public void 传来的力也可过载断线() {
        var batch = new 联合张力();
        batch.登记(drive(X.scale(-.6)),0);
        var weak = batch.登记(material(1,.04).采样(A,B,List.of(),2,List.of(),0,绳摆.静止),0);
        batch.求解();
        assertTrue(weak.结果().断裂());
        assertEquals(.04,weak.结果().拉力(),EPS);
        assertTrue(weak.结果().终点增速().x<0);
        assertTrue(weak.结果().终点增速().x>-.04);
    }

    @Test public void 闭环和分叉共享动量且不受登记顺序影响() {
        var edges = List.of(drive(X.scale(-.6)),link(A,B,2),link(B,C,2),link(C,A,4));
        var expected = new java.util.HashMap<Integer,Vec3>();
        for (var order : List.of(edges,edges.reversed())) {
            var batch = new 联合张力();
            var tickets = order.stream().map(edge -> batch.登记(edge,0)).toList();
            batch.求解();
            var v = new java.util.HashMap<Integer,Vec3>();
            for (int i=0;i<order.size();i++)
                order.get(i).记录(tickets.get(i).结果(),(id,delta) -> v.merge(id,delta,Vec3::add));
            assertEquals(-.6,v.values().stream().mapToDouble(velocity -> velocity.x).sum(),EPS);
            assertTrue(v.values().stream().mapToDouble(Vec3::lengthSqr).sum()<.36);
            if (expected.isEmpty()) expected.putAll(v);
            else expected.forEach((id,value) -> assertEquals(0,value.distanceTo(v.get(id)),EPS));
        }
    }

    @Test public void 后排只能分到储能实际给出的冲量() {
        var supply = new com.v2t.puellamagi.foundation.physics.可用功(.005);
        for (int step=0;step<2;step++) {
            var batch = new 联合张力();
            var release = new 联合张力.释放源(1,Vec3.ZERO,1,supply);
            var anchor = end(0,X.scale(-3),0);
            var source = SPRING.释放(.75).采样(anchor,A,List.of(),2,List.of(),0,绳摆.静止);
            var arm = batch.登记(source,0,0,release);
            var chain = batch.登记(link(A,B,2),0);
            batch.求解();
            var first = arm.结果().终点增速().add(chain.结果().起点增速());
            var second = chain.结果().终点增速();
            assertEquals(step==0 ? -.1 : 0,first.x+second.x,EPS);
            if (step==0) assertTrue(second.x<0);
            else assertEquals(0,second.length(),EPS);
        }
    }

    @Test public void 自由放线不传力直到线长用尽() {
        var batch = new 联合张力();
        batch.登记(drive(X.scale(-.6)),0);
        var reserve = batch.登记(SPRING.采样(A,B,List.of(),2,List.of(),0,绳摆.静止,5),0);
        batch.求解();
        assertEquals(0,reserve.结果().拉力(),0);
        assertEquals(0,reserve.结果().终点增速().length(),0);
    }
}
