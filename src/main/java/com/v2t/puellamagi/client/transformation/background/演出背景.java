package com.v2t.puellamagi.client.transformation.background;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.v2t.puellamagi.client.transformation.model.骨骼动作.曲线;
import net.minecraft.client.gui.GuiGraphics;

import java.util.Map;

/** 背景只采样当前分镜和已有轨道。普通、快速、试播共用同一演出时间。 */
public interface 演出背景 {
    void draw(GuiGraphics graphics, int width, int height, float time, float yaw, float pitch);

    static 演出背景 read(JsonElement definition, Map<String, 曲线> tracks) {
        // 旧资源包只提供三色数组。
        if (definition == null) return new 星幕(0x0c0924, 0x483575, 0xb48be9);
        if (definition.isJsonArray()) return 星幕.read(definition.getAsJsonArray());
        var data = definition.getAsJsonObject();
        var stars = 星幕.read(data.getAsJsonArray("palette"));
        return switch (data.get("type").getAsString()) {
            case "stars" -> stars;
            case "clockwork" -> new 钟楼(stars, color(data.get("brass")),
                    channel(data, "rotation", tracks), channel(data, "light", tracks));
            default -> throw new IllegalArgumentException("Unknown backdrop " + data.get("type"));
        };
    }

    private static 曲线 channel(JsonObject data, String name, Map<String, 曲线> tracks) {
        String key = data.get(name).getAsString();
        var channel = tracks.get(key);
        if (channel == null || channel.keys()[0].length != 2)
            throw new IllegalArgumentException("Expected scalar backdrop channel " + key);
        return channel;
    }

    static int color(JsonElement value) {
        String hex = value.getAsString();
        if (!hex.matches("[0-9a-fA-F]{6}")) throw new IllegalArgumentException("Invalid RGB " + hex);
        return Integer.parseInt(hex, 16);
    }
}
