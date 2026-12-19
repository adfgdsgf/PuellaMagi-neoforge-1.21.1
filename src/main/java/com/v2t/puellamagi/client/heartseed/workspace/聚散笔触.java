package com.v2t.puellamagi.client.heartseed.workspace;

import com.v2t.puellamagi.foundation.client.surface.操作表面;
import com.v2t.puellamagi.foundation.client.surface.编辑空间;
import com.v2t.puellamagi.system.heartseed.workspace.魔力分布;
import net.minecraft.world.phys.Vec3;

import static java.lang.Math.*;

/** 定点推拉。每帧从同一原稿出发，力度决定相对分配和雾在承载面上的收放。 */
final class 聚散笔触 {
    private final 魔力分布 原;
    private final int 组;
    private final 编辑空间 空间;
    private final Vec3 锚,落点;
    private final double 范围,初始强度;
    private final 局部笔触 分配;

    聚散笔触(魔力分布 原,int 组,操作表面 面,雾团画笔 笔,Vec3 锚) {
        this.原=原;
        this.组=组;
        空间=面.操作();
        this.锚=空间.笔尖(锚);
        落点=面.落点(锚,0);
        范围=笔.半径();
        分配=new 局部笔触(原,组,面,笔);
        分配.扫过(锚,锚);
        初始强度=强度(原);
    }

    boolean 选中(int i) {return 分配.选中(i);}

    private double 强度(魔力分布 图) {
        return 落点==null?0:图.强度(原.各份().get(组).所属(),落点,1);
    }

    double 浓淡变化(魔力分布 图) {
        double 现=强度(图);
        return 现+初始强度==0?0:(现-初始强度)/(现+初始强度);
    }

    魔力分布 推拉(double 程度) {
        if(程度==0 || 落点==null) return 原;
        var 图=分配.聚散(程度);
        return 图.移动局部(组,分配::选中,点->移动(点,程度));
    }

    /** 圈边的位移与斜率同时归零。向外推使用同一映射的逆，避免在外缘堆出一圈。 */
    static double 收放(double 比,double 程度) {
        if(比<=0 || 比>=1 || 程度==0) return 比;
        double 余=1-比;
        if(程度>0) return 比/(1+程度*余*余);
        double 力=-程度;
        return 2*比*(1+力)/(1+2*比*力+sqrt(1+4*力*比*余));
    }

    private Vec3 移动(Vec3 点,double 程度) {
        var 原点=空间.工作点(点);
        double 比=原点.distanceTo(锚)/范围;
        if(比==0 || 比>=1) return 点;
        var 新=空间.移动(点,锚.lerp(原点,收放(比,程度)/比),魔力分布.扩散半径);
        return 新==null?点:新;
    }
}
