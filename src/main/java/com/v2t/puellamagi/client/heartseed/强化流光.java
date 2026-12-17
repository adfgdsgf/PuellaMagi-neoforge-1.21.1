package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.core.registry.ModCapabilities;
import com.v2t.puellamagi.system.replay.client.客户端复刻管理器;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import static com.v2t.puellamagi.client.heartseed.魔力光绘.*;
import static java.lang.Math.*;

/** 沿身体轮廓上浮的短弧和星屑。每帧按时间解析，无粒子实例或额外光源。 */
final class 强化流光 {
    private 强化流光() {}

    static int 可见强度(Player player, RenderLevelStageEvent event) {
        if (!player.hasData(ModCapabilities.强化显现) || !player.isAlive() || player.isInvisible()
                || player.isSpectator() || player.isSleeping()) return 0;
        var camera = event.getCamera();
        if (camera.getEntity() == player && !camera.isDetached()) return 0;
        if (player == Minecraft.getInstance().player && 客户端复刻管理器.是否分身回放模式()) return 0;
        if (player.distanceToSqr(camera.getPosition()) > 40 * 40
                || !event.getFrustum().isVisible(player.getBoundingBox().inflate(.6))) return 0;
        return player.getData(ModCapabilities.强化显现);
    }

    static void 绘制(魔力光绘 draw, Player player, int level, float partial) {
        var origin = player.getPosition(partial);
        double width = player.getBbWidth(), height = player.getBbHeight();
        double strength = level / (level + 3.0);
        double time = player.tickCount + partial + (player.getId() & 255);
        double radius = width * (.80 + .32 * strength);
        int streams = min(level + 1, 6);
        for (int i = 0; i < streams; i++) {
            double cycle = time * (.013 + strength * .008) + i * .618034;
            double progress = cycle - floor(cycle);
            double angle = time * .032 + i * 2.39996;
            double alpha = (.48 + .72 * strength) * sin(progress * PI);
            Vec3 previous = null, normal = null;
            int color = i % 3 == 1 ? 紫 : 冰蓝;
            for (int j = 0; j <= 16; j++) {
                double t = j / 16.0;
                double sweep = 1.35 + strength;
                double a = angle + t * sweep;
                double r = radius * (1 + .10 * sin(PI * t));
                double y = height * (.04 + .61 * progress + .23 * t);
                var point = origin.add(r * cos(a), y, r * sin(a));
                // 随弧线切向和观察方向展开光带，正面也能保持平滑的亮边。
                var tangent = new Vec3(-r * sweep * sin(a), height * .23, r * sweep * cos(a));
                var side = draw.带法线(point, tangent);
                if (previous != null) {
                    double fade = sin(PI * (j - .5) / 16);
                    draw.带(previous, point, normal, side, width * .105 * fade, alpha * .33 * fade, 湛蓝);
                    draw.带(previous, point, normal, side, width * .025 * fade, alpha * fade, color);
                }
                previous = point;
                normal = side;
            }
        }
        for (int i = 0; i < min(22, 4 + 3 * level); i++) {
            double cycle = time * (.016 + .005 * sin(i)) + i * .381966;
            double t = cycle - floor(cycle);
            double angle = i * 2.39996 + time * .013;
            double r = radius * (1.08 + .26 * cos(i * 3.8 + t * PI));
            var p = origin.add(r * cos(angle), height * t, r * sin(angle));
            double pulse = sin(PI * t) * (.66 + .34 * cos(time * .27 + i * 2));
            double glow = pulse * (.82 + .65 * strength);
            draw.晕(p, width * .14, .49 * glow, 冰蓝, .32, 8);
            draw.晕(p, width * .044, glow, 银白, .6, 6);
            if (i % 2 == 0) draw.闪光(p, width * .18 * pulse, glow);
        }
    }
}
