package com.v2t.puellamagi.foundation.rope;

import com.v2t.puellamagi.foundation.physics.*;
import com.v2t.puellamagi.foundation.geometry.碰撞场景;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;
import java.util.List;
import static org.junit.Assert.*;

public class ThreadCutTest {
    private static final Vec3 A=new Vec3(-2,1,0), B=new Vec3(2,1,0);
    private static final Vec3 Z=new Vec3(0,0,1);
    private static 绳材 rope(double strength,double modulus,double radius) {
        return new 绳材(new 受拉材料.截面(new 受拉材料(strength,.8,.1),1),
                radius,modulus,.04,.35,new 弹性碰撞(.75));
    }

    private static 接触切入 撞线(绳材 material,double speed,double length) {
        var path=受载路径.求解(A,B,List.of(),List.of(new 横向接触(0,1,false)),
                id->AABB.ofSize(new Vec3(0,1,.5),1,2,1),碰撞场景.空).orElseThrow();
        var sample=material.约束(.72).采样(new 张力.端(A,Vec3.ZERO,0),new 张力.端(B,Vec3.ZERO,0),
                path.支点(),length,path.受力().stream().map(pt->pt.侧压(Z.scale(speed),1)).toList(),0,绳摆.静止);
        var batch = new 联合张力();
        var ticket = batch.登记(sample,0);
        batch.求解();
        return ticket.结果().接触().getFirst().切入(material,30,1);
    }

    @Test public void 同一速度下普通线先断强而硬的细线切入() {
        assertEquals(0,撞线(rope(.8,.84,.025),2,4).功(),0);
        assertEquals(0,撞线(rope(.8,16,.025),2,4).功(),0);
        assertEquals(0,撞线(rope(8,.84,.025),2,4).功(),0);
        var steel = rope(8,16,.025);
        assertTrue(撞线(steel,2,4).功()>0);
        assertEquals(0,撞线(steel,2,8).功(),0);
        assertEquals(0,撞线(steel,-2,4).功(),0);
        assertEquals(0,撞线(steel,0,4).功(),0);
        assertEquals(0,撞线(rope(8,16,.2),2,4).功(),0);
    }

    @Test public void 无持续压力不能靠速度触发且断线只算已传冲量() {
        assertEquals(0,接触切入.计算(.05,30,1.5,100,10,1).功(),0);
        assertEquals(0,接触切入.计算(.05,30,3,100,0,1).功(),0);
        var full=接触切入.计算(.05,30,3,1,1,1);
        var part=接触切入.计算(.05,30,3,1,.2,1);
        assertTrue(part.功()>0 && full.功()>part.功() && full.功()<=.5);
        assertTrue(接触切入.计算(.05,30,3,2,1,1).功()>full.功());
    }

    @Test public void 随动线只取相对压入不把平移或滑过当切割() {
        var line=List.of(A,B);
        var box=AABB.ofSize(new Vec3(0,1,.5),1,2,1);
        var delta=Z.scale(2);
        assertTrue(随动接触.首次(line,line,box,Vec3.ZERO,.025).isEmpty());
        assertTrue(随动接触.首次(line,line,box,new Vec3(4,0,0),.025).isEmpty());
        var before=List.of(A.add(delta),B.add(delta));
        var hit=随动接触.首次(line,line,box,delta,.025).orElseThrow();
        var moved=随动接触.首次(before,line,box,Vec3.ZERO,.025).orElseThrow();
        assertTrue(随动接触.首次(before,line,box,delta.reverse(),.025).isEmpty());
        assertEquals(hit,moved);
        var steel=rope(8,16,.025);
        var batch=new 联合张力();
        var sample=hit.采样(steel.约束(.72),4,1,1);
        var ticket=batch.登记(sample,0,hit.时刻());
        batch.求解();
        var c=ticket.结果().接触().getFirst();
        assertTrue(c.切入(steel,30,1).功()>0);
    }
}
