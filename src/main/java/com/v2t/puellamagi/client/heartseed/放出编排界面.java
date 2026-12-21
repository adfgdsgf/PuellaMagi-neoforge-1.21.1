package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.core.network.packets.c2s.放出方案包;
import com.v2t.puellamagi.foundation.network.网络工具;
import com.v2t.puellamagi.system.heartseed.基础技能;
import com.v2t.puellamagi.system.heartseed.放出阵列;
import com.v2t.puellamagi.system.heartseed.放出阵列.星位;
import com.v2t.puellamagi.system.heartseed.魔力底色;
import com.v2t.puellamagi.system.heartseed.魔力放出器;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import java.util.ArrayList;
import com.v2t.puellamagi.foundation.client.ui.风味引文;
import com.v2t.puellamagi.foundation.client.ui.数值编辑器;
import java.util.EnumMap;
import org.lwjgl.glfw.GLFW;
import com.v2t.puellamagi.foundation.client.ui.界面外观;
import com.v2t.puellamagi.system.heartseed.放出节奏;
import java.util.ArrayDeque;
import java.util.Optional;
import static java.lang.Math.*;
import static com.v2t.puellamagi.system.heartseed.放出阵列.盘径;

public final class 放出编排界面 extends 作品星盘<放出阵列> {
    private static final int 顶=57,行高=20,行宽=130,边距=11,标签宽=25,单位宽=12;
    private static final int 按钮宽=行宽-标签宽-重置按钮.尺寸-2,数值宽=按钮宽-单位宽;
    private record 行项(放出调节 项,int x,int y,重置按钮 还原) {
        int 控件左() {return x+标签宽;}
        boolean 命中(double u,double v) {return u>=x && u<x+行宽 && v>=y && v<y+重置按钮.尺寸;}
    }
    private final EnumMap<放出调节,重置按钮> 重置键=new EnumMap<>(放出调节.class);
    private final EnumMap<放出调节,数值编辑器> 各值=new EnumMap<>(放出调节.class);
    private final ArrayList<行项> 行列=new ArrayList<>();
    private 放出节奏 上次;
    private 放出调节 编辑项,上次滚动;
    private double 累计;

    @Override protected void init() {
        super.init();
        各值.clear();
        重置键.clear();
        上次=null;
        编辑项=null;
        for(var 项:放出调节.values()) {
            重置键.put(项,addRenderableWidget(重置按钮.单项(0,0,()->重置单项(项))));
            if(!项.数值()) continue;
            var 控件=数值编辑器.离散(font,0,0,数值宽,重置按钮.尺寸,33,项.名称(),项.范围,
                    项.读取.applyAsInt(方案.节奏()),值->调节(项,值));
            各值.put(项,控件);
            addRenderableWidget(控件);
            addRenderableWidget(控件.输入);
        }
        项目();
    }

    private java.util.List<行项> 项目() {
        if(上次!=方案.节奏()) {
            上次=方案.节奏();
            行列.clear();
            for(var 控件:各值.values()) 控件.visible=控件.输入.visible=false;
            for(var 键:重置键.values()) 键.visible=false;
            int 左=顶,右=顶;
            for(var 项:放出调节.列表(上次)) {
                var 行=new 行项(项,项.弹道项()?宽-边距-行宽:边距,项.弹道项()?右:左,重置键.get(项));
                行列.add(行);
                行.还原.setPosition(行.x+行宽-重置按钮.尺寸,行.y);
                行.还原.visible=true;
                if(项.弹道项()) 右+=行高;else 左+=行高;
                if(项.数值()) {
                    var 控件=各值.get(项);
                    控件.定位(行.控件左(),行.y);
                    控件.visible=控件.输入.visible=true;
                }
            }
        }
        return 行列;
    }
    private 放出调节 指向(double x,double y) {
        for(var 行:项目()) if(行.命中(x,y)) return 行.项();
        return null;
    }
    private void 重置单项(放出调节 项) {
        if(确认中() || 拖动>=0) return;
        setFocused(null);
        编辑项=null;
        应用(项,项.重置(方案.节奏()));
        完成输入();
    }

    private void 调节(放出调节 项,int 值) {应用(项,项.调整(方案.节奏(),值));}

    private void 应用(放出调节 项,放出节奏 新) {
        if(新.equals(方案.节奏())) return;
        if(编辑项!=项) 历史.push(方案);
        编辑项=项.数值()?项:null;
        方案=new 放出阵列(方案.各点(),新);
    }

    private void 完成输入() {
        编辑项=null;
        for(var 项:各值.keySet()) {
            var 控件=各值.get(项);
            控件.同步文本(项.范围.显示(项.读取.applyAsInt(方案.节奏())));
        }
    }

    @Override public boolean keyPressed(int 键,int 扫描,int 修饰) {
        for(var 控件:各值.values()) if(控件.输入.isFocused() && !确认中()) {
            if(键==GLFW.GLFW_KEY_ESCAPE) 控件.输入.keyPressed(键,扫描,修饰);
            else if(键!=GLFW.GLFW_KEY_ENTER && 键!=GLFW.GLFW_KEY_KP_ENTER)
                return super.keyPressed(键,扫描,修饰);
            else if(!控件.输入.内容有效()) return true;
            setFocused(null);
            完成输入();
            return true;
        }
        return super.keyPressed(键,扫描,修饰);
    }
    private final ArrayDeque<放出阵列> 历史=new ArrayDeque<>();
    private final 放出预览 预览=new 放出预览();
    private int 拖动=-1;
    private double 偏横,偏纵,滚量;
    private int 滚点=-1;
    private 放出阵列 笔前;
    private static Component 文(String 键,Object... 值) {return Component.translatable("burst.pattern."+键,值);}

    public 放出编排界面(Screen 上页,ResourceLocation 编号) {
        super(文("edit"),上页,编号,基础技能.魔力放出.获取ID(),魔力放出器.方案库,"");
    }

    private Component 默认名;
    private String 名字基底;
    @Override Component 默认名() {
        var r=方案.节奏();
        var 名=文(r.持续()?"beam_name":r.要蓄力()?"charge_name":r.有间隔()?"burst_name":"name",方案.各点().size()).getString();
        if(!名.equals(名字基底)) {
            名字基底=名;
            var 已用=魔力放出器.方案库.读取(minecraft.player).名册();
            String 候选=名;
            for(int i=2;已用.containsValue(候选);i++) 候选=名+" "+i;
            默认名=Component.literal(候选);
        }
        return 默认名;
    }
    @Override boolean 有效() {return !方案.各点().isEmpty() && !方案.有重合() && !方案.超量()
            && 各值.values().stream().noneMatch(控件->控件.输入.visible && !控件.输入.内容有效());}
    @Override void 发送(String 名称,Optional<放出阵列> 参数) {
        网络工具.发送到服务端(new 放出方案包(编号,名称,参数));
    }
    @Override void 添加工具() {
        按键组.add(new 按键(34,13,46,Component.translatable("coil.button.undo"),
                ()->false,()->!历史.isEmpty(),false,()->{结束();方案=历史.pop();完成输入();}));
        按键组.add(new 按键(85,13,46,Component.translatable("gui.puellamagi.button.reset_all"),
                ()->false,()->!方案.equals(放出阵列.单发),false,()->{结束();历史.push(方案);方案=放出阵列.单发;完成输入();}));
    }

    private int 最近(double x,double y) {
        double 距=9;
        int 命中=-1;
        for(int i=0;i<方案.各点().size();i++) {
            var 点=方案.各点().get(i);
            double 差=hypot(x-横-点.右(),y-纵+点.上());
            if(差<距) {距=差;命中=i;}
        }
        return 命中;
    }

    private static 星位 定位(double x,double y,int 份) {
        if(abs(x)<2.5) x=0;
        if(abs(y)<2.5) y=0;
        double 比=min(1,盘径/max(1,hypot(x,y)));
        int a=(int)round(x*比),b=(int)round(y*比);
        if(a*a+b*b>盘径*盘径) {
            if(abs(a)>abs(b)) a-=Integer.signum(a);
            else b-=Integer.signum(b);
        }
        return new 星位(a,b,份);
    }

    private void 放到(double x,double y) {
        var 新=new ArrayList<>(方案.各点());
        int 份=拖动==新.size()?1:新.get(拖动).份数();
        var 点=定位(x-横+偏横,纵-y+偏纵,份);
        if(拖动==新.size()) 新.add(点);
        else 新.set(拖动,点);
        方案=方案.改星位(新);
    }

    @Override boolean 编辑(double x,double y,int 键) {
        var 项=指向(x,y);
        if(拖动>=0) return true;
        // 左键交给控件本身，避免拾取到星盘边沿的星位。
        if(项!=null && 重置键.get(项).isMouseOver(x,y)) return 键!=0;
        if(项!=null && 项.数值() && 键==0 && 各值.get(项).输入.isMouseOver(x,y)
                && 各值.get(项).输入.isFocused()) return false;
        完成输入();
        if(项!=null && (键==0 || 键==1)) {
            if(项.数值()) {
                if(键==0) return false;
                重置单项(项);
                return true;
            }
            setFocused(null);
            调节(项,键==0?1:-1);
            完成输入();
            return true;
        }
        int 选=最近(x,y);
        if(选<0 && hypot(x-横,y-纵)>盘径) return false;
        setFocused(null);
        滚点=-1;
        if(键==1 && 选>=0) {
            var 新=new ArrayList<>(方案.各点());
            新.remove(选);
            历史.push(方案);
            方案=方案.改星位(新);
        } else if(键==0) {
            if(选<0 && 方案.弹道数()+方案.节奏().每道弹数()>放出阵列.最大分支) return true;
            笔前=方案;
            拖动=选<0?方案.各点().size():选;
            if(选<0) {
                偏横=偏纵=0;
                放到(x,y);
            } else {
                var 点=方案.各点().get(选);
                偏横=点.右()-(x-横);
                偏纵=点.上()-(纵-y);
            }
        }
        return true;
    }
    @Override protected boolean 拖动页面(double x,double y,int 键,double dx,double dy) {
        if(拖动<0 || 键!=0) return super.拖动页面(x,y,键,dx,dy);
        放到(x,y);
        return true;
    }
    @Override protected boolean 松开页面(double x,double y,int 键) {
        if(键==0 && 各值.containsValue(getFocused())) 编辑项=null;
        if(拖动<0 || 键!=0) return super.松开页面(x,y,键);
        结束();
        return true;
    }
    private void 结束() {
        if(拖动>=0 && !方案.equals(笔前)) {
            // 避免两个控制点完全重合后无法分别选取。
            if(方案.有重合()) 方案=笔前;
            else 历史.push(笔前);
        }
        笔前=null;
        拖动=-1;
        滚点=-1;
    }
    @Override protected boolean 滚动页面(double x,double y,double dx,double dy) {
        if(确认中() || 拖动>=0) return true;
        var 项=指向(x,y);
        if(项!=null && 重置键.get(项).isMouseOver(x,y)) return true;
        if(项!=上次滚动) {上次滚动=项;累计=0;}
        if(项!=null) {
            累计+=dy;
            int 步=(int)累计;
            累计-=步;
            if(步!=0) {
                完成输入();
                if(项.数值()) 各值.get(项).微调(Math.clamp(步,-100,100)*(hasShiftDown()?10:1));
                else 调节(项,Integer.signum(步));
                完成输入();
            }
            return true;
        }
        int 选=最近(x,y);
        if(选<0 || 方案.各点().size()<2) return false;
        if(滚点!=选) {滚点=选;滚量=0;}
        滚量+=dy;
        int 增量=(int)滚量;
        滚量-=增量;
        var 点=方案.各点().get(选);
        int 份=Math.clamp((long)点.份数()+增量,1,放出阵列.最大份数);
        if(份!=点.份数()) {
            var 新=new ArrayList<>(方案.各点());
            新.set(选,new 星位(点.右(),点.上(),份));
            历史.push(方案);
            方案=方案.改星位(新);
        }
        return true;
    }

    @Override void 绘制内容(GuiGraphics g,int mx,int my,float partial) {
        int 选=拖动>=0?拖动:最近(mx,my);
        预览.绘制(g,方案,横,纵,选,魔力底色.读取(minecraft.player));
        居中(g,文("edit"),78,44,104,金);
        居中(g,文("path"),宽-78,44,104,金);
        var 目标=指向(mx,my);
        for(var 行:项目()) {
            var 项=行.项();
            boolean 亮=项==目标 && !确认中();
            居中(g,项.名称(),行.x+标签宽/2,行.y+8,标签宽,亮?金:蓝);
            if(项.数值()) {
                var 控件=各值.get(项);
                控件.active=控件.输入.active=!确认中();
                控件.render(g,mx,my,partial);
                控件.输入.render(g,mx,my,partial);
                居中(g,项.单位名(),行.控件左()+数值宽+单位宽/2,行.y+8,单位宽,暗);
            } else {
                界面外观.按钮(g,行.控件左(),行.y,按钮宽,重置按钮.尺寸,亮,false,1);
                居中(g,项.值(方案.节奏()),行.控件左()+按钮宽/2,行.y+8,按钮宽-12,亮?金:白);
            }
            行.还原.active=!确认中();
            行.还原.render(g,mx,my,partial);
        }
        居中(g,文("adjust"),78,230,110,暗);
        居中(g,文("preview"),宽-78,145,108,金);
        居中(g,文("count",方案.弹道数()),宽-78,221,105,蓝);
        居中(g,方案.节奏().说明(),宽-78,236,115,白);
    }
    @Override void 绘制提示(GuiGraphics g,int mx,int my) {
        for(var 组:各值.entrySet()) {
            var 输入=组.getValue().输入;
            if(输入.visible && !输入.内容有效()) {
                var 范围=组.getKey().范围;
                居中(g,文("range",范围.显示(范围.下限()),范围.显示(范围.上限()),范围.显示(1)),横,高-27,205,红);
                return;
            }
        }
        boolean 满=方案.弹道数()+方案.节奏().每道弹数()>放出阵列.最大分支;
        if(方案.超量()) {
            居中(g,文("too_many",放出阵列.最大分支),横,高-27,202,金);
            return;
        }
        if(方案.有重合()) {
            居中(g,文("overlap"),横,高-27,202,金);
            return;
        }
        var 项=指向(mx,my);
        if(项!=null && 重置键.get(项).isMouseOver(mx,my)) {
            居中(g,文("reset_one",项.名称(),项.值(放出节奏.默认),项.单位名()),横,高-27,205,金);
        } else if(项!=null) {
            风味引文.绘制(g,font,项.提示(方案.节奏()),横,高-37,200,true);
        } else {
            boolean 星=最近(mx,my)>=0;
            居中(g,文(!有效()?"empty":满?"full":星?"on_star":"center"),横,高-27,205,有效()?白:金);
        }
    }
}
