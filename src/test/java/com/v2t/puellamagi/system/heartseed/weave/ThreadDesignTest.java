package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.core.network.packets.c2s.丝线开发包;
import io.netty.buffer.Unpooled;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.Test;
import java.util.List;
import java.util.Optional;
import static org.junit.Assert.*;

public class ThreadDesignTest {
    @Test public void 原样参数不改变旧线且增强与减弱的用量相反() {
        var normal = 丝线参数.默认;
        var strength = 丝线参数.项.强度;
        assertEquals(1,normal.消耗万分比()/10000.0,0);
        assertEquals(.75,normal.恢复(.75),0);
        assertEquals(2,normal.修改(strength,strength.上限()).消耗万分比()/10000.0,0);
        assertEquals(.5,normal.修改(strength,strength.下限()).消耗万分比()/10000.0,0);
        assertEquals(1,normal.修改(丝线参数.项.刚度,4).消耗万分比()/10000.0,0);
    }

    @Test public void 数字输入与界面显示同值且拒绝非法输入() {
        var ratio = 丝线参数.项.强度.编辑范围();
        assertEquals("1.37",ratio.显示(ratio.编码("1.37")));
        assertEquals(1.37,丝线参数.默认.修改(丝线参数.项.强度,ratio.编码("1.37")).倍率(丝线参数.项.强度),1e-9);
        for (String value : List.of("",".","NaN","1e999","2.01","0.49","1.011")) assertFalse(ratio.合法(value));
        var percent = new 丝线参数.范围(0,93.75,75,.25);
        assertEquals(.855,丝线参数.默认.修改(丝线参数.项.回弹,percent.编码("85.5")).恢复(.75),1e-9);
        assertFalse(new 丝线参数.范围(1,4,1,1).合法("2.5"));
    }

    @Test public void 回弹调整单调且强化后保留损耗() {
        var key = 丝线参数.项.回弹;
        double last = -1;
        for (int n=-7500;n<=1875;n+=25) {
            double v = 丝线参数.默认.修改(key,n).恢复(.75);
            assertTrue(v >= 0 && v < 1 && v>last);
            last=v;
        }
        assertEquals(.9375,last,0);
    }

    @Test public void 存档保留选中项且重命名不会换编号() {
        var base = 丝线技能.INSTANCE.获取ID();
        var params = 丝线参数.默认.修改(丝线参数.项.刚度,-3);
        var book = 丝线开发.空.保存(base,"回雪",params);
        var id = book.名册().keySet().iterator().next();
        book = book.选用(id).保存(id,"春雪",params);
        var tag = 丝线开发.CODEC.encodeStart(NbtOps.INSTANCE,book).getOrThrow();
        var restored = 丝线开发.CODEC.parse(NbtOps.INSTANCE,tag).getOrThrow();
        assertEquals(id,restored.当前());
        assertEquals("春雪",restored.名册().get(id));
        assertEquals(params,restored.当前参数());
        assertSame(restored,restored.保存(base,"春雪",params));
        assertSame(restored,restored.删除(base));
        var deleted=restored.删除(id);
        assertTrue(deleted.名册().isEmpty());
        assertEquals(base,deleted.当前());
        assertSame(deleted,deleted.保存(id,"过期请求",params));
    }

    @Test public void 开发包只接受完整且有限的参数() {
        assertThrows(IllegalArgumentException.class,() -> new 丝线参数(List.of(0)));
        assertThrows(IllegalArgumentException.class,() -> new 丝线参数(List.of(0,101,0,0,0,0,0)));
        var id=丝线技能.INSTANCE.获取ID();
        var packet=new 丝线开发包(id,"弦",Optional.of(丝线参数.默认.修改(丝线参数.项.线密度,-5)));
        var buf=new FriendlyByteBuf(Unpooled.buffer());
        try {
            packet.encode(buf);
            assertEquals(packet,丝线开发包.decode(buf));
            assertFalse(buf.isReadable());
        } finally { buf.release(); }
    }
}
