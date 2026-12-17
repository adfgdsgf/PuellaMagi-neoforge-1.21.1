package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.system.heartseed.weave.环绕图;
import com.v2t.puellamagi.system.heartseed.weave.环绕线组;
import com.v2t.puellamagi.client.heartseed.画板投影.视图;
import com.v2t.puellamagi.system.heartseed.weave.环绕方案;
import org.junit.Test;
import java.util.List;
import static org.junit.Assert.*;

public class WrapBoardTest {
    private static final 画板投影 view=new 画板投影(100,300,0,100,50,25,0,.5,1.8,true,.5);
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

    @Test public void 三视图画同一个落点保持一致() {
        var v=new 画板投影(100,300,0,100,50,25,.07,.5,1.8,false,.37);
        for (var panel : List.of(视图.正视,视图.侧视,视图.俯视)) {
            var p=v.显示(panel,.19,.37,0);
            var at=v.落点(panel,p.x(),p.y());
            assertEquals(.19,at.u(),1e-8);
            assertEquals(.37,at.h(),1e-8);
        }
    }

    @Test public void 俯视跨缝连续绕两圈仍为一笔() {
        var draft=board(环绕图.空);
        var v=new 画板投影(100,300,0,100,50,25,.125,.5,1.8,false,.4);
        for (int i=0;i<=48;i++) {
            var p=v.显示(视图.俯视,.33+i/24.,.4,0);
            var at=v.落点(视图.俯视,p.x(),p.y());
            draft.沿圆采样(at.u(),at.h());
        }
        assertEquals(1,draft.预览().各笔().size());
        assertEquals(Math.TAU,draft.预览().总长(.5,1.8),1e-8);
    }

    @Test public void 竖线的俯视点能选中原笔画() {
        var v=new 画板投影(100,300,0,100,50,25,0,.5,1.8,false,.5);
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
}
