package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.client.heartseed.画板图元.图标;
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
    private boolean 旋转,画图,画人;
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
        按钮.add(new 键(x+12,by,42,17,图标.撤销,0,()->{稿.撤销();},false));
        按钮.add(new 键(x+57,by,42,17,图标.清空,0,()->{稿.提交(环绕图.空);},false));
        按钮.add(new 键(右-115,by,48,17,图标.取消,0,this::onClose,false));
        按钮.add(new 键(右-64,by,64,17,图标.保存,0,this::保存,true));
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
            界面外观.按钮(g,b.x,b.y,b.w,b.h,GUI按钮.命中检测(mx,my,b.x,b.y,b.w,b.h),b.selected,1);
            b.icon.绘制(g,b.x+b.w/2,b.y+b.h/2,b.index,b.selected ? 画板图元.亮 : 0xffdccdef);
        }
        var p = minecraft.player;
        if (p == null) return;
        var draft = 稿.预览();
        var budget = 环绕方案.余量(p);
        double radius = 环绕方案.标准半径(p), height = 环绕方案.标准高度(p);
        画板图元.余量条(g,左+118,y+17,右-左-121,budget,draft.总长(radius,height));
        for (int k=0;k<=8;k++) {
            int gx = 左+(右-左)*k/8, gy = 顶+(底-顶)*k/8;
            g.fill(gx,顶,gx+1,底+1,k==4 ? 0x8076bed2 : 0x353c6288);
            g.fill(左,gy,右+1,gy+1,0x4058769c);
        }
        int center = 左+(int)Math.round((.5+环绕图.短弧(朝向))*(右-左));
        画板图元.菱形(g,center,顶-4,2,画板图元.亮);
        g.fill(center,顶,center+1,底,0x359dd6f3);
        double walked = 0;
        g.enableScissor(x+12,顶-9,中线-5,底+3);
        try { 画人偶(g,p); } finally { g.disableScissor(); }
        g.pose().pushPose();
        g.pose().translate(0,0,210);
        for (var stroke : draft.各笔()) {
            var points = stroke.点();
            for (int j=1;j<points.size();j++) {
                var a = points.get(j-1);
                var b = points.get(j);
                double len = a.距离(b,radius,height);
                double u = 环绕图.短弧(a.u())+.5;
                double v = u+a.到(b);
                double ay = 底-(底-顶)*a.h(), by = 底-(底-顶)*b.h();
                int n = Math.max(1,(int)Math.ceil(Math.abs(a.到(b))*64));
                for (int k=0;k<n;k++) {
                    double start = (double)k/n, stop = (double)(k+1)/n;
                    double angle = (a.u()-朝向+a.到(b)*start)*Math.TAU;
                    double next = angle+a.到(b)*Math.TAU/n;
                    int tint = 画板图元.颜色(budget.判定(walked+len*(start+stop)/2));
                    double x0=u+(v-u)*start, x1=u+(v-u)*stop;
                    double y0=ay+(by-ay)*start, y1=ay+(by-ay)*stop;
                    展开线(g,x0,y0,x1,y1,tint);
                    画板图元.线(g,人偶+半宽*Math.sin(angle),y0,人偶+半宽*Math.sin(next),y1,
                            Math.cos(angle)>0 ? tint : (tint & 0xffffff) | 0x43000000);
                }
                walked += len;
            }
        }
        g.pose().popPose();
        if (在图内(mx,my)) {
            g.fill(mx,顶,mx+1,底,0x50ffffff);
            g.fill(左,my,右,my+1,0x50ffffff);
        }
        画板图元.弧(g,人偶,底+5,11,3,.4,Math.PI*1.91,0xffab9bbb);
        画板图元.线(g,人偶+10,底+4,人偶+7,底+2,画板图元.亮);
        画板图元.线(g,人偶+10,底+4,人偶+7,底+6,画板图元.亮);
    }

    private void 展开线(GuiGraphics g,double a,double ay,double b,double by,int color) {
        double w = 右-左;
        if (Math.floor(a) == Math.floor(b)) {
            画板图元.线(g,左+w*(a-Math.floor(a)),ay,左+w*(b-Math.floor(a)),by,color);
            return;
        }
        double edge = Math.ceil(Math.min(a,b));
        double y = ay+(by-ay)*(edge-a)/(b-a);
        画板图元.线(g,左+w*(a-Math.floor(a)),ay,b>a?右:左,y,color);
        画板图元.线(g,b>a?左:右,y,左+w*(b-Math.floor(b)),by,color);
    }

    private void 画人偶(GuiGraphics g, Player p) {
        float body=p.yBodyRot, old=p.yBodyRotO, head=p.yHeadRot, previous=p.yHeadRotO, pitch=p.getXRot();
        try {
            p.yBodyRot=p.yBodyRotO=p.yHeadRot=p.yHeadRotO=180+(float)(朝向*360);
            p.setXRot(0);
            InventoryScreen.renderEntityInInventory(g,人偶,(顶+底)*.5f,(底-顶)/p.getBbHeight(),
                    new Vector3f(0,p.getBbHeight()*.5f,0),new Quaternionf().rotateZ((float)Math.PI),new Quaternionf(),p);
        } finally {
            p.yBodyRot=body; p.yBodyRotO=old; p.yHeadRot=head; p.yHeadRotO=previous; p.setXRot(pitch);
        }
    }

    private boolean 在图内(double mx,double my) { return mx>=左 && mx<=右 && my>=顶 && my<=底; }
    private void 采样(double mx,double my) {
        double u = 画图 ? (mx-左)/(右-左)-.5 : 朝向+Math.asin(Math.clamp((mx-人偶)/半宽,-1,1))/Math.TAU;
        稿.落笔(环绕图.定位.取(u,(底-my)/(底-顶)));
    }

    @Override public boolean mouseClicked(double mx,double my,int button) {
        if (button==1 && mx>=x && mx<中线 && my>=顶 && my<=底) { 旋转=true; return true; }
        if (button!=0) return false;
        for (var b : 按钮) if (GUI按钮.命中检测((int)mx,(int)my,b.x,b.y,b.w,b.h)) {
            b.press.run();
            return true;
        }
        画图=在图内(mx,my);
        画人=Math.abs(mx-人偶)<=半宽 && my>=顶 && my<=底;
        if (!画图 && !画人) return false;
        采样(mx,my);
        return true;
    }
    @Override public boolean mouseDragged(double mx,double my,int button,double dx,double dy) {
        if (旋转 && button==1) { 朝向-=dx/(4*半宽); return true; }
        if (button!=0 || !(画图||画人)) return false;
        采样(mx,my);
        return true;
    }
    @Override public boolean mouseScrolled(double mx,double my,double dx,double dy) {
        if (mx>=中线) return false;
        朝向+=dy/24;
        if (画人) 采样(mx,my);
        return true;
    }
    @Override public boolean mouseReleased(double mx,double my,int button) {
        if (button==1) 旋转=false;
        if (button!=0 || !(画图||画人)) return false;
        采样(mx,my);
        画图=画人=false;
        var draft=稿.预览();
        稿.提交(draft);
        return true;
    }
    @Override public boolean keyPressed(int key,int scan,int mods) {
        if (key==GLFW.GLFW_KEY_Z && hasControlDown()) { 稿.撤销(); return true; }
        return super.keyPressed(key,scan,mods);
    }
}
