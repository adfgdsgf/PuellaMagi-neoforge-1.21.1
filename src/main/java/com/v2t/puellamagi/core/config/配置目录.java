package com.v2t.puellamagi.core.config;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.v2t.puellamagi.常量;
import net.neoforged.fml.config.ModConfigs;
import net.neoforged.fml.config.ModConfig.Type;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.*;
import java.util.stream.Collectors;

/** 只枚举本模组已注册的规格。网络键只用于目录查找，绝不作为文件路径。 */
public final class 配置目录 {
    private final Map<String, 项> 索引 = new LinkedHashMap<>();

    public static 配置目录 读取(boolean 服务端) {
        var 目录 = new 配置目录();
        for (var 文件 : ModConfigs.getModConfigs(常量.MOD_ID)) {
            Type 类型 = 文件.getType();
            if (服务端 ? 类型 != Type.COMMON && 类型 != Type.SERVER : 类型 != Type.CLIENT) continue;
            if (文件.getSpec() instanceof ModConfigSpec spec && spec.isLoaded()) {
                目录.收集(文件.getFileName(), spec, spec.getValues());
            }
        }
        return 目录;
    }

    void 收集(String 文件, ModConfigSpec spec, UnmodifiableConfig 节点) {
        for (Object 值 : 节点.valueMap().values()) {
            if (值 instanceof UnmodifiableConfig 子节点) {
                收集(文件, spec, 子节点);
            } else if (值 instanceof ModConfigSpec.ConfigValue<?> 字段) {
                var 项目 = new 项(文件, spec, 字段);
                if (索引.putIfAbsent(项目.键(), 项目) != null) throw new IllegalStateException(项目.键());
            }
        }
    }

    public Collection<项> 全部() {
        return Collections.unmodifiableCollection(索引.values());
    }

    public Map<String, String> 快照() {
        var result = new LinkedHashMap<String, String>();
        索引.forEach((k, v) -> result.put(k, v.当前()));
        return result;
    }

    /** 先完整校验，再按文件保存。只检查实际修改的键，允许不同管理员同时编辑不同项。 */
    public boolean 提交(Map<String, String> 原值, Map<String, String> 修改) {
        var 计划 = new LinkedHashMap<项, Object>();
        var 旧值 = new LinkedHashMap<项, Object>();
        for (var entry : 修改.entrySet()) {
            项 field = 索引.get(entry.getKey());
            if (field == null || !field.当前().equals(原值.get(entry.getKey()))) return false;
            Object parsed = field.解析(entry.getValue());
            if (parsed == null) return false;
            旧值.put(field, field.字段.getRaw());
            计划.put(field, parsed);
        }
        var 文件 = new LinkedHashSet<ModConfigSpec>();
        try {
            计划.forEach(项::写入);
            for (var field : 计划.keySet()) {
                if (文件.add(field.spec)) field.spec.save();
            }
            return true;
        } catch (RuntimeException failure) {
            旧值.forEach(项::写入);
            for (var spec : 文件) {
                try { spec.save(); } catch (RuntimeException e) { failure.addSuppressed(e); }
            }
            throw failure;
        }
    }

    public record 项(String 文件, ModConfigSpec spec, ModConfigSpec.ConfigValue<?> 字段) {
        public String 键() { return 文件 + "/" + String.join(".", 字段.getPath()); }
        public String 当前() { return 文本(字段.getRaw()); }
        public String 默认() { return 文本(字段.getDefault()); }

        private static String 文本(Object value) {
            if (value instanceof Enum<?> e) return e.name();
            if (value instanceof List<?> list) return list.stream().map(项::文本).collect(Collectors.joining(","));
            return value.toString();
        }

        public List<String> 候选() {
            Object def = 字段.getDefault();
            if (def instanceof Boolean) return List.of("false", "true");
            if (def instanceof Enum<?> e) return Arrays.stream(e.getDeclaringClass().getEnumConstants())
                    .filter(字段.getSpec()::test).map(Enum::name).toList();
            return List.of();
        }

        public Object 解析(String text) {
            try {
                Object value = 转换(字段.getDefault(), text.trim());
                return value != null && 字段.getSpec().test(value) ? value : null;
            } catch (IllegalArgumentException e) {
                return null;
            }
        }

        private static Object 转换(Object def, String raw) {
            return switch (def) {
                case Boolean b -> switch (raw) {
                    case "true" -> true;
                    case "false" -> false;
                    default -> null;
                };
                case Integer i -> Integer.valueOf(raw);
                case Long l -> Long.valueOf(raw);
                case Double d -> Double.isFinite(Double.parseDouble(raw)) ? Double.valueOf(raw) : null;
                case Float f -> Float.isFinite(Float.parseFloat(raw)) ? Float.valueOf(raw) : null;
                case Enum<?> e -> Arrays.stream(e.getDeclaringClass().getEnumConstants())
                        .filter(v -> v.name().equals(raw)).findFirst().orElse(null);
                case String s -> raw;
                case List<?> l -> raw.isEmpty() ? List.of() : Arrays.stream(raw.split(",", -1))
                        .map(v -> 转换(l.isEmpty() ? "" : l.getFirst(), v.trim())).toList();
                default -> null;
            };
        }

        // 只有通过默认类型转换和 ValueSpec 校验的值才能到达这里。
        @SuppressWarnings("unchecked")
        private void 写入(Object value) {
            ((ModConfigSpec.ConfigValue<Object>) 字段).set(value);
        }
    }
}
