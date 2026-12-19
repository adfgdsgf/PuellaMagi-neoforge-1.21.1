package com.v2t.puellamagi.client.heartseed.flow;

import com.v2t.puellamagi.foundation.geometry.球体扫掠;
import com.v2t.puellamagi.foundation.geometry.球组;
import com.v2t.puellamagi.foundation.geometry.相对布置;
import com.v2t.puellamagi.foundation.geometry.轮廓采样;
import com.v2t.puellamagi.system.heartseed.flow.魔力造型;
import com.v2t.puellamagi.system.heartseed.flow.魔力造型.种类;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

import static java.lang.Math.*;

/** 编辑局部截面。屏幕上可见的控制点与拾取共用同一次投影，拖动期间锁定起笔的坐标系。 */
public final class 造型编辑 {
    public enum 用途 { 支点, 节点, 插入, 大小 }
    public record 手柄(用途 操作,int 编号,Vec3 屏,double 半径) {
        double 距离(double x,double y) {return hypot(屏.x-x,屏.y-y);}
        boolean 命中(double x,double y) {
            return abs(距离(x,y)-半径)<=(操作==用途.大小 ? 3 : 5);
        }
    }
    private record 记录(相对布置 关系,魔力造型 形,int 选中) {}
    private record 拖曳(手柄 柄,double x,double y,double 初始大小) {}

    private final 摆放取景 图;
    private final ArrayDeque<记录> 历史=new ArrayDeque<>();
    private int 选中;
    private 记录 原状;
    private 拖曳 抓取;

    public 造型编辑(摆放取景 图) {this.图=图;}

    private 记录 当前() {return new 记录(图.结果(),图.造型(),选中);}
    private void 提交(记录 前) {
        if(!前.关系.equals(图.结果()) || !前.形.equals(图.造型())) 历史.push(前);
        图.适配();
    }
    public boolean 可撤回() {return !历史.isEmpty();}
    public void 撤回() {
        if (!可撤回()) return;
        var 前=历史.pop();
        图.恢复(前.关系,前.形);
        选中=前.选中;
    }
    public int 选中() {return 选中;}
    public 种类 类别() {return 图.造型().类别();}
    public boolean 是面() {return 类别()==种类.面;}

    private Vec3 法向() {
        if(图.贴面()) return 球体扫掠.离盒向量(图.支点(),图.基准().局部边界()).normalize();
        return 图.镜头().还原(new Vec3(0,0,1)).normalize();
    }
    public void 切换(种类 类型) {
        if (类别()==类型) return;
        var 前=当前();
        选中=0;
        switch (类型) {
            case 点 -> 图.设造型(魔力造型.初始);
            case 线 -> {
                var 偏移=图.镜头().还原(new Vec3(图.屏幕点().x>0?-1:1,0,0)).normalize();
                double 宽=魔力造型.初始半径*.4;
                图.设造型(魔力造型.路径(List.of(new 球组.球(Vec3.ZERO,宽),
                        new 球组.球(偏移.scale(魔力造型.初始半径*3.5),宽))));
                选中=1;
            }
            case 面 -> 图.设造型(魔力造型.面(魔力造型.最大展幅/2,法向(),false));
        }
        提交(前);
    }
    public void 沿面(boolean 值) {
        if(!是面() || !图.贴面() || 图.造型().沿面()==值) return;
        var 前=当前();
        图.设造型(魔力造型.面(图.造型().展幅(),法向(),值));
        提交(前);
    }

    private double 大小() {return 是面()?图.造型().展幅():图.造型().截点().get(选中).半径();}
    private Vec3 投影(Vec3 偏移) {return 图.镜头().投影(图.支点().add(偏移));}
    public List<手柄> 手柄组() {
        var 点=图.造型().截点();
        var 组=new ArrayList<手柄>();
        for (int i=0;i<点.size();i++)
            组.add(new 手柄(i==0?用途.支点:用途.节点,i,投影(点.get(i).偏移()),0));
        if(点.size()<魔力造型.最大点数) {
            for(int i=0;i+1<点.size();i++) {
                var 中=投影(轮廓采样.曲线(点,i,.5));
                if(组.get(i).距离(中.x,中.y)>8 && 组.get(i+1).距离(中.x,中.y)>8)
                    组.add(new 手柄(用途.插入,i+1,中,0));
            }
        }
        组.add(new 手柄(用途.大小,选中,组.get(选中).屏,max(9,大小()*图.镜头().单位()+3)));
        return 组;
    }
    public 手柄 命中(double x,double y) {
        for(var 柄:手柄组()) if(柄.命中(x,y)) return 柄;
        return null;
    }
    public boolean 删点(double x,double y) {
        var 柄=命中(x,y);
        if(柄==null || 柄.操作!=用途.节点) return false;
        var 前=当前();
        var 点=new ArrayList<>(图.造型().截点());
        点.remove(柄.编号);
        选中=柄.编号-1;
        图.设造型(魔力造型.路径(点));
        提交(前);
        return true;
    }

    public void 开始(double x,double y,boolean 自由) {
        原状=当前();
        var 柄=命中(x,y);
        if(柄==null) 柄=new 手柄(用途.支点,0,图.屏幕点(),0);
        if(柄.操作==用途.插入) {
            int i=柄.编号;
            var 点=new ArrayList<>(图.造型().截点());
            点.add(i,new 球组.球(轮廓采样.曲线(点,i-1,.5),(点.get(i-1).半径()+点.get(i).半径())*.5));
            var 新=魔力造型.路径(点);
            if(!新.有效()) return;
            图.设造型(新);
        }
        选中=柄.编号;
        抓取=new 拖曳(柄,x,y,大小());
        if(柄.操作==用途.支点) {
            图.开始(x,y,自由);
            贴合方向(原状.形);
        }
    }
    private void 改点(Vec3 偏移,double 径) {
        var 点=new ArrayList<>(图.造型().截点());
        if(偏移.length()>魔力造型.最大跨度) 偏移=偏移.normalize().scale(魔力造型.最大跨度);
        点.set(选中,new 球组.球(偏移,径));
        图.设造型(魔力造型.路径(点));
    }
    private void 改大小(double 值) {
        var 形=图.造型();
        if(是面()) 图.设造型(魔力造型.面(clamp(值,魔力造型.面厚,魔力造型.最大展幅),形.法向(),形.沿面()));
        else 改点(形.截点().get(选中).偏移(),clamp(值,魔力造型.最细,魔力造型.最粗));
    }
    public void 拖动(double x,double y,boolean 自由) {
        if(抓取==null) return;
        var 柄=抓取.柄;
        switch(柄.操作) {
            case 支点 -> {
                图.拖动(x,y,自由);
                贴合方向(原状.形);
            }
            case 大小 -> 改大小(抓取.初始大小+(柄.距离(x,y)-柄.距离(抓取.x,抓取.y))/图.镜头().单位());
            case 节点,插入 -> {
                var 屏=柄.屏.add(x-抓取.x,y-抓取.y,0);
                改点(图.镜头().还原(屏).subtract(图.支点()),大小());
            }
        }
    }
    public void 松开() {
        if(原状==null) return;
        图.松开();
        提交(原状);
        原状=null;
        抓取=null;
    }
    private void 贴合方向(魔力造型 起始) {
        if(!是面()) return;
        图.设造型(魔力造型.面(大小(),图.贴面()?法向():起始.法向(),图.贴面() && 起始.沿面()));
    }
    public void 调深(double x,double y,double 步,boolean 自由) {
        if(抓取!=null) return;
        var 前=当前();
        var 柄=命中(x,y);
        if(柄!=null && 柄.操作==用途.节点) {
            选中=柄.编号;
            var 屏=柄.屏.add(0,0,步*魔力造型.初始半径*图.镜头().单位()/3);
            改点(图.镜头().还原(屏).subtract(图.支点()),大小());
        } else {
            图.调深(步,自由);
            贴合方向(前.形);
        }
        提交(前);
    }
}
