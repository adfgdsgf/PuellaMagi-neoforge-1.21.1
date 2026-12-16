package com.v2t.puellamagi.client.transformation;

import com.google.gson.*;
import com.v2t.puellamagi.system.transformation.变身演出;
import net.minecraft.client.Minecraft;
import org.joml.Vector3f;
import java.io.IOException;
import java.util.*;

/** 导出文件的时间以秒计，所有模型与特效共享同一采样时刻。 */
final class 时轮 {
    record 曲线(float[][] keys) {
        float at(float t, int axis) {
            int a = 0, b = keys.length - 1;
            while (b - a > 1) {
                int m = (a + b) >>> 1;
                if (keys[m][0] > t) b = m; else a = m;
            }
            if (a == b) return keys[a][axis];
            float f = Math.clamp((t - keys[a][0]) / (keys[b][0] - keys[a][0]), 0f, 1f);
            return keys[a][axis] + (keys[b][axis] - keys[a][axis]) * f;
        }
        Vector3f vec(float t) { return new Vector3f(at(t,1), at(t,2), at(t,3)); }
    }

    record 动作(Map<String, Map<String, 曲线>> tracks, float duration) {
        Vector3f sample(String bone, String channel, float t) {
            var track = tracks.getOrDefault(bone, Map.of()).get(channel);
            return track == null ? null : track.vec(t);
        }
    }

    final 动作 before = readMotion("before"), after = readMotion("after");
    final Map<String, 曲线> effects = new HashMap<>();
    final 曲线 sweep;
    final 演出镜头 shots,wide;
    final String joint;
    final Vector3f accent;
    final float landing, radius, life;

    时轮() throws IOException {
        var scene = json("hourglass.json");
        shots = new 演出镜头(scene.get("shots"));
        wide = new 演出镜头(scene.get("wide"));
        var cut = scene.getAsJsonObject("transition");
        sweep = new 曲线(new float[][]{{num(cut,"begin"),num(cut,"from")},{num(cut,"end"),num(cut,"to")}});
        var fx = scene.getAsJsonObject("effects");
        var anchor=fx.getAsJsonObject("accent");
        joint=anchor.get("joint").getAsString();
        accent=new Vector3f(new Gson().fromJson(anchor.get("point"),float[].class));
        var wave = fx.getAsJsonObject("landing");
        landing = num(wave,"time");
        radius = num(wave,"radius");
        life = num(wave,"life");
        fx.entrySet().forEach(e -> {
            if (e.getValue().isJsonObject()) e.getValue().getAsJsonObject().entrySet().forEach(field -> {
                if (field.getValue().isJsonArray() && field.getValue().getAsJsonArray().get(0).isJsonArray())
                    effects.put(e.getKey()+"."+field.getKey(), new 曲线(new Gson().fromJson(field.getValue(),float[][].class)));
            });
        });
    }

    private static float num(JsonObject obj, String key) { return obj.get(key).getAsFloat(); }

    private static JsonObject json(String file) throws IOException {
        try (var reader = Minecraft.getInstance().getResourceManager().openAsReader(变身演出.id("transformation/"+file))) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    private static 动作 readMotion(String phase) throws IOException {
        String name = "hourglass_" + phase;
        var animation = json(name+".animation.json").getAsJsonObject("animations").getAsJsonObject(name);
        var tracks = new HashMap<String, Map<String, 曲线>>();
        animation.getAsJsonObject("bones").entrySet().forEach(bone -> {
            var channels = new HashMap<String, 曲线>();
            bone.getValue().getAsJsonObject().entrySet().forEach(channel -> {
                var frames = channel.getValue().getAsJsonObject();
                var keys = new float[frames.size()][4];
                int i = 0;
                for (var frame : frames.entrySet()) {
                    var v = frame.getValue().getAsJsonArray();
                    float sign = channel.getKey().equals("rotation") ? -1 : 1;
                    keys[i++] = new float[]{Float.parseFloat(frame.getKey()), sign*v.get(0).getAsFloat(),
                            sign*v.get(1).getAsFloat(), v.get(2).getAsFloat()};
                }
                Arrays.sort(keys, Comparator.comparingDouble(k -> k[0]));
                channels.put(channel.getKey(), new 曲线(keys));
            });
            tracks.put(bone.getKey(), channels);
        });
        return new 动作(tracks, num(animation,"animation_length"));
    }
}
