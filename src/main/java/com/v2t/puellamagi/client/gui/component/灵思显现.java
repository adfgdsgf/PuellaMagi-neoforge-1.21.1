package com.v2t.puellamagi.client.gui.component;

import com.v2t.puellamagi.client.客户端技能开启缓存;
import com.v2t.puellamagi.system.heartseed.开华阶段;
import com.v2t.puellamagi.system.heartseed.心之种物品;
import com.v2t.puellamagi.system.heartseed.心之种读数;
import com.v2t.puellamagi.system.heartseed.growth.心之种成长;
import com.v2t.puellamagi.system.heartseed.meditation.本相构建;
import com.v2t.puellamagi.system.heartseed.meditation.灵思;
import com.v2t.puellamagi.常量;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderHandEvent;

@EventBusSubscriber(modid = 常量.MOD_ID, value = Dist.CLIENT)
public final class 灵思显现 {
    private 灵思显现() {}
    private static int 入静刻;
    private static int 当前 = -1;

    private static boolean 入静(Player 玩家) {
        return 客户端技能开启缓存.是否开启(玩家.getUUID(), 灵思.INSTANCE.获取ID());
    }

    private static int 手侧(Player 玩家) {
        if (!Minecraft.getInstance().options.getCameraType().isFirstPerson()) return 0;
        for (var 手 : InteractionHand.values()) {
            var 物品 = 玩家.getItemInHand(手);
            if (物品.getItem() instanceof 心之种物品 种 && 玩家.getUUID().equals(种.获取所有者UUID(物品))) {
                boolean 右 = (手 == InteractionHand.MAIN_HAND) == (玩家.getMainArm() == HumanoidArm.RIGHT);
                return 右 ? 1 : -1;
            }
        }
        return 0;
    }

    // 仅在第一人称用原画接替被捧起的道具，保留副手、其他视角和无着色器时的原版模型。
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void 捧种(RenderHandEvent 事件) {
        var 游戏 = Minecraft.getInstance();
        var 玩家 = 游戏.player;
        if (!(事件.getItemStack().getItem() instanceof 心之种物品) || 玩家 == null
                || 游戏.screen != null || 游戏.options.hideGui || !入静(玩家)
                || !晶体着色器.灵思.已加载() || 心之种仪表.徽记(开华阶段.当前(玩家)) == null) return;
        var 手臂 = 事件.getHand() == InteractionHand.MAIN_HAND ? 玩家.getMainArm() : 玩家.getMainArm().getOpposite();
        if (手侧(玩家) == (手臂 == HumanoidArm.RIGHT ? 1 : -1))
            事件.setCanceled(true);
    }

    public static void 绘制(GuiGraphics 画布, Player 玩家, 心之种读数 读数, float 帧) {
        if (!入静(玩家)) {
            当前 = -1;
            return;
        }
        if (当前 != 玩家.getId()) {
            当前 = 玩家.getId();
            入静刻 = 玩家.tickCount;
        }
        float 刻 = 玩家.tickCount - 入静刻 + 帧;
        float 同调 = 灵思.可引导(玩家) ? 0 : -1;
        if (同调 == 0 && 玩家.getUseItem().getItem() instanceof 心之种物品)
            同调 = (float) 本相构建.读取(心之种成长.读取(玩家)).同调(玩家.getTicksUsingItem() + 帧);
        晶体着色器.绘制灵思(画布, 心之种仪表.徽记(读数.阶段()), 刻 / 20, Math.min(1, 刻 / 14), 手侧(玩家), 同调);
    }
}
