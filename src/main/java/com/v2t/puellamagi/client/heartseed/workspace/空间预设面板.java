package com.v2t.puellamagi.client.heartseed.workspace;

import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.system.heartseed.workspace.试样册;
import com.v2t.puellamagi.system.heartseed.workspace.试样操纵.动作;
import com.v2t.puellamagi.system.heartseed.workspace.魔力试样;
import net.minecraft.Util;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import static com.v2t.puellamagi.client.heartseed.workspace.样品光绘.*;
import static com.v2t.puellamagi.client.heartseed.workspace.工具纹章.*;
import static java.lang.Math.*;

/** 两列星轨固定在引出时左右两侧。预设可替换当前草稿，保存始终保留原版。 */
final class 空间预设面板 {
    private 悬浮书页 左页,右页;
    private 悬浮书页.落点 指向;
    private long 起始,确认至;
    private int 待删;
    private boolean 展开,可前翻,可后翻;
    private Runnable 点击;
    private double 时;

    void 清空() {
        左页=右页=null;
        展开=false;
        挂起();
    }

    void 挂起() { 指向=null; 点击=null; 待删=0; }
    boolean 命中() { return 点击!=null; }
    void 触发() { if (点击!=null) 点击.run(); }
    void 滚动(空间操纵 手,int 方向) {
        if (展开 && (方向>0?可前翻:可后翻)) 手.发送(动作.翻页,-方向);
    }

    private boolean 区(double x,double y,double 宽,double 高,Runnable 操作) {
        if (指向==null || !指向.位于(x,y,宽,高)) return false;
        点击=操作;
        return true;
    }

    private void 按钮(悬浮书页.绘制 画,工具纹章 标,double x,String 名,boolean 开,boolean 可用,Runnable 操作) {
        boolean 主=x==0;
        double y=轨高(x),r=主?16:12;
        boolean 亮=区(x,y+5,36,42,可用?操作:()->{}) && 可用;
        int 色=开?金:主?0x9bf9ff:0xb3c5ff;
        标.绘制(画,x,y,r,色,亮||开,可用,时);
        double 下=y+r+10;
        画.光(x,下,20,0x050820,.13);
        画.底(x,下,15,7,0x091431,.62);
        画.名(名,x,下,!可用?0x7d8ca2:开||亮?雪:0xdfedff);
    }

    private static double 轨高(double x) { return -.006*x*x; }

    private void 星轨(悬浮书页.绘制 画) {
        for(int s:new int[]{-1,1}) {
            for(int x=15;x<69;x++) {
                double 光=(69-x)/54d;
                double 亮=.67+.27*cos(时*2-x*.19);
                画.线(x*s,轨高(x),(x+1)*s,轨高(x+1),金,光*亮);
                画.线(x*s,轨高(x)+3,(x+1)*s,轨高(x+1)+3,蓝,光*.54);
            }
            画.星(s*27,轨高(27),2.2,雪);
            画.星(s*60,轨高(60),2,金);
        }
    }

    void 画(RenderLevelStageEvent 事件,空间画笔 笔,空间取景 视,Player 人,魔力试样 样,空间操纵 手,double 限) {
        if (左页==null || 起始!=样.起始()) {
            起始=样.起始();
            左页=悬浮书页.展开(人,样,-29,-.83,2.03);
            右页=悬浮书页.展开(人,样,30,-.69,2.24);
        }
        点击=null;
        时=(人.level().getGameTime()+事件.getCamera().getPartialTickTime()-起始)/20;
        var 册=人.getExistingData(模组附件.空间目录).orElse(试样册.目录.空);
        for (var 页:new 悬浮书页[]{左页,右页}) {
            if (视.眼().subtract(页.中心()).dot(页.前())>-.08) continue;
            指向=手.操作中()?null:页.命中(视,限);
            笔.清空();
            var 画=页.new 绘制(笔,视);
            星轨(画);
            if (页==左页) {
                按钮(画,撤回,-40,"mana_space.undo",false,册.可撤回(),()->手.发送(动作.撤回));
                按钮(画,描线,0,手.描线?"mana_space.finish":"mana_space.draw",手.描线,true,手::切换画笔);
                按钮(画,召回,40,"mana_space.recall",false,true,()->手.发送(动作.召回));
            } else {
                按钮(画,新建,-40,"mana_space.new",false,true,()->手.发送(动作.新建));
                按钮(画,保存,0,"mana_space.save",false,true,()->{手.发送(动作.保存); 展开=true; 待删=0;});
                按钮(画,预设,40,"mana_space.presets",展开,true,()->{展开=!展开; 待删=0;});
                if (展开) 目录(画,册,手);
            }
            画.提交(事件);
        }
    }

    private void 目录(悬浮书页.绘制 画,试样册.目录 册,空间操纵 手) {
        if (Util.getMillis()>确认至) 待删=0;
        可前翻=册.页码()>1;
        可后翻=册.页码()<册.总页();
        if (册.列表().isEmpty()) {
            画.底(0,-50,30,10,0x101937,.81);
            画.名("mana_space.empty",0,-50,0xc9caff);
            return;
        }
        for (int i=0;i<册.列表().size();i++) {
            var 项=册.列表().get(i);
            double x=(i-(册.列表().size()-1)*.5)*49,y=-57+轨高(x)*.35;
            int 号=项.编号();
            boolean 确认中=待删==号;
            boolean 亮=区(x-3,y+3,32,45,()->{手.发送(动作.载入,号); 展开=false; 待删=0;});
            boolean 删=区(x+17,y-14,15,15,()->{
                if (待删==号 && Util.getMillis()<=确认至) {
                    手.发送(动作.删除,号);
                    待删=0;
                } else { 待删=号; 确认至=Util.getMillis()+2600; }
            });
            画.线(0,-17,x,y,紫,.46);
            画.底(x,y,17,17,0x0b1739,.93);
            画.弧(x,y,17,17,0,TAU,亮?雪:紫,.92);
            画.弧(x,y,19,19,时+i,时+i+PI*.87,亮?金:蓝,.81);
            画.星(x,y-17,2.6,金);
            画.底(x,y+22,11,6,0x0c1c3f,.83);
            画.字(Integer.toString(号),x,y+22,亮?雪:0xdfedff,.9);
            缩影(画,项,x,y);
            (确认中?确认:移除).绘制(画,x+17,y-14,5.7,确认中?0xff998e:0xb5d5fa,删||确认中,true,时);
        }
        if (册.总页()>1) {
            boolean 前=区(-27,-95,20,18,()->滚动(手,1));
            boolean 后=区(27,-95,20,18,()->滚动(手,-1));
            上一页.绘制(画,-27,-95,7,蓝,前,可前翻,时);
            下一页.绘制(画,27,-95,7,蓝,后,可后翻,时);
            画.底(0,-95,17,7,0x0c1c3f,.83);
            画.字(册.页码()+" / "+册.总页(),0,-95,0xd5ddff,.9);
        }
    }

    private static void 缩影(悬浮书页.绘制 画,试样册.缩影 项,double x,double y) {
        if(项.轮廓().光幕().isPresent()) {
            画.星(x,y,9,蓝);
            return;
        }
        var 图=魔力试样.空().采用(项.轮廓());
        double 大=魔力试样.各部.stream().mapToDouble(件->图.放置点(件).length()+图.半径(件)).max().orElseThrow();
        double 比=13/大;
        for (var 件:魔力试样.各部) {
            var 点=图.相对(图.放置点(件));
            double u=x+点.x*比,v=y+点.y*比,r=图.半径(件)*比;
            画.线(x,y,u,v,件.色,.54);
            switch (件) {
                case 星核 -> 画.星(u,v,r*1.12,蓝);
                case 星环 -> 画.弧(u,v,r,r*.8,0,TAU,金,.91);
                case 花瓣 -> {
                    for (int i=0;i<5;i++) 画.星(u+r*.66*cos(i*TAU/5),v+r*.66*sin(i*TAU/5),r*.41,紫);
                }
            }
        }
        if (项.笔数()>0) 画.弧(x,y,13,13,PI*.15,PI*.85,蓝,.9);
    }
}
