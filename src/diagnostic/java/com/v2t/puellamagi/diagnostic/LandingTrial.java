package com.v2t.puellamagi.diagnostic;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import java.util.*;

/** 分离跳跃能力与落地支撑。沿用原实体起跳速度，只在起跳步给一次前向输入。 */
final class LandingTrial {
    private static final int OBSERVATION_STEPS=100;

    record Flight(String outcome,int steps,double drive,double peak,double dz,double vx,double vz) {}

    static List<Flight> measure(Mob actor,double[] drives) {
        // 最大值是可用蹬地的乐观上界。三次连续试跳只用于测量，不决策 AI。
        double drive=Arrays.stream(drives).max().orElse(0);
        if (drive<=0) return List.of();
        var sequence=new ArrayList<Flight>();
        for (int i=0;i<3;i++) {
            var flight=jump(actor,drive);
            sequence.add(flight);
            if (!flight.outcome.equals("landed")) break;
        }
        return sequence;
    }

    private static Flight jump(Mob actor,double drive) {
        var start=actor.position();
        actor.jumpFromGround();
        double peak=0;
        for (int step=1;step<=OBSERVATION_STEPS;step++) {
            actor.travel(step==1 ? new Vec3(0,0,drive) : Vec3.ZERO);
            peak=Math.max(peak,actor.getY()-start.y);
            if (actor.horizontalCollision || actor.verticalCollision && !actor.verticalCollisionBelow)
                return sample(actor,start,"collision",step,drive,peak);
            if (actor.onGround())
                return sample(actor,start,peak>0?"landed":"no_ascent",step,drive,peak);
        }
        return sample(actor,start,"unresolved",OBSERVATION_STEPS,drive,peak);
    }

    private static Flight sample(Mob actor,Vec3 start,String status,int steps,double drive,double peak) {
        var v=actor.getDeltaMovement();
        return new Flight(status,steps,drive,peak,actor.getZ()-start.z,v.x,v.z);
    }
}
