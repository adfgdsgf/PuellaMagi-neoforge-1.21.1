package com.v2t.puellamagi.system.destruction;

import com.v2t.puellamagi.core.config.肢体物理配置;
import com.v2t.puellamagi.常量;
import java.util.*;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

/** 只跟踪已经入场的物理掉落件，按生成顺序回收，空世界无需扫描或计时。 */
@EventBusSubscriber(modid=常量.MOD_ID)
public final class 掉落件管理 {
    private 掉落件管理() {}
    private static final Map<ServerLevel,LinkedHashSet<残肢实体>> 存活=new IdentityHashMap<>();

    public static boolean 生成(ServerLevel level,残肢实体 piece) {
        if (肢体物理配置.数量上限.get()==0 || !level.addFreshEntity(piece)) return false;
        var active=存活.computeIfAbsent(level,k->new LinkedHashSet<>());
        active.add(piece);
        限量(active);
        return true;
    }

    private static void 限量(LinkedHashSet<残肢实体> active) {
        int limit=肢体物理配置.数量上限.get();
        while (active.size()>limit) active.removeFirst().discard();
    }

    static boolean 到期(残肢实体 piece) {
        var active=存活.get(piece.level());
        if (active!=null && !active.isEmpty() && active.getFirst()==piece) 限量(active);
        return piece.isRemoved() || piece.tickCount>=肢体物理配置.寿命秒.get()*net.minecraft.SharedConstants.TICKS_PER_SECOND;
    }

    @SubscribeEvent public static void 离开(EntityLeaveLevelEvent event) {
        if (!(event.getEntity() instanceof 残肢实体 piece) || !(event.getLevel() instanceof ServerLevel level)) return;
        var active=存活.get(level);
        if (active==null) return;
        active.remove(piece);
        if (active.isEmpty()) 存活.remove(level);
    }

    @SubscribeEvent public static void 卸载(LevelEvent.Unload event) { 存活.remove(event.getLevel()); }
}
