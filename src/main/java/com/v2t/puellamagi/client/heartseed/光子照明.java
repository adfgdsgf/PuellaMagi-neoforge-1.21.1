package com.v2t.puellamagi.client.heartseed;

import com.lowdragmc.photon.client.light.LightProvider;
import com.lowdragmc.photon.client.light.PhotonLights;
import net.minecraft.client.Minecraft;

import java.util.Collection;

/** Photon 只消费弹体的连续位置。无弹时移除提供者，不让空场景启用光照通道。 */
final class 光子照明 {
    private static LightProvider provider;
    private 光子照明() {}

    static void 开启(Collection<魔力弹特效.光弹> bolts) {
        provider = (sink, partialTick) -> {
            var world = Minecraft.getInstance().level;
            if (world == null) return;
            for (var bolt : bolts) {
                double age = world.getGameTime() - bolt.开始 + partialTick;
                var pos = bolt.位置(age);
                // 光源留在受击表面外侧，避免与墙面共面导致照度突然归零。
                if (bolt.命中 && age >= bolt.结束) pos = pos.subtract(bolt.轨迹.方向().scale(.18));
                if (pos.distanceToSqr(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()) > 64 * 64) continue;
                sink.next().at(pos.x, pos.y, pos.z).color(.13f, .52f, 1f)
                        .range(3 + (float) bolt.截面.尺度()).intensity((float) (5 * bolt.截面.尺度() * bolt.强度(age)))
                        .shadows(false);
            }
        };
        PhotonLights.addProvider(provider);
    }

    static void 关闭() {
        PhotonLights.removeProvider(provider);
        provider = null;
    }
}
