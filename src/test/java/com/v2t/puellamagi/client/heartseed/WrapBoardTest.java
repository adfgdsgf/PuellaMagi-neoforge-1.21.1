package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.system.heartseed.weave.环绕图;
import com.v2t.puellamagi.system.heartseed.weave.环绕线组;
import com.v2t.puellamagi.client.heartseed.画板投影.视图;
import com.v2t.puellamagi.client.heartseed.画板投影.模式;
import com.v2t.puellamagi.system.heartseed.weave.环绕方案;
import org.junit.Test;
import java.util.List;
import static org.junit.Assert.*;

public class WrapBoardTest {
    private static final 画板投影 view=new 画板投影(100,300,0,100,50,25,new 周向画带(10,36,0),.5,1.8,模式.展开,.5);
    private static 环绕图.笔画 stroke(double a,double b,double h) {
        return new 环绕图.笔画(List.of(环绕图.定位.取(a,h),环绕图.定位.取(b,h)));
    }
    private static 布线草稿 board(环绕图 pattern) {
        return new 布线草稿(new 环绕方案(0,List.of(pattern,环绕图.空,环绕图.空)));
    }
    @Test public void 同一笔从两视图选择删除可撤销() {
        var pattern=new 环绕图(List.of(stroke(-.125,.125,.5),stroke(-.1,.1,.75)));
        var draft=board(pattern);
        assertEquals(List.of(0),view.命中(pattern,环绕线组.布置(pattern,.5,1.8,.05),视图.正视,50,50));
        draft.点选(view.命中(pattern,环绕线组.布置(pattern,.5,1.8,.05),视图.展开,200,50));
        draft.删除选线();
        assertEquals(List.of(pattern.各笔().get(1)),draft.当前().各笔());
        draft.撤销();
        assertEquals(pattern,draft.当前());
        draft.切换(1);
        draft.删除选线();
        assertEquals(环绕图.空,draft.当前());
    }
    @Test public void 背部跨缝不误选画板中间() {
        var pattern=new 环绕图(List.of(stroke(.46,-.46,.5)));
        assertTrue(view.命中(pattern,环绕线组.布置(pattern,.5,1.8,.05),视图.展开,200,50).isEmpty());
        assertEquals(List.of(0),view.命中(pattern,环绕线组.布置(pattern,.5,1.8,.05),视图.展开,101,50));
        assertEquals(List.of(0),view.命中(pattern,环绕线组.布置(pattern,.5,1.8,.05),视图.展开,299,50));
    }
    @Test public void 重叠按笔轮选且只删除选中编号() {
        var pattern=new 环绕图(List.of(stroke(-.1,.1,.5),stroke(-.1,.1,.5)));
        var draft=board(pattern);
        var hits=view.命中(pattern,环绕线组.布置(pattern,.5,1.8,.05),视图.展开,200,50);
        draft.点选(hits);
        assertEquals(1,draft.选线());
        draft.点选(hits);
        assertEquals(0,draft.选线());
        draft.删除选线();
        assertEquals(1,draft.当前().各笔().size());
        draft.删除选线();
        assertEquals(1,draft.当前().各笔().size());
    }
    @Test public void 一笔跨多周和折返不丢线长() {
        var draft=board(环绕图.空);
        draft.采样(-.5,.5);
        draft.采样(.5,.5);
        draft.采样(-.5,.5);
        assertEquals(1,draft.预览().各笔().size());
        assertEquals(Math.TAU,draft.预览().总长(.5,1.8),1e-8);
        draft.提交(draft.预览());
        assertEquals(draft.当前(),环绕图.解码(draft.当前().编码()));
    }

    @Test public void 环面与俯视图画同一个落点保持一致() {
        var v=new 画板投影(100,300,0,100,50,25,new 周向画带(10,36,.07),.5,1.8,模式.环视,.37);
        for (var panel : List.of(视图.环面,视图.俯视)) {
            var p=v.显示(panel,.19,.37,0);
            var at=v.落点(panel,p.x(),p.y());
            assertEquals(.19,at.u(),1e-8);
            assertEquals(.37,at.h(),1e-8);
        }
    }

    @Test public void 俯视跨缝连续绕两圈仍为一笔() {
        var draft=board(环绕图.空);
        var v=new 画板投影(100,300,0,100,50,25,new 周向画带(10,36,.125),.5,1.8,模式.环视,.4);
        for (int i=0;i<=48;i++) {
            var p=v.显示(视图.俯视,.33+i/24.,.4,0);
            var at=v.落点(视图.俯视,p.x(),p.y());
            draft.沿圆采样(at.u(),at.h());
        }
        assertEquals(1,draft.预览().各笔().size());
        assertEquals(Math.TAU,draft.预览().总长(.5,1.8),1e-8);
    }

    @Test public void 竖线的俯视点能选中原笔画() {
        var v=new 画板投影(100,300,0,100,50,25,new 周向画带(10,36,0),.5,1.8,模式.环视,.5);
        var vertical=new 环绕图.笔画(List.of(环绕图.定位.取(.25,.1),环绕图.定位.取(.25,.8)));
        var draft=new 环绕图(List.of(vertical));
        var layout=环绕线组.布置(draft,.5,1.8,.05);
        var at=v.显示(视图.俯视,.25,.5,0);
        assertEquals(List.of(0),v.命中(draft,layout,视图.俯视,at.x(),at.y()));
        assertEquals(视图.俯视,v.区域(at.x(),at.y()));
    }

    @Test public void 点圆心一圈只占一笔且连续撤销返回原图() {
        var initial=new 环绕图(List.of(stroke(-.1,.2,.4)));
        var draft=board(initial);
        draft.绕一圈(.125,.65);
        draft.绕一圈(.125,.65);
        assertEquals(3,draft.当前().各笔().size());
        assertEquals(2*Math.PI,draft.当前().总长(.5,1.8)-initial.总长(.5,1.8),1e-8);
        draft.撤销();
        assertEquals(2,draft.当前().各笔().size());
        draft.撤销();
        assertEquals(initial,draft.当前());
    }

    @Test public void 轻微抖动仍算点选人偶边界与图外拖拽不会绕回() {
        assertFalse(view.可起笔(2,1));
        assertTrue(view.可起笔(3,1));
        assertEquals(视图.正视,view.区域(75,60));
        assertEquals(.25,view.落点(视图.正视,600,45).u(),1e-8);
        assertEquals(.5,view.落点(视图.展开,600,45).u(),1e-8);
        assertEquals(1,view.落点(视图.正视,40,-40).h(),1e-8);
    }

    @Test public void 四面可以直接起笔且相邻视角没有折返() {
        for (int width : new int[]{45,64,73}) {
            var strip=new 周向画带(10,width,.13);
            for (int i=strip.首面();i<=strip.末面();i++) {
                if (strip.中心(i)>=strip.左() && strip.中心(i)<=strip.右())
                    assertEquals(i*.25,strip.周向(strip.中心(i)),1e-7);
            }
            double prev=strip.周向(strip.左());
            for (int x=strip.左()+1;x<strip.右();x++) {
                double u=strip.周向(x);
                assertTrue(u>prev);
                assertEquals(0,环绕图.短弧((strip.横坐标(u)-x)/strip.周宽()),1e-8);
                prev=u;
            }
            assertEquals(1,strip.周向(strip.右())-strip.周向(strip.左()),1e-9);
        }
    }

    @Test public void 双向越过外沿保持单笔并能连续撤销() {
        for (int direction:new int[]{1,-1}) {
            var draft=board(环绕图.空);
            double yaw=0;
            var strip=new 周向画带(20,60,yaw);
            double start=direction>0 ? strip.左() : strip.右();
            double edge=direction>0 ? strip.右()+10 : strip.左()-10;
            draft.采样(strip.周向(start),.5);
            draft.采样(strip.周向(edge),.5);
            for (int i=0;i<40;i++) {
                yaw+=strip.转速(edge)/20;
                strip=new 周向画带(20,60,yaw);
                draft.采样(strip.周向(edge),.5);
            }
            draft.提交(draft.预览());
            assertEquals(1,draft.当前().各笔().size());
            assertEquals(Math.TAU,draft.当前().总长(.5,1.8),1e-8);
            assertEquals(0,strip.转速((strip.左()+strip.右())*.5),0);
            draft.撤销();
            assertEquals(环绕图.空,draft.当前());
        }
    }

    @Test public void 外沿跨缝不会把左右两头连成横线() {
        var v=new 画板投影(100,300,0,100,50,25,new 周向画带(10,36,0),.5,1.8,模式.环视,.5);
        var draft=new 环绕图(List.of(stroke(.475,.525,.5)));
        var layout=环绕线组.布置(draft,.5,1.8,.05);
        for (int x:new int[]{11,153}) assertEquals(List.of(0),v.命中(draft,layout,视图.环面,x,50));
        assertTrue(v.命中(draft,layout,视图.环面,80,50).isEmpty());
    }

    @Test public void 四个方向各显示一次且旋转后仍能选中背面() {
        var draft=new 环绕图(List.of(stroke(.47,.53,.6)));
        var layout=环绕线组.布置(draft,.5,1.8,.05);
        for (int turn=0;turn<5;turn++) {
            var strip=new 周向画带(10,36,turn*.25);
            var v=new 画板投影(100,300,0,100,50,25,strip,.5,1.8,模式.环视,.5);
            for (int i=strip.首面();i<=strip.末面();i++) {
                double u=v.落点(视图.环面,strip.中心(i),40).u();
                assertEquals(Math.abs(环绕图.短弧(u-.5))<1e-8 ? List.of(0) : List.of(),
                        v.命中(draft,layout,视图.环面,strip.中心(i),40));
            }
        }
    }

    @Test public void 首尾光标留在实际触碰的一侧且俯视落点相同() {
        var strip=new 周向画带(10,36,.18);
        var v=new 画板投影(100,300,0,100,50,25,strip,.5,1.8,模式.环视,.5);
        for (int edge : new int[]{strip.左(),strip.右()})
            assertEquals(edge,v.光标(视图.环面,视图.环面,edge,50).x(),0);
        var a=v.光标(视图.环面,视图.俯视,strip.左(),50);
        var b=v.光标(视图.环面,视图.俯视,strip.右(),50);
        assertEquals(a.x(),b.x(),1e-8);
        assertEquals(a.y(),b.y(),1e-8);
    }

    @Test public void 拖动时人偶和线移动相同距离且窗口始终只有一周() {
        var base=new 周向画带(16,58,0);
        for (int dx=-500;dx<500;dx++) {
            var v=new 周向画带(16,58,-(double)dx/base.周宽());
            int visible=0;
            for(int i=v.首面();i<=v.末面();i++)
                visible+=Math.min(v.右(),v.分隔(i+1))-Math.max(v.左(),v.分隔(i));
            assertEquals(v.周宽(),visible);
            assertEquals(dx,v.中心(0)-base.中心(0),1e-6);
            for(double u:new double[]{-.49,-.23,.01,.18,.34,.45})
                assertEquals(0,环绕图.短弧((v.横坐标(u)-base.横坐标(u)-dx)/base.周宽()),1e-8);
        }
    }

    @Test public void 单人偶转身只在左右边缘触发且能一笔连续绕身() {
        var single=new 画板投影(100,300,0,100,50,25,new 周向画带(10,36,0),.5,1.8,模式.单人,.5);
        assertEquals(0,single.转速(视图.正视,60),0);
        assertEquals(0,single.转速(视图.俯视,200),0);
        assertTrue(single.转速(视图.正视,70)<single.转速(视图.正视,75));
        for (int sign:new int[]{-1,1}) {
            var draft=board(环绕图.空);
            double yaw=0;
            int x=50+sign*25;
            for (int i=0;i<=100;i++) {
                var v=new 画板投影(100,300,0,100,50,25,new 周向画带(10,36,yaw),.5,1.8,模式.单人,.5);
                var at=v.落点(视图.正视,x,50);
                draft.采样(at.u(),at.h());
                assertEquals(x,v.显示(视图.正视,at.u(),at.h(),0).x(),1e-7);
                yaw+=v.转速(视图.正视,x)/20;
            }
            assertEquals(1,draft.预览().各笔().size());
            assertTrue(draft.预览().总长(.5,1.8)>Math.TAU);
        }
    }
}
