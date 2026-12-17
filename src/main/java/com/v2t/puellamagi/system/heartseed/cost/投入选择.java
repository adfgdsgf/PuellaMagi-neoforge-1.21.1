package com.v2t.puellamagi.system.heartseed.cost;

import com.v2t.puellamagi.api.I技能;
import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.core.network.packets.s2c.变身同步包;
import com.v2t.puellamagi.core.registry.ModCapabilities;
import com.v2t.puellamagi.foundation.network.网络工具;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.Optional;

/** 心之种技能共用投入选择与存档。费用由技能结算，成功后才更新玩家偏好。 */
public interface 投入选择 extends I技能 {
    @Override default int 获取投入上限() { return 支持修饰键() ? 心之种配置.档数.get() : 0; }

    @Override default int 获取投入档位(Player p) {
        if (!支持修饰键()) return 0;
        int saved = p.getData(ModCapabilities.变身能力).获取能力数据().getInt(获取ID().toString());
        return Math.clamp(saved, 1, 获取投入上限());
    }

    Optional<Component> 应用投入(ServerPlayer p, int next);

    @Override default void 修饰键按下时(Player player, Level world) {
        if (!(player instanceof ServerPlayer p) || !支持修饰键()) return;
        int next = 获取投入档位(p) % 获取投入上限() + 1;
        if (尝试投入(p, next).isPresent() && next != 1) 设置投入档位(p, 1);
    }

    @Override default void 设置投入档位(ServerPlayer p, int target) {
        if (target < 1 || target > 获取投入上限()) return;
        尝试投入(p, target).ifPresent(msg -> p.displayClientMessage(msg, true));
    }

    private Optional<Component> 尝试投入(ServerPlayer p, int next) {
        if (next == 获取投入档位(p)) return Optional.empty();
        var failure = 应用投入(p, next);
        if (failure.isPresent()) return failure;
        var data = p.getData(ModCapabilities.变身能力);
        data.获取能力数据().putInt(获取ID().toString(), next);
        网络工具.发送给玩家(p, new 变身同步包(p.getUUID(), data.写入NBT()));
        return Optional.empty();
    }
}
