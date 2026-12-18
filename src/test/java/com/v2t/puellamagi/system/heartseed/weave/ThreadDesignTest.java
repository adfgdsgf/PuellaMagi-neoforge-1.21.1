package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.core.network.packets.c2s.丝线开发包;
import io.netty.buffer.Unpooled;
import com.v2t.puellamagi.foundation.energy.转换效率;
import com.v2t.puellamagi.system.heartseed.weave.丝线参数.项;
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
        assertEquals(2,normal.修改(strength,100).消耗万分比()/10000.0,0);
        assertEquals(.1,normal.修改(strength,-90).消耗万分比()/10000.0,0);
        assertEquals(1,normal.修改(丝线参数.项.刚度,4).消耗万分比()/10000.0,0);
    }

    private static final 丝线预算 标准 = new 丝线预算(100,转换效率.无损,4,1,.75);

    @Test public void 数字输入与界面显示同值且保留超预算草稿() {
        var ratio = 标准.编辑范围(项.强度,丝线参数.默认);
        int value = ratio.解析(项.强度,"1.37").orElseThrow();
        assertEquals("1.37",ratio.显示(value));
        assertEquals(1.37,丝线参数.默认.修改(项.强度,value).倍率(项.强度),1e-9);
        for (String raw : List.of("",".","NaN","1e999","0.09","1.011","99999999999999"))
            assertTrue(ratio.解析(项.强度,raw).isEmpty());
        int high = ratio.解析(项.强度,"30").orElseThrow();
        assertEquals("30",ratio.显示(high));
        assertFalse(ratio.包含(high));
        var percent = 标准.编辑范围(项.耗散,丝线参数.默认);
        assertEquals(.8,丝线参数.默认.修改(项.耗散,percent.解析(项.耗散,"36").orElseThrow()).恢复(.75),1e-9);
        assertTrue(标准.编辑范围(项.并股,丝线参数.默认).解析(项.并股,"2.5").isEmpty());
    }

    @Test public void 共用预算的参数改变可用上限但都在同一固定量程内() {
        var low = 丝线参数.默认.修改(项.强度,-90).修改(项.延展,-90);
        var high = 丝线参数.默认.修改(项.并股,4).修改(项.延展,100);
        for (var key : 项.values()) {
            assertEquals(标准.编辑范围(key,low).最大(),标准.量程上限(key),0);
            assertTrue(标准.编辑范围(key,high).最大() <= 标准.量程上限(key));
        }
        assertEquals(2500,标准.量程上限(项.并股),0);
        assertEquals(250,标准.量程上限(项.强度),0);
        assertEquals(2.5,标准.编辑范围(项.强度,high).最大(),0);
    }

    @Test public void 变更股数投入和掌控时范围联动但不改旧方案() {
        var profile = 丝线参数.默认.修改(项.并股,4).修改(项.延展,100);
        assertEquals(2.5,标准.编辑范围(项.强度,profile).最大(),0);
        assertEquals(12,标准.编辑范围(项.并股,profile).最大(),0);
        var tired = new 丝线预算(100,new 转换效率(1,2),4,2,.75);
        assertEquals(.62,tired.编辑范围(项.强度,profile).最大(),0);
        assertFalse(tired.可保存(profile));
        assertTrue(标准.可保存(profile));
        assertEquals(6.25,tired.编辑范围(项.刚度,profile).最大(),0);
        var stiff = 丝线参数.默认.修改(项.刚度,526);
        assertTrue(标准.可保存(stiff));
        assertFalse(tired.可塑形(stiff));
        assertTrue(tired.可塑形(stiff.修改(项.刚度,525)));
        assertTrue(标准.可保存(丝线参数.默认.修改(项.摩擦,-100)));
        assertEquals(.1,tired.编辑范围(项.线密度,profile).最小(),0);
        assertEquals(0,tired.编辑范围(项.摩擦,profile).最小(),0);
        assertEquals(12.11,tired.编辑范围(项.耗散,profile).最小(),0);
        assertEquals(1,tired.编辑范围(项.并股,profile).最小(),0);
        assertFalse(new 丝线预算(0,转换效率.无损,4,1,.75).可保存(丝线参数.默认));
    }

    @Test public void 单段承载参数最后一个可用刻度与结算一致() {
        for (int eff=1;eff<=100;eff++) {
            var b = new 丝线预算(99,new 转换效率(eff,100),4,3,.75);
            var draft = 丝线参数.默认.修改(项.并股,1).修改(项.延展,37);
            for (var key : List.of(项.强度,项.延展,项.并股)) {
                var range = b.编辑范围(key,draft);
                int last = range.解析(key,java.math.BigDecimal.valueOf(range.最大()).stripTrailingZeros().toPlainString()).orElseThrow();
                for (int tick : List.of(last,last+1)) {
                    var pick = draft.修改(key,tick);
                    var model = ThreadFixtures.线(pick.股数(),b.投入());
                    var line = new 线材(model.魔力(),model.物性(),pick.消耗万分比());
                    boolean fits = b.效率().所需出力(line.单段出力(b.每段出力())) <= b.上限();
                    assertEquals(fits,b.可保存(pick));
                    if (tick>last) assertFalse(fits);
                }
            }
        }
    }

    @Test public void 旧回弹迁移为能量耗散且不放大入射速度() {
        var profile = 丝线参数.迁移(List.of(1,0,37,0,500,0,0),.75);
        assertEquals(.8,profile.恢复(.75),1e-9);
        assertEquals(37,profile.值(项.延展));
        var range = 标准.编辑范围(项.耗散,profile);
        assertEquals("36",range.显示(profile.值(项.耗散)));
        double last = 1;
        for (int n=-3164;n<=5625;n+=25) {
            double v = profile.修改(项.耗散,n).恢复(.75);
            assertTrue(v>=0 && v<last);
            last=v;
        }
        assertEquals(0,profile.修改(项.耗散,5625).恢复(.75),0);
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

    @Test public void 极端组合的价格饱和不溢出且不能保存() {
        var profile = 丝线参数.默认.修改(项.并股,丝线参数.最大股数-1)
                .修改(项.强度,99999900).修改(项.延展,99999900);
        var sample = ThreadFixtures.线(profile.股数(),12);
        var material = new 线材(sample.魔力(),sample.物性(),profile.消耗万分比());
        assertEquals(Integer.MAX_VALUE,material.单段出力(100000));
        assertTrue(material.用量()>0);
        assertFalse(标准.可保存(profile));
    }

    @Test public void 开发包只接受完整且有限的参数() {
        assertThrows(IllegalArgumentException.class,() -> new 丝线参数(List.of(0)));
        assertThrows(IllegalArgumentException.class,() -> new 丝线参数(List.of(0,Integer.MAX_VALUE,0,0,0,0,0)));
        var id=丝线技能.INSTANCE.获取ID();
        var packet=new 丝线开发包(id,"弦",Optional.of(丝线参数.默认.修改(项.线密度,-5).修改(项.强度,70000)));
        var buf=new FriendlyByteBuf(Unpooled.buffer());
        try {
            packet.encode(buf);
            assertEquals(packet,丝线开发包.decode(buf));
            assertFalse(buf.isReadable());
        } finally { buf.release(); }
    }
}
