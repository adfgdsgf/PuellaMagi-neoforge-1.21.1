package com.v2t.puellamagi.client.destruction;

import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.api.destruction.残缺数据;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import java.util.*;

/** 只在收到有效恢复时启动。新伤和切换身体之前先结清旧过渡，避免新伤继承旧治疗。 */
@EventBusSubscriber(modid=常量.MOD_ID,value=Dist.CLIENT)
public final class 伤口过渡 {
    private static final Map<Integer,伤口过渡> 进行中=new HashMap<>();
    private static final int 时长=8;
    private int 剩余;
    private float 目标;

    public static void 推进(int id,float ratio) {
        if (残缺客户端缓存.获取(id)==null || !(ratio>0)) return;
        var pending=进行中.computeIfAbsent(id,k -> new 伤口过渡());
        pending.目标=残缺数据.累计恢复(pending.目标,ratio);
        pending.剩余=时长;
    }

    @SubscribeEvent
    public static void 帧末(ClientTickEvent.Post event) {
        if (进行中.isEmpty()) return;
        for (int id:List.copyOf(进行中.keySet())) {
            var pending=进行中.get(id);
            var data=残缺客户端缓存.获取(id);
            if (data==null) {
                取消(id);
                continue;
            }
            float step=pending.目标/pending.剩余;
            if (--pending.剩余==0) 取消(id);
            else if (pending.目标<1) pending.目标=(pending.目标-step)/(1-step);
            int before=data.数量();
            data.修复(step);
            if (data.是否为空()) 残缺客户端缓存.清除(id);
            else if (data.数量()!=before) 残缺网格缓存.标脏(id);
            else 几何捕获器.更新修复(id);
        }
    }

    static void 取消(int id) { 进行中.remove(id); }
    static void 清除全部() { 进行中.clear(); }
}
