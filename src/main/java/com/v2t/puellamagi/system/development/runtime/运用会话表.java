package com.v2t.puellamagi.system.development.runtime;

import com.v2t.puellamagi.foundation.operation.运用会话;
import com.v2t.puellamagi.system.development.可开发技能;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;

/** 挂在玩家上，不复制、不随预设持久化。查询开启状态不创建会话。 */
public final class 运用会话表 {
    private final Map<ResourceLocation, 运用会话<ServerPlayer, ?>> 会话 = new HashMap<>();

    public 运用会话<ServerPlayer, ?> 获取(可开发技能 skill) {
        return 会话.computeIfAbsent(skill.获取ID(), id -> skill.创建会话());
    }

    void 接手(ResourceLocation id, 运用会话<ServerPlayer,?> 当前) {
        会话.put(id,当前);
    }

    public boolean 使用中(ResourceLocation id) {
        var session = 会话.get(id);
        return session != null && session.操纵中();
    }

    public void 维持后台(ServerPlayer p, boolean 可操纵) {
        for (var session : 会话.values()) {
            if (session.使用中() && (!可操纵 || !session.操纵中())) session.tick(p);
        }
    }

    public void 结束(ServerPlayer p, ResourceLocation id) {
        var session = 会话.remove(id);
        if (session != null) session.结束(p);
    }

    public void 清空(ServerPlayer p) {
        会话.values().forEach(s -> s.结束(p));
        会话.clear();
    }
}
