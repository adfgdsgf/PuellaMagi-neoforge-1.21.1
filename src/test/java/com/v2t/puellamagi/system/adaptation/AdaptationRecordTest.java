package com.v2t.puellamagi.system.adaptation;

import com.v2t.puellamagi.api.adaptation.适应推进结果;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.Test;
import java.util.Set;
import static org.junit.Assert.*;

public class AdaptationRecordTest {
    private static final ResourceLocation 现象 = id("phenomenon");
    private static final ResourceLocation 路线 = id("route");
    private static final ResourceLocation 另一方向 = id("next");
    private static final ResourceLocation 成果 = id("result");

    @Test
    public void 禁用期间继续强化但不会自动启用() {
        适应记录 记录 = new 适应记录(现象);
        assertTrue(记录.应用(完成(1), null));
        assertTrue(记录.设置成果启用(成果, false));
        assertFalse(记录.设置成果启用(成果, false));
        assertTrue(记录.应用(完成(2), null));
        var 状态 = 记录.获取快照(null);
        assertFalse(状态.成果已启用(成果));
        assertEquals(2, 状态.已完成总轮数());
        assertEquals(2, 状态.已完成成果状态().getInt("value"));
        assertTrue(记录.设置成果启用(成果, true));
        assertTrue(记录.获取快照(null).成果已启用(成果));
        assertEquals(2, 记录.获取快照(null).已完成成果状态().getInt("value"));
        assertFalse(记录.设置成果启用(id("unknown"), true));
    }

    @Test
    public void 路线完成即计为一次转动且释放正在进行的路线() {
        适应记录 记录 = new 适应记录(现象);
        assertTrue(记录.应用(完成(1), null));
        assertFalse(记录.应用(开始(记录), 路线));
        assertTrue(记录.是否适应中());
        assertTrue(记录.应用(完成(1), null));
        assertFalse(记录.是否适应中());
        assertEquals(2, 记录.获取快照(null).已完成总轮数());
    }

    @Test
    public void 并行路线全部完成后才增加一次现象轮次() {
        ResourceLocation 另一条路线 = id("parallel");
        适应记录 记录 = new 适应记录(现象);
        assertFalse(记录.应用(开始(记录, 路线), null));
        assertFalse(记录.应用(开始(记录, 另一条路线), null));

        assertTrue(记录.应用(完成(路线, 1), null));
        assertEquals(0, 记录.获取快照(null).已完成总轮数());
        assertEquals(1, 记录.获取进行中路线快照().size());

        CompoundTag 第二路线状态 = new CompoundTag();
        第二路线状态.putInt("value", 2);
        assertTrue(记录.应用(new 适应推进结果(另一条路线, true, 第二路线状态,
                new CompoundTag(), Set.of(成果), 0, 0), null));
        assertEquals(1, 记录.获取快照(null).已完成总轮数());
        assertEquals(1, 记录.获取快照(null).完成轮数(路线));
        assertEquals(1, 记录.获取快照(null).完成轮数(另一条路线));
    }

    @Test
    public void 未完成轮锁定方向且关闭只保留已完成部分() {
        适应记录 记录 = new 适应记录(现象);
        记录.应用(完成(1), null);
        记录.设置成果启用(成果, false);
        记录.应用(开始(记录), 路线);
        记录.推进时间();
        assertEquals(路线, 记录.获取快照(另一方向).玩家方向());
        assertEquals(1, 记录.获取快照(null).本轮已用时间());
        记录.关闭(true);
        var 保留 = 记录.获取快照(另一方向);
        assertFalse(保留.是否适应中());
        assertEquals(另一方向, 保留.玩家方向());
        assertEquals(0, 保留.本轮已用时间());
        assertEquals(1, 保留.已完成总轮数());
        assertFalse(保留.成果已启用(成果));
        记录.关闭(false);
        assertTrue(记录.是否为空());
        assertTrue(记录.获取快照(null).已禁用成果().isEmpty());
        assertEquals(0, 记录.获取快照(null).已完成总轮数());
    }

    @Test
    public void 快照不能反向修改记录() {
        适应记录 记录 = new 适应记录(现象);
        记录.应用(完成(1), null);
        var 状态 = 记录.获取快照(null);
        状态.已完成成果状态().putInt("value", 999);
        assertThrows(UnsupportedOperationException.class, () -> 状态.已禁用成果().add(成果));
        assertThrows(UnsupportedOperationException.class, () -> 状态.路线完成次数().clear());
        assertEquals(1, 记录.获取快照(null).已完成成果状态().getInt("value"));
    }

    private static 适应推进结果 完成(int 数值) {
        return 完成(路线, 数值);
    }

    private static 适应推进结果 完成(ResourceLocation 路线ID, int 数值) {
        CompoundTag 数据 = new CompoundTag();
        数据.putInt("value", 数值);
        return new 适应推进结果(路线ID, true, 数据, new CompoundTag(), Set.of(成果), 0, 0);
    }

    private static 适应推进结果 开始(适应记录 记录) {
        return 开始(记录, 路线);
    }

    private static 适应推进结果 开始(适应记录 记录, ResourceLocation 路线ID) {
        return new 适应推进结果(路线ID, false, 记录.获取快照(null).已完成成果状态(),
                new CompoundTag(), Set.of(), 100, 0);
    }

    private static ResourceLocation id(String 路径) { return ResourceLocation.fromNamespaceAndPath("test", 路径); }
}
