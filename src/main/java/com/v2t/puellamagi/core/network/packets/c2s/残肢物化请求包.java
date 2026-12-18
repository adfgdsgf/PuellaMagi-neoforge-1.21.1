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
import net.minecraft.world.phys.AABB;
import com.v2t.puellamagi.foundation.world.实体动力;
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
    private final AABB 局部盒;
    private final double 体积;

    public 残肢物化请求包(int 目标ID, int cutId, List<String> 部件名s, AABB 局部盒, double 体积) {
        this.目标ID = 目标ID;
        this.cutId = cutId;
        this.部件名s = 部件名s;
        this.局部盒 = 局部盒;
        this.体积 = 体积;
    }

    public static void encode(残肢物化请求包 msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.目标ID);
        buf.writeVarInt(msg.cutId);
        buf.writeVarInt(msg.部件名s.size());
        for (String 名 : msg.部件名s) {
            buf.writeUtf(名);
        }
        buf.writeVec3(msg.局部盒.getMinPosition());
        buf.writeVec3(msg.局部盒.getMaxPosition());
        buf.writeDouble(msg.体积);
    }

    public static 残肢物化请求包 decode(FriendlyByteBuf buf) {
        int 目标ID = buf.readVarInt();
        int cutId = buf.readVarInt();
        int 数量 = buf.readVarInt();
        if (数量 < 1 || 数量 > buf.readableBytes() - 7 * Double.BYTES)
            throw new io.netty.handler.codec.DecoderException("Invalid fragment member count");
        List<String> 部件名s = new ArrayList<>(数量);
        for (int i = 0; i < 数量; i++) {
            部件名s.add(buf.readUtf());
        }
        AABB 局部盒 = new AABB(buf.readVec3(),buf.readVec3());
        return new 残肢物化请求包(目标ID, cutId, 部件名s, 局部盒, buf.readDouble());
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
        var cut=数据.获取所有切面().stream().filter(c->c.cutId()==msg.cutId).findFirst().orElse(null);
        var motion = 数据.获取运动(msg.cutId);
        if (cut == null || motion == null || msg.部件名s.isEmpty()) return;
        String 件签名 = 残缺数据.掉落件签名(msg.cutId,msg.部件名s);
        if (数据.是否已物化(件签名)) return;

        // 客户端仅提供几何。两个对角点都必须在来源实体的合理活动范围内。
        var box = msg.局部盒.move(生物.position());
        var bounds = 生物.getBoundingBox().inflate(Math.max(生物.getBbWidth(),生物.getBbHeight()));
        if (!bounds.contains(box.getMinPosition()) || !bounds.contains(box.getMaxPosition())
                || box.getXsize()<=0 || box.getYsize()<=0 || box.getZsize()<=0) return;
        if (!(msg.体积>0) || !Double.isFinite(msg.体积)) return;
        double volume = Math.min(msg.体积,box.getXsize()*box.getYsize()*box.getZsize());
        var mass = 实体动力.物性(生物).取体积(volume);
        var piece = new 残肢实体(生物,cut,msg.部件名s,box,motion,mass);
        if (level.addFreshEntity(piece)) 数据.标记已物化(件签名);
    }
}
