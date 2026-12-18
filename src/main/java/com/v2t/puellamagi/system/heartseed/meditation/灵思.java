package com.v2t.puellamagi.system.heartseed.meditation;

import com.v2t.puellamagi.api.I技能;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.foundation.data.资源工具;
import com.v2t.puellamagi.system.heartseed.开华管理器;
import com.v2t.puellamagi.system.heartseed.开华阶段;
import com.v2t.puellamagi.system.heartseed.心之种物品;
import com.v2t.puellamagi.system.heartseed.魔力身;
import com.v2t.puellamagi.system.heartseed.growth.心之种成长;
import com.v2t.puellamagi.system.resource.出力管理器;
import com.v2t.puellamagi.system.resource.资源管理器;
import com.v2t.puellamagi.system.resource.impl.魔力值;
import com.v2t.puellamagi.system.series.impl.心之种系列;
import com.v2t.puellamagi.system.skill.技能管理器;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public enum 灵思 implements I技能 {
    INSTANCE;

    private static final ResourceLocation 编号 = 资源工具.本mod("meditation");
    @Override public ResourceLocation 获取ID() { return 编号; }
    @Override public Component 获取名称() { return Component.translatable("skill.puellamagi.meditation"); }
    @Override public Component 获取描述() { return Component.translatable("skill.puellamagi.meditation.desc"); }
    @Override public ResourceLocation 获取图标() { return 心之种系列.INSTANCE.获取图标(); }
    @Override public 按键类型 获取按键类型() { return 按键类型.切换; }
    @Override public int 获取冷却时间() { return 0; }
    @Override public boolean 需要持续支付(Player 玩家) { return false; }
    @Override public boolean 需要开启tick() { return true; }
    @Override public boolean 是否开启(Player 玩家) { return 玩家.hasData(模组附件.灵思); }
    @Override public boolean 可以使用(Player 玩家) {
        if (!魔力身.生效中(玩家) || !玩家.isAlive() || 玩家.isSpectator()
                || !玩家.onGround() || 玩家.isPassenger()) return false;
        return !(玩家 instanceof ServerPlayer 主体) || (魔力身.供能状态(主体).能维持()
                && 出力管理器.分配(主体).用量(主体.level().getGameTime()) == 0);
    }

    @Override public Component 获取不可用提示(Player 玩家) {
        return Component.translatable("heart.meditation.rest");
    }

    @Override public void 执行(Player 玩家, Level 世界) { 开启时(玩家, 世界); }
    @Override public void 开启时(Player 玩家, Level 世界) {
        if (玩家 instanceof ServerPlayer 主体 && 可以使用(主体)) 主体.getData(模组附件.灵思).提示(主体);
    }
    @Override public void 关闭时(Player 玩家, Level 世界) {
        if (玩家 instanceof ServerPlayer 主体) 结束(主体);
    }

    private static boolean 入静中(ServerPlayer 玩家) {
        return 玩家.getExistingData(模组附件.灵思).filter(状态 -> 状态.仍在原地(玩家))
                .isPresent() && INSTANCE.可以使用(玩家);
    }

    public static double 回流倍率(ServerPlayer 玩家) { return 入静中(玩家) ? 3 : 1; }

    public static void 结束(ServerPlayer 玩家) {
        if (!INSTANCE.是否开启(玩家)) return;
        玩家.removeData(模组附件.灵思);
        if (玩家.getUseItem().getItem() instanceof 心之种物品) 玩家.stopUsingItem();
    }

    @Override public void 开启tick(Player 玩家, Level 世界) {
        if (!(玩家 instanceof ServerPlayer 主体)) return;
        if (!入静中(主体) || 主体.swinging) {
            结束(主体);
            return;
        }
        var 过程 = 心之种成长.受载(主体);
        if (过程 != null) 本相构建.灵思负荷(过程);
        主体.getData(模组附件.灵思).反馈(主体);
    }

    public static boolean 捧起(ServerPlayer 玩家, ItemStack 物品) {
        if (!心之种物品.有效(物品, 玩家)) return false;
        if (!INSTANCE.是否开启(玩家)) 技能管理器.按键按下(玩家, 编号, false);
        return 入静中(玩家);
    }

    public static boolean 可引导(Player 玩家) {
        return 心之种系列.INSTANCE.可以进阶(玩家, 开华阶段.当前(玩家).ordinal());
    }

    public static void 松手(ServerPlayer 玩家, ItemStack 物品, int 持续刻数) {
        if (!入静中(玩家) || !心之种物品.有效(物品, 玩家) || !可引导(玩家)) return;
        if (本相构建.读取(心之种成长.读取(玩家)).同调(持续刻数) < 1) return;
        float 原上限 = 资源管理器.获取有效上限(玩家, 魔力值.ID);
        if (!开华管理器.切换(玩家, 开华阶段.芽)) return;
        资源管理器.补充(玩家, 魔力值.ID, 资源管理器.获取有效上限(玩家, 魔力值.ID) - 原上限);
        资源管理器.同步(玩家);
        玩家.level().playSound(null, 玩家.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1, 1);
    }
}
