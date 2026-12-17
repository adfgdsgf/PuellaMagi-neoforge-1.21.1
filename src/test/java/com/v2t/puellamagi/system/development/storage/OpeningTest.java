package com.v2t.puellamagi.system.development.storage;

import com.v2t.puellamagi.api.development.技巧;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.*;

public class OpeningTest {
    @Test public void 按能力隔离并可跨存档恢复() {
        var data = new CompoundTag();
        var first = ResourceLocation.fromNamespaceAndPath("test", "a");
        var second = ResourceLocation.fromNamespaceAndPath("test", "b");
        var recipe = 技巧.组合("focus", "split");
        new 起手设置(data, first).保存(recipe);
        var restored = new 起手设置(data.copy(), first);
        assertTrue(new 起手设置(data, second).读取().isEmpty());
        assertEquals(recipe, restored.读取().orElseThrow());
        restored.还原();
        assertTrue(restored.读取().isEmpty());
        assertEquals(recipe, new 起手设置(data, first).读取().orElseThrow());
    }

    @Test public void 组合不可变且不能注入命令或无限延长() {
        var source = new ArrayList<>(List.of("focus"));
        var plan = new 技巧(source);
        source.clear();
        assertEquals("focus", plan.编码());
        assertEquals(plan, 技巧.解析("  focus  ").orElseThrow());
        for (String bad : List.of("", "  ", "/kill", "x;foo", "a ".repeat(17), "x".repeat(33)))
            assertTrue(技巧.解析(bad).isEmpty());
    }
}
