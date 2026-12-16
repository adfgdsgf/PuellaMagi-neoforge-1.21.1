package com.v2t.puellamagi.system.adaptation;

import com.v2t.puellamagi.client.adaptation.客户端法轮缓存;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import static org.junit.Assert.*;

public class WheelAnimationTest {
    @Test public void 连续完成逐次播放动画和声音() {
        客户端法轮缓存.清理全部();
        UUID id = UUID.randomUUID();
        AtomicInteger 声音次数 = new AtomicInteger();
        客户端法轮缓存.设置显示(id, true);
        客户端法轮缓存.记录旋转(id, 45);
        for (int i=0;i<5;i++) 客户端法轮缓存.tick(x -> 声音次数.incrementAndGet());
        float 中途 = 客户端法轮缓存.获取显示角度(id, 1);
        客户端法轮缓存.记录旋转(id, 45);
        assertEquals(中途, 客户端法轮缓存.获取显示角度(id, 1), 0);
        for (int i=0;i<5;i++) 客户端法轮缓存.tick(x -> 声音次数.incrementAndGet());
        assertEquals(45, 客户端法轮缓存.获取显示角度(id, 1), 0.001);
        assertEquals(1, 声音次数.get());
        for (int i=0;i<10;i++) 客户端法轮缓存.tick(x -> 声音次数.incrementAndGet());
        assertEquals(90, 客户端法轮缓存.获取显示角度(id, 1), 0.001);
        assertEquals(2, 声音次数.get());
        for (int i=0;i<20;i++) 客户端法轮缓存.tick(x -> 声音次数.incrementAndGet());
        assertEquals(2, 声音次数.get());
        客户端法轮缓存.记录旋转(id, 45);
        客户端法轮缓存.设置显示(id, false);
        客户端法轮缓存.tick(x -> 声音次数.incrementAndGet());
        assertEquals(2, 声音次数.get());
        assertFalse(客户端法轮缓存.是否显示(id));
    }
}
