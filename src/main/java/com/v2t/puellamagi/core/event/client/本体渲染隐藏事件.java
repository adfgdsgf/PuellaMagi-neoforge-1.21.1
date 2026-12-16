package com.v2t.puellamagi.core.event.client;

import com.v2t.puellamagi.system.replay.client.客户端复刻管理器;
import com.v2t.puellamagi.常量;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

/**
 * 本体渲染隐藏事件（§19 解放本体·第一人称友好版）。
 *
 * <p>分身回放期间，本体<b>照常 tick、自己走输入回放</b>（这样第一人称手臂流畅不抽），
 * 但它的<b>世界身体</b>必须整体隐藏——因为相机已锁在分身上，本体身体会和分身重叠成两个人。</p>
 *
 * <p>做法：在 {@link RenderPlayerEvent.Pre} 取消本体的渲染。这同时隐藏了模型与
 * F3+B 的碰撞箱线框（线框也走玩家渲染管线），实现"连碰撞箱都看不见"的彻底隐藏。
 * 本体位置偏不偏无所谓——既然看不见，位置就无意义（这正是不必钉住本体的根据）。</p>
 *
 * <p>关键：只隐藏<b>本体</b>，不隐藏分身——分身是 RemotePlayer，也会触发本事件，
 * 必须用 UUID 精确判定"是本地玩家本人"才取消，否则会把要展示的分身也一并隐藏。</p>
 */
@EventBusSubscriber(modid = 常量.MOD_ID, value = Dist.CLIENT)
public final class 本体渲染隐藏事件 {

    private 本体渲染隐藏事件() {
    }

    @SubscribeEvent
    public static void onRenderPlayerPre(RenderPlayerEvent.Pre event) {
        if (!客户端复刻管理器.是否分身回放模式()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        // 仅隐藏本体本人；分身（不同 UUID）正常渲染
        if (event.getEntity().getUUID().equals(mc.player.getUUID())) {
            event.setCanceled(true);
        }
    }
}
