package com.v2t.puellamagi.diagnostic;

import com.google.gson.Gson;
import com.v2t.puellamagi.mixin.diagnostic.MobProbeAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/** 封闭房间内指定目标并发出一次接近请求。由原有 AI 决定如何移动、是否出手以及怎样出手。 */
@GameTestHolder
@PrefixGameTestTemplate(false)
public final class ActionTrial {
    private static final String ROOM="end_city/base_floor";
    private static final boolean PARTS=Boolean.getBoolean("puellamagi.parts");
    private static final boolean EXPERIMENT=PARTS || Boolean.getBoolean("puellamagi.intervention");
    private static final int WINDOW=110, WARMUP=PARTS?WINDOW:0;
    private static final Path OUTPUT=Path.of(PARTS?"parts":EXPERIMENT?"dependencies":"evidence");
    private static final Gson JSON=new Gson();

    private static final UUID BATCH=UUID.randomUUID();
    private enum Start { FAR, NEAR }
    private record Setting(int pair,Start start,Intervention mode,HumanoidArm side) {
        Setting(int pair,Start start,Intervention mode) { this(pair,start,mode,null); }
    }
    private record Position(double distance,boolean inReach,boolean overlapping) {}
    private record Result(Setting setting,Position position,Intervention.Evidence probe,ActionTrace.Round trace) {}
    private record Series(UUID batch,List<Result> rounds) {}

    private static Position place(Mob actor,Mob target,Start start) {
        // 取碰撞边界和近战可达边界的中点，再用实际攻击判定复核。
        var bounds=actor.getBoundingBox();
        var reach=((MobProbeAccess)actor).attackBounds();
        double gap=(reach.maxX-bounds.maxX)/2;
        double contact=(bounds.getXsize()+target.getBoundingBox().getXsize())/2;
        actor.moveTo(target.position().add(start==Start.NEAR ? -(contact+gap) : -4,0,0));
        return new Position(actor.distanceTo(target),actor.isWithinMeleeAttackRange(target),
                actor.getBoundingBox().intersects(target.getBoundingBox()));
    }

    private static List<Setting> schedule() {
        var settings=new ArrayList<Setting>();
        for (int pair=1;pair<=(EXPERIMENT?5:3);pair++) {
            if (PARTS) {
                var conditions=new ArrayList<Setting>();
                conditions.add(new Setting(pair,Start.FAR,Intervention.CONTROL));
                conditions.add(new Setting(pair,Start.FAR,Intervention.REPEAT));
                for (var arm:HumanoidArm.values())
                    for (var mode:List.of(Intervention.NO_USE,Intervention.NO_SWING,Intervention.DISARM))
                        conditions.add(new Setting(pair,Start.FAR,mode,arm));
                Collections.shuffle(conditions,new Random(pair));
                settings.addAll(conditions);
                continue;
            }
            settings.add(new Setting(pair,Start.FAR,Intervention.CONTROL));
            if (!EXPERIMENT) continue;
            // 轮换顺序，避免某一干预总处于固定的世界时间。
            var modes=new ArrayList<>(EnumSet.complementOf(EnumSet.of(Intervention.CONTROL)));
            Collections.shuffle(modes,new Random(pair));
            for (var mode:modes) settings.add(new Setting(pair,Start.FAR,mode));
            for (var mode:List.of(Intervention.CONTROL,Intervention.REPEAT,Intervention.NO_INPUT))
                settings.add(new Setting(pair,Start.NEAR,mode));
        }
        return List.copyOf(settings);
    }

    @GameTestGenerator
    public static Collection<TestFunction> actions() {
        if (Boolean.getBoolean("puellamagi.gait")) return List.of();
        var settings=schedule();
        int timeout=settings.size()*(WINDOW+WARMUP)+20;
        var specimens=PARTS?Specimens.partCases():Specimens.actionCases();
        return specimens.stream()
                .map(specimen -> new TestFunction("action",specimen.label(),ROOM,timeout,0,true,
                        h->test(h,specimen,settings))).toList();
    }

    private static void test(GameTestHelper h,Specimens.Case specimen,List<Setting> settings) {
        for (int x=0;x<=8;x++) for (int y=1;y<=6;y++) for (int z=0;z<=8;z++) {
            boolean boundary=x==0 || z==0 || x==8 || z==8 || y==1 || y==6;
            h.setBlock(new BlockPos(x,y,z),boundary?Blocks.STONE:Blocks.AIR);
        }
        run(h,specimen,settings,new ArrayList<>(),Set.of());
    }

    private static void run(GameTestHelper h,Specimens.Case specimen,List<Setting> settings,
                            List<Result> rounds,Set<String> observed) {
        var setting=settings.get(rounds.size());
        var actor=specimen.create(h.getLevel());
        actor.setPersistenceRequired();
        var target=h.spawn(EntityType.ZOMBIE,6,2,4);
        var position=place(actor,target,setting.start);
        h.assertTrue(h.getLevel().addFreshEntity(actor),"actor did not spawn");
        target.setNoAi(true);
        target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);
        target.setHealth(target.getMaxHealth());
        if (EXPERIMENT) {
            actor.getRandom().setSeed(setting.pair);
            target.getRandom().setSeed(~setting.pair);
        }
        var initial=PARTS?Intervention.CONTROL:setting.mode;
        var trace=new ActionTrace(actor,target,new Intervention.Probe(actor,initial,observed,null));
        if (PARTS) {
            trace.watchHands();
            h.runAfterDelay(WARMUP,()->trace.intervene(setting.mode,setting.side));
        }
        actor.setTarget(target);
        actor.getNavigation().moveTo(target,1);
        h.runAfterDelay(WARMUP+WINDOW,()->{
            ActionTrace.Round snapshot;
            try (trace) {
                snapshot=trace.snapshot();
                rounds.add(new Result(setting,position,trace.evidence(),snapshot));
            } finally {
                trace.projectiles().forEach(Entity::discard);
                actor.discard();
                target.discard();
            }
            if (rounds.size()<settings.size()) {
                var sources=setting.mode==Intervention.CONTROL?snapshot.attackGoals():observed;
                run(h,specimen,settings,rounds,sources);
                return;
            }
            try {
                Files.createDirectories(OUTPUT);
                var output=EXPERIMENT?new Series(BATCH,rounds):rounds.stream().map(Result::trace).toList();
                Files.writeString(OUTPUT.resolve(specimen.label()+".json"),JSON.toJson(output));
                System.out.println("BODY_ACTION "+specimen.label()+" rounds="+rounds.size());
            } catch(IOException e) { throw new UncheckedIOException(e); }
            h.succeed();
        });
    }
}
