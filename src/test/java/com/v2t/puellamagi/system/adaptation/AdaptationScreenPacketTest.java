package com.v2t.puellamagi.system.adaptation;

import com.v2t.puellamagi.api.adaptation.适应快照;
import com.v2t.puellamagi.client.adaptation.客户端适应界面缓存;
import com.v2t.puellamagi.core.network.packets.c2s.探索新解法请求包;
import com.v2t.puellamagi.core.network.packets.s2c.适应界面同步包;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.junit.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class AdaptationScreenPacketTest {
    @Test public void 界面快照编解码保留发现状态和成果数据() {
        ResourceLocation phenomenon = ResourceLocation.fromNamespaceAndPath("test", "fire");
        ResourceLocation route = ResourceLocation.fromNamespaceAndPath("test", "recovery");
        ResourceLocation effect = ResourceLocation.fromNamespaceAndPath("test", "recovery");
        CompoundTag results = new CompoundTag();
        results.putDouble("progress", 0.75);
        CompoundTag process = new CompoundTag();
        process.putString("phase", "observing");
        适应快照 snapshot = new 适应快照(phenomenon, route, Set.of(), Map.of(), results, process,
                Set.of(effect), Set.of(effect), 400, 125, 8.0, 12.0, route);
        var entry = new 客户端适应界面缓存.条目(phenomenon, "adaptation.phenomenon.test.fire", 2, snapshot,
                List.of(new 客户端适应界面缓存.成果(effect, "result.name", "result.description", false, 0.5)));
        FriendlyByteBuf buffer = new FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        try {
            适应界面同步包.encode(new 适应界面同步包(List.of(entry)), buffer);
            var decoded = 适应界面同步包.decode(buffer).获取条目().get(0);
            assertEquals(entry.现象ID(), decoded.现象ID());
            assertEquals(entry.现象名称键(), decoded.现象名称键());
            assertEquals(entry.级别(), decoded.级别());
            assertEquals(snapshot, decoded.状态());
            assertEquals(1, decoded.成果列表().size());
            assertEquals(effect, decoded.成果列表().get(0).ID());
            assertFalse(decoded.成果列表().get(0).已启用());
            assertTrue(decoded.状态().已获得成果().contains(effect));
        } finally {
            buffer.release();
        }
    }

    @Test public void 探索提示与请求轮次往返() {
        var id = ResourceLocation.fromNamespaceAndPath("test", "problem");
        var snapshot = new 适应快照(id, null, Set.of(id), Map.of(id, 1), new CompoundTag(),
                new CompoundTag(), Set.of(id), Set.of(), 0, 0, 0, 0, null);
        var entry = new 客户端适应界面缓存.条目(id, "problem", 1, snapshot, List.of(), true);
        FriendlyByteBuf buffer = new FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        try {
            适应界面同步包.encode(new 适应界面同步包(List.of(entry)), buffer);
            var decoded = 适应界面同步包.decode(buffer).获取条目().getFirst();
            assertTrue(decoded.可探索());
            var request = new 探索新解法请求包(decoded.现象ID(), decoded.状态().已完成总轮数());
            request.encode(buffer);
            assertEquals(new 探索新解法请求包(id, 1), 探索新解法请求包.decode(buffer));
        } finally {
            buffer.release();
        }
    }

    @Test public void 暂停时界面不推进且保留出力设置() {
        var id = ResourceLocation.fromNamespaceAndPath("test", "paused");
        var 记录 = new 适应记录(id);
        记录.应用(new com.v2t.puellamagi.api.adaptation.适应推进结果(id, false, new CompoundTag(),
                new CompoundTag(), Set.of(id), 100, 25), null);
        记录.设置出力(id, 40);
        var entry = new 客户端适应界面缓存.条目(id, "paused", 1, 记录.获取快照(null),
                List.of(new 客户端适应界面缓存.成果(id, "vision", "", true, 1, false, 0.25, 0)), false, false);
        FriendlyByteBuf buffer = new FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        try {
            适应界面同步包.encode(new 适应界面同步包(List.of(entry)), buffer);
            客户端适应界面缓存.更新(适应界面同步包.decode(buffer).获取条目(), 0);
            var 显示 = 客户端适应界面缓存.获取条目(500).getFirst();
            assertEquals(0.25, 显示.成果列表().getFirst().轮数(), 1e-8);
            assertFalse(显示.成果列表().getFirst().可调());
            assertEquals(25, 显示.状态().本轮已用时间());
            assertEquals(40, 显示.状态().出力百分比(id));
            var 请求 = new com.v2t.puellamagi.core.network.packets.c2s.适应出力请求包(id, null, 100);
            请求.encode(buffer);
            assertEquals(请求, com.v2t.puellamagi.core.network.packets.c2s.适应出力请求包.decode(buffer));
        } finally {
            客户端适应界面缓存.清除();
            buffer.release();
        }
    }

    @Test public void 空快照编解码保留空列表语义() {
        FriendlyByteBuf buffer = new FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        try {
            适应界面同步包.encode(new 适应界面同步包(List.of()), buffer);
            assertTrue(适应界面同步包.decode(buffer).获取条目().isEmpty());
        } finally {
            buffer.release();
        }
    }

    @Test public void 客户端仅插值进行中的时间且封顶于本轮目标() {
        ResourceLocation phenomenon = ResourceLocation.fromNamespaceAndPath("test", "fire");
        ResourceLocation route = ResourceLocation.fromNamespaceAndPath("test", "route");
        ResourceLocation effect = ResourceLocation.fromNamespaceAndPath("test", "effect");
        var snapshot = new 适应快照(phenomenon, route, Set.of(route), Map.of(route, 1),
                new CompoundTag(), new CompoundTag(), Set.of(effect), Set.of(),
                300, 120, 5.0, 5.0, route);
        var entry = new 客户端适应界面缓存.条目(phenomenon, "phenomenon", 1, snapshot,
                List.of(new 客户端适应界面缓存.成果(effect, "effect", "", true, 1, true, 1.4, 1.0 / 300)));
        客户端适应界面缓存.更新(List.of(entry), 100L);
        try {
            var 显示 = 客户端适应界面缓存.获取条目(100.5).getFirst();
            assertEquals(1.4 + 0.5 / 300, 显示.成果列表().getFirst().轮数(), 1e-8);
            assertEquals(120L, 显示.状态().本轮已用时间());
            var 封顶 = 客户端适应界面缓存.获取条目(500).getFirst().成果列表().getFirst();
            assertEquals(2, 封顶.轮次());
            assertEquals(100, 封顶.百分比(), 1e-8);
            客户端适应界面缓存.更新(List.of(new 客户端适应界面缓存.条目(phenomenon, "test", 1, snapshot,
                    List.of(new 客户端适应界面缓存.成果(effect, "a", "", false, 0, false, 2, -0.01),
                            new 客户端适应界面缓存.成果(route, "b", "", false, 0, true, 0.5, -0.01)),
                    false, false)), 0);
            var 倒退 = 客户端适应界面缓存.获取条目(0.5).getFirst().成果列表();
            assertEquals(1.995, 倒退.getFirst().轮数(), 1e-8);
            assertEquals(0.495, 倒退.getLast().轮数(), 1e-8);
            assertEquals(1, 客户端适应界面缓存.获取条目(50).getFirst().成果列表().size());
            assertTrue(客户端适应界面缓存.获取条目(200).isEmpty());
        } finally {
            客户端适应界面缓存.清除();
        }
    }
}
