package com.v2t.puellamagi.system.heartseed.workspace;

import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.system.heartseed.魔力技能;
import com.v2t.puellamagi.system.skill.技能管理器;
import com.v2t.puellamagi.常量;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.jetbrains.annotations.Nullable;

/** 试样不进入战斗魔力场，不收费或产生伤害。归属由发包连接确定。 */
@EventBusSubscriber(modid=常量.MOD_ID)
public final class 试样操纵 {
    private 试样操纵() {}
    public enum 动作 { 引出, 分合, 抓住, 松手, 上滚, 下滚, 复原, 收回 }

    public static @Nullable 魔力试样 读取(Player 玩家) {
        return 玩家.getExistingData(模组附件.空间试样).orElse(null);
    }

    public static boolean 引导中(Player 玩家) {
        var 样=读取(玩家);
        return 样!=null && 样.引导中(玩家.level().getGameTime());
    }

    private static boolean 可用(ServerPlayer p) {
        return p.isAlive() && !p.isSpectator() && 技能管理器.获取可用技能(p).contains(魔力技能.INSTANCE.获取ID());
    }

    private static 魔力试样 引出(ServerPlayer p) {
        var 眼=p.getEyePosition();
        var 向=p.getLookAngle();
        double 初距=3.2;
        var 尽头=眼.add(向.scale(初距));
        var 击中=p.level().clip(new ClipContext(眼,尽头,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p));
        double 距=击中.getType()==HitResult.Type.MISS ? 初距 : Math.max(.75,眼.distanceTo(击中.getLocation())-.32);
        return 魔力试样.引出(眼.add(向.scale(距)),向,p.level().getGameTime());
    }

    public static void 操作(ServerPlayer p, 动作 动, 魔力试样.部件 件) {
        var 旧=读取(p);
        if (动==动作.收回 || !可用(p)) {
            if (旧!=null) p.removeData(模组附件.空间试样);
            return;
        }
        if (旧==null && 动!=动作.引出) return;
        var 眼=p.getEyePosition();
        var 向=p.getLookAngle();
        var 新=switch(动) {
            case 引出,复原 -> 引出(p);
            case 分合 -> 旧.分合(p.level().getGameTime());
            case 抓住 -> 旧.抓住(件,眼,向);
            case 松手 -> 旧.松手(眼,向);
            case 上滚,下滚 -> 旧.滚动(件,动==动作.上滚?1:-1);
            case 收回 -> throw new IllegalStateException();
        };
        if (!新.equals(旧)) p.setData(模组附件.空间试样,新);
    }

    @SubscribeEvent public static void 离开(PlayerEvent.PlayerChangedDimensionEvent e) {
        if (e.getEntity().hasData(模组附件.空间试样)) e.getEntity().removeData(模组附件.空间试样);
    }

    @SubscribeEvent public static void 清理(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer 人) || !人.hasData(模组附件.空间试样)) return;
        var 样=人.getData(模组附件.空间试样);
        if (!人.isAlive() || 人.isSpectator() || 人.distanceToSqr(样.中心())>16*16
                || 人.tickCount%20==0 && !可用(人)) 人.removeData(模组附件.空间试样);
    }
}
