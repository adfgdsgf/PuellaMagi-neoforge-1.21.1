package com.v2t.puellamagi.system.resource;

import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.foundation.measurement.逐刻统计;
import com.v2t.puellamagi.常量;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Consumer;

/** 按请求建立有限时间的服务端观测。一次只观察一种资源，额外物理量沿用同一时钟。 */
@EventBusSubscriber(modid = 常量.MOD_ID)
public abstract class 资源观测 {
    private final ResourceLocation resource;
    private boolean started;
    private final 逐刻统计 spent = new 逐刻统计();
    private final 逐刻统计 recovered = new 逐刻统计();

    protected 资源观测(ResourceLocation resource) { this.resource = resource; }
    public 逐刻统计.读数 支付() { return spent.读取(); }
    public 逐刻统计.读数 回流() { return recovered.读取(); }
    protected abstract void 采样(ServerPlayer player);
    protected void 出力变化(int used) {}

    static void 已分配(ServerPlayer player, int used) {
        var sample = 当前(player);
        if (sample != null) sample.出力变化(used);
    }

    /** 主世界附件只作为当前服务器的会话容器，跨维度不换窗口，换实体不继承。 */
    public static final class 会话表 {
        private final Map<ServerPlayer, 窗口> active = new IdentityHashMap<>();
    }
    private record 窗口(资源观测 数据, int 时长, Runnable 完成) {}

    public static <T extends 资源观测> boolean 开始(ServerPlayer player, T sample, int ticks, Consumer<T> done) {
        资源观测 observation = sample;
        if (ticks <= 0 || observation.started) return false;
        var table = player.server.overworld().getData(模组附件.观测窗口);
        if (table.active.containsKey(player)) return false;
        observation.started = true;
        table.active.put(player, new 窗口(sample, ticks, () -> done.accept(sample)));
        return true;
    }

    protected static 资源观测 当前(ServerPlayer player) {
        var world = player.server.overworld();
        if (!world.hasData(模组附件.观测窗口)) return null;
        var window = world.getData(模组附件.观测窗口).active.get(player);
        return window == null ? null : window.数据;
    }

    static void 已支付(ServerPlayer player, ResourceLocation id, double value) {
        var sample = 当前(player);
        if (sample != null && sample.resource.equals(id)) sample.spent.计入(value);
    }

    static void 已回流(ServerPlayer player, ResourceLocation id, double value) {
        var sample = 当前(player);
        if (sample != null && sample.resource.equals(id)) sample.recovered.计入(value);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void 刻末(ServerTickEvent.Post event) {
        var world = event.getServer().overworld();
        if (!world.hasData(模组附件.观测窗口)) return;
        var active = world.getData(模组附件.观测窗口).active;
        var finished = new java.util.ArrayList<Runnable>();
        active.entrySet().removeIf(entry -> {
            var player = entry.getKey();
            if (player.isRemoved() || event.getServer().getPlayerList().getPlayer(player.getUUID()) != player) return true;
            var window = entry.getValue();
            var sample = window.数据;
            sample.spent.结算();
            sample.recovered.结算();
            sample.采样(player);
            if (sample.spent.刻数() < window.时长) return false;
            finished.add(window.完成);
            return true;
        });
        if (active.isEmpty()) world.removeData(模组附件.观测窗口);
        finished.forEach(Runnable::run);
    }
}
