package com.v2t.puellamagi.client.transformation;

import com.google.gson.JsonObject;
import org.joml.Vector3f;
import java.util.*;

/** Bedrock 数值关键帧。模型日常动作和变身共用同一套时间采样和轴向转换。 */
final class 骨骼动作 {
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

    static 动作 parse(JsonObject animation) {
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
        return new 动作(tracks, animation.get("animation_length").getAsFloat());
    }
}
