package com.v2t.puellamagi.foundation.world;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.common.world.chunk.TicketController;
import java.util.*;

/** 一份区块占用属于一个来源。存档恢复时由真实来源重建，避免崩溃留下孤票。 */
public final class 区块维持 {
    private 区块维持() {}

    public static TicketController 控制器(ResourceLocation id) {
        return new TicketController(id, (level, tickets) ->
                List.copyOf(tickets.getEntityTickets().keySet()).forEach(tickets::removeAllTickets));
    }

    public static boolean 更新(TicketController 控制器, ServerLevel 世界, UUID 来源, ChunkPos 块, boolean 加载) {
        return 控制器.forceChunk(世界, 来源, 块.x, 块.z, 加载, true);
    }

    /** 沿线段穿越的区块逐个取样，长斜线不加载整个外接矩形。 */
    public static void 沿线(List<net.minecraft.world.phys.Vec3> 路径, java.util.function.Consumer<net.minecraft.world.phys.Vec3> 收集) {
        if (路径.isEmpty()) return;
        var 首 = 路径.getFirst();
        收集.accept(首);
        for (int i=1;i<路径.size();i++) {
            var 尾 = 路径.get(i);
            var 差 = 尾.subtract(首);
            double 格 = net.minecraft.core.SectionPos.SECTION_SIZE;
            double x = 首.x/格, z = 首.z/格;
            double 跨X = 格/Math.abs(差.x), 跨Z = 格/Math.abs(差.z);
            double 下X = 差.x==0 ? Double.POSITIVE_INFINITY : (差.x>0 ? Math.floor(x)+1-x : x-Math.floor(x))*跨X;
            double 下Z = 差.z==0 ? Double.POSITIVE_INFINITY : (差.z>0 ? Math.floor(z)+1-z : z-Math.floor(z))*跨Z;
            while (Math.min(下X,下Z)<1) {
                double 交点=Math.min(下X,下Z);
                if (交点==下X) 下X+=跨X;
                if (交点==下Z) 下Z+=跨Z;
                double 下界=Math.min(1,Math.min(下X,下Z));
                收集.accept(首.lerp(尾,(交点+下界)/2));
            }
            收集.accept(尾);
            首=尾;
        }
    }

    /** 先拿到新位置的票，再放开旧位置。只在跨越区块时变更。 */
    public static final class 范围 {
        private final UUID 来源;
        private final TicketController 控制器;
        private final Set<ChunkPos> 当前 = new HashSet<>();

        public 范围(TicketController 控制器, UUID 来源) {
            this.控制器 = 控制器;
            this.来源 = 来源;
        }

        public void 设置(ServerLevel 世界, Set<ChunkPos> 目标) {
            for (var 块 : 目标) {
                if (!当前.contains(块) && 更新(控制器, 世界, 来源, 块, true)) 当前.add(块);
            }
            当前.removeIf(块 -> !目标.contains(块) && 更新(控制器, 世界, 来源, 块, false));
        }
    }
}
