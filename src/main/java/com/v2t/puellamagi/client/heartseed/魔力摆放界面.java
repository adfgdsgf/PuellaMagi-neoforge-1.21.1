package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.client.heartseed.flow.构思草稿;
import com.v2t.puellamagi.client.heartseed.flow.摆放取景;
import com.v2t.puellamagi.client.transformation.preview.对象预览;
import com.v2t.puellamagi.foundation.client.render.渲染工具;
import com.v2t.puellamagi.foundation.geometry.空间参照;
import com.v2t.puellamagi.foundation.geometry.预览视角;
import com.v2t.puellamagi.system.heartseed.flow.魔力对象;
import com.v2t.puellamagi.client.heartseed.flow.造型编辑;
import com.v2t.puellamagi.client.heartseed.workspace.魔力团绘制;
import com.v2t.puellamagi.system.heartseed.flow.造型姿态;
import com.v2t.puellamagi.system.heartseed.flow.魔力造型.种类;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import java.util.Optional;
import java.util.function.BooleanSupplier;

/** 编辑的是相对位置。试动仅替换预览的参照，和游戏使用同一套位置解算。 */
final class 魔力摆放界面 extends 星盘页面 {
    private static final int 半径=110;
    private final 魔力构思界面 上页;
    private final 构思草稿 草稿;
    private final boolean 指定;
    private Entity 示意;
    private Component 标注;
    private 摆放取景 图;
    private 造型编辑 编辑;
    private int 操作=-1;
    private long 起时;
    private boolean 试动;

    static Component 文(String 键,Object... 值) { return Component.translatable("mana_layout."+键,值); }

    魔力摆放界面(魔力构思界面 上页,构思草稿 草稿) {
        super(文("title"));
        this.上页=上页;
        this.草稿=草稿;
        指定=草稿.作品().目标().isPresent();
    }

    @Override protected void init() {
        super.init();
        if (图==null) {
            var 作品=草稿.作品();
            var 对象=作品.目标().flatMap(v->魔力对象.选取(minecraft.player,v));
            示意=对象.orElse(minecraft.player);
            标注=对象.map(Entity::getDisplayName).orElseGet(()->文(指定?"example":"origin"));
            图=new 摆放取景(魔力对象.参照(示意),作品,半径);
            编辑=new 造型编辑(图);
        }
        操作=-1;
        编辑.松开();
        按键组.clear();
        形态(45,"point",种类.点);
        形态(74,"line",种类.线);
        形态(103,"plane",种类.面);
        按键组.add(new 按键(44,208,60,Component.translatable("coil.button.undo"),
                ()->false,编辑::可撤回,false,()->{试动=false;编辑.撤回();更新铺面选项();}));
        选项(74,116,"fixed",()->!指定 || !图.随位置(),true,()->图.随位置(false));
        选项(74,139,"follow",()->指定 && 图.随位置(),指定,()->图.随位置(true));
        选项(宽-74,116,"initial",()->!图.视线() && (!指定 || !图.随方向()),true,()->图.朝向(false,false));
        选项(宽-74,139,"turn",()->!图.视线() && 指定 && 图.随方向(),指定,()->图.朝向(true,false));
        选项(宽-74,162,"look",图::视线,true,()->图.朝向(false,true));
        选项(74,185,"demo",()->试动,true,()->{
            试动=!试动;
            起时=Util.getMillis();
        });
        按键组.add(new 按键(32,高-37,55,文("auto"),()->false,()->true,false,()->{
            草稿.应用布置(Optional.empty(),草稿.作品().使用视线());
            onClose();
        },文("default_hint")));
        按键组.add(new 按键(宽-132,高-37,48,通用("cancel"),()->false,()->true,false,this::onClose));
        按键组.add(new 按键(宽-80,高-37,48,文("apply"),()->false,()->true,false,()->{
            草稿.应用布置(Optional.of(图.结果()),图.视线(),图.造型());
            onClose();
        }));
        铺面选项.clear();
        铺面选项.add(new 按键(364,52,40,文("flat"),()->!图.造型().沿面(),()->true,false,()->编辑.沿面(false),文("flat_hint")));
        铺面选项.add(new 按键(408,52,40,文("wrap"),()->图.造型().沿面(),图::贴面,false,()->编辑.沿面(true),文("wrap_hint")));
        更新铺面选项();
    }

    private final java.util.List<按键> 铺面选项=new java.util.ArrayList<>();

    private void 更新铺面选项() {
        按键组.removeAll(铺面选项);
        if(编辑.是面()) 按键组.addAll(铺面选项);
    }

    private void 形态(int x,String 键,种类 类别) {
        按键组.add(new 按键(x-13,52,26,文(键),()->编辑.类别()==类别,()->true,false,()->{
            试动=false;
            编辑.切换(类别);
            更新铺面选项();
        },文(键+"_hint")));
    }

    private void 选项(int x,int y,String 键,BooleanSupplier 选中,boolean 可用,Runnable 选择) {
        var 提示=!可用 ? 文("need") : switch(键) {
            case "look" -> 文("sync");
            case "turn","follow" -> 文(键+"_hint");
            default -> null;
        };
        按键组.add(new 按键(x-30,y,60,文(键),选中,()->可用,false,选择,提示));
    }

    @Override public void onClose() { minecraft.setScreen(上页); }

    @Override protected void 绘制页面(GuiGraphics g,int mx,int my,float partial) {
        天幕.显示(g,0,0,宽,高,1,1);
        居中(g,文("title"),横,19,122,金);
        居中(g,文("position"),74,96,86,金);
        居中(g,文("direction"),宽-74,96,86,蓝);
        居中(g,标注,74,37,106,白);
        居中(g,接触标注(),宽-74,37,100,图.贴面()?金:蓝);
        显示摆放(g,mx-横,my-纵);
        int 中=宽-74;
        居中(g,文("far"),中-34,204,19,暗);
        居中(g,文("near"),中+34,204,19,蓝);
        画板图元.线(g,中-22,204,中+22,204,0x9ba1c9fa);
        画板图元.菱形(g,中,204,1,0xffa1c9fa);
        画板图元.菱形(g,中+(int)Math.round(图.相对深度()*22),204,2,0xfffce6ac);
        绘制按键(g,mx,my);
        var 柄=编辑.命中(mx-横,my-纵);
        String 键=柄==null?"hint":switch(柄.操作()) {
            case 节点 -> "node";
            case 插入 -> "insert";
            case 大小 -> 编辑.是面()?"spread":"radius";
            case 支点 -> "root";
        };
        var 提示=文(试动?"demo_hint":键);
        for (var b:按键组) if (b.提示()!=null && b.命中(mx,my)) 提示=b.提示();
        居中(g,提示,横,高-27,204,白);
    }

    private Component 接触标注() {
        if(!图.贴面()) return 文("free");
        var 法=图.贴面法向();
        if(Math.abs(法.y)>1-1e-8) return 文(法.y>0?"surface.top":"surface.bottom");
        if(Math.abs(法.z)>1-1e-8) return 文(法.z>0?"surface.front":"surface.back");
        return 文(Math.abs(法.x)>1-1e-8?"surface.side":"surface.edge");
    }

    private void 显示摆放(GuiGraphics g,int mx,int my) {
        double 时=(Util.getMillis()-起时)/1000.;
        var 基准=图.基准();
        var 镜头=图.镜头();
        double 平移=试动 ? Math.sin(时*1.6)*半径*.31/镜头.单位() : 0;
        float 转角=试动 ? (float)Math.sin(时*1.2)*105 : 0;
        var 对象=new 空间参照(new Vec3(平移,0,0),基准.半轴(),转角,0);
        var 关系=图.结果();
        var 系=关系.解析(基准,指定?对象:基准);
        if (图.视线()) {
            float 视向=试动 ? (float)Math.sin(时*1.3)*-55 : 0;
            系=new 空间参照(系.中心(),系.半轴(),视向,0);
        }
        var 人=镜头.投影(对象.中心());
        var 中心=镜头.投影(系.中心());
        var 支点=关系.世界(系,图.造型().半径());
        var 球=镜头.投影(支点);
        var 角=new 预览视角(镜头.视角().横转()-转角,镜头.视角().俯仰());
        渲染工具.局部裁剪(g,横-半径-32,纵-半径-3,横+半径+32,纵+半径+3);
        try {
            对象预览.绘制(g,示意,角,(float)(横+人.x),(float)(纵+人.y),(float)镜头.单位());
        } finally {g.disableScissor();}
        var 姿态=造型姿态.取(图.造型(),系,关系);
        魔力团绘制.预览(g,镜头,姿态,姿态.展开(),支点,关系.朝向(系,图.造型().半径()),
                草稿.作用(),横,纵,Util.getMillis()/1000.);
        if(!试动) {
            var 栈=g.pose();
            栈.pushPose();
            栈.translate(横,纵,260);
            画板图元.线(g,中心.x,中心.y,球.x,球.y,0x80b5e6ff);
            画板图元.菱形(g,(int)中心.x,(int)中心.y,2,0xfffae7a9);
            造型手柄.绘制(g,编辑,mx,my);
            栈.popPose();
        }
    }

    private boolean 盘内(double x,double y) { return Math.hypot(x-横,y-纵)<=半径; }

    @Override protected boolean 点击页面(double x,double y,int button) {
        if (button==0 && 点按(x,y)) return true;
        if (操作!=-1 || !盘内(x,y) || button<0 || button>2) return false;
        试动=false;
        操作=button;
        if(button==1 && 编辑.删点(x-横,y-纵)) {操作=-1;return true;}
        if (button==0) 编辑.开始(x-横,y-纵,hasShiftDown());
        return true;
    }

    @Override protected boolean 拖动页面(double x,double y,int button,double dx,double dy) {
        if (button!=操作) return false;
        if (button==0) 编辑.拖动(x-横,y-纵,hasShiftDown());
        else 图.旋转(dx,dy,半径*3);
        return true;
    }

    @Override protected boolean 松开页面(double x,double y,int button) {
        if (button!=操作) return false;
        操作=-1;
        编辑.松开();
        return true;
    }

    @Override protected boolean 滚动页面(double x,double y,double dx,double dy) {
        if (!盘内(x,y) && 操作!=0) return false;
        试动=false;
        编辑.调深(x-横,y-纵,dy,hasShiftDown());
        return true;
    }
}
