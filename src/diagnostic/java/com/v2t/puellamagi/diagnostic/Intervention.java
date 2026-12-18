package com.v2t.puellamagi.diagnostic;

import com.v2t.puellamagi.mixin.diagnostic.MobProbeAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import java.util.*;

/** 干预只改变测试实例的一个条件。不能唯一定位、没有可改对象、没有触发入口均不作有效对照。 */
public enum Intervention {
    CONTROL, REPEAT, DISARM, TRANSFER, NO_USE, NO_SWING, NO_JUMP, NO_INPUT, NO_RELATIVE, REMOVE_GOAL;

    record Hands(String main,String off) {
        static Hands of(Mob mob) {
            return of(mob.getItemBySlot(EquipmentSlot.MAINHAND),mob.getItemBySlot(EquipmentSlot.OFFHAND));
        }

        static Hands of(ItemStack main,ItemStack off) {
            return new Hands(key(main),key(off));
        }

        private static String key(ItemStack stack) {
            return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        }
    }

    record Evidence(Hands before,Hands initial,Hands end,String goal,int interceptions,String status) {}

    static final class Probe {
        private final Mob actor;
        private final Intervention mode;
        private final HumanoidArm side;
        private final Hands before,initial;
        private final String goal;
        private int interceptions;
        private String status;

        Probe(Mob actor,Intervention mode,Set<String> observedGoals,HumanoidArm side) {
            this.side=side;
            this.actor=actor;
            this.mode=mode;
            before=Hands.of(actor);
            goal=observedGoals.size()==1 ? observedGoals.iterator().next() : null;
            status=switch (mode) {
                case CONTROL,REPEAT -> "reference";
                case DISARM,TRANSFER -> changeEquipment();
                case REMOVE_GOAL -> removeObservedGoal();
                default -> "unreached";
            };
            initial=Hands.of(actor);
        }

        private String changeEquipment() {
            var slot=side==null || actor.getMainArm()==side ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND;
            var original=actor.getItemBySlot(slot).copy();
            if (original.isEmpty() || (mode==TRANSFER && !actor.getOffhandItem().isEmpty())) return "inapplicable";
            actor.setItemSlot(slot,ItemStack.EMPTY);
            if (mode==TRANSFER) actor.setItemSlot(EquipmentSlot.OFFHAND,original);
            var after=Hands.of(actor);
            boolean other=mode==TRANSFER ? ItemStack.matches(original,actor.getOffhandItem()) :
                    slot==EquipmentSlot.MAINHAND ? before.off.equals(after.off) : before.main.equals(after.main);
            return actor.getItemBySlot(slot).isEmpty() && other ? "applied" : "rejected";
        }

        private String removeObservedGoal() {
            if (goal==null) return "no_unique_source";
            var selector=((MobProbeAccess)actor).actionGoals();
            var candidates=selector.getAvailableGoals().stream().map(g->g.getGoal())
                    .filter(g->g.getClass().getName().equals(goal)).toList();
            if (candidates.size()!=1) return "no_unique_match";
            selector.removeGoal(candidates.getFirst());
            return "applied";
        }

        boolean intercept(Intervention entry,InteractionHand hand) {
            if (entry!=mode) return false;
            if (side!=null && (hand==null || HandHistory.arm(actor,hand)!=side)) return false;
            interceptions++;
            status="applied";
            return true;
        }

        Evidence evidence() {
            var end=Hands.of(actor);
            if (mode==REMOVE_GOAL && goal!=null && ((MobProbeAccess)actor).actionGoals().getAvailableGoals()
                    .stream().anyMatch(g->g.getGoal().getClass().getName().equals(goal)) && status.equals("applied"))
                status="restored";
            if ((mode==DISARM || mode==TRANSFER) && !initial.equals(end)) status="changed";
            return new Evidence(before,initial,end,mode==REMOVE_GOAL?goal:null,interceptions,status);
        }
    }
}
