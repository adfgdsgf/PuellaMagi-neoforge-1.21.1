package com.v2t.puellamagi.system.transformation;

import com.v2t.puellamagi.api.settings.玩家设置项;
import com.v2t.puellamagi.system.settings.玩家设置管理器;
import com.v2t.puellamagi.常量;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

/** 客户端只选择外观和预设，时长由服务端决定。 */
public record 变身演出(ResourceLocation model, 动画 motion) {
    private static final java.util.regex.Pattern EXTERNAL = java.util.regex.Pattern.compile("(ysm|skin|geo)/[a-z0-9_-]{1,64}");
    public static final ResourceLocation 原貌 = id("original");
    /** 服务端校验与客户端资源目录共用同一份内置外观定义。 */
    public enum 外观 {
        portrait("hourglass", true), cuique("weave", false);

        public final ResourceLocation model;
        public final String scene;
        public final boolean separateArms;

        外观(String scene, boolean separateArms) {
            this.model = ResourceLocation.fromNamespaceAndPath(常量.MOD_ID, name());
            this.scene = scene;
            this.separateArms = separateArms;
        }

        public String resource(String file) {
            return "transformation/"+name()+"/"+file;
        }

        public static String gait(String key) {
            return java.util.Arrays.stream(values()).filter(item->item.name().equals(key))
                    .findFirst().map(item->item.resource(key+".animation.json"))
                    .orElse("transformation/"+key+".animation.json");
        }

        public static java.util.Optional<外观> 查找(ResourceLocation model) {
            return java.util.Arrays.stream(values()).filter(entry -> entry.model.equals(model)).findFirst();
        }
    }
    public static final ResourceLocation 内置 = 外观.portrait.model;
    public static final 变身演出 默认 = new 变身演出(内置, 动画.normal);
    public static final 变身演出 无 = new 变身演出(原貌, 动画.normal);

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(常量.MOD_ID, path);
    }

    public enum 动画 {
        normal(210), fast(70);
        public final int ticks;
        动画(int ticks) { this.ticks = ticks; }
    }

    public boolean 可用() {
        String path = model.getPath();
        return model.getNamespace().equals(常量.MOD_ID) && (外观.查找(model).isPresent()
                || EXTERNAL.matcher(path).matches());
    }

    public static boolean 跳过(Player player) {
        return 玩家设置管理器.获取布尔(player, 玩家设置项.跳过变身动画.获取key());
    }

    public record 时间轴(动画 motion, long start) {
        public boolean 播放中(long now) {
            return now >= start && now - start < motion.ticks;
        }
        public float 进度(long now, float partial) {
            return Math.clamp((now - start + partial) / motion.ticks, 0f, 1f);
        }
    }
}
