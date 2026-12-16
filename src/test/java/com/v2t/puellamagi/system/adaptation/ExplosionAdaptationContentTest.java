package com.v2t.puellamagi.system.adaptation;

import com.v2t.puellamagi.api.adaptation.I适应证据;
import com.v2t.puellamagi.api.adaptation.适应事实键;
import com.v2t.puellamagi.api.adaptation.适应证据描述;
import com.v2t.puellamagi.api.adaptation.适应快照;
import com.v2t.puellamagi.api.adaptation.适应推进结果;
import com.v2t.puellamagi.system.adaptation.content.explosion.爆炸适应内容;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.Test;

import java.util.Map;
import java.util.Set;

import static org.junit.Assert.*;

public class ExplosionAdaptationContentTest {
    @Test
    public void 爆炸事实启动一条共享路线() {
        爆炸适应内容 内容 = new 爆炸适应内容();
        适应记录 记录 = new 适应记录(内容.获取现象ID());
        I适应证据 证据 = new 测试证据(true);

        assertTrue(内容.匹配证据(证据));
        assertEquals(1, 内容.获取全部路线().size());
        记录.应用(内容.获取全部路线().get(0).处理遭遇(null, 记录.获取快照(null), 证据).orElseThrow(), null);
        assertEquals(1, 记录.获取进行中路线快照().size());
    }

    @Test
    public void 爆炸共享路线完成只记录一轮且不直接强化成果() {
        爆炸适应内容 内容 = new 爆炸适应内容();
        适应记录 记录 = new 适应记录(内容.获取现象ID());
        var 路线 = 内容.获取全部路线().get(0);
        适应推进结果 开始 = 路线.处理遭遇(null, 记录.获取快照(null), new 测试证据(true)).orElseThrow();
        记录.应用(开始, null);
        for (int i = 0; i < 300; i++) 记录.推进时间();

        适应推进结果 完成 = 路线.持续解析(null, 记录.获取快照(路线.获取ID(), null)).orElseThrow();
        assertTrue(记录.应用(完成, null));
        适应快照 状态 = 记录.获取快照(null);
        assertEquals(0.0D, 状态.已完成成果状态().getDouble("explosionDamageProgress"), 0.0001D);
        assertEquals(0.0D, 状态.已完成成果状态().getDouble("explosionForcedDisplacementProgress"), 0.0001D);
        assertFalse(状态.已获得成果().contains(爆炸适应内容.成果_伤害减弱));
        assertFalse(状态.已获得成果().contains(爆炸适应内容.成果_强制位移减弱));
        assertEquals(1, 状态.已完成总轮数());
    }

    @Test
    public void 爆炸伤害随适应进度逐渐减弱并在顶点失效() {
        爆炸适应内容 内容 = new 爆炸适应内容();
        assertEquals(10.0F, 爆炸适应内容.计算爆炸伤害(null, 状态(0.0D), 10.0F), 0.0001F);
        assertEquals(5.0F, 爆炸适应内容.计算爆炸伤害(null, 状态(0.5D), 10.0F), 0.0001F);
        assertEquals(0.0F, 爆炸适应内容.计算爆炸伤害(null, 状态(1.0D), 10.0F), 0.0001F);
        assertTrue(内容.判定结果(null, new com.v2t.puellamagi.api.adaptation.适应结算上下文(
                内容.获取现象ID(), new CompoundTag()), 状态(0.99D)).是否有效());
        assertFalse(内容.判定结果(null, new com.v2t.puellamagi.api.adaptation.适应结算上下文(
                内容.获取现象ID(), new CompoundTag()), 状态(1.0D)).是否有效());
    }

    private static 适应快照 状态(double 进度) {
        CompoundTag 成果状态 = new CompoundTag();
        成果状态.putDouble("explosionDamageProgress", 进度);
        return new 适应快照(爆炸适应内容.现象ID, null, Set.of(), Map.of(),
                成果状态, new CompoundTag(), Set.of(爆炸适应内容.成果_伤害减弱), Set.of(),
                0, 0, 0.0D, 0.0D, null);
    }

    private static final class 测试证据 implements I适应证据 {
        private final boolean 强制位移;

        private 测试证据(boolean 强制位移) { this.强制位移 = 强制位移; }

        @Override public 适应证据描述 获取描述() {
            Set<net.minecraft.resources.ResourceLocation> 后果 = new java.util.LinkedHashSet<>();
            后果.add(适应事实键.后果_生命损失);
            if (强制位移) 后果.add(适应事实键.后果_强制位移);
            return new 适应证据描述(后果, Set.of(适应事实键.来源_爆炸), Set.of(), new CompoundTag());
        }
    }
}
