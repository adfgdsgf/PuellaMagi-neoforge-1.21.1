package com.v2t.puellamagi.system.adaptation.evidence;

import com.v2t.puellamagi.api.adaptation.I适应证据;
import com.v2t.puellamagi.api.adaptation.适应证据描述;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

/** 一次伤害事实转换成的适应证据。 */
public final class 伤害适应证据 implements I适应证据 {
    private final 适应证据描述 描述;

    public 伤害适应证据(适应证据描述 描述) {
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
