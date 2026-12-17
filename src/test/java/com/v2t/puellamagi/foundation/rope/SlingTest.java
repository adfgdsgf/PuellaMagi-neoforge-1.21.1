package com.v2t.puellamagi.foundation.rope;

import com.v2t.puellamagi.foundation.physics.受拉材料;
import com.v2t.puellamagi.foundation.physics.可用功;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;
import java.util.List;
import static org.junit.Assert.*;

public class SlingTest {
    private static 张力.结果 加载(double length, double extension, double speed, double toughness) {
        var section = new 受拉材料.截面(new 受拉材料(.8,toughness),1);
        var line = new 张力(.84,.72,section);
        var fixed = new 张力.端(Vec3.ZERO,Vec3.ZERO,0);
        var hand = new 张力.端(new Vec3(length+extension,0,0),new Vec3(speed,0,0),0);
        return line.求解(fixed,hand,List.of(),length);
    }

    @Test public void 同等伸长按原长和韧性决定是否过载() {
        assertTrue(加载(4,4,0,1).断裂());
        assertFalse(加载(8,4,0,1).断裂());
        assertFalse(加载(4,4,0,1.2).断裂());
        assertTrue(加载(8,8,0,1).断裂());
    }

    @Test public void 同一位置快拉先断且松线不凭速度受力() {
        assertFalse(加载(16,4,.1,1).断裂());
        assertTrue(加载(16,4,20,1).断裂());
        assertEquals(0,加载(16,-1,20,1).拉力(),1e-8);
        assertFalse(加载(16,4,-20,1).断裂());
    }

    private static final List<Vec3> 支点 = List.of(new Vec3(-3,0,0),new Vec3(3,0,0));
    private static final Vec3 后方 = new Vec3(0,0,-3);

    @Test public void 连续多刻共享一次释放的功且保留切向惯性() {
        var source = new 可用功(2);
        var v = new Vec3(1,0,0);
        for (int i=0;i<10;i++) v = v.add(source.取用(v,new Vec3(0,0,1.5),1));
        assertEquals(1,v.x,1e-8);
        assertEquals(2,v.z,1e-8);
    }

    @Test public void 被动回摆只归还制动吸收的功且同刻反向也要折损() {
        var impulse = new Vec3(0,0,5);
        var start = new Vec3(1,0,-2);
        var direct = 可用功.回摆(.75);
        var v = start.add(direct.取用(start,impulse,1));
        assertEquals(1.5,v.z,1e-8);
        assertEquals(1,v.x,1e-8);
        assertEquals(0,direct.取用(v,impulse,1).length(),1e-8);
        var slow = 可用功.回摆(.75);
        var stopped = start.add(slow.取用(start,new Vec3(0,0,2),1));
        var back = stopped.add(slow.取用(stopped,impulse,1));
        assertEquals(0,v.distanceTo(back),1e-8);
    }

    private record 轨迹(double 峰速,double 越界) {}

    private static 轨迹 释放(int perSide,int strands,double draw) {
        var spring = new 张力(.84,.72,new 受拉材料.截面(new 受拉材料(2,1),strands)).释放(.75);
        var pos = new Vec3(0,0,-draw);
        var v = Vec3.ZERO;
        var guides = List.of(new Vec3(-3,1.6,0),new Vec3(3,1.6,0));
        double energy = 2*perSide*spring.截面().弹性势能(spring.弹性模量(),guides.getFirst().length(),pos.distanceTo(guides.getFirst()));
        var source = new 可用功(energy);
        var normal = new 张力(spring.弹性模量(),spring.限速(),spring.截面());
        boolean returning = true;
        double farthest = pos.z;
        double peak = 0;
        for (int t=0;t<60;t++) {
            if (pos.distanceTo(guides.getFirst()) <= guides.getFirst().length()) returning = false;
            var material = returning ? spring : normal;
            var batch = new 联合张力();
            var origin = returning ? new 联合张力.释放源(1,v,1/1.134,source) : null;
            var tickets = new java.util.ArrayList<联合张力.受载>();
            for (var guide : guides) for (int i=0;i<perSide;i++)
                tickets.add(batch.登记(material.采样(new 张力.端(guide,Vec3.ZERO,0),
                        new 张力.端(pos,v,1/1.134,1),List.of(),guide.length(),List.of(),0,绳摆.静止),0,0,origin));
            batch.求解();
            var sum = Vec3.ZERO;
            for (var ticket : tickets) {
                assertFalse(ticket.结果().断裂());
                sum = sum.add(ticket.结果().终点增速());
            }
            v = v.add(sum);
            peak = Math.max(peak,v.length());
            pos = pos.add(v);
            if (pos.y < 0) pos = new Vec3(0,0,pos.z);
            farthest = Math.max(farthest,pos.z);
            v = new Vec3(0,pos.y==0?0:(v.y-.08)*.98,v.z*(pos.y==0?.546:.91));
        }
        return new 轨迹(peak,farthest);
    }

    @Test public void 并联储能独立于布线笔数() {
        var two=释放(1,1,3.6);
        var four=释放(2,1,3.6);
        var eight=释放(4,1,3.6);
        var bundle=释放(1,4,3.6);
        assertTrue(释放(1,1,2).峰速 < two.峰速);
        assertTrue(释放(1,1,4).峰速 > two.峰速);
        assertEquals(bundle.峰速,eight.峰速,1e-6);
        assertTrue(two.峰速+1e-6 < four.峰速 && four.峰速+1e-6 < eight.峰速);
        assertTrue(two.越界+1e-6 < four.越界 && four.越界+1e-6 < eight.越界);
        assertEquals(bundle.越界,eight.越界,1e-6);
    }

    @Test public void 排布相同的击退与后退只看移动方向和支点() {
        assertTrue(弹射行程.两侧支撑(后方,new Vec3(0,0,-.01),支点));
        assertTrue(弹射行程.两侧支撑(后方,new Vec3(0,0,-20),支点));
        assertFalse(弹射行程.两侧支撑(后方,Vec3.ZERO,支点));
        assertFalse(弹射行程.两侧支撑(后方,后方,List.of(new Vec3(1,0,0),new Vec3(3,0,0))));
    }

    @Test public void 越过支点的松线重绷后能再次牵回() {
        var spring = new 张力(.84,.72,new 受拉材料.截面(new 受拉材料(.8,1),1));
        var guide = new 张力.端(支点.getFirst(),Vec3.ZERO,0);
        var slow = new Vec3(0,0,.1);
        var center = spring.求解(guide,new 张力.端(Vec3.ZERO,slow,1),List.of(),3.5);
        assertFalse(center.断裂());
        assertEquals(0,center.拉力(),0);
        var beyond = spring.求解(guide,new 张力.端(后方.reverse(),slow,1),List.of(),3.5);
        assertFalse(beyond.断裂());
        assertTrue(beyond.终点增速().z < 0);
        var fast = spring.求解(guide,new 张力.端(后方.reverse(),slow.scale(40),1),List.of(),3.5);
        assertTrue(fast.断裂());
    }

    @Test public void 回走和横移自由且后退随负荷连续衰减() {
        var pull = new Vec3(0,0,.5);
        var side = new Vec3(1,0,0);
        assertEquals(side,弹射行程.限制(side,pull));
        assertEquals(pull,弹射行程.限制(pull,pull));
        assertEquals(.75,弹射行程.限制(后方,pull).z/后方.z,1e-8);
        assertEquals(0,弹射行程.限制(后方,pull.scale(2)).length(),1e-8);
    }

    @Test public void 握持时抵住已作用的合力且有推力上限() {
        var v = new Vec3(.2,.1,.4);
        var axis = new Vec3(0,0,1);
        assertEquals(0,绳摆.平面牵拉(Vec3.ZERO,axis,v,1,1,2).add(v).length(),1e-8);
        assertEquals(.25,绳摆.平面牵拉(Vec3.ZERO,axis,v,.5,.5,2).length(),1e-8);
        assertTrue(绳摆.平面牵拉(new Vec3(0,-1,0),axis,v,1,1,2).z < 0);
    }

    @Test public void 悬空无外力连续回摆的速度与振幅逐次衰减() {
        for (int count : List.of(1,2,4)) {
            double half = 3.475;
            double inverse = 1/1.134;
            var line = new 张力(.84,.72,new 受拉材料.截面(new 受拉材料(2,1),1));
            var pos = new Vec3(0,0,-2.8);
            var velocity = Vec3.ZERO;
            var budget = new 可用功(2*count*line.截面().弹性势能(.84,half,Math.hypot(half,pos.z)));
            boolean returning = false;
            double[] prior = new double[count*2];
            double lastPeak = Double.POSITIVE_INFINITY, lastAmplitude = -pos.z, peak = 0;
            int turns = 0;
            for (int tick=0;tick<200 && turns<6;tick++) {
                var batch = new 联合张力();
                var moving = new 张力.端(pos,velocity,inverse,1);
                var spring = returning ? line : line.释放(.75);
                var source = returning ? null : new 联合张力.释放源(1,velocity,inverse,budget);
                var tickets = new java.util.ArrayList<联合张力.受载>();
                for (int i=0;i<prior.length;i++) {
                    var anchor = new 张力.端(new Vec3(i%2==0?-half:half,0,0),Vec3.ZERO,0);
                    var sample = spring.采样(anchor,moving,List.of(),half,List.of(),0,绳摆.静止);
                    tickets.add(batch.登记(sample,prior[i],0,source));
                }
                batch.求解();
                var next = velocity;
                for (int i=0;i<tickets.size();i++) {
                    var step = tickets.get(i).结果();
                    assertFalse(step.断裂());
                    prior[i] = step.拉力();
                    next = next.add(step.终点增速());
                }
                if (prior[0] == 0) returning = true;
                if (velocity.z*next.z < 0) {
                    assertTrue(peak > 0 && peak < lastPeak);
                    assertTrue(Math.abs(pos.z) < lastAmplitude);
                    lastPeak = peak;
                    lastAmplitude = Math.abs(pos.z);
                    peak = 0;
                    turns++;
                }
                velocity = next;
                peak = Math.max(peak,Math.abs(velocity.z));
                pos = pos.add(velocity);
            }
            assertEquals(6,turns);
        }
    }
}
