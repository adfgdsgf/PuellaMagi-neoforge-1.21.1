package com.v2t.puellamagi.core.config;

import com.v2t.puellamagi.client.gui.component.GUI滚动条;
import com.v2t.puellamagi.core.network.packets.c2s.玩家设置更新包;
import com.v2t.puellamagi.core.network.packets.c2s.配置请求包;
import com.v2t.puellamagi.core.network.packets.s2c.配置响应包;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ConfigTracker;
import net.neoforged.fml.config.IConfigSpec;
import net.neoforged.fml.config.ModConfig.Type;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforgespi.language.IModInfo;
import org.junit.Test;

import java.lang.reflect.Proxy;
import java.util.*;

import static org.junit.Assert.*;

public class ConfigEditorTest {
    @Test public void 滚轮覆盖内容区和轨道并支持单轴输入与拖动() {
        var bar = new GUI滚动条(100, 10, 100).滚动范围(10, 5);
        assertFalse(bar.mouseScrolled(99, 50, 0, -1, false));
        assertFalse(bar.mouseScrolled(102, 50, 0, 0, true));
        assertTrue(bar.mouseScrolled(102, 50, 0, -1, false));
        assertEquals(1, bar.获取当前行());
        assertTrue(bar.mouseScrolled(10, 50, 2, 0, true));
        assertEquals(3, bar.获取当前行());
        assertTrue(bar.mouseScrolled(10, 50, 0, 0.1, true));
        assertEquals(2, bar.获取当前行());
        assertTrue(bar.mouseClicked(101, 32, 0));
        assertTrue(bar.mouseDragged(200, 95, 0, 99, 63));
        assertEquals(5, bar.获取当前行());
        assertTrue(bar.mouseReleased(200, 95, 0));
        assertFalse(bar.是否正在拖动());
        bar.滚动范围(3, 5);
        assertEquals(0, bar.获取当前行());
        assertFalse(bar.mouseScrolled(102, 50, 0, -1, true));
    }

    @Test public void 编解码保留原值和修改值() {
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            var changes = Map.of("配置/字段", "0.5");
            var request = new 配置请求包(UUID.randomUUID(), Map.of("配置/字段","1.0"), changes);
            配置请求包.encode(request, buf);
            assertEquals(request, 配置请求包.decode(buf));
            var reply = new 配置响应包(request.请求(), 配置响应包.结果.读取, changes);
            配置响应包.encode(reply, buf);
            assertEquals(reply, 配置响应包.decode(buf));
            var personal = new 玩家设置更新包(Map.of("a", "on", "b", "off"));
            玩家设置更新包.encode(personal, buf);
            assertEquals(personal, 玩家设置更新包.decode(buf));
            assertEquals(0, buf.readableBytes());
        } finally { buf.release(); }
    }

    @org.junit.Rule public final org.junit.rules.TemporaryFolder 临时目录 = new org.junit.rules.TemporaryFolder();

    @Test public void 遍历真实注册表并检查默认值及批量提交() {
        net.neoforged.fml.loading.FMLPaths.loadAbsolutePaths(临时目录.getRoot().toPath());
        var tracker = new ConfigTracker();
        var server = new 配置目录();
        var client = new 配置目录();
        var types = EnumSet.noneOf(Type.class);
        var path = 临时目录.getRoot().toPath();
        var info = (IModInfo) Proxy.newProxyInstance(getClass().getClassLoader(), new Class[]{IModInfo.class},
                (p,m,a) -> "getModId".equals(m.getName()) ? "configtest" : null);
        var container = new ModContainer(info) {
            @Override public IEventBus getEventBus() { return null; }
            @Override public void registerConfig(Type type, IConfigSpec spec, String name) {
                var definition = (ModConfigSpec) spec;
                types.add(type);
                tracker.registerConfig(type, spec, this, name);
                (type == Type.CLIENT ? client : server).收集(name, definition, definition.getValues());
            }
        };
        try {
            ModConfig.register(container);
            types.forEach(t -> tracker.loadConfigs(t, path));
            assertFalse(client.全部().isEmpty());
            assertFalse(server.全部().isEmpty());
            for (var catalog : List.of(server, client)) {
                for (var row : catalog.全部()) {
                    assertEquals(row.键(), row.默认(), row.当前());
                    assertNotNull(row.键(), row.解析(row.默认()));
                    for (String choice : row.候选()) assertNotNull(row.键(), row.解析(choice));
                }
            }
            var original = server.快照();
            var buffer = new FriendlyByteBuf(Unpooled.buffer());
            try {
                var all = new 配置请求包(UUID.randomUUID(), original, original);
                配置请求包.encode(all, buffer);
                assertTrue(buffer.readableBytes() < 32768);
                assertEquals(all, 配置请求包.decode(buffer));
            } finally {
                buffer.release();
            }
            var key = server.全部().stream().filter(r -> r.字段() == 灵魂宝石配置.距离阈值)
                    .findFirst().orElseThrow().键();
            var number = server.全部().stream().filter(r -> r.字段() == 适应配置.一级适应时长秒)
                    .findFirst().orElseThrow().键();
            assertFalse(server.提交(original, Map.of(key,"30,10,5")));
            assertFalse(server.提交(original, Map.of(key,"1,2,3", number,"-1")));
            assertFalse(server.提交(original, Map.of(client.全部().iterator().next().键(),"0")));
            assertEquals(original, server.快照());
            assertEquals(灵魂宝石配置.获取正常范围(), 灵魂宝石配置.获取距离阈值数组()[0]);
            assertTrue(server.提交(original, Map.of(key,"1,2,3", number,"123")));
            assertEquals(1, 灵魂宝石配置.获取正常范围());
            assertEquals(123, 适应配置.一级适应时长秒.getAsInt());
            types.forEach(tracker::unloadConfigs);
            types.forEach(t -> tracker.loadConfigs(t, path));
            assertEquals(1, 灵魂宝石配置.获取正常范围());
            assertEquals(123, 适应配置.一级适应时长秒.getAsInt());
            assertFalse(server.提交(original, Map.of(key,"2,3,4")));
            assertTrue(server.提交(server.快照(), original));
            assertEquals(original, server.快照());
        } finally {
            types.forEach(tracker::unloadConfigs);
        }
    }
}
