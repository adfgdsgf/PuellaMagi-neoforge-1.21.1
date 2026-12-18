// 文件路径: src/main/java/com/v2t/puellamagi/client/destruction/残肢碎块缓存.java

package com.v2t.puellamagi.client.destruction;

import com.v2t.puellamagi.foundation.geometry.凸体;
import net.minecraft.world.phys.Vec3;
import com.v2t.puellamagi.core.config.肢体物理配置;
import com.v2t.puellamagi.system.destruction.残肢实体;
import com.v2t.puellamagi.常量;
import net.minecraft.SharedConstants;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import java.util.*;

/** 等待物化的几何按切面暂存。实体出生后接走自己的部件，生命周期随实体。 */
@EventBusSubscriber(modid=常量.MOD_ID,value=Dist.CLIENT)
public final class 残肢碎块缓存 {
    private 残肢碎块缓存() {}
    private record 暂存(long 入场时刻, Map<String,切割结构.碎块> 碎块) {}
    private static final LinkedHashMap<Long,暂存> 待接收=new LinkedHashMap<>();
    private static final Map<残肢实体,Map<String,List<残缺多边形>>> 在场=new IdentityHashMap<>();
    private static long 时刻;

    static boolean 启用() { return 肢体物理配置.数量上限.get()>0; }

    @SubscribeEvent
    public static void 清理(ClientTickEvent.Post event) {
        if (待接收.isEmpty()) return;
        时刻++;
        long lifetime=(long)肢体物理配置.寿命秒.get()*SharedConstants.TICKS_PER_SECOND;
        int limit=肢体物理配置.数量上限.get();
        while (!待接收.isEmpty() && (待接收.size()>limit || 时刻-待接收.firstEntry().getValue().入场时刻()>=lifetime))
            待接收.pollFirstEntry();
    }

    private static long 键(int id, int cut) {
        return ((long) id << 32) | (cut & 0xFFFFFFFFL);
    }

    static void 设置(int id,int cut,切割结构.碎块 block) {
        设置(id,cut,block.标识(),block);
    }

    static void 设置(int id,int cut,String key,切割结构.碎块 block) {
        待接收.computeIfAbsent(键(id,cut),k -> new 暂存(时刻,new HashMap<>())).碎块().putIfAbsent(key,block);
    }

    /** 额外出生数据解码后才能知道本件的标识。其他客户端先上报时，本地捕获可能稍晚。 */
    public static void 接收(残肢实体 piece) {
        var result=领取(piece.获取来源实体ID(),piece.获取cutId(),piece.获取部件名s());
        if (!result.isEmpty()) 在场.put(piece,result);
    }

    static Map<String,List<残缺多边形>> 领取(int source,int cut,List<String> names) {
        long id=键(source,cut);
        var pending=待接收.get(id);
        if (pending==null) return Map.of();
        Map<String,List<残缺多边形>> result=new LinkedHashMap<>();
        for (String key:names) {
            var block=pending.碎块().remove(key);
            if (block!=null)
                result.computeIfAbsent(block.来源().部件(),k -> new ArrayList<>()).addAll(block.网格());
        }
        if (pending.碎块().isEmpty()) 待接收.remove(id);
        return result;
    }

    /** 局部挂点跟随同一刚体渲染，无需调用方自行积分位置或角速度。 */
    public record 挂点(残肢实体 载体, Vec3 偏移) {
        public Vec3 位置(float partial) {
            return 载体.getPosition(partial).add(new Vec3(载体.插值朝向(partial).transform(偏移.toVector3f())));
        }
    }

    /** 找到包含参考点的冻结几何，定位在沿指定方向的最外层表面。 */
    public static 挂点 表面(int id, int cut, Vec3 point, Vec3 direction) {
        for (var entry:在场.entrySet()) {
            var piece=entry.getKey();
            if (piece.获取来源实体ID()!=id || piece.获取cutId()!=cut || piece.isRemoved()) continue;
            var parts=entry.getValue().values().stream().filter(mesh -> !mesh.isEmpty())
                    .map(mesh -> new 凸体(残缺多边形.面环(mesh))).toList();
            var exit=parts.stream().flatMapToDouble(part -> part.出射(point,direction).stream()).max();
            if (exit.isEmpty()) continue;
            var bounds=parts.stream().map(凸体::包围盒).reduce(net.minecraft.world.phys.AABB::minmax).orElseThrow();
            return new 挂点(piece,point.add(direction.scale(exit.getAsDouble())).subtract(bounds.getCenter()));
        }
        return null;
    }

    static Map<String,List<残缺多边形>> 汇集(残肢实体 piece) {
        if (!在场.containsKey(piece)) 接收(piece);
        return 在场.getOrDefault(piece,Map.of());
    }

    static void 释放(残肢实体 piece) { 在场.remove(piece); }

    public static void 清除实体(int 来源实体ID) {
        待接收.keySet().removeIf(键 -> (int) (键 >> 32) == 来源实体ID);
    }

    /** 清除全部（客户端断开连接时）。 */
    public static void 清除全部() {
        待接收.clear();
        在场.clear();
    }
}
