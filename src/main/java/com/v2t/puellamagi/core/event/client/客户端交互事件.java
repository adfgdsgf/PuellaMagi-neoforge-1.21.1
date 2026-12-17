// 文件路径: src/main/java/com/v2t/puellamagi/core/event/client/客户端交互事件.java

package com.v2t.puellamagi.core.event.client;

import com.v2t.puellamagi.api.timestop.时停;
import com.v2t.puellamagi.client.keybind.按键绑定;
import com.v2t.puellamagi.client.pickup.客户端冻结拾取判据;
import com.v2t.puellamagi.core.network.packets.c2s.掉落物拾取请求包;
import com.v2t.puellamagi.core.network.packets.c2s.投射物拾取请求包;
import com.v2t.puellamagi.core.network.packets.c2s.搜身请求包;
import com.v2t.puellamagi.foundation.network.网络工具;
import com.v2t.puellamagi.常量;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import org.lwjgl.glfw.GLFW;

/**
 * 客户端交互事件
 *
 * 处理：
 * - 右键取下"被某种能力冻住"的投射物（时停静止 / 屏障悬停 / 将来任何同类能力）
 * - 时停中右键拾取掉落物
 * - 搜身（修饰键+右键点击玩家）
 *
 * <h2>为什么拾取判据不再写在本类里</h2>
 * 本类的职责是<b>把一次右键翻译成一个请求</b>：检测准星、决定要不要吃掉这次点击、发包。
 * "凭什么算能捡"随能力而变（时停有时停的说法、悬停有悬停的说法），若写在这里，
 * 每加一种能冻结投射物的能力就要回来改一次输入处理。
 *
 * <p>故判据外移到 {@link 客户端冻结拾取判据}（客户端猜测）与服务端的
 * {@code 冻结投射物注册表}（权威判定）。本类只问它一句"值不值得试"。</p>
 */
@EventBusSubscriber(modid = 常量.MOD_ID, value = Dist.CLIENT)
public class 客户端交互事件 {

    @SubscribeEvent
    public static void onMouseClick(InputEvent.MouseButton.Pre event) {
        // 只处理右键按下
        if (event.getButton() != GLFW.GLFW_MOUSE_BUTTON_RIGHT) return;
        if (event.getAction() != GLFW.GLFW_PRESS) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        if (mc.screen != null) return;

        // 优先检测搜身（修饰键+右键+目标是玩家）
        if (尝试搜身(mc)) {
            event.setCanceled(true);
            return;
        }

        处理拾取(mc, event);
    }

    /**
     * 尝试搜身
     * @return 是否成功触发搜身（需要取消原事件）
     */
    private static boolean 尝试搜身(Minecraft mc) {
        // 检查修饰键是否按住
        if (!按键绑定.搜身修饰键.isDown()) {
            return false;
        }

        // 检测准心指向的玩家
        Player target = 检测准心玩家(mc);
        if (target == null) {
            return false;
        }

        // 不能搜自己
        if (target.equals(mc.player)) {
            return false;
        }

        // 发送搜身请求
        网络工具.发送到服务端(new 搜身请求包(target.getUUID()));
        return true;
    }

    /**
     * 检测准心指向的玩家
     */
    private static Player 检测准心玩家(Minecraft mc) {
        if (mc.player == null) return null;

        double reach = mc.player.entityInteractionRange();

        Vec3 eyePos = mc.player.getEyePosition();
        Vec3 lookVec = mc.player.getViewVector(1.0F);
        Vec3 endPos = eyePos.add(lookVec.scale(reach));

        AABB searchBox = mc.player.getBoundingBox()
                .expandTowards(lookVec.scale(reach))
                .inflate(1.0);

        EntityHitResult result = ProjectileUtil.getEntityHitResult(
                mc.player,
                eyePos,
                endPos,
                searchBox,
                entity -> entity instanceof Player && !entity.isSpectator() && entity != mc.player,
                reach * reach
        );

        if (result != null && result.getEntity() instanceof Player player) {
            return player;
        }

        return null;
    }

    /**
     * 处理右键拾取（掉落物 / 被冻结的投射物）。
     *
     * <h3>两者的门槛不同</h3>
     * <b>掉落物</b>只有时停语境需要右键捡（平时走过去自动就捡了），故仍受时停门控；
     * <b>投射物</b>则由 {@link 客户端冻结拾取判据} 统一回答——它可能是被时停停住的，
     * 也可能是被谁的力场顶在半空的，本类不必知道是哪一种。
     */
    private static void 处理拾取(Minecraft mc, InputEvent.MouseButton.Pre event) {
        Entity target = 检测准心物品或投射物(mc);
        if (target == null) {
            return;
        }

        if (target instanceof ItemEntity) {
            // 掉落物：只有时停中才需要手动捡
            if (!时停中(mc)) {
                return;
            }
            网络工具.发送到服务端(new 掉落物拾取请求包(target.getId()));
            event.setCanceled(true);
            return;
        }

        if (target instanceof Projectile 投射物
                && 客户端冻结拾取判据.值得尝试(投射物, mc.player)) {
            网络工具.发送到服务端(new 投射物拾取请求包(target.getId()));
            event.setCanceled(true);
        }
    }

    /** 本机玩家是否正处在自己发动的时停中。 */
    private static boolean 时停中(Minecraft mc) {
        if (!(mc.level instanceof 时停 时停)) {
            return false;
        }
        return 时停.puellamagi$isTimeStopper(mc.player) && 时停.puellamagi$hasActiveTimeStop();
    }

    /**
     * 检测准心指向的掉落物或投射物。
     *
     * <p>候选放宽到全部 {@link Projectile}（原先只认箭）：判定"能不能捡"是
     * {@link 客户端冻结拾取判据} 的事，射线检测这一步只负责"你指着的是什么"。
     * 若在这里就把非箭类筛掉，将来支持别的可拾取投射物又得回来改一次。</p>
     */
    private static Entity 检测准心物品或投射物(Minecraft mc) {
        if (mc.player == null) return null;

        double reach = mc.player.entityInteractionRange();
        reach = Math.max(reach, com.v2t.puellamagi.system.pickup.冻结投射物拾取.最小拾取距离);

        Vec3 eyePos = mc.player.getEyePosition();
        Vec3 lookVec = mc.player.getViewVector(1.0F);
        Vec3 endPos = eyePos.add(lookVec.scale(reach + 1.0));

        AABB searchBox = mc.player.getBoundingBox()
                .expandTowards(lookVec.scale(reach + 1.0))
                .inflate(1.5);

        EntityHitResult result = ProjectileUtil.getEntityHitResult(
                mc.player,
                eyePos,
                endPos,
                searchBox,
                entity -> (entity instanceof ItemEntity || entity instanceof Projectile)
                        && !entity.isSpectator(),
                reach * reach
        );

        if (result != null) {
            return result.getEntity();
        }

        return null;
    }
}
