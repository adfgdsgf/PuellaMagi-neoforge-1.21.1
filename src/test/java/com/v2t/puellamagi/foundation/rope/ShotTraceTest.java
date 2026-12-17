package com.v2t.puellamagi.foundation.rope;
import com.v2t.puellamagi.foundation.physics.受拉材料;
import com.v2t.puellamagi.foundation.physics.可用功;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

public class ShotTraceTest {
    private final Vec3 axis=new Vec3(0,0,1);
    private record Result(boolean broken,double before,double after,double reach) {}
    private Result run(int n,double draw,double toughness) {
        double rest=3;
        var normal = new 张力(.84,.72,new 受拉材料.截面(new 受拉材料(.8,toughness),1));
        var recovery = normal.释放(.75);
        var source = new 可用功(2*n*normal.截面().弹性势能(.84,rest,Math.hypot(rest,draw)));
        double z=-draw,v=0,entry=0,exit=0,max=z;
        boolean broken=false;
        var prev=new double[2*n];
        for (int tick=0;tick<40;tick++) {
            var batch=new 联合张力();
            var rows=new ArrayList<联合张力.受载>();
            var moving=new 张力.端(axis.scale(z),axis.scale(v),1/1.134,1);
            if (!broken) {
                var spring = z<0 ? recovery : normal;
                var supply = z<0 ? new 联合张力.释放源(1,moving.速度(),moving.逆质量(),source) : null;
                for (int i=0;i<2*n;i++) {
                    var pin=new 张力.端(new Vec3(i%2==0?-rest:rest,0,0),Vec3.ZERO,0);
                    rows.add(batch.登记(spring.采样(pin,moving,List.of(),rest,List.of(),0,绳摆.静止),prev[i],0,supply));
                }
                batch.求解();
                var sum=Vec3.ZERO;
                for (int i=0;i<rows.size();i++) {
                    var change=rows.get(i).结果();
                    sum=sum.add(change.终点增速());
                    prev[i]=change.拉力();
                    if(change.断裂())broken=true;
                }
                if(z>=0 && entry==0)entry=v;
                if (z<0)assertFalse("broke on loading",broken);
                v+=sum.z;
                if(broken)exit=v;
            }
            z+=v;
            max=Math.max(max,z);
            if(v<=0)break;
            v*=.91;
        }
        return new Result(broken,entry,exit,max);
    }

    @Test public void 同一拉距下储能较少时回摆高速重绷后才冲破() {
        var slow = run(4,4,1);
        var fast = run(8,4,1);
        var tough = run(8,4,2);
        assertFalse(slow.broken);
        assertTrue(fast.broken);
        assertTrue(fast.before>slow.before);
        assertTrue(fast.after>0 && fast.after<fast.before);
        assertTrue(fast.reach>slow.reach);
        assertFalse(tough.broken);
        assertEquals(fast.before,tough.before,1e-8);
    }
}
