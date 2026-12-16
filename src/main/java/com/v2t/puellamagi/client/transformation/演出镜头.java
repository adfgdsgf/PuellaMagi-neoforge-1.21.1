package com.v2t.puellamagi.client.transformation;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** 一镜一条连续曲线。镜头之间直接切换，环绕角度保留整圈，避免跨越 180 度时倒转。 */
final class 演出镜头 {
    private final float[][][] shots;

    演出镜头(JsonElement data) {
        shots=new Gson().fromJson(data,float[][][].class);
        for (var shot:shots) {
            if (shot.length<2) throw new IllegalArgumentException("Empty shot");
            float last=-1;
            for (var key:shot) {
                if (key.length!=8 || key[0]<=last || key[7]<=0) throw new IllegalArgumentException("Invalid camera key");
                last=key[0];
            }
        }
    }

    private static float slope(float[][] keys,int i,int axis) {
        if (i==0 || i==keys.length-1) return 0;
        float a=(keys[i][axis]-keys[i-1][axis])/(keys[i][0]-keys[i-1][0]);
        float b=(keys[i+1][axis]-keys[i][axis])/(keys[i+1][0]-keys[i][0]);
        return a*b<=0 ? 0 : 2*a*b/(a+b);
    }

    float[] sample(float time) {
        int shot=0;
        while (shot+1<shots.length && time>=shots[shot+1][0][0]) shot++;
        var keys=shots[shot];
        int i=0;
        while (i+2<keys.length && time>=keys[i+1][0]) i++;
        float duration=keys[i+1][0]-keys[i][0];
        float u=Math.clamp((time-keys[i][0])/duration,0f,1f);
        float[] value=new float[8];
        for (int axis=1;axis<8;axis++) {
            value[axis]=Mth.lerp(u*u*(3-2*u),keys[i][axis],keys[i+1][axis])
                    +duration*u*(1-u)*((1-u)*slope(keys,i,axis)-u*slope(keys,i+1,axis));
        }
        return value;
    }

    变身渲染.取景 frame(Player player,float partial,float time) {
        var v=sample(time);
        float body=Mth.rotLerp(partial,player.yBodyRotO,player.yBodyRot);
        var offset=new Vec3(v[4],v[5],-v[6]).scale(角色骨架.UNIT).yRot(-body*Mth.DEG_TO_RAD);
        return new 变身渲染.取景(player.getPosition(partial).add(offset),body+180-v[1],v[2],v[3],v[7]*角色骨架.UNIT);
    }
}
