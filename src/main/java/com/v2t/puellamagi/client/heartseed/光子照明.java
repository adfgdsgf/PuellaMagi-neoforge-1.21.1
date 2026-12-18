package com.v2t.puellamagi.client.heartseed;

import com.lowdragmc.photon.client.light.LightProvider;
import com.lowdragmc.photon.client.light.PhotonLights;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.system.heartseed.flow.星光;
import com.v2t.puellamagi.system.heartseed.魔力弹道;
import com.v2t.puellamagi.foundation.magic.魔力结构;

import java.util.Collection;

/** Photon 复用显现的截面和插值。无光时移除提供者，不让空场景启用光照通道。 */
final class 光子照明 {
    private static LightProvider provider;
    private 光子照明() {}

    static void 更新(ClientLevel 世界, Collection<魔力弹特效.光弹> bolts) {
        boolean 活跃 = 世界 != null && (!bolts.isEmpty() || 世界.players().stream().anyMatch(p -> p.hasData(模组附件.魔力显现)));
        if (!活跃) {
            关闭();
            return;
        }
        if (provider != null) return;
        provider = (sink, partialTick) -> {
            var world = Minecraft.getInstance().level;
            if (world == null) return;
            var eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            for (var 人 : world.players()) {
                var 星 = 人.getExistingData(模组附件.魔力显现).orElse(null);
                if (星 == null) continue;
                var pos = 星.插值(world.getGameTime() - 星.时刻() + partialTick);
                if (pos.distanceToSqr(eye) > 64 * 64) continue;
                sink.next().at(pos.x, pos.y, pos.z).color(.13f, .52f, 1f)
                        .range(范围(星光.结构)).intensity(强度(星光.结构, 1)).shadows(false);
            }
            for (var bolt : bolts) {
                double age = world.getGameTime() - bolt.开始 + partialTick;
                var pos = bolt.位置(age);
                // 光源留在受击表面外侧，避免与墙面共面导致照度突然归零。
                if (bolt.命中 && age >= bolt.结束) pos = pos.subtract(bolt.轨迹.方向().scale(.18));
                if (pos.distanceToSqr(eye) > 64 * 64) continue;
                var 结构 = 魔力弹道.离体结构(bolt.截面);
                sink.next().at(pos.x, pos.y, pos.z).color(.13f, .52f, 1f)
                        .range(范围(结构)).intensity(强度(结构, bolt.强度(age)))
                        .shadows(false);
            }
        };
        PhotonLights.addProvider(provider);
    }

    private static float 范围(魔力结构 结构) {
        return 3 + (float) 结构.截面().尺度();
    }

    private static float 强度(魔力结构 结构, double 相位) {
        return (float) (5 * 结构.截面().尺度() * 结构.相对亮度(魔力弹道.标准面密度) * 相位);
    }

    static void 关闭() {
        if (provider == null) return;
        PhotonLights.removeProvider(provider);
        provider = null;
    }
}
