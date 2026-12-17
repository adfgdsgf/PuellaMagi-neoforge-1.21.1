package com.v2t.puellamagi.foundation.operation;

import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/** 仅记录能力内的操作标识。目标、世界与资源在每次使用时重新求值。 */
public record 技巧(List<String> 步骤) {
    private static final int 最多步骤 = 16;
    private static final Pattern 标识 = Pattern.compile("[a-z0-9_]{1,32}");

    public 技巧 {
        步骤 = List.copyOf(步骤);
        if (步骤.isEmpty() || 步骤.size() > 最多步骤 || !步骤.stream().allMatch(标识.asMatchPredicate()))
            throw new IllegalArgumentException("Invalid technique");
    }

    public static 技巧 组合(String... steps) { return new 技巧(List.of(steps)); }

    public String 编码() { return String.join(" ", 步骤); }

    public static Optional<技巧> 解析(String text) {
        try {
            return Optional.of(组合(text.strip().split(" +", 最多步骤 + 1)));
        } catch (IllegalArgumentException invalid) {
            return Optional.empty();
        }
    }
}
