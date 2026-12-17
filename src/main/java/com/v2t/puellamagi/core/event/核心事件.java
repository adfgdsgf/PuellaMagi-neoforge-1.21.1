// 文件路径: src/main/java/com/v2t/puellamagi/core/event/核心事件.java

package com.v2t.puellamagi.core.event;

import com.v2t.puellamagi.system.ability.玩家能力;
import com.v2t.puellamagi.PuellaMagi;
import com.v2t.puellamagi.core.command.命令注册器;
import com.v2t.puellamagi.core.network.packets.s2c.技能能力同步包;
import com.v2t.puellamagi.core.registry.ModCapabilities;
import com.v2t.puellamagi.system.ability.能力管理器;
import com.v2t.puellamagi.system.ability.time.timestop.时停管理器;
import com.v2t.puellamagi.system.contract.契约能力;
import com.v2t.puellamagi.system.skill.impl.预知技能;
import com.v2t.puellamagi.system.soulgem.effect.假死状态处理器;
import com.v2t.puellamagi.system.soulgem.effect.假死环境保护管理器;
import com.v2t.puellamagi.system.adaptation.适应管理器;
import com.v2t.puellamagi.system.soulgem.污浊度管理器;
import com.v2t.puellamagi.system.transformation.变身能力;
import com.v2t.puellamagi.system.skill.技能能力;
import com.v2t.puellamagi.foundation.item.绑定物品工具;
import com.v2t.puellamagi.foundation.network.网络工具;
import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.system.replay.recording.录制管理器;
import com.v2t.puellamagi.system.replay.recording.录制组管理器;
import com.v2t.puellamagi.system.ability.time.epitaph.复刻引擎;
import com.v2t.puellamagi.system.ability.time.epitaph.预知状态管理;
import com.v2t.puellamagi.system.team.队伍邀请管理器;
import com.v2t.puellamagi.foundation.network.存在屏蔽器;
import com.v2t.puellamagi.system.replay.input.输入接管器;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

/**
 * 核心事件处理
 *
 * 职责：
 * - 命令注册
 * - 玩家克隆（死亡/维度切换时的数据迁移）
 * - 服务器关闭清理
 * - 技能能力同步工具方法
 *
 * 不含业务逻辑，只做初始化和数据迁移
 */
@EventBusSubscriber(modid = 常量.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public class 核心事件 {

    @SubscribeEvent
    public static void 注册命令(RegisterCommandsEvent event) {
        命令注册器.register(event.getDispatcher());
        PuellaMagi.LOGGER.info("Puella Magi 命令注册完成");
    }

    @SubscribeEvent
    public static void 玩家克隆(PlayerEvent.Clone event) {
        Player 原玩家 = event.getOriginal();
        Player 新玩家 = event.getEntity();

        if (原玩家 instanceof ServerPlayer p) com.v2t.puellamagi.system.development.运用入口.结束(p);
        com.v2t.puellamagi.system.resource.出力管理器.清理(原玩家);
        com.v2t.puellamagi.system.skill.技能管理器.清理输入追踪(原玩家);
        // ==================== 能力复制 ====================

        // NeoForge 自动复制非死亡克隆的全部可序列化附件（包括残缺）。
        // 死亡重生仅迁移以下五项，保留原有技能冷却与资源重置规则。
        if (!event.isWasDeath()) return;

        var 变身 = 新玩家.getData(ModCapabilities.变身能力);
        变身.复制自(原玩家.getData(ModCapabilities.变身能力));
        变身.设置变身状态(false);
        能力管理器.失效能力(原玩家);
        时停管理器.玩家下线(原玩家);

        var 技能 = 新玩家.getData(ModCapabilities.技能能力);
        技能.复制自(原玩家.getData(ModCapabilities.技能能力));
        技能.清除所有冷却();
        新玩家.getData(ModCapabilities.契约能力).复制自(原玩家.getData(ModCapabilities.契约能力));
        新玩家.getData(ModCapabilities.玩家设置能力).复制自(原玩家.getData(ModCapabilities.玩家设置能力));

        var 资源池 = 新玩家.getData(ModCapabilities.资源池能力);
        资源池.复制自(原玩家.getData(ModCapabilities.资源池能力));
        资源池.重生重置();
        污浊度管理器.玩家死亡(新玩家);

        // ==================== 死亡专属处理 ====================

        // 死亡时停止出力，未变身期间由适应时钟衰减。
        if (原玩家 instanceof ServerPlayer 服务端原玩家) {
            适应管理器.关闭(服务端原玩家);
        }

        // 清除假死状态
        假死状态处理器.清除玩家状态(新玩家.getUUID());

        // 强制终止预知能力
        预知技能.玩家下线(新玩家.getUUID());

        // 同步死亡保留的绑定物品
        绑定物品工具.同步到新玩家(原玩家, 新玩家);
    }

    /**
     * 玩家开始跟踪某实体时，补发该实体已有的残缺数据。
     *
     * 解决"后进入视野的玩家看到的是完好实体"的问题：残缺数据是服务端权威，
     * 新跟踪者必须主动补一份当前快照，才能正确渲染已有的切口。
     */
    @SubscribeEvent
    public static void 开始跟踪实体(PlayerEvent.StartTracking event) {
        if (!(event.getEntity() instanceof ServerPlayer 玩家)) return;
        Entity 被跟踪 = event.getTarget();

        if (被跟踪 instanceof ServerPlayer target) {
            网络工具.发送给玩家(玩家, new com.v2t.puellamagi.core.network.packets.s2c.变身同步包(
                    target.getUUID(), target.getData(ModCapabilities.变身能力).写入NBT()));
        }

        // 残缺能力（通用肢体破坏系统）：新跟踪者补发当前残缺快照，保证后进入者也能正确渲染。
        if (被跟踪 instanceof LivingEntity && 被跟踪.hasData(ModCapabilities.残缺能力)) {
            var 能力 = 被跟踪.getData(ModCapabilities.残缺能力);
            if (能力.是否被破坏()) {
                网络工具.发送给玩家(玩家,
                        new com.v2t.puellamagi.core.network.packets.s2c.残缺数据同步包(
                                被跟踪.getId(), 能力.获取残缺数据()));
            }
        }
    }

    @SubscribeEvent
    public static void 服务器关闭(ServerStoppingEvent event) {
        // 通用清理
        假死状态处理器.clearAll();
        假死环境保护管理器.清理全部();
        绑定物品工具.清理所有缓存();

        // 预知系统清理
        录制管理器.清除全部();
        录制组管理器.清除全部();
        复刻引擎.清除全部();
        预知状态管理.清除全部();
        输入接管器.清除全部();
        存在屏蔽器.清除全部();

        // 队伍邀请清理（非持久化数据）
        队伍邀请管理器.clearAll();

        PuellaMagi.LOGGER.info("服务器关闭，已清理所有缓存");
    }

    // ==================== 公共工具方法 ====================

    /**
     * 同步技能能力到客户端
     *
     * 被多个事件处理类调用（登录、重生、维度切换等），所以放在核心事件中
     */
    public static void 同步技能能力(ServerPlayer player) {
        玩家能力.获取技能能力(player).ifPresent(cap -> {
            技能能力同步包 packet = new 技能能力同步包(player.getUUID(), cap.写入NBT());
            网络工具.发送给玩家(player, packet);
        });
    }
}
