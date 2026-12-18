package com.v2t.puellamagi.system.heartseed;

import com.v2t.puellamagi.system.resource.出力分配;
import com.v2t.puellamagi.system.resource.资源池能力;
import com.v2t.puellamagi.system.resource.impl.本相;
import net.minecraft.resources.ResourceLocation;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.*;

public class HeartRulesTest {
    private final ResourceLocation a = ResourceLocation.parse("test:a");
    private final ResourceLocation b = ResourceLocation.parse("test:b");
    private final 出力分配 pool = new 出力分配();

    @Test public void 调档按差额占用且失败保留原档() {
        assertTrue(pool.调整(a, 20, 50, 0, () -> fail("调档不应关闭")));
        assertTrue(pool.调整(a, 40, 50, 0, () -> {}));
        assertFalse(pool.调整(a, 51, 50, 0, () -> {}));
        assertEquals(40, pool.用量(0));
        assertFalse(pool.调整(b, 11, 50, 0, () -> {}));
        assertTrue(pool.调整(b, 10, 50, 0, () -> {}));
        assertEquals(50, pool.用量(0));
    }

    @Test public void 瞬发只与同一刻竞争() {
        assertTrue(pool.调整(a, 30, 50, 1, () -> {}));
        assertTrue(pool.瞬发(15, 50, 1));
        assertFalse(pool.瞬发(6, 50, 1));
        assertFalse(pool.调整(b, 6, 50, 1, () -> {}));
        assertEquals(45, pool.用量(1));
        assertEquals(30, pool.用量(2));
        assertTrue(pool.调整(b, 20, 50, 2, () -> {}));
    }

    @Test public void 受创后停止最新效果且清理幂等() {
        var stopped = new ArrayList<ResourceLocation>();
        pool.调整(a, 20, 50, 0, () -> stopped.add(a));
        pool.调整(b, 25, 50, 0, () -> stopped.add(b));
        pool.收缩(30, 0);
        assertEquals(List.of(b), stopped);
        assertTrue(pool.已占用(a));
        pool.清空();
        pool.清空();
        assertEquals(List.of(b, a), stopped);
        assertEquals(0, pool.用量(0));
    }

    @Test public void 普通重伤不会穿透且修复不透支() {
        assertEquals(20, 本相规则.受创后(20, 100, false, false), 0);
        var repair = 本相规则.计算修复(20, 1, 2, .5f);
        assertEquals(.25f, repair.生命(), 0);
        assertEquals(.5f, repair.魔力(), 0);
        assertEquals(17, 本相规则.受创后(20, 3, true, false), 0);
    }

    @Test public void 直击本相无需耗尽魔力且同一击只结算一次() {
        assertEquals(16, 本相规则.受创后(20, 4, false, true), 0);
        assertEquals(16, 本相规则.受创后(20, 4, true, true), 0);
        assertEquals(0, 本相规则.受创后(3, 4, false, true), 0);
    }

    @Test public void 修复按实际恢复量扣费() {
        assertEquals(new 本相规则.修复量(.5f, 1), 本相规则.计算修复(.5f, 1, 2, 100));
        assertEquals(new 本相规则.修复量(1, 0), 本相规则.计算修复(3, 1, 0, 0));
        assertEquals(new 本相规则.修复量(0, 0), 本相规则.计算修复(3, 1, 2, 0));
    }

    @Test public void 本相损伤跨存档保留且重生恢复() {
        var saved = new 资源池能力();
        saved.应用同步(本相.ID, 14, 20, 20);
        var restored = new 资源池能力();
        restored.从NBT读取(saved.写入NBT());
        assertEquals(.7f, 心之种读数.读取(0, restored).完整度().比例(), .0001);
        restored.重生重置();
        assertEquals(1, 心之种读数.读取(0, restored).完整度().比例(), 0);
    }
    @Test public void 重新计量不重复施法也不改瞬发和撤销顺序() {
        var actual = new java.util.concurrent.atomic.AtomicInteger(15);
        var ended = new ArrayList<ResourceLocation>();
        assertTrue(pool.调整(a,actual::get,50,1,()->ended.add(a)));
        assertTrue(pool.调整(b,20,50,1,()->ended.add(b)));
        assertTrue(pool.瞬发(5,50,1));
        actual.set(35);
        pool.重新计量();
        assertEquals(60,pool.用量(1));
        assertTrue(ended.isEmpty());
        pool.收缩(50,1);
        assertEquals(List.of(b),ended);
        assertEquals(35,pool.用量(2));
    }
}
