package com.v2t.puellamagi.system.magic;

import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.core.network.packets.s2c.魔力回馈包;
import com.v2t.puellamagi.foundation.energy.能量截面;
import com.v2t.puellamagi.foundation.energy.脉冲干涉;
import com.v2t.puellamagi.foundation.magic.波动采样;
import com.v2t.puellamagi.foundation.magic.魔力波动;
import com.v2t.puellamagi.foundation.magic.魔力结构;
import com.v2t.puellamagi.常量;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.minecraft.world.phys.Vec3;

import com.v2t.puellamagi.foundation.physics.双体冲量;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import java.util.HashMap;
import java.util.function.Predicate;

/** 只持有本维度活跃的魔力。世界内所有来源共用同一时间轴，读取波动不会创建场。 */
@EventBusSubscriber(modid = 常量.MOD_ID)
public final class 魔力场 {
    public interface 载体 extends 脉冲干涉.载体 {
        ServerPlayer 来源();
        魔力结构 结构();
        default boolean 有效(ServerLevel 世界) {
            return !来源().isRemoved() && 来源().level() == 世界 && 余时() > 0;
        }
        default boolean 就绪(long 时刻) { return true; }
        default void 步后() {}
        default int 波纹() { return 魔力波动.原生波纹(来源().getUUID()); }
        @Override default 能量截面 截面() { return 结构().截面(); }

        /** 用干涉前后的速度差反馈受扰方位与强度。触感与身体扣血相互独立。 */
        @Override default void 响应(脉冲干涉.响应 变化) {
            var 受扰 = 速度().subtract(变化.速度());
            if (受扰.lengthSqr() > 1e-8)
                来源().serverLevel().getData(模组附件.世界魔力).触感.merge(来源(), 受扰,
                        (先, 后) -> 先.lengthSqr() >= 后.lengthSqr() ? 先 : 后);
            干涉后(new 脉冲干涉.响应(变化.速度(), 结构().剩余比例(变化)));
        }
        void 干涉后(脉冲干涉.响应 变化);
    }

    // 同一刻多个接触只回传最强的一次，不让迭代求解次数影响网络和画面。
    private final HashMap<ServerPlayer, Vec3> 触感 = new HashMap<>();
    private final ArrayList<载体> 活跃 = new ArrayList<>();

    public static void 加入(载体 新) {
        新.来源().serverLevel().getData(模组附件.世界魔力).活跃.add(新);
    }

    static List<VoxelShape> 收集表面(
            ServerLevel 世界,net.minecraft.world.entity.Entity 实体,AABB 盒,List<VoxelShape> 原有) {
        var 场=世界.getExistingData(模组附件.世界魔力).orElse(null);
        if(场==null) return 原有;
        var 结果=原有;
        for(var 体:场.活跃) {
            if(!(体 instanceof 维持体 团) || !团.有效(世界)) continue;
            var 面=团.接触面(实体,盒);
            if(面==null) continue;
            if(结果==原有) 结果=new ArrayList<>(原有);
            面.追加(盒,结果,实体,团.平移参照());
        }
        return 结果;
    }

    public static boolean 存在(ServerLevel 世界, Predicate<载体> 匹配) {
        var 场 = 世界.getExistingData(模组附件.世界魔力).orElse(null);
        if (场 == null) return false;
        for (var 体 : 场.活跃) if (体.有效(世界) && 匹配.test(体)) return true;
        return false;
    }

    /** 先裁剪原版和线的碰撞路径，只有投射物接受改向才向魔力回传相反冲量。 */
    public record 交点(维持体 魔力,Vec3 位置,双体冲量 交换) {
        public void 确认() {魔力.受力(交换.甲速度());}
    }

    public static 交点 首次接触(ServerLevel 世界,Vec3 起点,Vec3 终点,Vec3 速度,double 半径,double 质量) {
        var 场=世界.getExistingData(模组附件.世界魔力).orElse(null);
        if(场==null) return null;
        交点 首=null;
        double 时间=Double.POSITIVE_INFINITY;
        for(var 体:场.活跃) {
            if(!(体 instanceof 维持体 团) || !团.有效(世界)) continue;
            var 碰=团.轮廓().首碰(团.位置(),起点,终点,半径);
            if(!碰.相交() || 碰.参数t()>=时间) continue;
            var 响应=团.接触(速度,质量,碰.球面法向());
            if(响应.乙速度().equals(速度)) continue;
            首=new 交点(团,碰.交点(),响应);
            时间=碰.参数t();
        }
        return 首;
    }

    public static void 采样(ServerPlayer 自身, 波动采样 接收) {
        var 世界 = 自身.serverLevel();
        var 场 = 世界.getExistingData(模组附件.世界魔力).orElse(null);
        if (场 == null) return;
        for (var 体 : 场.活跃) {
            if (体.来源() == 自身 || !体.有效(世界)) continue;
            接收.接收(new 魔力波动(体.波纹(), 体.位置(), 体.截面().份量()));
        }
    }

    @SubscribeEvent
    public static void 推进(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel 世界) || !世界.hasData(模组附件.世界魔力)) return;
        var 场 = 世界.getData(模组附件.世界魔力);
        var 活跃 = 场.活跃;
        // 命中回调可以新增载体。新载体从下一步开始参与扫掠。
        var 本刻 = new ArrayList<载体>(活跃.size());
        for (var 体 : 活跃) if (体.有效(世界) && 体.就绪(世界.getGameTime())) 本刻.add(体);
        脉冲干涉.推进(本刻, 1);
        for (var 体 : 本刻) if (体.有效(世界)) 体.步后();
        场.触感.forEach(魔力回馈包::触感);
        场.触感.clear();
        活跃.removeIf(体 -> !体.有效(世界));
        if (活跃.isEmpty()) 世界.removeData(模组附件.世界魔力);
    }
}
