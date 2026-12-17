package com.v2t.puellamagi.client.transformation;

import com.google.gson.*;
import com.v2t.puellamagi.system.transformation.变身演出;
import net.minecraft.client.Minecraft;
import org.joml.Vector3f;
import java.io.IOException;
import java.util.*;
import static com.v2t.puellamagi.client.transformation.骨骼动作.*;

/** 导出文件的时间以秒计，所有模型与特效共享同一采样时刻。 */
final class 时轮 {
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
        return 骨骼动作.parse(animation);
    }
}
