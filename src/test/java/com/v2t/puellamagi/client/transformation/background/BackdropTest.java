package com.v2t.puellamagi.client.transformation.background;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.v2t.puellamagi.client.transformation.model.骨骼动作.曲线;
import com.v2t.puellamagi.system.transformation.变身演出;
import org.junit.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.junit.Assert.*;

public class BackdropTest {
    private JsonObject backdrop(变身演出.外观 entry) throws Exception {
        var path = "/assets/puellamagi/" + entry.resource(entry.scene + ".json");
        try (var in = getClass().getResourceAsStream(path)) {
            assertNotNull(in);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("backdrop");
        }
    }

    @Test public void 时轮背景绑定已有轨道且翠雀独立() throws Exception {
        var turn = new 曲线(new float[][]{{0, 0}, {1, 2}, {2, 2}});
        var power = new 曲线(new float[][]{{0, 0}, {1, 1}});
        var clock = (钟楼) 演出背景.read(backdrop(变身演出.外观.portrait),
                Map.of("dial.turn", turn, "dial.power", power));
        assertSame(turn, clock.rotation());
        assertSame(power, clock.light());
        assertTrue(演出背景.read(backdrop(变身演出.外观.cuique), Map.of()) instanceof 星幕);
    }

    @Test public void 旧色板可读且错误配置在加载阶段拒绝() throws Exception {
        var stars = backdrop(变身演出.外观.cuique);
        assertEquals(演出背景.read(stars, Map.of()), 演出背景.read(stars.get("palette"), Map.of()));
        var clock = backdrop(变身演出.外观.portrait);
        assertThrows(IllegalArgumentException.class, () -> 演出背景.read(clock, Map.of()));
        stars.getAsJsonArray("palette").remove(0);
        assertThrows(IllegalArgumentException.class, () -> 演出背景.read(stars, Map.of()));
    }
}
