package com.v2t.puellamagi.client.gui;

import com.v2t.puellamagi.api.settings.玩家设置项;
import com.v2t.puellamagi.core.config.配置目录;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

final class 配置草稿 {
    record 数域(double min, double max, double step) {}
    final String 键, 名称, 分组, 文件, 说明, 默认, 原值;
    final List<String> 候选;
    final 数域 范围;
    final boolean 是开关;
    private final Predicate<String> 校验;
    private String 内容;
    private boolean 有效;

    配置草稿(玩家设置项 item, String value) {
        this(item.获取key(), Component.translatableWithFallback(item.获取翻译键(), item.获取key()).getString(),
                Component.translatable("gui.puellamagi.settings.title").getString(), "", "", item.获取默认选项(),
                value, item.获取候选值(), item.是否布尔(), null, item::是否合法选项);
    }

    static 配置草稿 从规格(配置目录.项 item, String value) {
        var field = item.字段();
        var spec = field.getSpec();
        String group = item.文件().substring(item.文件().lastIndexOf('/') + 1).replaceFirst("\\.toml$", "");
        String comment = spec.getComment() == null ? "" : spec.getComment();
        String fallback = comment.isBlank() ? field.getPath().getLast() : comment.lines().findFirst().orElseThrow().split("[。；]", 2)[0];
        String key = spec.getTranslationKey();
        if (key == null) key = "config.puellamagi." + String.join(".", field.getPath());
        String label = Component.translatableWithFallback(key, fallback).getString();
        数域 range = null;
        if (spec.getRange() != null && field.getDefault() instanceof Number n) {
            double min = ((Number) spec.getRange().getMin()).doubleValue();
            double max = ((Number) spec.getRange().getMax()).doubleValue();
            double step = n instanceof Integer || n instanceof Long ? 1 : Math.pow(10, Math.floor(Math.log10(Math.min(0.01, (max - min) / 100))));
            if (max > min) range = new 数域(min, max, step);
        }
        return new 配置草稿(item.键(), label, group, item.文件(), comment, item.默认(), value,
                item.候选(), field.getDefault() instanceof Boolean, range, s -> item.解析(s) != null);
    }

    private 配置草稿(String key, String name, String group, String file, String help, String def, String initial,
                 List<String> choices, boolean toggle, 数域 range, Predicate<String> valid) {
        键 = key;
        名称 = name;
        分组 = group;
        文件 = file;
        说明 = help;
        默认 = def;
        原值 = initial;
        候选 = choices;
        是开关 = toggle;
        范围 = range;
        校验 = valid;
        修改(initial);
    }

    /** 常用页保留可直接选择的行为；需要填写参数的项目留在高级页。 */
    boolean 常用() { return 是开关 || !候选.isEmpty(); }

    boolean 匹配(String query) {
        return (分组 + " " + 名称 + " " + 键 + " " + 说明).toLowerCase(Locale.ROOT).contains(query);
    }

    void 修改(String value) {
        内容 = value;
        有效 = 校验.test(value);
    }

    // 个人设置和规格都按关、开排列，各自保留原有序列化值。
    boolean 开启() { return 是开关 && 候选.getLast().equals(内容); }
    void 切换开关() {
        if (是开关) 修改(开启() ? 候选.getFirst() : 候选.getLast());
    }

    String 值() { return 内容; }
    boolean 合法() { return 有效; }
    boolean 已修改() { return !原值.equals(内容); }
    boolean 可用(String value) { return 校验.test(value); }

    Component 文本(String key) {
        if (key.equals("true")) return Component.translatable("options.on");
        if (key.equals("false")) return Component.translatable("options.off");
        return Component.translatableWithFallback(玩家设置项.获取选项翻译键(key), key);
    }
}
