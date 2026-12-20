package com.v2t.puellamagi.client.heartseed.flow;

import com.v2t.puellamagi.client.timestop.时停冻结帧;
import com.v2t.puellamagi.core.network.packets.c2s.技能交互请求包;
import com.v2t.puellamagi.foundation.input.拖动输入;
import com.v2t.puellamagi.foundation.network.网络工具;
import com.v2t.puellamagi.system.heartseed.flow.雾团快照;
import com.v2t.puellamagi.system.heartseed.flow.魔力作品;
import com.v2t.puellamagi.foundation.input.技能交互;
import com.v2t.puellamagi.system.heartseed.魔力技能;
import com.v2t.puellamagi.system.replay.client.客户端复刻管理器;
import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.system.magic.场内运动;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;

/** 只移交输入意图，玩家原有惯性和平台带来的位移不会再送回魔力。 */
@EventBusSubscriber(modid=常量.MOD_ID,value=Dist.CLIENT)
public final class 魔力移动输入 {
    private 魔力移动输入() {}

    /** 使用其他操作消耗之后、实际交给行走的输入。 */
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void 约束移动(MovementInputUpdateEvent 事件) {
        var 人=事件.getEntity();
        if(人!=Minecraft.getInstance().player || !人.hasData(模组附件.受场约束)) return;
        var 键=事件.getInput();
        var 行走=new Vec3(键.leftImpulse,0,键.forwardImpulse).yRot((float)-Math.toRadians(人.getYRot()));
        场内运动.玩家移动(人,行走);
    }

    @SubscribeEvent(priority=EventPriority.LOW)
    public static void 收集(MovementInputUpdateEvent 事件) {
        var mc=Minecraft.getInstance();
        var p=mc.player;
        if (p==null || p!=事件.getEntity() || !雾团快照.牵引中(p)
                || !魔力作品.当前(p).接收(技能交互.拖动)
                || !p.isAlive() || p.isSpectator() || p.isPassenger()
                || mc.getCameraEntity()!=p || mc.screen!=null || mc.getOverlay()!=null || !mc.isWindowActive()
                || 时停冻结帧.处于冻结状态() || 客户端复刻管理器.本地玩家是否输入回放中()) return;

        var 键=事件.getInput();
        var 意图=new Vec3(键.leftImpulse,(键.jumping?1:0)-(键.shiftKeyDown?1:0),键.forwardImpulse);
        if (意图.lengthSqr()>0) {
            var 输入=new 拖动输入(意图.lengthSqr()>1?意图.normalize():意图);
            网络工具.发送到服务端(技能交互请求包.拖动(魔力技能.INSTANCE.获取ID(),0,输入));
        }
        键.leftImpulse=键.forwardImpulse=0;
        键.up=键.down=键.left=键.right=键.jumping=键.shiftKeyDown=false;
    }
}
