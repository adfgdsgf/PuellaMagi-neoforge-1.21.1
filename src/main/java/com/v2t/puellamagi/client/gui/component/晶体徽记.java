package com.v2t.puellamagi.client.gui.component;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.v2t.puellamagi.PuellaMagi;
import com.v2t.puellamagi.foundation.client.ui.界面外观.图块;
import com.v2t.puellamagi.常量;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import net.minecraft.server.packs.resources.Resource;

import java.io.IOException;

/** 增色随贴图重载。中心用原图的归一化坐标，未标注的资源保持原色。 */
record 晶体徽记(图块 图像, 增色 色彩) {
    record 增色(float 中心X, float 中心Y, float 内层, float 外层) {
        private static final 增色 原色 = new 增色(0, 0, 0, 0);
        private static final Codec<Float> 比例 = Codec.floatRange(0, 1);
        private static final MetadataSectionType<增色> 配置 = MetadataSectionType.fromCodec(
                常量.MOD_ID + ":crystal", RecordCodecBuilder.create(i -> i.group(
                        比例.fieldOf("x").forGetter(增色::中心X),
                        比例.fieldOf("y").forGetter(增色::中心Y),
                        比例.fieldOf("inner").forGetter(增色::内层),
                        比例.fieldOf("outer").forGetter(增色::外层)
                ).apply(i, 增色::new)));

        boolean 启用() { return 内层 > 0 || 外层 > 0; }
    }

    static 晶体徽记 加载(ResourceLocation id, Resource resource) {
        var image = new 图块(id, 1, 1, 0, 0, 1, 1, 0);
        try {
            return new 晶体徽记(image, resource.metadata().getSection(增色.配置).orElse(增色.原色));
        } catch (IOException | RuntimeException error) {
            PuellaMagi.LOGGER.warn("读取 {} 的晶体增色失败，保留原色", id, error);
            return new 晶体徽记(image, 增色.原色);
        }
    }
}
