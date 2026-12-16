package com.v2t.puellamagi.system.adaptation.evidence;

import com.v2t.puellamagi.api.adaptation.I适应证据;
import com.v2t.puellamagi.api.adaptation.适应事实键;
import java.util.Optional;
import java.util.Set;
import com.v2t.puellamagi.api.adaptation.适应证据描述;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

/** 非伤害环境事实转换成的适应证据。 */
public final class 环境适应证据 implements I适应证据 {
    private final 适应证据描述 描述;
    private static final 环境适应证据 低照度 = new 环境适应证据(new 适应证据描述(
            Set.of(适应事实键.后果_视觉受限), Set.of(适应事实键.来源_环境, 适应事实键.来源_黑暗),
            Set.of(), new CompoundTag()));

    public static Optional<环境适应证据> 从光照提取(int 亮度, int 黑暗上限) {
        return 亮度 <= 黑暗上限 ? Optional.of(低照度) : Optional.empty();
    }


    public 环境适应证据(适应证据描述 描述) {
        this.描述 = 描述;
    }

    @Override
    public 适应证据描述 获取描述() {
        return 描述;
    }

    @Override
    public CompoundTag 获取数据() {
        return 描述.数据();
    }

    @Override
    public ResourceLocation 获取现象ID() {
        return null;
    }
}
