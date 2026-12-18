package com.v2t.puellamagi.core.config;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class 肢体物理配置 {
    private 肢体物理配置() {}
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.IntValue 寿命秒, 数量上限;
    static {
        var builder = new ModConfigSpec.Builder();
        builder.push("fragments");
        寿命秒 = builder.translation("config.puellamagi.fragments.lifetimeSeconds")
                .comment("尸体和断肢保留多少秒。调整后也影响现有掉落件。")
                .defineInRange("lifetimeSeconds",30,1,3600);
        数量上限 = builder.translation("config.puellamagi.fragments.limit")
                .comment("每个维度内尸体与断肢合计上限。超出时移除最旧的，0 表示关闭。")
                .defineInRange("limit",64,0,1024);
        builder.pop();
        SPEC=builder.build();
    }
}
