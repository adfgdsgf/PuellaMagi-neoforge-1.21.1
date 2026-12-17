package com.v2t.puellamagi.client.gui;

import com.v2t.puellamagi.core.config.配置目录;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.junit.Test;
import java.util.List;
import static org.junit.Assert.*;

public class ConfigCategoryTest {
    @Test public void 同名不同路径分开且分类重置不影响其他草稿() {
        var builder = new ModConfigSpec.Builder();
        var field = builder.defineInRange("factor", 1, 0, 10);
        var other = builder.define("enabled", true);
        var spec = builder.build();
        var first = 配置草稿.从规格(new 配置目录.项("a/example.toml", spec, field), "5");
        var second = 配置草稿.从规格(new 配置目录.项("b/example.toml", spec, field), "2");
        var third = 配置草稿.从规格(new 配置目录.项("a/example.toml", spec, other), "false");
        assertFalse(first.常用());
        assertTrue(third.常用());
        var all = List.of(first, second, third);
        var groups = 配置分类.按文件(all);
        assertEquals(2, groups.size());
        assertEquals(List.of(first, third), groups.getFirst().项目());
        all.stream().filter(row -> row.匹配("factor")).forEach(row -> row.修改("9"));
        assertEquals(1, groups.getFirst().已修改数());
        first.修改("11");
        assertTrue(groups.getFirst().有错误());
        groups.getFirst().重置();
        assertFalse(groups.getFirst().有错误());
        assertEquals("1", first.值());
        assertEquals("true", third.值());
        assertEquals("9", second.值());
        assertEquals(2, groups.getFirst().已修改数());
        assertTrue(配置分类.按文件(List.of()).isEmpty());
    }
}
