package com.v2t.puellamagi.client.heartseed.workspace;

import com.v2t.puellamagi.foundation.client.ui.界面字体;
import com.v2t.puellamagi.foundation.geometry.球形摆放;
import com.v2t.puellamagi.foundation.world.方块碰撞;
import com.v2t.puellamagi.system.heartseed.workspace.魔力试样;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.List;

import static java.lang.Math.*;

/** 操作者私有的世界面片。文字、装饰和取点共用同一组轴，转头时不会追着准星跑。 */
record 悬浮书页(Vec3 中心,Vec3 右,Vec3 下,Vec3 前,double 单位) {
    悬浮书页(com.v2t.puellamagi.foundation.client.surface.光幕 幕) {
        this(幕.中心(),幕.右(),幕.下(),幕.前(),幕.单位());
    }
    record 落点(double x,double y) {
        boolean 位于(double x0,double y0,double 宽,double 高) {
            return abs(x-x0)<宽*.5 && abs(y-y0)<高*.5;
        }
    }

    static 悬浮书页 展开(Player 人,魔力试样 样,double 方位,double 高,double 距) {
        var 眼=样.环心();
        var 场=new 球形摆放(new 方块碰撞(人));
        var 望=样.环绕(toRadians(方位),距,高);
        var 位=场.靠近(眼,望,.53).orElse(望);
        var 法线=位.subtract(眼).normalize();
        var 横=样.下().cross(法线).normalize();
        if (横.lengthSqr()<.01) return new 悬浮书页(位,样.右(),样.下(),样.朝向(),.008);
        return new 悬浮书页(位,横,法线.cross(横),法线,clamp(位.distanceTo(眼)/316,.004,.011));
    }

    落点 命中(空间取景 视,double 遮挡) {
        double 正=视.前().dot(前);
        if (正<=1e-5) return null;
        double 深=中心.subtract(视.眼()).dot(前)/正;
        if (深<=.1 || 深>遮挡) return null;
        var 差=视.眼().add(视.前().scale(深)).subtract(中心);
        return new 落点(差.dot(右)/单位,差.dot(下)/单位);
    }

    Vec3 坐标(double x,double y) { return 中心.add(右.scale(x*单位)).add(下.scale(y*单位)); }

    private record 字样(String 文,double x,double y,int 色,double 倍,double 宽,boolean 左对齐) {}

    final class 绘制 {
        private final 空间画笔 笔;
        private final 空间取景 视;
        private final List<字样> 字列=new ArrayList<>();

        绘制(空间画笔 笔,空间取景 视) { this.笔=笔; this.视=视; }

        private 空间取景.点 点(double x,double y) { return 视.投影(坐标(x,y)); }
        void 线(double x,double y,double u,double v,int 色,double 亮度) {
            笔.线(点(x,y),点(u,v),1.28,色,亮度);
        }
        void 星(double x,double y,double 尺寸,int 色) {
            var 点=点(x,y);
            笔.星(点,尺寸*空间取景.焦距*单位/max(.3,-点.z()*魔力试样.单位),色,.95);
        }

        void 光(double x,double y,double r,int 色,double 亮度) {
            var p=点(x,y);
            笔.晕(p,r*空间取景.焦距*单位/max(.3,-p.z()*魔力试样.单位),色,亮度);
        }
        void 弧(double x,double y,double w,double h,double 起,double 终,int 色,double 亮度) {
            int n=(int)ceil(max(3,(终-起)*max(w,h)/2));
            var a=点(x+w*cos(起),y+h*sin(起));
            for(int i=1;i<=n;i++) {
                double t=起+(终-起)*i/n;
                var b=点(x+w*cos(t),y+h*sin(t));
                笔.线(a,b,1.36,色,亮度);
                a=b;
            }
        }
        void 底(double x,double y,double w,double h,int 色,double 遮) {
            var 中=点(x,y);
            var a=点(x+w,y);
            for (int i=1;i<=36;i++) {
                double 角=TAU*i/36;
                var b=点(x+w*cos(角),y+h*sin(角));
                笔.面(中,a,b,色,1,遮);
                a=b;
            }
        }

        void 字(String 文,double x,double y,int 色,double 倍) {
            字列.add(new 字样(文,x,y,色,倍,40,false));
        }
        void 行(String 键,double x,double y,int 色,double 倍,double 宽) {
            字列.add(new 字样(Component.translatable(键).getString(),x,y,色,倍,宽,true));
        }
        void 名(String 键,double x,double y,int 色) {
            字(Component.translatable(键).getString(),x,y,色,1);
        }

        void 提交(RenderLevelStageEvent 事件) {
            笔.提交图面(事件,视,false);
            var mc=Minecraft.getInstance();
            var 字体=界面字体.获取();
            var 批=mc.renderBuffers().bufferSource();
            var 变换=new Matrix4f();
            for (int i=0;i<3;i++) {
                var v=(i==0?右:i==1?下:前).scale(单位);
                变换.setColumn(i,new Vector4f((float)v.x,(float)v.y,(float)v.z,0));
            }
            var 坐标=中心.subtract(视.眼()).subtract(前.scale(.002));
            变换.setTranslation((float)坐标.x,(float)坐标.y,(float)坐标.z);
            变换.mulLocal(事件.getPoseStack().last().pose());
            for (var 字:字列) {
                float 倍=(float)min(字.倍,字.宽/max(1,字体.width(字.文)));
                var 位=new Matrix4f(变换).translate((float)字.x,(float)字.y,0).scale(倍);
                字体.drawInBatch(字.文,字.左对齐?0:-字体.width(字.文)*.5f,-字体.lineHeight*.44f,0xff000000|字.色,
                        false,位,批,Font.DisplayMode.NORMAL,0,LightTexture.FULL_BRIGHT);
            }
            批.endBatch();
        }
    }
}
