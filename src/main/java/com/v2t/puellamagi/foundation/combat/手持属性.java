package com.v2t.puellamagi.foundation.combat;

import com.v2t.puellamagi.mixin.combat.AttributeStorageAccessor;
import com.v2t.puellamagi.mixin.combat.EquippedHandsAccessor;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import java.util.ArrayDeque;

/** 只暂借手持装备实际占用的修饰符。其他槽、基础属性和被动效果继续参与原版计算。 */
final class 手持属性 implements AutoCloseable {
    private final ServerPlayer 玩家;
    private final ArrayDeque<Runnable> 还原=new ArrayDeque<>();

    手持属性(ServerPlayer 玩家) {this.玩家=玩家;}

    private int 空手位置;

    double 切换(ItemStack 武器) {
        var 已生效=(EquippedHandsAccessor)玩家;
        for(var 手: new EquipmentSlot[]{EquipmentSlot.MAINHAND,EquipmentSlot.OFFHAND}) {
            var 原件=已生效.puellamagi$appliedHand(手);
            if(!原件.isEmpty()) 原件.forEachModifier(手,(属性,项)->替换(属性,项,false));
        }
        空手位置=还原.size();
        double 基准=玩家.getAttributeValue(Attributes.ATTACK_DAMAGE);
        if(!武器.isEmpty()) 武器.forEachModifier(EquipmentSlot.MAINHAND,(属性,项)->替换(属性,项,true));
        return 基准;
    }

    void 卸下武器() {
        while(还原.size()>空手位置) 还原.pop().run();
    }

    private void 替换(Holder<Attribute> 属性,AttributeModifier 项,boolean 加入) {
        AttributeInstance 实例=玩家.getAttribute(属性);
        if(实例==null) return;
        var 旧=实例.getModifier(项.id());
        if(!加入 && !项.equals(旧)) return;
        boolean 永久=旧!=null && ((AttributeStorageAccessor)实例).puellamagi$permanent().containsKey(项.id());
        还原.push(()->{
            if(加入 && 实例.getModifier(项.id())==项) 实例.removeModifier(项.id());
            if(旧!=null && !实例.hasModifier(项.id())) {
                if(永久) 实例.addPermanentModifier(旧);
                else 实例.addTransientModifier(旧);
            }
        });
        if(旧!=null) 实例.removeModifier(项.id());
        if(加入) 实例.addTransientModifier(项);
    }
    @Override public void close() {while(!还原.isEmpty()) 还原.pop().run();}
}
