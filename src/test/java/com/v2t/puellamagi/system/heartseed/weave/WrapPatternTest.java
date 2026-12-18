package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.foundation.energy.转换效率;
import com.v2t.puellamagi.foundation.rope.线体分割;
import com.v2t.puellamagi.foundation.rope.断裂运动;
import com.v2t.puellamagi.foundation.rope.承力线;
import com.v2t.puellamagi.foundation.physics.受拉材料;
import com.v2t.puellamagi.core.network.packets.c2s.环绕方案包;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.util.Collections;
import java.util.List;

import static com.v2t.puellamagi.foundation.rope.RopeFixtures.rope;
import static org.junit.Assert.*;

public class WrapPatternTest {
    private static 环绕图.定位 point(double u) { return 环绕图.定位.取(u,.5); }
    private static final 环绕图.笔画 loop=new 环绕图.笔画(List.of(point(0),point(.25),point(.5),point(.75),point(1)));

    @Test public void 跨缝按短弧跟随身体朝向() {
        var part=new 环绕图.笔画(List.of(point(.875),point(.125)));
        assertEquals(Math.PI/2,part.长度(1,2),1e-8);
        var points=环绕线组.布置(new 环绕图(List.of(part)),1,2,.05).各笔().getFirst().展开(Vec3.ZERO,1,2,Math.PI/2);
        assertTrue(points.stream().allMatch(p -> p.x<0 && Math.abs(p.y-1)<1e-8));
        assertEquals(0,points.getFirst().z+points.getLast().z,1e-8);
    }

    @Test public void 分笔前后总用量不变() {
        var a=new 环绕图.笔画(loop.点().subList(0,3));
        var b=new 环绕图.笔画(loop.点().subList(2,5));
        assertEquals(loop.长度(.5,2),new 环绕图(List.of(a,b)).总长(.5,2),1e-9);
    }

    @Test public void 大量重叠线可以保存且往返不去重() {
        var pattern=new 环绕图(Collections.nCopies(160,loop));
        var plans=new 环绕方案(1,List.of(环绕图.空,pattern,环绕图.空));
        var buf=new FriendlyByteBuf(Unpooled.buffer());
        try {
            new 环绕方案包(plans).encode(buf);
            assertEquals(plans,环绕方案包.decode(buf).方案());
            assertEquals(160*Math.PI,pattern.总长(.5,1.8),1e-6);
        } finally { buf.release(); }
    }

    @Test public void 数据边界按实际载荷校验() {
        assertThrows(IllegalArgumentException.class,()->环绕图.解码(new int[]{Integer.MAX_VALUE,1,2}));
        assertThrows(IllegalArgumentException.class,()->环绕图.解码(new int[]{2,-1,2}));
        assertThrows(IllegalArgumentException.class,()->环绕图.解码(new int[]{2,1,1}));
    }

    @Test public void 替换方案时只扣其他技能占用() {
        var budget=布线余量.计算(100,40,16,8,4,转换效率.无损);
        assertEquals(36,budget.可用(),0);
        assertEquals(48,budget.上限(),0);
        assertEquals(布线余量.状况.可布设,budget.判定(36));
        assertEquals(布线余量.状况.暂占,budget.判定(36.01));
        assertEquals(布线余量.状况.超限,budget.判定(48.01));
    }

    @Test public void 独立连线断开一根保留其它编号和锚点() {
        var anchor=new com.v2t.puellamagi.system.heartseed.weave.anchor.方块锚点(
                net.minecraft.core.BlockPos.ZERO,Vec3.ZERO,new Vec3(0,1,0));
        var a=new 连线(1,java.util.Optional.of(anchor),anchor,4,ThreadFixtures.线(1,1));
        var b=new 连线(2,java.util.Optional.empty(),anchor,5,ThreadFixtures.线(1,1));
        var state=丝线.准备(1).更新(a).更新(b);
        assertTrue(state.手持());
        assertEquals(List.of(b),state.松开(java.util.Set.of(1)).连接());
        assertEquals(List.of(a),state.松开(java.util.Set.of(2)).连接());
        assertEquals(2,state.连接().size());
        var pulled = new 连线(1,a.线根(),anchor,3,ThreadFixtures.线(1,1));
        assertEquals(List.of(pulled,b),state.更新(pulled).连接());
        assertTrue(state.更新(pulled).手持());
        var parked = state.停操();
        assertFalse(parked.在场());
        assertEquals(List.of(a),parked.连接());
        assertEquals(state.松开(java.util.Set.of(2)),parked.开始(1));
        assertEquals(丝线.收回,丝线.准备(1).更新(b).停操());
    }

    @Test public void 断头继承原端跨缝不改变图稿() {
        var source=new 环绕图.笔画(List.of(point(.79),point(.97),point(.12),point(.29)));
        var path=布置(source).展开(Vec3.ZERO,.51,1.8,0);
        var line=new 承力线(path,rope(1),0);
        var hit=line.相交(new Vec3(0,.9,1),new Vec3(0,.9,0),.09).orElseThrow();
        var split = 悬丝.约束.环绕(布置(source)).分配(line.断开(hit,.09),1,10,断裂运动.静止);
        assertEquals(1,split.挂住().size());
        assertEquals(1,split.脱落().size());
        assertEquals(布置(source).挂点(),split.挂住().getFirst().固定());
        assertFalse(split.脱落().getFirst().双断口());
        assertEquals(path.getLast(),split.脱落().getFirst().路径().getFirst());
        assertEquals(4,source.点().size());
    }

    @Test public void 回到起点不产生第二个挂点且断口位置决定剩余长度() {
        var ends = 悬丝.约束.环绕(new 环绕线组.线(布置(loop).局部(),8));
        var path = List.of(Vec3.ZERO,new Vec3(4,0,0),Vec3.ZERO);
        var pieces = 线体分割.断开(path,List.of(2.0));
        var split = ends.分配(pieces,1,4,断裂运动.静止);
        assertEquals(1,split.挂住().size());
        assertEquals(2,split.挂住().getFirst().线长(),1e-8);
        assertEquals(1,split.脱落().size());
        assertFalse(split.脱落().getFirst().双断口());
        assertTrue(ends.分配(线体分割.断开(path,List.of(0.)),1,4,断裂运动.静止).挂住().isEmpty());
        var paired = new 丝线快照(java.util.Optional.of(Vec3.ZERO),java.util.Optional.of(Vec3.ZERO),0,List.of(),8,8,.1,0);
        var suspended = 悬丝.约束.连线(paired,paired.目标长度()).分配(pieces,1,4,断裂运动.静止);
        assertEquals(2,suspended.挂住().size());
        assertTrue(suspended.脱落().isEmpty());
    }

    @Test public void 五圈连画与分画在相同截面下保留不同的原端() {
        for (int loops : new int[]{1,5}) {
            var points = java.util.stream.IntStream.rangeClosed(0,4*loops).mapToObj(i -> point(-.5+i*.25)).toList();
            var stroke = new 环绕图.笔画(points);
            var path = 布置(stroke).展开(Vec3.ZERO,.51,1.8,0);
            var material = new 受拉材料.截面(new 受拉材料(1),1);
            var line = new 承力线(path,rope(material,.025),0);
            var hit = line.相交(new Vec3(0,.9,1),new Vec3(0,.9,0),.09).orElseThrow();
            assertEquals(loops,line.截取(hit.截面中心(),.09).面积(),1e-7);
            var parts = line.断开(hit,.09);
            int count = 5/loops;
            assertEquals(loops+1,parts.size());
            assertEquals(loops==1 ? 0 : 4,count*parts.stream().filter(r -> r.继承()==线体分割.原端.无).count());
            var split = 悬丝.约束.环绕(布置(stroke)).分配(parts,1,10,断裂运动.静止);
            assertEquals(loops==1 ? 5 : 1,count*split.挂住().size());
            assertEquals(5,count*split.脱落().size());
            assertEquals(loops-1,split.脱落().stream().filter(悬丝.落段::双断口).count());
            assertEquals(Math.PI*.51,split.挂住().getFirst().线长(),.015);
        }
    }

    private static 环绕线组.线 布置(环绕图.笔画 stroke) {
        return 环绕线组.布置(new 环绕图(List.of(stroke)),.51,1.8,.05).各笔().getFirst();
    }

    @Test public void 实际线径同时决定层间距与可击中的股数() {
        for (double diameter : new double[]{.025,.05,.09}) {
            var draft = new 环绕图(java.util.Collections.nCopies(5,loop));
            var arranged = 环绕线组.布置(draft,.51,1.8,diameter);
            var field = new com.v2t.puellamagi.foundation.rope.拦截场<Integer>();
            for (int i=0;i<5;i++) {
                var path = arranged.各笔().get(i).展开(Vec3.ZERO,.51,1.8,0);
                for (var pos : path) assertEquals(.9+(i-2)*diameter,pos.y,1e-8);
                field.设置(i,new 承力线(path,rope(new 受拉材料.截面(new 受拉材料(1),1),diameter*.5),0));
            }
            var start = new Vec3(0,.9,1);
            var end = new Vec3(0,.9,0);
            var cuts = new java.util.ArrayList<Integer>();
            assertEquals(0,field.扫过(start,end,diameter*2,4,1,(i,h)->cuts.add(i)).剩余(),1e-8);
            assertTrue(cuts.isEmpty());
            assertEquals(2,field.扫过(start,end,.001,3,1,(i,h)->cuts.add(i)).剩余(),1e-8);
            assertEquals(List.of(2),cuts);
        }
    }

    @Test public void 连画五圈与分笔五圈正面承载一致() {
        var points = java.util.stream.IntStream.rangeClosed(0,20).mapToObj(i -> point(-.5+i*.25)).toList();
        var stroke = new 环绕图.笔画(points);
        var path = 布置(stroke).展开(Vec3.ZERO,.51,1.8,0);
        var line = new 承力线(path,rope(1),0);
        var start = new Vec3(0,.9,1);
        var end = new Vec3(0,.9,0);
        for (double r : new double[]{.005,.11}) {
            var hit = line.相交(start,end,r).orElseThrow();
            assertEquals(r<.01 ? 1 : 5,line.截取(hit.截面中心(),r).面积(),1e-8);
            assertEquals(r<.01 ? 2 : 6,line.断开(hit,r).size());
        }
    }

    @Test public void 竖线沿周向排开且跨缝保持真实直径() {
        for (double offset : new double[]{0,.125,.97}) {
            var vertical = new 环绕图.笔画(List.of(环绕图.定位.取(offset,.15),环绕图.定位.取(offset,.85)));
            var draft = new 环绕图(Collections.nCopies(5,vertical));
            var layout = 环绕线组.布置(draft,.51,1.8,.05);
            Vec3 last = null;
            for (var line : layout.各笔()) {
                var path = line.展开(Vec3.ZERO,.51,1.8,0);
                var start = path.getFirst();
                if (last!=null) assertEquals(.05,start.distanceTo(last),1e-7);
                assertEquals(start.x,path.getLast().x,1e-8);
                assertEquals(start.z,path.getLast().z,1e-8);
                assertEquals(line.挂点().贴身位置(Vec3.ZERO,.51,1.8,0),start);
                last = start;
            }
        }
    }

    @Test public void 交叉走线不改变笔画数量与交叉以外的走向() {
        var a = new 环绕图.笔画(List.of(point(.85),point(.15)));
        var b = new 环绕图.笔画(List.of(环绕图.定位.取(0,.1),环绕图.定位.取(0,.9)));
        var draft = new 环绕图(List.of(a,b));
        var result = 环绕线组.布置(draft,.51,1.8,.05);
        assertEquals(List.of(布置(a),布置(b)),result.各笔());
        assertEquals(draft.总长(.51,1.8),result.总长(),1e-9);
    }

    @Test public void 同一根线竖向反复折返仍占据五个截面() {
        var top = 环绕图.定位.取(.0,.8);
        var bottom = 环绕图.定位.取(.0,.2);
        var stroke = new 环绕图.笔画(List.of(top,bottom,top,bottom,top,bottom));
        var path = 布置(stroke).展开(Vec3.ZERO,.51,1.8,0);
        var line = new 承力线(path,rope(1),0);
        var hit = line.相交(new Vec3(0,.9,1),new Vec3(0,.9,0),.11).orElseThrow();
        assertEquals(6,line.断开(hit,.11).size());
    }
    @Test public void 画板换图收回实际占用且临界长度与整图结算一致() {
        for (int efficiency=1;efficiency<=100;efficiency++) {
            var rate = new 转换效率(efficiency,100);
            int held = rate.所需出力(4);
            var budget = 布线余量.计算(99.75,held+23,4,4,4,rate);
            for(int segments=1;segments<=26;segments++) {
                int use = rate.所需出力(segments*4);
                var status = use>99 ? 布线余量.状况.超限 : use>76 ? 布线余量.状况.暂占 : 布线余量.状况.可布设;
                assertEquals(status,budget.判定(segments*4));
            }
        }
    }
}
