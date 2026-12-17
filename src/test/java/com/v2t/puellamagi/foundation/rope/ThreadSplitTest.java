package com.v2t.puellamagi.foundation.rope;

import com.v2t.puellamagi.foundation.physics.受拉材料;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;
import java.util.List;
import static org.junit.Assert.*;

public class ThreadSplitTest {
    private final Vec3 a=Vec3.ZERO, b=new Vec3(2,0,0), c=new Vec3(2,0,4);
    private final 弧长路径 path=new 弧长路径(List.of(a,b,c));

    @Test public void 先分成两段再判支撑() {
        var parts=线体分割.切开(path.长度(),List.of(3.));
        assertEquals(List.of(new 线体分割.片段(0,3,false,true),new 线体分割.片段(3,6,true,false)),parts);
        assertEquals(path.长度(),parts.stream().mapToDouble(线体分割.片段::长度).sum(),1e-12);
        var loose=线体分割.断开(List.of(a,b,c),List.of(3.));
        assertEquals(线体分割.原端.起点,loose.getFirst().继承());
        assertEquals(线体分割.原端.终点,loose.getLast().继承());
        assertEquals(List.of(a,b,new Vec3(2,0,1)),loose.getFirst().路径());
        assertEquals(List.of(c,new Vec3(2,0,1)),loose.getLast().路径());
    }

    @Test public void 顶点端点与相邻断口没有反向或零长残线() {
        var parts=线体分割.切开(6,List.of(0.,2.,2.,2.02,6.));
        assertEquals(3,parts.size());
        assertTrue(parts.stream().allMatch(p -> p.起端断开() && p.止端断开()));
        var rest=线体分割.断开(List.of(a,b,c),List.of(0.,2.,2.,2.02,6.));
        assertEquals(3,rest.size());
        assertTrue(rest.stream().allMatch(p -> p.继承()==线体分割.原端.无 && p.占比()>0));
    }

    @Test public void 一笔折返同时穿断两处留下三段() {
        var thread = new 承力线(List.of(a,b,a),new 受拉材料.截面(new 受拉材料(1,1),1),.025,0);
        var hit = thread.相交(new Vec3(1,0,-1),new Vec3(1,0,1),.1).orElseThrow();
        var result=thread.断开(hit,.1);
        assertEquals(3,result.size());
        assertEquals(线体分割.原端.无,result.get(1).继承());
        assertEquals(.5,result.get(1).占比(),1e-9);
        assertEquals(1,result.stream().mapToDouble(线体分割.残段::占比).sum(),1e-9);
    }

    @Test public void 同一处细分不会增加断点() {
        var thread=new 承力线(List.of(a,a,b.scale(.5),b),new 受拉材料.截面(new 受拉材料(1,1),1),.025,0);
        var hit=thread.相交(new Vec3(1,0,-1),new Vec3(1,0,1),.1).orElseThrow();
        assertEquals(2,thread.断开(hit,.1).size());
    }
}
