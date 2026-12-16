package com.v2t.puellamagi.system.adaptation;

import com.v2t.puellamagi.api.adaptation.适应快照;
import com.v2t.puellamagi.system.adaptation.content.fire.火焰适应内容;
import org.junit.Test;
import static org.junit.Assert.*;

public class FireAdaptationContentTest {
    @Test
    public void 火焰是一级现象且一轮十五秒() {
        火焰适应内容 内容 = new 火焰适应内容();
        assertEquals(1, 内容.获取现象描述().级别());
        assertEquals(300L, 适应时长规则.按现象等级计算tick(内容.获取现象描述().级别(), 15, 5));
    }

    @Test
    public void 初始没有方向选择时两条方向都是零级无门槛() {
        火焰适应内容 内容 = new 火焰适应内容();
        for (var 路线 : 内容.获取全部路线()) {
            assertEquals(0, 路线.方向等级());
            assertEquals(0, 路线.解锁所需轮数());
        }
    }

    @Test
    public void 初始成果没有数值贡献() {
        火焰适应内容 内容 = new 火焰适应内容();
        assertTrue(内容.获取数值贡献(null, new 适应记录(内容.获取现象ID()).获取快照(null)).isEmpty());
    }

    @Test
    public void 燃烧成果独立归零且停用后恢复原规则() {
        var 内容 = new 火焰适应内容();
        var 记录 = new 适应记录(内容.获取现象ID());
        var 燃烧成果 = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("puellamagi", "fire_burn_duration");
        var 成果状态 = new net.minecraft.nbt.CompoundTag();
        成果状态.putDouble("fireBurnDurationProgress", 0.9D);
        记录.应用转动结算(成果状态, java.util.Set.of(燃烧成果));
        assertFalse(火焰适应内容.燃烧时间是否归零(记录.获取快照(null)));

        成果状态.putDouble("fireBurnDurationProgress", 1.0D);
        记录.应用转动结算(成果状态, java.util.Set.of());
        var 满级状态 = 记录.获取快照(null);
        assertTrue(火焰适应内容.燃烧时间是否归零(满级状态));
        assertEquals(0.0D, 火焰适应内容.获取火焰伤害进度(满级状态), 0.0D);
        assertTrue(记录.设置成果启用(燃烧成果, false));
        assertFalse(火焰适应内容.燃烧时间是否归零(记录.获取快照(null)));
    }

    @Test
    public void 火焰使用一条共享路线启动() {
        火焰适应内容 内容 = new 火焰适应内容();
        适应记录 记录 = new 适应记录(内容.获取现象ID());
        assertEquals(1, 内容.获取全部路线().size());
        var 路线 = 内容.获取全部路线().get(0);
        assertFalse(记录.应用(路线.处理遭遇(null, 记录.获取快照(null), null).orElseThrow(), null));
        assertEquals(1, 记录.获取进行中路线快照().size());
    }

    @Test
    public void 一次共享路线完成只记录一轮且不直接强化成果() {
        火焰适应内容 内容 = new 火焰适应内容();
        var 路线 = 内容.获取全部路线().get(0);
        var 记录 = new 适应记录(内容.获取现象ID());
        记录.应用(路线.处理遭遇(null, 记录.获取快照(null), null).orElseThrow(), null);
        var 成果状态 = new net.minecraft.nbt.CompoundTag();
        var 完成结果 = new com.v2t.puellamagi.api.adaptation.适应推进结果(
                路线.获取ID(), true, 成果状态, new net.minecraft.nbt.CompoundTag(),
                java.util.Set.of(), 0, 0);
        assertTrue(记录.应用(完成结果, null));
        assertEquals(1, 记录.获取快照(null).已完成总轮数());
        assertEquals(0.0D, 记录.获取快照(null).已完成成果状态().getDouble("fireBurnDurationProgress"), 0.0001D);
        assertEquals(0.0D, 记录.获取快照(null).已完成成果状态().getDouble("fireDamageFrequencyProgress"), 0.0001D);
    }

    @Test
    public void 共享路线成果达到上限后不再作为下一次转动载体() {
        火焰适应内容 内容 = new 火焰适应内容();
        assertEquals(1, 内容.获取全部路线().size());
        assertEquals(2, 内容.获取全部成果().size());
        var 成果状态 = new net.minecraft.nbt.CompoundTag();
        成果状态.putDouble("fireBurnDurationProgress", 1.0D);
        成果状态.putDouble("fireDamageFrequencyProgress", 1.0D);
        var 已有成果 = java.util.Set.of(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("puellamagi", "fire_burn_duration"),
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("puellamagi", "fire_damage_immunity"));
        var 快照 = new com.v2t.puellamagi.api.adaptation.适应快照(
                内容.获取现象ID(), null, 已有成果, java.util.Map.of(), 成果状态, new net.minecraft.nbt.CompoundTag(),
                已有成果, java.util.Set.of(), 0, 0, 5.0D, 5.0D, null, java.util.Map.of(), 0, 0,
                已有成果);

        assertTrue(内容.获取候选路线(null, 快照, null).isEmpty());
    }
}
