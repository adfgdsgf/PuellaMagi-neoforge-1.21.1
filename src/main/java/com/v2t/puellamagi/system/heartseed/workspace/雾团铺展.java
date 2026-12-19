package com.v2t.puellamagi.system.heartseed.workspace;

import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.List;

/**
 * 将同一份量从密处铺向空处。最近的两个微元有最多重叠，移走其中一个仍有另一个覆盖。
 * 距离取承载物的局部三维坐标，正背面不因投影重合而相互覆盖。
 */
public final class 雾团铺展 {
    private final 魔力分布 原;
    private final List<魔力分布.微元> 点;
    private final int 组;
    private final int[] 同组;
    private final double[] 间距;
    private final int[] 邻;
    private boolean 就绪,已变;

    public 雾团铺展(魔力分布 原,int 组) {
        this.原=原;
        this.组=组;
        点=new ArrayList<>(原.各份());
        同组=new int[原.数量(组)];
        间距=new double[点.size()];
        邻=new int[点.size()];
        for(int i=0,k=0;i<点.size();i++) if(点.get(i).组()==组) 同组[k++]=i;
    }

    private void 比较(int i,int j) {
        double d=点.get(i).点().distanceToSqr(点.get(j).点());
        if(d<间距[i]) {间距[i]=d;邻[i]=j;}
    }

    private void 最近邻(int i) {
        间距[i]=Double.POSITIVE_INFINITY;
        for(int j:同组) if(j!=i) 比较(i,j);
    }

    /** 当新位置无法改善覆盖时停止。局部反复落笔不叠加份量。 */
    public void 铺向(Vec3 目标,double 间隔) {
        double 空隙=Double.POSITIVE_INFINITY;
        for(int i:同组) 空隙=Math.min(空隙,点.get(i).点().distanceToSqr(目标));
        if(空隙<间隔*间隔) return;
        if(!就绪) {
            for(int i:同组) 最近邻(i);
            就绪=true;
        }
        int 移=组;
        for(int i:同组) if(间距[i]<间距[移]) 移=i;
        if(同组.length>1) {
            if(空隙<=间距[移]) return;
            int 另=邻[移];
            if(点.get(另).点().distanceToSqr(目标)<点.get(移).点().distanceToSqr(目标)) 移=另;
        }
        点.set(移,点.get(移).移至(目标));
        已变=true;
        for(int i:同组) {
            if(i==移 || 邻[i]==移) 最近邻(i);
            else 比较(i,移);
        }
    }

    public 魔力分布 结果() {return 已变?new 魔力分布(点).定形(组):原;}
}
