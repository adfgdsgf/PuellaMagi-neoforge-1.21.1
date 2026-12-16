package com.v2t.puellamagi.system.adaptation;

import org.junit.Test;
import static org.junit.Assert.*;

public class AdaptationDpsTest {
    @Test
    public void 低伤高频按一秒窗口累计并保留历史最高值() {
        现象DPS记录 记录 = new 现象DPS记录();
        for (int i = 0; i < 10; i++) 记录.记录(i * 90L, 1.0D);
        assertEquals(10.0D, 记录.获取最高DPS(), 0.0001D);
        记录.记录(2000L, 1.0D);
        assertEquals(10.0D, 记录.获取最高DPS(), 0.0001D);
    }

    @Test
    public void 不同现象记录互不共享() {
        现象DPS记录 火焰 = new 现象DPS记录();
        现象DPS记录 爆炸 = new 现象DPS记录();
        火焰.记录(0L, 10.0D);
        assertEquals(10.0D, 火焰.获取最高DPS(), 0.0001D);
        assertEquals(0.0D, 爆炸.获取最高DPS(), 0.0001D);
    }
}
