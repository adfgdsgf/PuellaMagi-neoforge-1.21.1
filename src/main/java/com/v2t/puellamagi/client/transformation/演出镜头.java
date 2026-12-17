package com.v2t.puellamagi.client.transformation;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.v2t.puellamagi.client.transformation.model.角色骨架;
import com.v2t.puellamagi.client.transformation.model.骨骼动作.曲线;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.Map;
import java.util.function.Supplier;

/** 一镜一条连续曲线。镜头之间直接切换，环绕角度保留整圈，避免跨越 180 度时倒转。 */
public final class 演出镜头 {
    private final 曲线[] shots;
    private final 演出场景.挂点[] focus;

    public 演出镜头(JsonElement data) {
        var list=data.getAsJsonArray();
        if (list.isEmpty()) throw new IllegalArgumentException("Empty camera edit");
        shots=new 曲线[list.size()];
        focus=new 演出场景.挂点[list.size()];
        var gson=new Gson();
        for(int i=0;i<shots.length;i++) {
            var entry=list.get(i);
            float enter=0,leave=0;
            if(entry.isJsonObject()) {
                var obj=entry.getAsJsonObject();
                focus[i]=演出场景.挂点.read(obj.getAsJsonObject("focus"));
                if(obj.has("velocity")) {
                    var speeds=obj.getAsJsonArray("velocity");
                    enter=speeds.get(0).getAsFloat();
                    leave=speeds.get(1).getAsFloat();
                }
                entry=obj.get("keys");
            }
            float[][] shot=gson.fromJson(entry,float[][].class);
            if (!Float.isFinite(enter) || !Float.isFinite(leave))
                throw new IllegalArgumentException("Invalid shot speed");
            if (shot.length<2) throw new IllegalArgumentException("Empty shot");
            float last=-1;
            for (var key:shot) {
                if (key.length!=8 || key[0]<=last || key[7]<=0) throw new IllegalArgumentException("Invalid camera key");
                for (float value : key) if (!Float.isFinite(value))
                    throw new IllegalArgumentException("Nonfinite camera key");
                last=key[0];
            }
            if (i > 0 && shot[0][0] <= shots[i-1].keys()[0][0])
                throw new IllegalArgumentException("Out of order shot");
            shots[i]=new 曲线(shot,true,enter,leave);
        }
    }

    public 镜位 sample(float time) { return sample(time,null); }

    /** 运镜曲线记录相对目标的偏移。只在跟拍镜头中求目标姿势。 */
    镜位 sample(float time,Supplier<Map<String,Matrix4f>> pose) {
        int shot=0;
        while (shot+1<shots.length && time>=shots[shot+1].keys()[0][0]) shot++;
        var keys = shots[shot];
        float x = keys.at(time, 4), y = keys.at(time, 5), z = keys.at(time, 6);
        if (focus[shot] != null && pose != null) {
            var point = focus[shot].locate(pose.get());
            if (point != null) {
                x += point.x;
                y += point.y;
                z -= point.z;
            }
        }
        return new 镜位(keys.at(time, 1), keys.at(time, 2), keys.at(time, 3), x, y, z, keys.at(time, 7));
    }

    /** 统一舞台坐标的朝向和取景高度。世界镜头和画布只负责各自的投影。 */
    public record 镜位(float yaw, float pitch, float roll, float x, float y, float z, float height) {
        public 镜位 {
            if (!(height > 0) || !Float.isFinite(height) || !Float.isFinite(yaw) || !Float.isFinite(pitch)
                    || !Float.isFinite(roll) || !Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(z))
                throw new IllegalArgumentException("Invalid camera frame");
        }

        变身渲染.取景 frame(Player player, float partial) {
            float body = Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot);
            var offset = new Vec3(x, y, -z).scale(角色骨架.UNIT).yRot(-body * Mth.DEG_TO_RAD);
            return new 变身渲染.取景(player.getPosition(partial).add(offset),
                    body + 180 - yaw, pitch, roll, height * 角色骨架.UNIT);
        }
    }
}
