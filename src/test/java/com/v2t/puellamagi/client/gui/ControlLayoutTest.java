package com.v2t.puellamagi.client.gui;

import com.v2t.puellamagi.api.settings.布尔选项;
import com.v2t.puellamagi.api.settings.玩家设置项;
import com.v2t.puellamagi.core.config.配置目录;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.junit.Test;
import static org.junit.Assert.*;

public class ControlLayoutTest {
    @Test public void 两种开关保留各自编码() {
        var player = new 配置草稿(玩家设置项.友伤, 布尔选项.关);
        var builder = new ModConfigSpec.Builder();
        var flag = builder.define("enabled", false);
        var number = builder.defineInRange("limit", 1, 0, 10);
        var spec = builder.build();
        var server = 配置草稿.从规格(new 配置目录.项("a.toml", spec, flag), "false");
        var numeric = 配置草稿.从规格(new 配置目录.项("a.toml", spec, number), "1");
        assertFalse(numeric.是开关);
        for (var row : new 配置草稿[]{player, server}) {
            assertTrue(row.是开关);
            assertFalse(row.开启());
            row.切换开关();
            assertTrue(row.开启() && row.合法() && row.已修改());
            assertEquals(row == player ? 布尔选项.开 : "true", row.值());
            row.切换开关();
            assertFalse(row.已修改());
        }
    }

    @Test public void 配置页内容避开边框() {
        for (int w : new int[]{320, 424, 510, 640, 1920}) {
            for (int h = 240; h <= 1080; h++) {
                var p = 面板布局.配置页(w, h, 27, 80);
                assertTrue(p.x() >= 0 && p.x() + p.宽() <= w);
                assertTrue(p.y() >= 0 && p.y() + p.高() <= h);
                assertTrue(p.内容左() > p.x() + p.宽() * 0.02);
                assertTrue(p.内容左() + p.内容宽() < p.x() + p.宽() * 0.98);
                int margin = (h - p.行数() * 27) / 2 - 40 - p.y();
                assertTrue(margin >= 面板布局.纵距(p.高()));
                assertTrue(p.行数() > 0);
            }
        }
    }
}
