package com.v2t.puellamagi.diagnostic;

import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

/** 名称与物种只用于选择实验对象。 */
final class Specimens {
    record State(String actor, String hand, String item) {
        static State observe(Mob actor) {
            return new State(BuiltInRegistries.ENTITY_TYPE.getKey(actor.getType()).toString(),
                    actor.getMainArm().name(),BuiltInRegistries.ITEM.getKey(actor.getMainHandItem().getItem()).toString());
        }
    }

    record Case(String label,EntityType<?> type,Item tool,boolean left,Item offhand) {
        Case(String label,EntityType<?> type,Item tool,boolean left) { this(label,type,tool,left,Items.AIR); }
        Case(String label,EntityType<? extends Mob> type) { this(label,type,Items.AIR,false); }
        Mob create(Level level) {
            if (!(type.create(level) instanceof Mob e)) throw new IllegalArgumentException(label);
            equip(e);
            if (e instanceof Slime s) s.setSize(3,true);
            e.yBodyRotO=e.yBodyRot=e.yHeadRotO=e.yHeadRot=0;
            return e;
        }
        void equip(Mob e) {
            e.setLeftHanded(left);
            e.setItemSlot(EquipmentSlot.MAINHAND,tool.getDefaultInstance());
            if (offhand!=Items.AIR) e.setItemSlot(EquipmentSlot.OFFHAND,offhand.getDefaultInstance());
        }
    }
    static List<Case> actionCases() {
        var tests=new ArrayList<>(List.of(
            new Case("husk",EntityType.HUSK),
            new Case("iron_golem",EntityType.IRON_GOLEM),
            new Case("cow",EntityType.COW),
            new Case("rabbit",EntityType.RABBIT),
            new Case("spider",EntityType.SPIDER),
            new Case("bee",EntityType.BEE),
            new Case("blaze",EntityType.BLAZE),
            new Case("snow_golem",EntityType.SNOW_GOLEM),
            new Case("stray_unarmed",EntityType.STRAY),
            new Case("stray_left",EntityType.STRAY,Items.BOW,true),
            new Case("stray_bow",EntityType.STRAY,Items.BOW,false),
            new Case("stray_sword",EntityType.STRAY,Items.IRON_SWORD,false),
            new Case("vindicator",EntityType.VINDICATOR,Items.IRON_AXE,false),
            new Case("pillager",EntityType.PILLAGER,Items.CROSSBOW,false)));
        net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(
                net.minecraft.resources.ResourceLocation.parse("guardvillagers:guard")).ifPresent(type->{
            tests.add(new Case("guard_unarmed",type,Items.AIR,false));
            tests.add(new Case("guard_bow",type,Items.BOW,false));
            tests.add(new Case("guard_sword",type,Items.IRON_SWORD,false));
            tests.add(new Case("guard_crossbow",type,Items.CROSSBOW,false));
        });
        return tests;
    }

    // 两把独立的初始装备。交战后不提供替补武器。
    static List<Case> partCases() {
        var cases=new ArrayList<Case>();
        for (var c:actionCases()) {
            cases.add(c);
            if (c.tool()!=Items.AIR)
                cases.add(new Case(c.label()+"_dual",c.type(),c.tool(),c.left(),c.tool()));
        }
        return cases;
    }

    static List<Case> validationCases() {
        var tests=actionCases();
        tests.addAll(List.of(
            new Case("villager",EntityType.VILLAGER),
            new Case("pig",EntityType.PIG),
            new Case("sheep",EntityType.SHEEP),
            new Case("wolf",EntityType.WOLF),
            new Case("cat",EntityType.CAT),
            new Case("chicken",EntityType.CHICKEN),
            new Case("cave_spider",EntityType.CAVE_SPIDER),
            new Case("bat",EntityType.BAT),
            new Case("magma_cube",EntityType.MAGMA_CUBE),
            new Case("squid",EntityType.SQUID),
            new Case("vex",EntityType.VEX)));
        return tests;
    }
}
