package com.v2t.puellamagi.system.soulgem.item;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.nbt.CompoundTag;
import org.junit.Test;
import javax.imageio.ImageIO;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import static org.junit.Assert.*;

public class SoulGemAppearanceTest {
    @Test public void legacyAndInvalidKeysAllowMigration() {
        CompoundTag tag = new CompoundTag();
        tag.putString("OwnerName", "test");
        assertNull(灵魂宝石数据.解析造型(tag));
        tag.putString("SoulGemAbility", "invalid key");
        assertNull(灵魂宝石数据.解析造型(tag));
        tag.putString("SoulGemAbility", "other:ability/example");
        assertEquals("other:ability/example", 灵魂宝石数据.解析造型(tag).toString());
    }

    private JsonObject model(String path) throws Exception {
        try (var stream = getClass().getResourceAsStream("/assets/puellamagi/models/" + path + ".json")) {
            assertNotNull(path, stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test public void generatedOverridesResolveToTransparentSprites() throws Exception {
        var base = model("item/soul_gem");
        assertEquals(model("item/soul_gem/puellamagi/time_control").getAsJsonObject("textures").get("layer0"),
                base.getAsJsonObject("textures").get("layer0"));
        boolean timeFound = false;
        for (var entry : base.getAsJsonArray("overrides")) {
            var override = entry.getAsJsonObject();
            var condition = override.getAsJsonObject("predicate");
            String key = condition.keySet().iterator().next();
            timeFound |= key.equals("puellamagi:time_control");
            assertEquals(1, condition.get(key).getAsInt());
            String path = "item/soul_gem/" + key.replace(':', '/');
            assertEquals("puellamagi:" + path, override.get("model").getAsString());
            assertEquals("puellamagi:" + path, model(path).getAsJsonObject("textures").get("layer0").getAsString());
            try (var stream = getClass().getResourceAsStream("/assets/puellamagi/textures/" + path + ".png")) {
                assertNotNull(path, stream);
                var image = ImageIO.read(stream);
                assertEquals(image.getWidth(), image.getHeight());
                assertEquals(1, Integer.bitCount(image.getWidth()));
                var pixels = image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
                assertTrue(java.util.Arrays.stream(pixels).anyMatch(p -> (p >>> 24) == 0));
                assertTrue(java.util.Arrays.stream(pixels).anyMatch(p -> (p >>> 24) > 128));
            }
        }
        assertTrue(timeFound);
    }
}
