package com.v2t.puellamagi.system.adaptation;

import com.v2t.puellamagi.api.adaptation.I适应证据;
import com.v2t.puellamagi.core.config.适应配置;
import com.v2t.puellamagi.api.adaptation.适应快照;
import com.v2t.puellamagi.api.adaptation.适应证据描述;
import com.v2t.puellamagi.api.adaptation.适应推进结果;
import com.v2t.puellamagi.system.adaptation.content.survival.生存适应内容;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.Test;

import java.util.Set;

import static org.junit.Assert.*;

public class BasicAdaptationContentTest {
    @Test
    public void 仅实际扣血触发生存适应() {
        var 内容 = new 生存适应内容();
        assertFalse(内容.匹配证据(new 测试证据(ResourceLocation.fromNamespaceAndPath("puellamagi", "fire"))));
        assertFalse(内容.匹配证据(com.v2t.puellamagi.system.adaptation.evidence.环境适应证据.从光照提取(0, 7).orElseThrow()));
        assertFalse(内容.匹配证据(伤害(com.v2t.puellamagi.api.adaptation.适应事实键.后果_生命损失)));
        assertTrue(内容.匹配证据(伤害(com.v2t.puellamagi.api.adaptation.适应事实键.后果_实际扣血)));
    }

    private I适应证据 伤害(ResourceLocation 后果) {
        return new com.v2t.puellamagi.system.adaptation.evidence.伤害适应证据(
                new 适应证据描述(Set.of(后果), Set.of(), Set.of(), new CompoundTag()));
    }

    @Test
    public void 基础路线完成后保留收益并自动启动下一轮() {
        生存适应内容 内容 = new 生存适应内容();
        适应记录 记录 = new 适应记录(内容.获取现象ID());
        I适应证据 证据 = new 测试证据(null);

        适应推进结果 开始 = 内容.处理遭遇(null, 记录.获取快照(null), 证据).orElseThrow();
        记录.应用(开始, null);
        for (int i = 0; i < 适应配置.获取适应时长tick(1); i++) {
            记录.推进时间();
        }

        适应推进结果 完成 = 内容.持续解析(null, 记录.获取快照(null)).orElseThrow();
        assertTrue(记录.应用(完成, null));
        适应快照 完成状态 = 记录.获取快照(null);
        assertEquals(1, 完成状态.完成轮数(ResourceLocation.fromNamespaceAndPath("puellamagi", "universal_recovery")));
        assertEquals(1, 完成状态.已完成总轮数());
        assertEquals(0.0D, 完成状态.已完成成果状态().getDouble("universalRecoveryProgress"), 0.0001D);

        适应推进结果 下一轮 = 内容.处理遭遇(null, 完成状态, 证据).orElseThrow();
        assertFalse(记录.应用(下一轮, null));
        assertTrue(记录.是否适应中());
        assertEquals(1, 记录.获取快照(null).已完成总轮数());
    }

    @Test
    public void 基础成果封顶后不再启动下一次转动() {
        生存适应内容 内容 = new 生存适应内容();
        CompoundTag 成果状态 = new CompoundTag();
        成果状态.putDouble("universalRecoveryProgress", 1.0D);
        适应快照 状态 = new 适应快照(内容.获取现象ID(), null, Set.of(), java.util.Map.of(),
                成果状态, new CompoundTag(), Set.of(生存适应内容.成果_生命恢复), Set.of(),
                0, 0, 5.0D, 5.0D, null, java.util.Map.of(), 0, 0,
                Set.of(生存适应内容.成果_生命恢复));

        assertTrue(内容.处理遭遇(null, 状态, new 测试证据(null)).isEmpty());
    }

    private static final class 测试证据 implements I适应证据 {
        private final ResourceLocation 现象ID;

        private 测试证据(ResourceLocation 现象ID) {
            this.现象ID = 现象ID;
        }

        @Override
        public ResourceLocation 获取现象ID() {
            return 现象ID;
        }

        @Override
        public 适应证据描述 获取描述() {
            return new 适应证据描述(Set.of(), Set.of(), Set.of(), new CompoundTag());
        }
    }
}
