package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.client.heartseed.画板图元.图标;
import com.v2t.puellamagi.client.heartseed.画板投影.视图;
import com.v2t.puellamagi.system.heartseed.weave.环绕线组;
import com.v2t.puellamagi.core.network.packets.c2s.环绕方案包;
import com.v2t.puellamagi.foundation.client.ui.GUI按钮;
import com.v2t.puellamagi.foundation.client.ui.界面外观;
import com.v2t.puellamagi.foundation.network.网络工具;
import com.v2t.puellamagi.system.heartseed.weave.环绕图;
import com.v2t.puellamagi.system.heartseed.weave.环绕方案;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

/** 人偶与展开图编辑同一组身体坐标。正面居中，展开图两端是同一条背部接缝。 */
public final class 环绕画板 extends Screen {
    private final Screen 上页;
    private 布线草稿 稿;
    private int x,y,w,h,中线,顶,底,左,右,人偶,半宽;
    private double 朝向;
    private enum 操作 { 空闲,旋转,调高,整圈,绘制 }
    private 操作 操作中=操作.空闲;
    private boolean 已拖动,展开模式;
    private 视图 当前视图;
    private double 层高 = .5;
    private 环绕图 上次;
    private 环绕线组 布局;
    private double 缓存半径,缓存高度,缓存线径;
    private static final 视图[] 三视 = {视图.正视,视图.侧视,视图.俯视};
    private static final 视图[] 平面 = {视图.正视,视图.展开};
    private double 按下X,按下Y;
    private record 键(int x,int y,int w,int h,图标 icon,int index,Runnable press,boolean selected) {}
    private final java.util.List<键> 按钮 = new java.util.ArrayList<>();

    public 环绕画板(Screen parent) {
        super(Component.translatable("coil.edit"));
        上页 = parent;
    }

    @Override protected void init() {
        if (稿 == null) 稿 = new 布线草稿(环绕方案.读取(minecraft.player));
        w = Math.min(408,width-8);
        h = Math.min(244,height-8);
        x = (width-w)/2;
        y = (height-h)/2;
        中线 = x+w/3;
        顶 = y+38;
        底 = y+h-46;
        左 = 中线+10;
        右 = x+w-14;
        人偶 = (x+中线)/2;
        半宽 = (int)Math.round((底-顶)*环绕方案.标准半径(minecraft.player)/环绕方案.标准高度(minecraft.player));
        刷新按钮();
    }

    private void 视图切换(boolean flat) {
        展开模式=flat;
        刷新按钮();
    }

    private void 刷新按钮() {
        按钮.clear();
        for (int i = 0; i < 环绕方案.数量; i++) {
            int slot = i;
            按钮.add(new 键(左+i*35,y+10,31,15,图标.方案,i,()->{
                稿.切换(slot);
                刷新按钮();
            },i == 稿.编号()));
        }
        int by = y+h-28;
        按钮.add(new 键(x+12,by,30,17,图标.撤销,0,稿::撤销,false));
        按钮.add(new 键(x+45,by,30,17,图标.删除,0,稿::删除选线,false));
        按钮.add(new 键(x+81,by,30,17,图标.清空,0,()->{稿.提交(环绕图.空);},false));
        int step=Math.min(34,(右-左-4)/5);
        按钮.add(new 键(左,by,step-2,17,图标.三视,0,()->视图切换(false),!展开模式));
        按钮.add(new 键(左+step,by,step-2,17,图标.摊开,0,()->视图切换(true),展开模式));
        按钮.add(new 键(左+step*2,by,step-2,17,图标.归正,0,()->{朝向=0;层高=.5;},false));
        int space=右-左-3*step-8, cancel=space*2/5;
        按钮.add(new 键(右-space,by,cancel,17,图标.取消,0,this::onClose,false));
        按钮.add(new 键(右-space+cancel+3,by,space-cancel-3,17,图标.保存,0,this::保存,true));
    }

    private void 保存() {
        var plans = 稿.方案();
        网络工具.发送到服务端(new 环绕方案包(plans));
        onClose();
    }

    @Override public void onClose() { minecraft.setScreen(上页); }
    @Override public boolean isPauseScreen() { return false; }

    @Override public void render(GuiGraphics g,int mx,int my,float t) {
        g.fill(0,0,width,height,0x90070614);
        界面外观.主面板(g,x,y,w,h);
        界面外观.详情(g,x+10,顶-13,中线-x-13,底-顶+27);
        界面外观.详情(g,左-5,顶-13,右-左+10,底-顶+27);
        画板图元.弧(g,人偶,y+18,18,4,.08,Math.TAU-.08,0xffab9bbb);
        画板图元.菱形(g,人偶+(int)Math.round(18*Math.sin(朝向*Math.TAU)),y+18+(int)Math.round(4*Math.cos(朝向*Math.TAU)),2,画板图元.亮);
        for (var b : 按钮) {
            boolean enabled = b.icon!=图标.删除 || 稿.选线()>=0;
            boolean hover = enabled && GUI按钮.命中检测(mx,my,b.x,b.y,b.w,b.h);
            界面外观.按钮(g,b.x,b.y,b.w,b.h,hover,b.selected,enabled?1:.45f);
            int color = !enabled ? 0xff6e6575 : b.selected ? 画板图元.亮 : 0xffdccdef;
            b.icon.绘制(g,b.x+b.w/2,b.y+b.h/2,b.index,color);
        }
        var p = minecraft.player;
        if (p == null) return;
        var draft = 稿.预览();
        var budget = 环绕方案.余量(p);
        var projection = 投影(p);
        if (budget.有限()) 画板图元.余量条(g,左+118,y+17,右-左-121,budget,draft.总长(projection.半径(),projection.高度()));
        var layout = 排布(p,draft,projection);
        if (展开模式) {
            for (int k=0;k<=8;k++) {
                int gx=左+(右-左)*k/8, gy=顶+(底-顶)*k/8;
                g.fill(gx,顶,gx+1,底+1,k==4 ? 0x8076bed2 : 0x353c6288);
                g.fill(左,gy,右+1,gy+1,0x4058769c);
            }
            int center=左+(int)Math.round((.5+环绕图.短弧(朝向))*(右-左));
            画板图元.菱形(g,center,顶-4,2,画板图元.亮);
            g.fill(center,顶,center+1,底,0x359dd6f3);
        } else {
            画人偶(g,p,projection.侧心(),projection.方位(视图.侧视));
            俯视底图(g,projection);
        }
        画人偶(g,p,人偶,朝向);
        g.pose().pushPose();
        g.pose().translate(0,0,210);
        int selected=稿.选线();
        projection.投影(draft,layout,(id,panel,front,ax,ay,bx,by,distance) -> {
            int tint=画板图元.颜色(budget.判定(distance));
            if (selected==id) {
                double dx=Math.abs(by-ay)>Math.abs(bx-ax)?1:0,dy=1-dx;
                画板图元.线(g,ax-dx,ay-dy,bx-dx,by-dy,0x79d38af9);
                画板图元.线(g,ax+dx,ay+dy,bx+dx,by+dy,0x79d38af9);
                tint=front ? 0xfffff1ad : 0xaaecc0ff;
            } else if (!front || selected>=0) tint=(tint & 0xffffff) | (front ? 0x76000000 : 0x43000000);
            画板图元.线(g,ax,ay,bx,by,tint);
        });
        if (!展开模式) {
            int y0=(int)Math.round(projection.屏高(层高)),bar=projection.分界();
            g.fill(bar,顶,bar+1,底,0x998eb8e4);
            画板图元.菱形(g,bar,y0,4,画板图元.亮);
            for (int cx:new int[]{人偶,projection.侧心()})
                for (int i=-半宽;i<半宽;i+=5) g.fill(cx+i,y0,cx+i+2,y0+1,0x75f2c888);
        }
        var panels=展开模式 ? 平面 : 三视;
        for (int i=0;i<layout.各笔().size();i++) {
            var start=layout.各笔().get(i).局部().getFirst();
            for (var panel:panels) {
                var at=projection.显示(panel,start.x,start.y,start.z);
                if (panel==视图.展开) {
                    var source=draft.各笔().get(i).点().getFirst();
                    at=projection.显示(panel,source.u(),source.h(),0);
                }
                int tint=selected==i ? 画板图元.亮 : at.近侧() ? 画板图元.蓝 : 0x927a94bf;
                画板图元.菱形(g,(int)Math.round(at.x()),(int)Math.round(at.y()),selected==i ? 2 : 1,tint);
            }
        }
        var hover=当前视图!=null ? 当前视图 : projection.区域(mx,my);
        if (!展开模式) 整圈按钮(g,projection,projection.在圆心(mx,my));
        if ((操作中==操作.空闲 || 操作中==操作.绘制) && hover!=null) {
            var at=projection.落点(hover,mx,my);
            for (var panel:panels) 标点(g,projection,panel,at);
        }
        g.pose().popPose();
        画板图元.弧(g,人偶,底+5,11,3,.4,Math.PI*1.91,0xffab9bbb);
        画板图元.线(g,人偶+10,底+4,人偶+7,底+2,画板图元.亮);
        画板图元.线(g,人偶+10,底+4,人偶+7,底+6,画板图元.亮);
    }

    private 环绕线组 排布(Player p,环绕图 draft,画板投影 view) {
        double diameter=环绕方案.线径();
        if (!draft.equals(上次) || 缓存半径!=view.半径() || 缓存高度!=view.高度() || 缓存线径!=diameter) {
            上次=draft;
            缓存半径=view.半径();
            缓存高度=view.高度();
            缓存线径=diameter;
            布局=环绕方案.排布(p,draft);
        }
        return 布局;
    }

    private static void 标点(GuiGraphics g,画板投影 view,视图 panel,画板投影.笔尖 at) {
        var v=view.显示(panel,at.u(),at.h(),0);
        画板图元.菱形(g,(int)Math.round(v.x()),(int)Math.round(v.y()),2,画板图元.亮);
    }

    private void 俯视底图(GuiGraphics g,画板投影 view) {
        int cx=view.圆心(), cy=view.中高(), r=view.圆径();
        画板图元.弧(g,cx,cy,r,r,0,Math.TAU,0xaaa6ccef);
        画板图元.弧(g,cx,cy,r-3,r-3,0,Math.TAU,0x453378b0);
        for (int i=0;i<16;i++) {
            double a=i*Math.TAU/16, dx=Math.sin(a),dy=Math.cos(a);
            int l=i%4==0 ? 6 : 3;
            画板图元.线(g,cx+dx*(r-l),cy+dy*(r-l),cx+dx*r,cy+dy*r,0xaa93bbd5);
        }
        var pose=g.pose();
        pose.pushPose();
        pose.translate(cx,cy,0);
        pose.mulPose(new Quaternionf().rotateZ((float)(朝向*Math.TAU)));
        画板图元.线(g,-4,r*.43,0,r*.57,画板图元.亮);
        画板图元.线(g,4,r*.43,0,r*.57,画板图元.亮);
        pose.popPose();
    }

    private void 整圈按钮(GuiGraphics g,画板投影 view,boolean hover) {
        int cx=view.圆心(),cy=view.中高(),r=(int)Math.round(view.圆径()*.28);
        int c=hover ? 画板图元.亮 : 画板图元.蓝;
        画板图元.弧(g,cx,cy,r,r,0,Math.TAU,hover ? 0xffab87e9 : 0x997b649d);
        int inner=(int)(r*.64);
        画板图元.弧(g,cx,cy,inner,inner/2,-.8,Math.TAU-1.35,c);
        画板图元.线(g,cx,cy-inner/2-2,cx+4,cy-inner/2,c);
        画板图元.线(g,cx,cy-inner/2+2,cx+4,cy-inner/2,c);
    }

    private 画板投影 投影(Player player) {
        return new 画板投影(左,右,顶,底,人偶,半宽,朝向,环绕方案.标准半径(player),环绕方案.标准高度(player),展开模式,层高);
    }

    private void 画人偶(GuiGraphics g, Player p,int cx,double yaw) {
        float body=p.yBodyRot, old=p.yBodyRotO, head=p.yHeadRot, previous=p.yHeadRotO, pitch=p.getXRot();
        g.enableScissor(cx-半宽-8,顶-9,cx+半宽+8,底+3);
        try {
            p.yBodyRot=p.yBodyRotO=p.yHeadRot=p.yHeadRotO=180+(float)(yaw*360);
            p.setXRot(0);
            InventoryScreen.renderEntityInInventory(g,cx,(顶+底)*.5f,(底-顶)/p.getBbHeight(),
                    new Vector3f(0,p.getBbHeight()*.5f,0),new Quaternionf().rotateZ((float)Math.PI),new Quaternionf(),p);
        } finally {
            p.yBodyRot=body; p.yBodyRotO=old; p.yHeadRot=head; p.yHeadRotO=previous; p.setXRot(pitch);
            g.disableScissor();
        }
    }

    private void 采样(double mx,double my) {
        var projection=投影(minecraft.player);
        if (当前视图==视图.俯视 && projection.在圆心(mx,my)) return;
        var at=projection.落点(当前视图,mx,my);
        if (当前视图==视图.俯视) 稿.沿圆采样(at.u(),at.h());
        else {
            层高=at.h();
            稿.采样(at.u(),at.h());
        }
    }

    @Override public boolean mouseClicked(double mx,double my,int button) {
        var view=投影(minecraft.player);
        if (操作中!=操作.空闲) return false;
        if (button==1 && view.区域(mx,my)!=null) { 操作中=操作.旋转; return true; }
        if (button!=0) return false;
        for (var b : 按钮) if (GUI按钮.命中检测((int)mx,(int)my,b.x,b.y,b.w,b.h)) {
            b.press.run();
            return true;
        }
        if (view.在圆心(mx,my)) {
            操作中=操作.整圈;
            return true;
        }
        if (view.在高度轴(mx,my)) {
            操作中=操作.调高;
            层高=view.高度值(my);
            return true;
        }
        当前视图=view.区域(mx,my);
        if (当前视图==null) { 稿.取消(); return false; }
        操作中=操作.绘制;
        按下X=mx;
        按下Y=my;
        已拖动=false;
        return true;
    }

    private void 试画(double mx,double my,boolean rotate) {
        if (!已拖动) {
            if (!rotate && !投影(minecraft.player).可起笔(mx-按下X,my-按下Y)) return;
            已拖动=true;
            采样(按下X,按下Y);
        }
        采样(mx,my);
    }

    @Override public boolean mouseDragged(double mx,double my,int button,double dx,double dy) {
        if (操作中==操作.旋转 && button==1) { 朝向-=dx/(4*半宽); return true; }
        if (button!=0) return false;
        if (操作中==操作.调高) { 层高=投影(minecraft.player).高度值(my); return true; }
        if (当前视图==null) return false;
        试画(mx,my,false);
        return true;
    }
    @Override public boolean mouseScrolled(double mx,double my,double dx,double dy) {
        var view=投影(minecraft.player);
        var which=当前视图!=null ? 当前视图 :
                view.在圆心(mx,my) || view.在高度轴(mx,my) ? 视图.俯视 : view.区域(mx,my);
        if (which==视图.展开 || which==null) return false;
        if (当前视图!=null && !已拖动) 试画(mx,my,true);
        if (which==视图.俯视) 层高=Math.clamp(层高+dy/32,0,1);
        else 朝向+=dy/24;
        if (当前视图!=null) 采样(mx,my);
        return true;
    }
    @Override public boolean mouseReleased(double mx,double my,int button) {
        var action=操作中;
        if (action==操作.空闲 || button!=(action==操作.旋转 ? 1 : 0)) return false;
        操作中=操作.空闲;
        if (action==操作.整圈 && 投影(minecraft.player).在圆心(mx,my)) 稿.绕一圈(朝向,层高);
        if (action!=操作.绘制) return true;
        试画(mx,my,false);
        if (已拖动) 稿.提交(稿.预览());
        else {
            var view=投影(minecraft.player);
            稿.点选(view.命中(稿.当前(),排布(minecraft.player,稿.当前(),view),当前视图,按下X,按下Y));
        }
        当前视图=null;
        return true;
    }
    @Override public boolean keyPressed(int key,int scan,int mods) {
        if (操作中!=操作.空闲) return super.keyPressed(key,scan,mods);
        if (key==GLFW.GLFW_KEY_DELETE || key==GLFW.GLFW_KEY_BACKSPACE) { 稿.删除选线(); return true; }
        if (key==GLFW.GLFW_KEY_Z && hasControlDown()) { 稿.撤销(); return true; }
        return super.keyPressed(key,scan,mods);
    }
}
