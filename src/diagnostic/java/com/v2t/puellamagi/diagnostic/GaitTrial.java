package com.v2t.puellamagi.diagnostic;

import com.google.gson.Gson;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/** 独立地面实验。统一控制前进指令，在同一平地调用实际 travel，未生成野外 AI。 */
@GameTestHolder
public final class GaitTrial {
    private record Profile(String type,int run,Map<String,double[]> drives) {}
    record Body(double height,double gravity,double[] velocity) {}
    record Trial(String condition,Set<String> removed,double[] inputs,double[] forward,
                         double coast,boolean grounded,boolean collided,Body body,List<LandingTrial.Flight> flights) {}
    record Result(String type,int run,List<Trial> trials,String error) {}
    private static final Gson JSON=new Gson();

    @GameTestGenerator
    public static Collection<TestFunction> gait() throws IOException {
        if (!Boolean.getBoolean("puellamagi.travel")) return List.of();
        var profiles=JSON.fromJson(Files.readString(Path.of("profiles.json")),Profile[].class);
        if (profiles.length==0) throw new IllegalArgumentException("empty profiles");
        return List.of(new TestFunction("gait","ground_drive","end_city/base_floor",profiles.length+40,0,true,h->{
            for (int x=0;x<=8;x++) for (int z=0;z<=8;z++) for (int y=1;y<=7;y++)
                h.setBlock(new BlockPos(x,y,z),y==1?Blocks.STONE:Blocks.AIR);
            var results=new ArrayList<Result>();
            for (int i=0;i<profiles.length;i++) {
                var profile=profiles[i];
                h.runAfterDelay(i+1,()->{
                    results.add(run(h,profile));
                    if (results.size()!=profiles.length) return;
                    try {
                        Files.writeString(Path.of("travel.json"),JSON.toJson(results));
                    } catch(IOException ex) { throw new UncheckedIOException(ex); }
                    System.out.println("BODY_TRAVEL "+results.size());
                    h.succeed();
                });
            }
        }));
    }

    private static Result run(GameTestHelper h,Profile p) {
        var trials=new ArrayList<Trial>();
        try {
            var drive=new GroundDrive(p.drives);
            var intact=drive.remaining(Set.of());
            var continuous=new double[intact.length];
            Arrays.fill(continuous,1);
            trials.add(travel(h,p,"continuous",Set.of(),continuous));
            trials.add(travel(h,p,"intact",Set.of(),intact));
            trials.add(travel(h,p,"sham",Set.of(),drive.remaining(Set.of("absent"))));
            var ids=List.copyOf(p.drives.keySet());
            for (int i=0;i<ids.size();i++) {
                var single=Set.of(ids.get(i));
                trials.add(travel(h,p,"single",single,drive.remaining(single)));
                for (int j=0;j<i;j++) {
                    var pair=Set.of(ids.get(i),ids.get(j));
                    trials.add(travel(h,p,"pair",pair,drive.remaining(pair)));
                }
            }
            trials.add(travel(h,p,"none",p.drives.keySet(),drive.remaining(p.drives.keySet())));
            return new Result(p.type,p.run,trials,null);
        } catch(RuntimeException ex) {
            return new Result(p.type,p.run,trials,ex.toString());
        }
    }

    private static Mob prepare(GameTestHelper h,Profile p) {
        var type=BuiltInRegistries.ENTITY_TYPE.getOptional(ResourceLocation.parse(p.type)).orElseThrow();
        if (!(type.create(h.getLevel()) instanceof Mob mob)) throw new IllegalArgumentException(p.type);
        mob.getRandom().setSeed(p.run);
        mob.moveTo(h.absoluteVec(new Vec3(4.5,2,2.5)));
        mob.setYRot(0);
        // 统一试验速度，保证跑道能容纳完整样本。已有外力独立于驱动。
        mob.setSpeed(.04f);
        mob.setOnGround(true);
        mob.setDeltaMovement(Vec3.ZERO);
        return mob;
    }

    private static Trial travel(GameTestHelper h,Profile p,String condition,Set<String> removed,double[] inputs) {
        var mob=prepare(h,p);
        mob.setDeltaMovement(0,-mob.getGravity(),.08);
        boolean grounded=true,collided=false;
        var forward=new double[inputs.length];
        // 记录真实的初态和每次 travel 前的速度，不能用位移反推受摩擦之前的速度。
        var body=new Body(mob.getBoundingBox().getYsize(),mob.getGravity(),new double[inputs.length]);
        for (int i=0;i<inputs.length;i++) {
            double z=mob.getZ();
            body.velocity[i]=mob.getDeltaMovement().z;
            grounded&=mob.onGround();
            mob.travel(new Vec3(0,0,inputs[i]));
            forward[i]=mob.getZ()-z;
            collided|=mob.horizontalCollision;
        }
        double z=mob.getZ();
        mob.travel(Vec3.ZERO);
        var flights=LandingTrial.measure(prepare(h,p),inputs);
        return new Trial(condition,removed,inputs,forward,mob.getZ()-z,grounded,collided || mob.horizontalCollision,body,flights);
    }
}
