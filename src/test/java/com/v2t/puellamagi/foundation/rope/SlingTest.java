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

    private record 轨迹(double 峰速,double 越界) {}

    private static 轨迹 释放(int perSide,int strands,double draw) {
        var spring = new 张力(.84,.72,new 受拉材料.截面(new 受拉材料(2,1),strands)).释放(.75);
        var pos = new Vec3(0,0,-draw);
        var v = Vec3.ZERO;
        var shot = new 弹射行程(pos);
        var guides = List.of(new Vec3(-3,1.6,0),new Vec3(3,1.6,0));
        double energy = 2*perSide*spring.截面().弹性势能(spring.弹性模量(),guides.getFirst().length(),pos.distanceTo(guides.getFirst()));
        var source = new 可用功(energy);
        boolean held = true;
        double peak = 0;
        for (int t=0;t<60;t++) {
            if (held) {
                var batch = new 联合张力();
                var tickets = new java.util.ArrayList<联合张力.受载>();
                for (var guide : guides) for (int i=0;i<perSide;i++)
                    tickets.add(batch.登记(spring.采样(new 张力.端(guide,Vec3.ZERO,0),
                            new 张力.端(pos,v,1/1.134,1),List.of(),guide.length(),List.of(),0,绳摆.静止),0));
                batch.求解();
                var sum = Vec3.ZERO;
                for (var ticket : tickets) {
                    assertFalse(ticket.结果().断裂());
                    sum = sum.add(ticket.结果().终点增速());
                }
                v = v.add(source.取用(v,sum,1/1.134));
            }
            peak = Math.max(peak,v.length());
            pos = pos.add(v);
            if (pos.y < 0) pos = new Vec3(0,0,pos.z);
            if (held && shot.脱离(pos,guides,false,.12)) held=false;
            v = new Vec3(0,pos.y==0?0:(v.y-.08)*.98,v.z*(pos.y==0?.546:.91));
        }
        return new 轨迹(peak,pos.z);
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

    @Test public void 正中过线才脱离() {
        var shot = new 弹射行程(后方);
        assertFalse(shot.脱离(后方,支点,false,.1));
        assertFalse(shot.脱离(后方.scale(.3),支点,true,.1));
        assertTrue(shot.脱离(Vec3.ZERO,支点,true,.1));
    }

    @Test public void 一步跨过斜向支点不会错失脱离() {
        var start = new Vec3(1,1,-1);
        var guides = List.of(new Vec3(-2,0,-2),new Vec3(2,2,2));
        assertTrue(new 弹射行程(start).脱离(start.add(-3,0,3),guides,true,.1));
    }

    @Test public void 松手时仍向外移动不会提早脱线() {
        var shot = new 弹射行程(后方);
        assertFalse(shot.脱离(后方.scale(1.2),支点,false,.1));
        assertFalse(shot.脱离(后方,支点,false,.1));
        assertTrue(shot.脱离(后方.scale(-.1),支点,false,.1));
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
}
