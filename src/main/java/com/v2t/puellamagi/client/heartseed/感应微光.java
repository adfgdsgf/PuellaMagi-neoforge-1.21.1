package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.core.network.packets.s2c.魔力回馈包;
import com.v2t.puellamagi.foundation.magic.波动采样.感应;
import com.v2t.puellamagi.常量;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.LevelEvent;

import java.util.List;

/** 按来向投到近处，只向本人呈现。持续感知与受撞时的短闪互不覆盖。 */
@EventBusSubscriber(modid = 常量.MOD_ID, value = Dist.CLIENT)
public final class 感应微光 {
    private 感应微光() {}
    private static final int 触感时长 = 7;
    private static final int 余晖 = 2;
    private static List<感应> 波 = List.of(), 触 = List.of();
    private static long 接收刻, 触发刻;

    public static void 回响(Vec3 来向,double 强度,long 刻) {
        触=List.of(new 感应(0,来向.normalize().scale(强度)));
        触发刻=刻;
    }

    public static void 接收(魔力回馈包 包) {
        var 世界 = Minecraft.getInstance().level;
        if (世界 == null) return;
        if (包.接触()) {
            触 = 包.波纹();
            触发刻 = 世界.getGameTime();
        } else {
            波 = 包.波纹();
            接收刻 = 世界.getGameTime();
        }
    }

    @SubscribeEvent public static void 卸载(LevelEvent.Unload 事件) {
        if (事件.getLevel().isClientSide()) 波 = 触 = List.of();
    }

    static boolean 可见(long 刻) {
        if (刻 - 接收刻 >= 魔力回馈包.感知间隔 + 余晖) 波 = List.of();
        if (刻 - 触发刻 >= 触感时长) 触 = List.of();
        return !波.isEmpty() || !触.isEmpty();
    }

    static void 绘制(魔力光绘 绘, Vec3 眼, double 刻) {
        double 渐隐 = Math.clamp(1 - (刻 - 接收刻 - 魔力回馈包.感知间隔) / 余晖, 0, 1);
        for (var 点 : 波) {
            var 位 = 眼.add(点.来向().normalize().scale(.25));
            double 强 = Math.min(1, Math.sqrt(点.来向().length())) * 渐隐;
            int 色 = Mth.hsvToRgb(.48f + (点.波纹() & 255) / 1024f, .58f, 1);
            绘.晕(位, .011, 强, 色, .3, 16);
            绘.晕(位, .0035, 强, 色, .8, 12);
            绘.闪光(位, .005, 强);
        }
        for (var 点 : 触) {
            double t = Math.clamp((刻 - 触发刻) / 触感时长, 0, 1);
            double 强 = Math.min(1, 点.来向().length()) * (1 - t);
            var 位 = 绘.触感位置(点.来向());
            绘.晕(位, .018 + .03 * t, 强, 魔力光绘.紫, .15, 16);
            绘.闪光(位, .024 * (1 - t), 强);
        }
    }
}
