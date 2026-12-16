// 文件路径: src/main/java/com/v2t/puellamagi/core/network/packets/c2s/残肢物化请求包.java

package com.v2t.puellamagi.core.network.packets.c2s;

import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.api.destruction.残缺数据;
import com.v2t.puellamagi.core.registry.ModCapabilities;
import com.v2t.puellamagi.system.destruction.残肢实体;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.List;

/**
 * 残肢物化请求包（C2S）——把客户端推导的掉落件交给服务端物化成残肢实体（阶段3）
 *
 * 端划分铁律的自然延伸（见 plans/肢体布娃娃系统-设计.md §2）：掉落件划分依赖模型树，
 * 模型只在客户端存在。客户端把"这次切割产生的掉落件"发上来，服务端负责【校验+存证+物化】。
 * 选型理由（可扩展性）：残肢是服务端实体——将来拾取/搜身/时停/尸体布娃娃等扩展
 * 都需要服务端存在与持久化；纯客户端渲染是死胡同，不做。
 */
public class 残肢物化请求包 implements CustomPacketPayload {
    public static final Type<残肢物化请求包> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(常量.MOD_ID, "c2s/limb_materialization"));

    @Override
    public Type<残肢物化请求包> type() {
        return TYPE;
    }

    private final int 目标ID;
    private final int cutId;
    private final List<String> 部件名s;
    private final Vec3 初速度;

    public 残肢物化请求包(int 目标ID, int cutId, List<String> 部件名s, Vec3 初速度) {
        this.目标ID = 目标ID;
        this.cutId = cutId;
        this.部件名s = 部件名s;
        this.初速度 = 初速度;
    }

    public static void encode(残肢物化请求包 msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.目标ID);
        buf.writeVarInt(msg.cutId);
        buf.writeVarInt(msg.部件名s.size());
        for (String 名 : msg.部件名s) {
            buf.writeUtf(名);
        }
        buf.writeDouble(msg.初速度.x);
        buf.writeDouble(msg.初速度.y);
        buf.writeDouble(msg.初速度.z);
    }

    public static 残肢物化请求包 decode(FriendlyByteBuf buf) {
        int 目标ID = buf.readVarInt();
        int cutId = buf.readVarInt();
        int 数量 = buf.readVarInt();
        List<String> 部件名s = new ArrayList<>(数量);
        for (int i = 0; i < 数量; i++) {
            部件名s.add(buf.readUtf());
        }
        Vec3 初速度 = new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
        return new 残肢物化请求包(目标ID, cutId, 部件名s, 初速度);
    }

    public static void handle(残肢物化请求包 msg, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer player)) {
            return;
        }
        ServerLevel level = player.serverLevel();
        Entity 目标 = level.getEntity(msg.目标ID);
        if (!(目标 instanceof LivingEntity 生物) || !生物.isAlive()) {
            return;
        }
        残缺数据 数据 = 生物.getData(ModCapabilities.残缺能力).获取残缺数据();
        boolean cutId在案 = 数据.获取所有切面().stream()
                .anyMatch(切面 -> 切面.cutId() == msg.cutId);
        // 一刀可切出多个掉落件，所以"已物化"必须【按件】记账，不能按 cutId——
        // 否则同一刀的第二件起会被误判重复而永不生成。多客户端各自请求时也靠这条去重。
        String 件签名 = 残缺数据.掉落件签名(msg.cutId, msg.部件名s);
        if (!cutId在案 || 数据.是否已物化(件签名)) {
            return;
        }
        数据.标记已物化(件签名);

        残肢实体 残肢 = new 残肢实体(
                level,
                生物.getType(),
                msg.目标ID,
                msg.cutId,
                msg.部件名s,
                生物.position().add(0, 生物.getBbHeight() * 0.5, 0),
                msg.初速度);
        level.addFreshEntity(残肢);
    }
}
