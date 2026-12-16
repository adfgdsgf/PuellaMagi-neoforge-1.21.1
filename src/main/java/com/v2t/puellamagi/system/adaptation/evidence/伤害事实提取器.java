package com.v2t.puellamagi.system.adaptation.evidence;

import com.v2t.puellamagi.api.adaptation.适应证据描述;
import com.v2t.puellamagi.api.adaptation.适应事实键;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import java.util.LinkedHashSet;
import java.util.Set;

/** 从标准 DamageSource 提取事实，不决定这些事实属于哪个适应内容。 */
public final class 伤害事实提取器 {
    private 伤害事实提取器() {}

    public static 适应证据描述 提取(DamageSource 来源) {
        Set<net.minecraft.resources.ResourceLocation> 后果 = new LinkedHashSet<>();
        Set<net.minecraft.resources.ResourceLocation> 来源特征 = new LinkedHashSet<>();
        Set<net.minecraft.resources.ResourceLocation> 附加特征 = new LinkedHashSet<>();
        CompoundTag 数据 = new CompoundTag();
        后果.add(适应事实键.后果_生命损失);

        if (来源 == null) {
            来源特征.add(适应事实键.来源_未知);
            return new 适应证据描述(后果, 来源特征, 附加特征, 数据);
        }

        来源.typeHolder().unwrapKey().ifPresent(key -> 数据.putString(适应事实键.数据_伤害类型, key.location().toString()));
        if (来源.is(DamageTypeTags.IS_FIRE)) 来源特征.add(适应事实键.来源_火焰);
        if (来源.is(DamageTypeTags.IS_EXPLOSION)) 来源特征.add(适应事实键.来源_爆炸);
        if (来源.is(DamageTypeTags.IS_PROJECTILE)) 来源特征.add(适应事实键.来源_投射物);
        if (来源.is(DamageTypeTags.IS_FALL)) 来源特征.add(适应事实键.来源_重力);
        if (来源.is(DamageTypeTags.IS_FREEZING)) 来源特征.add(适应事实键.来源_冻结);
        if (来源.is(DamageTypeTags.IS_DROWNING)) 来源特征.add(适应事实键.来源_溺水);
        if (来源.is(DamageTypeTags.BYPASSES_ARMOR)) 附加特征.add(适应事实键.附加_绕过护甲);
        if (来源.is(DamageTypeTags.BYPASSES_RESISTANCE)) 附加特征.add(适应事实键.附加_绕过抗性);

        Entity 直接来源 = 来源.getDirectEntity();
        Entity 攻击者 = 来源.getEntity();
        if (直接来源 != null) {
            来源特征.add(适应事实键.来源_外部);
            数据.putString(适应事实键.数据_直接来源类型, 直接来源.getType().toString());
            数据.putInt(适应事实键.数据_直接来源ID, 直接来源.getId());
            if (直接来源 instanceof Projectile) 来源特征.add(适应事实键.来源_投射物实体);
        }
        if (攻击者 != null) {
            来源特征.add(适应事实键.来源_外部);
            数据.putString(适应事实键.数据_攻击者类型, 攻击者.getType().toString());
            数据.putInt(适应事实键.数据_攻击者ID, 攻击者.getId());
            if (直接来源 == null) 来源特征.add(适应事实键.来源_实体);
        }
        if (直接来源 == null && 攻击者 == null) 来源特征.add(适应事实键.来源_环境);

        return new 适应证据描述(后果, 来源特征, 附加特征, 数据);
    }
}
