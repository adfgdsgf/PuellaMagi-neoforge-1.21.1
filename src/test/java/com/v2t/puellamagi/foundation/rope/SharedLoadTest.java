package com.v2t.puellamagi.foundation.rope;

import com.v2t.puellamagi.foundation.geometry.碰撞场景;
import com.v2t.puellamagi.foundation.physics.受拉材料;
import com.v2t.puellamagi.foundation.physics.质量属性;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;
import java.util.List;
import java.util.ArrayList;

import static org.junit.Assert.*;

public class SharedLoadTest {
    private static final double EPS = 1e-8;
    private static final Vec3 X = new Vec3(1,0,0), Z = new Vec3(0,0,1);
    private static final 张力.端 A = new 张力.端(new Vec3(-3,1,0),Vec3.ZERO,0);
    private static final 张力.端 B = new 张力.端(new Vec3(3,1,0),Vec3.ZERO,0);

    private static 张力 spring(int strands, double strength) {
        return new 张力(.84,.72,new 受拉材料.截面(new 受拉材料(strength),strands));
    }

    private static 张力.约束 contact(int id, double z, double speed, int strands, double strength) {
        return contact(id,z,speed,strands,strength,质量属性.标准方块);
    }

    private static 张力.约束 contact(int id,double z,double speed,int strands,double strength,质量属性 mass) {
        var box = AABB.ofSize(new Vec3(0,1,z),1,2,1);
        var path = 受载路径.求解(A.位置(),B.位置(),List.of(),List.of(new 横向接触(0,id,false)),i->box,碰撞场景.空).orElseThrow();
        var loads = path.受力().stream().map(pt -> pt.侧压(Z.scale(speed),mass.逆质量())).toList();
        return spring(strands,strength).采样(A,B,path.支点(),6,loads,0,绳摆.静止);
    }

    @Test public void 同一物体越快冲断线相对损速越小且仍扣除真实冲量() {
        double previous = 1;
        for (double speed : new double[]{2,3,4,5,8,20}) {
            var batch = new 联合张力();
            var load = batch.登记(contact(1,speed-.5,speed,1,.8),0);
            batch.求解();
            var result = load.结果();
            assertTrue(result.断裂());
            double fraction = -result.侧向增速().getFirst().z / speed;
            assertTrue(fraction > 0 && fraction < previous);
            previous = fraction;
        }
        assertTrue(previous < .001);
    }

    @Test public void 擦过线的切向速度不计入断裂负荷() {
        var box = AABB.ofSize(new Vec3(0,1,0),1,2,1);
        var path = 受载路径.求解(A.位置(),B.位置(),List.of(),List.of(new 横向接触(0,1,false)),i->box,碰撞场景.空).orElseThrow();
        for (double sideways : new double[]{0,20}) {
            var velocity = new Vec3(sideways,0,.5);
            var loads = path.受力().stream().map(pt -> pt.侧压(velocity,1)).toList();
            var result = spring(1,.8).求解(A,B,path.支点(),6,loads,0,绳摆.静止);
            assertFalse(result.断裂());
            assertEquals(contact(1,0,.5,1,.8).单独求解().拉力(),result.拉力(),EPS);
        }
    }

    private record Trial(double 弯曲, double 峰值, double 速度) {}

    private static Trial hit(double speed, int count, int strands) {
        double v=speed, z=-.5, previous=0, peak=0;
        for (int tick=0;v>0 && tick<40;tick++) {
            z+=v;
            var batch = new 联合张力();
            var lines = new ArrayList<联合张力.受载>();
            for (int i=0;i<count;i++) lines.add(batch.登记(contact(1,z,v,strands,.8),previous));
            batch.求解();
            for (var line:lines) {
                var result = line.结果();
                assertFalse(result.断裂());
                previous = result.拉力();
                peak = Math.max(peak,previous/strands);
                v += result.侧向增速().getFirst().z;
            }
        }
        assertTrue(v<=0);
        return new Trial(z+.5,peak,v);
    }

    @Test public void 同速下独立线与同截面并股分担一致() {
        var one=hit(1,1,1);
        var four=hit(1,4,1);
        var bundle=hit(1,1,4);
        assertTrue(four.弯曲 < one.弯曲 && four.峰值 < one.峰值);
        assertEquals(bundle.弯曲,four.弯曲,EPS);
        assertEquals(bundle.峰值,four.峰值,EPS);
        assertEquals(bundle.速度,four.速度,EPS);
    }

    @Test public void 反推不会随重复架线无限放大() {
        for (int n : new int[]{1,4,8,32,128}) {
            var trial=hit(1.5,n,1);
            assertTrue(Math.abs(trial.速度)<1.5);
        }
    }

    @Test public void 弱线断前的冲量只计一次且后段按剩余速度求解() {
        var sample=contact(1,.5,1,1,.8);
        var reference = new 联合张力();
        var half=reference.登记(sample,0);
        reference.登记(sample,0);
        reference.求解();
        double threshold = half.结果().拉力()/2;
        double early = half.结果().侧向增速().getFirst().z/8;
        assertTrue(early < 0);
        for (boolean reverse : new boolean[]{false,true}) {
            var batch = new 联合张力();
            var weak=contact(1,.5,1,1,threshold);
            var first=batch.登记(reverse?weak:sample,0);
            var second=batch.登记(reverse?sample:weak,0);
            batch.求解();
            var broken=(reverse?first:second).结果();
            var surviving=(reverse?second:first).结果();
            assertTrue(broken.断裂());
            assertFalse(surviving.断裂());
            assertEquals(early,broken.侧向增速().getFirst().z,EPS);
            var rest = contact(1,.5,1+2*early,1,.8).单独求解();
            assertEquals(rest.拉力(),surviving.拉力(),EPS);
            assertEquals(early+.5*rest.侧向增速().getFirst().z,surviving.侧向增速().getFirst().z,EPS);
            assertTrue(surviving.拉力() < sample.单独求解().拉力());
        }
    }

    private 张力.约束 end(int id,Vec3 axis,double length) {
        var a = new 张力.端(Vec3.ZERO,new Vec3(.3,0,.3),1,id);
        var b = new 张力.端(axis.scale(-5),Vec3.ZERO,0);
        return spring(1,1).采样(a,b,List.of(),length,List.of(),0,绳摆.静止);
    }

    @Test public void 正交松弛和其他实体不分走承载() {
        var batch = new 联合张力();
        var primary=end(1,X,4);
        var ticket=batch.登记(primary,0);
        batch.登记(end(1,Z,4),0);
        batch.登记(end(1,X,6),0);
        batch.登记(end(2,X,4),0);
        batch.求解();
        assertEquals(primary.单独求解().拉力(),ticket.结果().拉力(),EPS);
    }

    @Test public void 正交方向的后续接触不改变已有作用时间() {
        var batch = new 联合张力();
        var x = end(1,X,4);
        var initial = batch.登记(x,0);
        batch.登记(end(1,Z,4),0,.75);
        batch.求解();
        assertEquals(x.单独求解().起点增速().x,initial.结果().起点增速().x,EPS);
    }

    @Test public void 后排只接到前排断裂减速之后的目标() {
        var sample=contact(1,.5,1,1,.8);
        double limit = sample.单独求解().拉力()/2;
        var first = contact(1,.5,1,1,limit);
        var batch = new 联合张力();
        var back = batch.登记(sample,0,.75);
        var front = batch.登记(first,0,0);
        batch.求解();
        assertTrue(front.结果().断裂());
        double v = 1 + front.结果().侧向增速().getFirst().z;
        assertTrue(v<1 && v>0);
        var residual = contact(1,.5,v,1,.8).单独求解();
        assertEquals(residual.拉力(),back.结果().拉力(),EPS);
        assertEquals(residual.侧向增速().getFirst().z*.25,back.结果().侧向增速().getFirst().z,EPS);
    }

    @Test public void 刻末才接触没有提前的冲量() {
        var batch = new 联合张力();
        var sample = contact(1,.5,1,1,.8);
        batch.登记(sample,0);
        var last = batch.登记(sample,0,1);
        batch.求解();
        assertEquals(0,last.结果().侧向增速().getFirst().length(),EPS);
    }

    @Test public void 前排和后排按相对扫速登记首触() {
        for (double z : new double[]{0,.5}) {
            Vec3 a=A.位置().add(0,0,z), b=B.位置().add(0,0,z);
            var scan = new 接触跟踪(受载路径.空载(a,b,List.of()),4);
            var span = scan.跨段(0,new 横向接触.跨段(a,b));
            span.采集(1,AABB.ofSize(new Vec3(0,1,1),1,2,1),Z.scale(2));
            var contacts=scan.选取(16);
            assertEquals(1,contacts.size());
            assertEquals((.5+z)/2,scan.首触(contacts),EPS);
        }
    }

    @Test public void 先后接触仅共享当刻有效的支撑() {
        var batch=new 联合张力();
        var sample=contact(1,.5,1,1,.8);
        var early=batch.登记(sample,0);
        batch.求解();
        var both=batch.登记(sample,early.结果().拉力());
        batch.登记(sample,0);
        batch.求解();
        var last=batch.登记(sample,both.结果().拉力());
        batch.求解();
        assertTrue(early.结果().拉力()>both.结果().拉力());
        assertEquals(early.结果().拉力(),last.结果().拉力(),EPS);
    }

    private record Impact(double depth, double speed, boolean broken) {}
    private static Impact runImpact(质量属性 mass, double strength) {
        double speed=.65, z=-.5, tension=0;
        for (int i=0;i<80 && speed>0;i++) {
            z+=speed;
            var batch=new 联合张力();
            var line=batch.登记(contact(1,z,speed,1,strength,mass),tension);
            batch.求解();
            var result=line.结果();
            speed+=result.侧向增速().getFirst().z;
            if(result.断裂()) return new Impact(z+.5,speed,true);
            tension=result.拉力();
        }
        return new Impact(z+.5,speed,false);
    }

    @Test public void 同速同接触轨迹对比原版兔子与劫掠兽的惯性() {
        var small=质量属性.盒(.4,.5,.4);
        var large=质量属性.盒(1.95,2.2,1.95);
        var a=runImpact(small,.8);
        var b=runImpact(large,.8);
        assertTrue(a.depth < b.depth);
        assertFalse(a.broken);
        assertFalse(b.broken);
        var light=runImpact(small,.4);
        var heavy=runImpact(large,.4);
        assertFalse(light.broken);
        assertTrue(heavy.broken);
        assertTrue(heavy.speed>0 && heavy.speed<.65);
        var weakLight=runImpact(small,.1);
        var weakHeavy=runImpact(large,.1);
        assertTrue(weakLight.broken && weakHeavy.broken);
        assertTrue(weakHeavy.speed>weakLight.speed);
    }
}
