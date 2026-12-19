package com.v2t.puellamagi.client.heartseed.workspace;

import com.v2t.puellamagi.foundation.client.surface.操作表面;
import com.v2t.puellamagi.foundation.client.surface.编辑空间;
import com.v2t.puellamagi.system.heartseed.workspace.魔力分布;
import com.v2t.puellamagi.system.heartseed.workspace.魔力塑形;
import net.minecraft.world.phys.Vec3;
import java.util.BitSet;

import static com.v2t.puellamagi.system.heartseed.workspace.魔力分布.扩散半径;
import static java.lang.Math.*;

/** 命中处决定抓自由雾还是接已有笔迹，笔圈决定这一笔能动用哪些份额。 */
final class 塑造取材 {
    private final 魔力分布 原;
    private final int 组;
    private final 编辑空间 空间;
    private final 投影选区 选区;
    private final Vec3 起点;
    private final boolean 接画,整团;
    private final BitSet 材料=new BitSet();
    private final double 占比;

    塑造取材(魔力分布 原,int 组,编辑空间 空间,Vec3 指针,雾团画笔 笔) {
        this.原=原;
        this.组=组;
        this.空间=空间;
        var 面=空间.表面();
        var 命中=空间.笔尖(指针);
        选区=new 投影选区(原,组,空间,指针,笔::范围);
        double 最强=0,权重=0,深度=0;
        int 近=-1;
        boolean 有笔迹=false;
        for(int i=组;i<原.各份().size();i++) {
            var v=原.各份().get(i);
            var q=选区.投影(i);
            if(q==null) continue;
            double 力=v.强度(命中);
            if(力>最强) {最强=力;近=i;}
            if(!v.笔迹()) continue;
            有笔迹=true;
            // 只在命中层内求接头深度，避免反复接画时逐笔向镜头漂移。
            if(abs(q.z-指针.z)>2*扩散半径) continue;
            double 比=面.取圈(q,扩散半径).相对距离(指针);
            double 量=v.覆盖(比*比*扩散半径*扩散半径)*v.份额();
            权重+=量;
            深度+=q.z*量;
        }
        接画=近>=0 && 原.各份().get(近).笔迹();
        起点=接画 && 权重>0?new Vec3(指针.x,指针.y,深度/权重):指针;
        整团=选区.全选 && !有笔迹;
        double 量=0;
        for(int i=组;i<原.各份().size();i++) {
            var v=原.各份().get(i);
            if(!选区.test(i) || v.笔迹()!=接画) continue;
            材料.set(i);
            量+=v.占比();
        }
        // 比采样间隔还细的笔尖也能接住实际覆盖指针的那一份雾。
        if(材料.isEmpty() && 近>=0) {
            材料.set(近);
            量=原.各份().get(近).占比();
        }
        占比=min(1,量);
    }

    操作表面.笔圈 圈() {return 选区.圈;}
    double 半径() {return 选区.半径;}
    double 占比() {return 占比;}
    Vec3 起点() {return 起点;}
    boolean 接画() {return 接画;}
    boolean 整团() {return 整团;}

    魔力塑形 起笔() {
        return new 魔力塑形(原,组,材料,接画,空间.笔尖(起点),空间::放置);
    }
}
