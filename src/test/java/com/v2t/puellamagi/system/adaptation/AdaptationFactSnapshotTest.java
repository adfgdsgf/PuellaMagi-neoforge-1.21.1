package com.v2t.puellamagi.system.adaptation;

import com.v2t.puellamagi.api.adaptation.适应事实快照;
import com.v2t.puellamagi.api.adaptation.适应事实键;
import net.minecraft.resources.ResourceLocation;
import org.junit.Test;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import static org.junit.Assert.*;

public class AdaptationFactSnapshotTest {
    @Test
    public void 按键读取事实并拒绝错误类型() {
        Map<ResourceLocation, Object> 值 = new LinkedHashMap<>();
        值.put(适应事实键.数值_饥饿值, 6);
        值.put(适应事实键.集合_开启技能, Set.of(ResourceLocation.fromNamespaceAndPath("puellamagi", "adaptation")));
        适应事实快照 快照 = new 适应事实快照(值);

        assertEquals(Integer.valueOf(6), 快照.获取(适应事实键.数值_饥饿值, Integer.class).orElseThrow());
        assertTrue(快照.获取(适应事实键.数值_饥饿值, Double.class).isEmpty());
        assertEquals(1, 快照.获取(适应事实键.集合_开启技能, Set.class).orElseThrow().size());
        assertThrows(UnsupportedOperationException.class,
                () -> 快照.值视图().put(ResourceLocation.fromNamespaceAndPath("puellamagi", "extra"), true));
    }

    @Test
    public void 空事实快照不包含任何键() {
        assertTrue(适应事实快照.空().键集合().isEmpty());
    }
}
