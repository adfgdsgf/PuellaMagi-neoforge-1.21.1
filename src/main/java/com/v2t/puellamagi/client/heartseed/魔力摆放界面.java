package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.client.heartseed.flow.构思草稿;
import com.v2t.puellamagi.client.heartseed.flow.摆放取景;
import com.v2t.puellamagi.client.transformation.preview.对象预览;
import com.v2t.puellamagi.foundation.client.render.渲染工具;
import com.v2t.puellamagi.foundation.geometry.空间参照;
import com.v2t.puellamagi.foundation.geometry.预览视角;
import com.v2t.puellamagi.system.heartseed.flow.魔力对象;
import com.v2t.puellamagi.system.heartseed.flow.魔力构思;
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
        }
        操作=-1;
        图.松开();
        按键组.clear();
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
            草稿.应用布置(Optional.of(图.结果()),图.视线());
            onClose();
        }));
    }

    private void 选项(int x,int y,String 键,BooleanSupplier 选中,boolean 可用,Runnable 选择) {
        var 提示=!可用 ? 文("need") : 键.equals("look") ? 文("sync") : null;
        按键组.add(new 按键(x-30,y,60,文(键),选中,()->可用,false,选择,提示));
    }

    @Override public void onClose() { minecraft.setScreen(上页); }

    @Override protected void 绘制页面(GuiGraphics g,int mx,int my,float partial) {
        天幕.显示(g,0,0,宽,高,1,1);
        居中(g,文("title"),横,19,122,金);
        居中(g,文("position"),74,96,86,金);
        居中(g,文("direction"),宽-74,96,86,蓝);
        居中(g,标注,74,70,106,白);
        居中(g,文(图.贴面()?"surface":"free"),宽-74,70,100,图.贴面()?金:蓝);
        显示摆放(g);
        int 中=宽-74;
        居中(g,文("far"),中-34,204,19,暗);
        居中(g,文("near"),中+34,204,19,蓝);
        画板图元.线(g,中-22,204,中+22,204,0x9ba1c9fa);
        画板图元.菱形(g,中,204,1,0xffa1c9fa);
        画板图元.菱形(g,中+(int)Math.round(图.相对深度()*22),204,2,0xfffce6ac);
        绘制按键(g,mx,my);
        var 提示=文(试动?"demo_hint":"hint");
        for (var b:按键组) if (b.提示()!=null && b.命中(mx,my)) 提示=b.提示();
        居中(g,提示,横,高-27,204,白);
    }

    private void 显示摆放(GuiGraphics g) {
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
        var 球=镜头.投影(关系.世界(系,魔力构思.半径()));
        var 角=new 预览视角(镜头.视角().横转()-转角,镜头.视角().俯仰());
        渲染工具.局部裁剪(g,横-半径-32,纵-半径-3,横+半径+32,纵+半径+3);
        try {
            对象预览.绘制(g,示意,角,(float)(横+人.x),(float)(纵+人.y),(float)镜头.单位());
            var 栈=g.pose();
            栈.pushPose();
            栈.translate(横,纵,260);
            画板图元.线(g,中心.x,中心.y,球.x,球.y,0x80b5e6ff);
            画板图元.菱形(g,(int)中心.x,(int)中心.y,2,0xfffae7a9);
            int x=(int)Math.round(球.x), y=(int)Math.round(球.y);
            int r=Math.max(4,(int)Math.round(图.球半径()));
            boolean 后方=球.z<人.z-.5;
            心种.显示(g,x-r,y-r,r*2,r*2,后方?.46f:.93f,1.22f);
            int 色=图.贴面()?0xfffee5ad:后方?0xb5bbafff:0xff9ffaff;
            for (int i=0;i<4;i++) {
                double a=i*Math.PI/2;
                画板图元.弧(g,x,y,r+2,r+2,a-.38,a+.38,色);
            }
            栈.popPose();
        } finally {g.disableScissor();}
    }

    private boolean 盘内(double x,double y) { return Math.hypot(x-横,y-纵)<=半径; }

    @Override protected boolean 点击页面(double x,double y,int button) {
        if (button==0 && 点按(x,y)) return true;
        if (操作!=-1 || !盘内(x,y) || button<0 || button>2) return false;
        试动=false;
        操作=button;
        if (button==0) 图.开始(x-横,y-纵,hasShiftDown());
        return true;
    }

    @Override protected boolean 拖动页面(double x,double y,int button,double dx,double dy) {
        if (button!=操作) return false;
        if (button==0) 图.拖动(x-横,y-纵,hasShiftDown());
        else 图.旋转(dx,dy,半径*3);
        return true;
    }

    @Override protected boolean 松开页面(double x,double y,int button) {
        if (button!=操作) return false;
        操作=-1;
        图.松开();
        return true;
    }

    @Override protected boolean 滚动页面(double x,double y,double dx,double dy) {
        if (!盘内(x,y) && 操作!=0) return false;
        试动=false;
        图.调深(dy,hasShiftDown());
        return true;
    }
}
