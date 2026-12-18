package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.foundation.client.ui.自适应界面;
import com.v2t.puellamagi.client.heartseed.画板图元.图标;
import com.v2t.puellamagi.client.heartseed.画板投影.视图;
import com.v2t.puellamagi.client.heartseed.画板投影.模式;
import com.v2t.puellamagi.system.heartseed.weave.环绕线组;
import com.v2t.puellamagi.core.network.packets.c2s.环绕方案包;
import com.v2t.puellamagi.core.config.客户端配置;
import com.v2t.puellamagi.foundation.client.ui.GUI按钮;
import com.v2t.puellamagi.foundation.client.ui.界面外观;
import com.v2t.puellamagi.foundation.client.ui.滑块外观;
import com.v2t.puellamagi.foundation.network.网络工具;
import com.v2t.puellamagi.system.heartseed.weave.环绕图;
import com.v2t.puellamagi.system.heartseed.weave.环绕方案;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.Util;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

/** 环面、俯视和展开图共享一份图稿。转动仅改变观察方向。 */
public final class 环绕画板 extends 自适应界面 {
    private final Screen 上页;
    private 布线草稿 稿;
    private int x,y,w,h,中线,顶,底,左,右,人偶,半宽;
    private double 朝向;
    private enum 操作 { 空闲,旋转,调速,调高,整圈,绘制 }
    private 操作 操作中=操作.空闲;
    private boolean 已拖动;
    private 模式 当前模式;
    private 画板转速条 转速条;
    private 视图 当前视图;
    private double 层高 = .5;
    private 环绕图 上次;
    private 环绕线组 布局;
    private double 缓存半径,缓存高度,缓存线径;
    private long 上次推进;
    private double 按下X,按下Y,笔尖X,笔尖Y;
    private record 键(int x,int y,int w,int h,图标 icon,int index,Runnable press,boolean selected) {}
    private final java.util.List<键> 按钮 = new java.util.ArrayList<>();

    public 环绕画板(Screen parent) {
        super(Component.translatable("coil.edit"),408,244);
        上页 = parent;
    }

    @Override protected void init() {
        if (稿 == null) 稿 = new 布线草稿(环绕方案.读取(minecraft.player));
        if (当前模式==null) 当前模式=客户端配置.画板环视.get() ? 模式.环视 : 模式.单人;
        w = 版宽;
        h = 版高;
        x = 0;
        y = 0;
        中线 = x+w/3;
        转速条=new 画板转速条(x+16,中线-6,y+17);
        顶 = y+38;
        底 = y+h-46;
        左 = 中线+10;
        右 = x+w-14;
        人偶 = (x+中线)/2;
        半宽 = (int)Math.round((底-顶)*环绕方案.标准半径(minecraft.player)/环绕方案.标准高度(minecraft.player));
        刷新按钮();
    }

    private void 视图切换(模式 mode) {
        当前模式=mode;
        if (mode!=模式.展开 && 客户端配置.画板环视.get()!=(mode==模式.环视)) {
            客户端配置.画板环视.set(mode==模式.环视);
            客户端配置.SPEC.save();
        }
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
        int step=Math.min(32,(右-左-4)/7);
        int bx=左;
        for (var mode:模式.values()) {
            var icon=switch (mode) {
                case 单人 -> 图标.单人;
                case 环视 -> 图标.环视;
                case 展开 -> 图标.摊开;
            };
            按钮.add(new 键(bx,by,step-2,17,icon,0,()->视图切换(mode),当前模式==mode));
            bx+=step;
        }
        按钮.add(new 键(bx,by,step-2,17,图标.归正,0,()->{朝向=0;层高=.5;},false));
        int space=右-bx-step-8, cancel=space*2/5;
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

    @Override protected void 绘制页面(GuiGraphics g,int mx,int my,float t) {
        g.fill(0,0,版宽,版高,0x90070614);
        界面外观.主面板(g,x,y,w,h);
        var p = minecraft.player;
        if (p == null) return;
        if (当前视图!=null && 已拖动 && Util.getMillis()-上次推进>=1000/net.minecraft.SharedConstants.TICKS_PER_SECOND)
            试画(笔尖X,笔尖Y,false);
        var projection = 投影(p);
        if (当前模式==模式.展开) {
            界面外观.详情(g,x+10,顶-13,中线-x-13,底-顶+27);
            界面外观.详情(g,左-5,顶-13,右-左+10,底-顶+27);
        } else 界面外观.详情(g,x+9,顶-13,w-18,底-顶+27);
        转速条.绘制(g,操作中==操作.调速 || 转速条.命中(mx,my));
        键 hoveredButton = null;
        for (var b : 按钮) {
            boolean enabled = b.icon!=图标.删除 || 稿.选线()>=0;
            boolean hover = 操作中==操作.空闲 && GUI按钮.命中检测(mx,my,b.x,b.y,b.w,b.h);
            if (hover && b.icon.名称!=null) hoveredButton = b;
            界面外观.按钮(g,b.x,b.y,b.w,b.h,hover && enabled,b.selected,enabled?1:.45f);
            int color = !enabled ? 0xff6e6575 : b.selected ? 画板图元.亮 : 0xffdccdef;
            b.icon.绘制(g,b.x+b.w/2,b.y+b.h/2,b.index,color);
        }
        var draft = 稿.预览();
        var budget = 环绕方案.余量(p);
        if (budget.有限()) 画板图元.余量条(g,左+118,y+17,右-左-121,budget,draft.总长(projection.半径(),projection.高度()));
        var layout = 排布(p,draft,projection);
        if (当前模式==模式.展开) {
            for (int k=0;k<=8;k++) {
                int gx=左+(右-左)*k/8, gy=顶+(底-顶)*k/8;
                g.fill(gx,顶,gx+1,底+1,k==4 ? 0x8076bed2 : 0x353c6288);
                g.fill(左,gy,右+1,gy+1,0x4058769c);
            }
            int center=左+(int)Math.round((.5+环绕图.短弧(朝向))*(右-左));
            画板图元.菱形(g,center,顶-4,2,画板图元.亮);
            g.fill(center,顶,center+1,底,0x359dd6f3);
        } else 俯视底图(g,projection);
        if (当前模式==模式.环视) 画环面(g,p,projection);
        else 画人偶(g,p,projection,projection.中心(),朝向,projection.画区左()-8,projection.画区右()+8);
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
        if (当前模式!=模式.展开) {
            int y0=(int)Math.round(projection.屏高(层高)),bar=projection.分界();
            滑块外观.垂直(g,bar,projection.顶(),projection.底(),层高,
                    操作中==操作.调高 || projection.在高度轴(mx,my));
            for (int i=projection.画区左();i<projection.画区右();i+=5)
                g.fill(i,y0,i+2,y0+1,0x75f2c888);
        }
        var panels=当前模式.面板;
        for (int i=0;i<layout.各笔().size();i++) {
            var start=layout.各笔().get(i).局部().getFirst();
            for (var panel:panels) {
                var at=projection.显示(panel,start.x,start.y,start.z);
                if (panel==视图.展开) {
                    var source=draft.各笔().get(i).点().getFirst();
                    at=projection.显示(panel,source.u(),source.h(),0);
                }
                int tint=selected==i ? 画板图元.亮 : at.近侧() ? 画板图元.蓝 : 0x927a94bf;
                落点标记(g,at,selected==i ? 2 : 1,tint);
            }
        }
        var hover=当前视图!=null ? 当前视图 : projection.区域(mx,my);
        if (当前模式!=模式.展开) 整圈按钮(g,projection,projection.在圆心(mx,my));
        if ((操作中==操作.空闲 || 操作中==操作.绘制) && hover!=null) {
            boolean drawing=当前视图!=null && 已拖动;
            for (var panel:panels) 落点标记(g,projection.光标(hover,panel,drawing ? 笔尖X : mx,drawing ? 笔尖Y : my),2,画板图元.亮);
        }
        g.pose().popPose();
        if (当前模式!=模式.环视) {
            int cx=projection.中心();
            画板图元.弧(g,cx,底+5,11,3,0,Math.TAU,0x917f7fba);
            画板图元.菱形(g,cx+(int)Math.round(11*Math.sin(朝向*Math.TAU)),底+5+(int)Math.round(3*Math.cos(朝向*Math.TAU)),1,画板图元.亮);
        }
        if (hoveredButton!=null) setTooltipForNextRenderPass(hoveredButton.icon.名称);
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

    private static void 落点标记(GuiGraphics g,画板投影.屏点 point,int size,int color) {
        int x=(int)Math.round(point.x()),y=(int)Math.round(point.y());
        画板图元.菱形(g,x,y,size,color);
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
        double radius=环绕方案.标准半径(player), height=环绕方案.标准高度(player);
        int diskSpace=Math.min(w/4,(底-顶)*5/8+20);
        var strip=周向画带.布置(x+14,右-diskSpace,(底-顶)*radius/height,朝向);
        int inset=当前模式!=模式.环视 ? 0 : Math.max(0,(int)Math.round(((底-顶)-strip.半径()*height/radius)/2));
        int center=当前模式==模式.单人 ? (x+12+左+(右-左)/4)/2 : 人偶;
        return new 画板投影(左,右,顶+inset,底-inset,center,半宽,strip,radius,height,当前模式,层高);
    }

    private void 画环面(GuiGraphics g, Player p,画板投影 view) {
        var strip=view.画带();
        com.v2t.puellamagi.foundation.client.render.渲染工具.局部裁剪(g,strip.左(),view.顶()-9,strip.右(),view.底()+10);
        try {
            for (int i=strip.首面();i<=strip.末面();i++) {
                int a=strip.分隔(i),b=strip.分隔(i+1);
                if (b<=strip.左() || a>=strip.右()) continue;
                for (int v=view.顶();v<view.底();v+=5) g.fill(a,v,a+1,v+2,0x385b91b9);
                画人偶(g,p,view,strip.中心(i),strip.方位(i),a,b);
                int cx=Math.round(strip.中心(i)), cy=view.底()+5;
                double angle=strip.方位(i)*Math.TAU;
                画板图元.弧(g,cx,cy,10,3,0,Math.TAU,0x917f7fba);
                画板图元.菱形(g,cx+(int)Math.round(10*Math.sin(angle)),cy+(int)Math.round(3*Math.cos(angle)),1,画板图元.亮);
            }
        } finally { g.disableScissor(); }
    }

    private void 画人偶(GuiGraphics g,Player p,画板投影 view,float cx,double yaw,int left,int right) {
        float body=p.yBodyRot, old=p.yBodyRotO, head=p.yHeadRot, previous=p.yHeadRotO, pitch=p.getXRot();
        com.v2t.puellamagi.foundation.client.render.渲染工具.局部裁剪(g,left,view.顶()-9,right,view.底()+3);
        try {
            p.yBodyRot=p.yBodyRotO=p.yHeadRot=p.yHeadRotO=180+(float)(yaw*360);
            p.setXRot(0);
            InventoryScreen.renderEntityInInventory(g,cx,view.中高(),(view.底()-view.顶())/p.getBbHeight(),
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

    @Override protected boolean 点击页面(double mx,double my,int button) {
        var view=投影(minecraft.player);
        if (操作中!=操作.空闲) return false;
        if (button==1) {
            boolean onStrip=当前模式!=模式.展开 && mx>=x+10 && mx<view.分界() && my>=顶-8 && my<=底+8;
            if (!onStrip && view.区域(mx,my)==null) return false;
            操作中=操作.旋转;
            return true;
        }
        if (button!=0) return false;
        if (转速条.命中(mx,my)) {
            操作中=操作.调速;
            转速条.调整(mx);
            return true;
        }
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
        } else {
            // 同一段时间的转角与鼠标位移只生成一个采样点，避免斜向拖动出现台阶。
            double seconds=Math.clamp(Util.getMillis()-上次推进,0,100)/1000.;
            double speed=投影(minecraft.player).转速(当前视图,笔尖X)*转速条.倍率();
            if (speed==0 && mx==笔尖X && my==笔尖Y) {
                上次推进=Util.getMillis();
                return;
            }
            朝向+=speed*seconds;
        }
        上次推进=Util.getMillis();
        笔尖X=mx;
        笔尖Y=my;
        采样(mx,my);
    }

    @Override protected boolean 拖动页面(double mx,double my,int button,double dx,double dy) {
        if (操作中==操作.旋转 && button==1) {
            double period=当前模式==模式.环视 ? 投影(minecraft.player).画带().周宽() : 4*半宽;
            朝向=环绕图.短弧(朝向-dx/period);
            return true;
        }
        if (button!=0) return false;
        if (操作中==操作.调速) { 转速条.调整(mx); return true; }
        if (操作中==操作.调高) { 层高=投影(minecraft.player).高度值(my); return true; }
        if (当前视图==null) return false;
        试画(mx,my,false);
        return true;
    }
    @Override protected boolean 滚动页面(double mx,double my,double dx,double dy) {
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
    @Override protected boolean 松开页面(double mx,double my,int button) {
        var action=操作中;
        if (action==操作.空闲 || button!=(action==操作.旋转 ? 1 : 0)) return false;
        操作中=操作.空闲;
        if (action==操作.调速) {
            转速条.调整(mx);
            转速条.保存();
        }
        if (action==操作.整圈 && 投影(minecraft.player).在圆心(mx,my)) 稿.绕一圈(朝向,层高);
        if (action!=操作.绘制) return true;
        试画(mx,my,false);
        if (已拖动) 稿.提交(稿.预览());
        else {
            var view=投影(minecraft.player);
            稿.点选(view.命中(稿.当前(),排布(minecraft.player,稿.当前(),view),当前视图,按下X,按下Y));
        }
        当前视图=null;
        朝向=环绕图.短弧(朝向);
        return true;
    }
    @Override public boolean keyPressed(int key,int scan,int mods) {
        if (操作中!=操作.空闲) return super.keyPressed(key,scan,mods);
        if (key==GLFW.GLFW_KEY_DELETE || key==GLFW.GLFW_KEY_BACKSPACE) { 稿.删除选线(); return true; }
        if (key==GLFW.GLFW_KEY_Z && hasControlDown()) { 稿.撤销(); return true; }
        return super.keyPressed(key,scan,mods);
    }
}
