package com.v2t.puellamagi.diagnostic;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import java.util.*;

/** 只读。按对象身份区分同类装备，槽位内容相同也不能视为同一件物品。 */
final class HandHistory {
    private final Mob actor;
    private final Map<ItemStack,Integer> tokens=new IdentityHashMap<>();
    private final List<Change> changes=new ArrayList<>();
    private record Grip(HumanoidArm dominant,int main,int off,Intervention.Hands items) {}
    private record Change(long time,int index,Grip grip) {}
    record Evidence(int boundary,InteractionHand activeAtBoundary,List<Change> changes) {}
    private int boundary;
    private InteractionHand active;

    HandHistory(Mob actor) { this.actor=actor; }

    static HumanoidArm arm(Mob actor,InteractionHand hand) {
        return hand==InteractionHand.MAIN_HAND ? actor.getMainArm() : actor.getMainArm().getOpposite();
    }

    int token(ItemStack stack) {
        return stack.isEmpty()?0:tokens.computeIfAbsent(stack,k->tokens.size()+1);
    }

    void sample(int index) {
        var main=actor.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND);
        var off=actor.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND);
        var grip=new Grip(actor.getMainArm(),token(main),token(off),Intervention.Hands.of(main,off));
        if (changes.isEmpty() || !changes.getLast().grip.equals(grip))
            changes.add(new Change(actor.level().getGameTime(),index,grip));
    }

    void mark(int index) {
        boundary=index;
        active=actor.isUsingItem()?actor.getUsedItemHand():null;
        sample(index);
    }

    Evidence evidence() { return new Evidence(boundary,active,List.copyOf(changes)); }
}
