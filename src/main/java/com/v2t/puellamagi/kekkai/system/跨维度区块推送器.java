// 文件路径: src/main/java/com/v2t/puellamagi/kekkai/system/跨维度区块推送器.java

package com.v2t.puellamagi.kekkai.system;

import com.v2t.puellamagi.kekkai.net.世界预热包;
import com.v2t.puellamagi.kekkai.net.跨维度区块包;
import com.v2t.puellamagi.foundation.network.网络工具;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * 把<b>另一个维度</b>的区块提前送到客户端——「切进去时不会看到空地形」的保证。
 *
 * <h2>为什么原版机制帮不上忙</h2>
 * 原版的区块推送由 {@code ChunkMap} 按"玩家所在维度 + 视距"自动完成。
 * 而这里要送的恰恰是<b>玩家现在不在</b>的那个维度的区块——原版的追踪逻辑
 * 根本不会考虑它，因为原版世界观里玩家只可能在一个维度里。
 *
 * <p>故这一步必须手工做：直接构造区块包、套上维度标签、发出去。</p>
 *
 * <h2>为什么用 getChunk 而不是只取已加载的</h2>
 * {@code getChunk} 会在区块不存在时<b>同步生成</b>它。对普通维度这是重操作，
 * 但结界维度用的是 {@code the_void} 型生成器（见 {@code kekkai.json}）——
 * 空区块几乎零成本。而"取不到就跳过"的写法会让预热在首次展开时全部落空
 * （那些区块本来就还没被生成过），于是玩家切进去正好看到虚空。
 *
 * <h2>为什么是螺旋顺序</h2>
 * 见 {@link #收集区块坐标}：网络有带宽上限，包是排队发的。若按行扫，
 * 队列前半是某一整边的区块，玩家脚下那格可能排在很后面。
 * 从中心向外螺旋能保证<b>先到的总是最要紧的</b>——即使带宽不足只送到一半，
 * 脚下与近处也已经就位，远处由常规追踪补齐。
 */
public final class 跨维度区块推送器 {

    private 跨维度区块推送器() {
        throw new UnsupportedOperationException("工具类不可实例化");
    }

    /**
     * 在<b>服务端</b>把目标维度的区块先加载出来（不涉及任何客户端）。
     *
     * <h3>为什么展开时就要做，而不是等有人真的进去</h3>
     * 窗口面一开，外面的人下一 tick 就可能踏进来。而穿越是<b>当帧完成</b>的：
     * 若那片区块此刻还没生成，玩家会落在一个尚不存在的地形里——
     * 表现为掉进虚空，或卡在半空等区块加载。
     *
     * <p>把加载提前到展开那一刻，代价被摊进了展开动画的那两秒里，
     * 而那两秒本来就是"什么都还没发生"的准备期。</p>
     *
     * <h3>为什么不留区块票据</h3>
     * {@code getChunk} 加载出来的区块会按原版规则在无人访问后自然卸载，
     * 这正是想要的：结界收束后没人再去那格，让它自己走掉比手工管票据可靠——
     * 票据一旦忘了归还（例如收束路径上抛了异常），那片区块会永久常驻，
     * 而这种泄漏只在长时间运行后以"内存缓慢增长"的形式暴露，极难归因。
     *
     * @param 目标世界 结界维度
     * @param 中心     结界在该维度里的中心
     * @param 半径     区块半径
     * @return 实际加载的区块数
     */
    public static int 预加载(ServerLevel 目标世界, Vec3 中心, int 半径) {
        ChunkPos 中心区块 = new ChunkPos(BlockPos.containing(中心));
        int 计数 = 0;
        for (ChunkPos 坐标 : 收集区块坐标(中心区块, 半径)) {
            目标世界.getChunk(坐标.x, 坐标.z);
            计数++;
        }
        return 计数;
    }

    /**
     * 让客户端<b>建好</b>目标维度的世界（推区块之前必须先做）。
     *
     * <p>顺序不可颠倒：区块包的处理需要目标 {@code ClientLevel} 已存在
     * （见 {@code 跨维度区块包#handle} 借用世界池切上下文那一步）。
     * 若区块先到，客户端找不到世界只能整包丢掉，之后玩家切进去就是虚空。</p>
     *
     * <p>维度类型与地形标志<b>由服务端读出来随包发</b>，不让客户端猜：
     * 客户端若按维度名推断类型，将来多一种结界维度就会静默用错类型，
     * 症状是天空盒/光照/建筑高度上限都不对。</p>
     */
    public static void 预热世界(ServerPlayer 玩家, ServerLevel 目标世界) {
        网络工具.发送给玩家(玩家, new 世界预热包(
                目标世界.dimension(),
                目标世界.dimensionTypeRegistration().unwrapKey().orElseThrow().location(),
                目标世界.isFlat(),
                BiomeManager.obfuscateSeed(目标世界.getSeed())));
    }

    /**
     * 把目标维度中心附近的区块推给玩家。
     *
     * @param 玩家   接收者
     * @param 目标世界 要推送哪个维度的区块
     * @param 中心   中心区块
     * @param 半径   区块半径（0 = 只推中心那一个）
     * @return 实际推送的区块数
     */
    public static int 推送区块(ServerPlayer 玩家, ServerLevel 目标世界, ChunkPos 中心, int 半径) {
        List<ChunkPos> 坐标表 = 收集区块坐标(中心, 半径);
        int 计数 = 0;
        for (ChunkPos 坐标 : 坐标表) {
            // getChunk(x, z) 保证返回非 null（必要时生成）。结界维度是空维度，代价极低。
            LevelChunk 区块 = 目标世界.getChunk(坐标.x, 坐标.z);
            ClientboundLevelChunkWithLightPacket 原版包 =
                    new ClientboundLevelChunkWithLightPacket(
                            区块, 目标世界.getLightEngine(), null, null);
            网络工具.发送给玩家(玩家, new 跨维度区块包(目标世界.dimension(), 原版包));
            计数++;
        }
        return 计数;
    }

    /**
     * 由中心向外螺旋展开的区块坐标序列。
     *
     * <p>实现上不做真正的螺旋行走，而是<b>按切比雪夫环分层</b>：先中心，
     * 再一圈，再一圈。效果与螺旋等价（同环内顺序无所谓，因为同环距离相同），
     * 但代码只有两层循环，不必处理转向状态。</p>
     */
    private static List<ChunkPos> 收集区块坐标(ChunkPos 中心, int 半径) {
        List<ChunkPos> 结果 = new ArrayList<>();
        结果.add(中心);
        for (int 环 = 1; 环 <= 半径; 环++) {
            for (int dx = -环; dx <= 环; dx++) {
                for (int dz = -环; dz <= 环; dz++) {
                    // 只取本环的边框：内部已在更早的环里加过
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != 环) {
                        continue;
                    }
                    结果.add(new ChunkPos(中心.x + dx, 中心.z + dz));
                }
            }
        }
        return 结果;
    }
}
