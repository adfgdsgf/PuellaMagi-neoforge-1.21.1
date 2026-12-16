// 文件路径: src/main/java/com/v2t/puellamagi/kekkai/worldgen/结界区块生成器.java

package com.v2t.puellamagi.kekkai.worldgen;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.v2t.puellamagi.kekkai.api.I结界内容;
import com.v2t.puellamagi.kekkai.api.结界朝向;
import com.v2t.puellamagi.kekkai.api.结界模板;
import com.v2t.puellamagi.kekkai.content.结界内容注册表;
import com.v2t.puellamagi.kekkai.content.结界模板注册表;
import com.v2t.puellamagi.kekkai.system.结界空间;
import com.v2t.puellamagi.kekkai.system.结界空间册;
import com.v2t.puellamagi.kekkai.system.结界区域分配器;
import com.v2t.puellamagi.kekkai.结界常量;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * 结界维度的区块生成器——「这一格里长着什么」这件事的<b>执行者</b>。
 *
 * <h2>它为什么必须是代码，而不是数据包里的生成器配置</h2>
 * 数据包生成器是<b>坐标的纯函数</b>：给它一个 XZ，它算出地形。它无法知道
 * 「这一格属于谁、那个人展开时朝着哪边」——那份信息在结界实例里，
 * 数据包碰不到。而需求恰恰是「进去之后标志性建筑一定在我要它出现的方向上」。
 *
 * <p>本类的做法是多绕一道：世界坐标 → 格号 → 查 {@code 结界空间册} 得到
 * 那块地方的模板与朝向 → 反旋转成内容坐标 → 问 {@code I结界内容} 要方块。
 * 于是同一个维度里，每一格可以长得完全不同，且各自朝向不同。</p>
 *
 * <h2>它仍然是惰性的——这是不引入卡顿的关键</h2>
 * 区块由原版按需生成：玩家走到哪，才生成那一块。没人去过的地方根本不存在。
 * 所以「展开一个巨大的领域」不产生任何一次性开销，代价与在主世界跑图相同。
 *
 * <p>这一点是当初否掉「展开时把结构粘进去」的全部理由：那条路要么一 tick 内
 * 写十一万个方块（服务器顿一下），要么摊到几十 tick（人进去后内容慢慢长出来）。
 * 而这两者都与无缝的目标相反。</p>
 *
 * <h2>为什么一个区块必然只属于一格</h2>
 * 格中心在 {@code 列 × 格间距}，势力范围是中心两侧各半个间距。
 * 默认间距 4096、半间距 2048，都是 16 的整数倍，故格边界<b>恰好落在区块边界上</b>。
 * 于是本类可以「每区块解析一次格号」而不是每方块解析一次，省掉上万次除法。
 *
 * <p>这条性质依赖 {@code cellSpacing} 是 32 的倍数（半间距要是 16 的倍数）。
 * 配置里那个值的下限与注释已经把它约束住；万一有人调成非对齐值，
 * 后果是跨界区块整块按其中一格生成——接缝处地形突变，肉眼可见但不会崩。</p>
 *
 * <h2>线程</h2>
 * {@link #fillFromNoise} 跑在<b>工作线程</b>上。因此本类只碰三样东西：
 * {@code 结界空间册}（ConcurrentHashMap）、两张注册表（同样是并发表）、
 * 以及 {@code I结界内容} 的纯函数。任何对 ServerLevel / SavedData 的访问
 * 都是数据竞争，故一处都没有。
 */
public class 结界区块生成器 extends ChunkGenerator {

    /**
     * 生成器的序列化格式。
     *
     * <p>只有一个字段「群系」。群系不参与地形，但原版要求生成器能回答
     * 「这个坐标是什么群系」（刷怪、环境音、雾色都要）。用
     * {@link FixedBiomeSource} 让整个维度一个群系，是因为结界的观感由
     * 方块与 {@code dimension_type} 的 effects 决定，群系变化只会带来
     * 不可控的天空色与环境音差异。</p>
     */
    public static final MapCodec<结界区块生成器> CODEC = RecordCodecBuilder.mapCodec(构建器 ->
            构建器.group(
                    Biome.CODEC.fieldOf("biome").forGetter(生成器 -> 生成器.群系)
            ).apply(构建器, 结界区块生成器::new));

    private final Holder<Biome> 群系;

    public 结界区块生成器(Holder<Biome> 群系) {
        super(new FixedBiomeSource(群系));
        this.群系 = 群系;
    }

    @Override
    protected MapCodec<? extends ChunkGenerator> codec() {
        return CODEC;
    }

    // ==================== 地形 ====================

    /**
     * 生成一个区块的方块。
     *
     * <h3>为什么同步做完而不是丢给执行器</h3>
     * 原版的平坦生成器就是这么做的：本方法已经在工作线程上被调用，
     * 再往执行器里投一次只是多一次调度。而结界内容全是纯计算，
     * 没有任何会阻塞的东西。
     *
     * <h3>为什么直接写 {@link LevelChunkSection} 而不是 {@code setBlockState}</h3>
     * 后者每次都要算区段索引、查旧方块、更新高度图、可能触发方块实体逻辑。
     * 一个区块最多几万格，那些开销会把区块生成时间推高一个数量级。
     * 直取区段是原版生成器的标准做法。
     *
     * <p>{@code acquire()/release()} 是区段的引用计数，配对使用；
     * 漏掉 release 会让区段永远被视为「有人在用」而无法卸载。</p>
     */
    @Override
    public CompletableFuture<ChunkAccess> fillFromNoise(Blender 混合器,
                                                        RandomState 随机态,
                                                        StructureManager 结构管理,
                                                        ChunkAccess 区块) {
        解析结果 解析 = 解析格(区块.getPos().getMinBlockX(), 区块.getPos().getMinBlockZ());
        if (解析 == null) {
            // 无主空间：留作虚空。不填默认内容，因为相邻格之间那片地
            // 谁也走不到（鬼打墙拦着），生成出来只是白占存档。
            return CompletableFuture.completedFuture(区块);
        }

        填充(区块, 解析);
        return CompletableFuture.completedFuture(区块);
    }

    private void 填充(ChunkAccess 区块, 解析结果 解析) {
        I结界内容 内容 = 解析.内容();
        Direction 朝向 = 解析.朝向();
        Rotation 旋转 = 解析.旋转();

        // 内容给出的界限是局部 Y，换成世界 Y 再与维度可建范围求交。
        // 夹紧而不是信任内容：内容作者可能写了一个超出维度高度的值，
        // 那会让区段索引越界——而那是一个会中断区块生成的硬错误，
        // 表现为客户端永远等不到那块地形。
        int 世界下界 = Math.max(结界区域分配器.求世界Y(内容.求填充下界()),
                区块.getMinBuildHeight());
        int 世界上界 = Math.min(结界区域分配器.求世界Y(内容.求填充上界()),
                区块.getMaxBuildHeight() - 1);
        if (世界下界 > 世界上界) {
            return;
        }

        Heightmap 地表图 = 区块.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG);
        Heightmap 表面图 = 区块.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);

        int 起X = 区块.getPos().getMinBlockX();
        int 起Z = 区块.getPos().getMinBlockZ();

        // 按区段外层循环：同一区段内的写入落在同一块内存里，
        // 且 acquire/release 每区段只做一次。
        for (int 世界Y = 世界下界; 世界Y <= 世界上界; 世界Y++) {
            LevelChunkSection 区段 = 区块.getSection(区块.getSectionIndex(世界Y));
            int 段内Y = 世界Y & 15;
            int 局部Y = 结界区域分配器.求局部Y(世界Y);

            区段.acquire();
            try {
                for (int 格内X = 0; 格内X < 16; 格内X++) {
                    int 局部X = 结界区域分配器.求局部X(起X + 格内X);
                    for (int 格内Z = 0; 格内Z < 16; 格内Z++) {
                        int 局部Z = 结界区域分配器.求局部Z(起Z + 格内Z);

                        BlockState 方块 = 内容.求方块(
                                结界朝向.局部到内容X(局部X, 局部Z, 朝向),
                                局部Y,
                                结界朝向.局部到内容Z(局部X, 局部Z, 朝向));

                        // null 与空气等价（见 I结界内容#求方块）。空气不必写：
                        // 区段默认就是空气，写进去只会让本该是「空区段」的
                        // 区段被标记为非空，白占内存与存档。
                        if (方块 == null || 方块.isAir()) {
                            continue;
                        }

                        // 坐标已经反旋转过了，但<b>方块自身的朝向</b>还没有。
                        //
                        // 内容作者按标准正面摆好一扇朝北的门，若不转这一下，
                        // 整座建筑会被转到施法者面朝的那一边，而那扇门<b>仍然朝北</b>——
                        // 于是门开在墙里、楼梯背对走廊、告示牌字冲着石头。
                        // 纯实心方块看不出差别（rotate 对它们返回自身），
                        // 所以这类缺陷会潜伏到第一次用上有朝向的方块才显形。
                        //
                        // 用<b>正</b>向旋转：坐标查询是反向的（局部→内容），
                        // 而方块要跟着建筑一起转到局部坐标系去，方向恰好相反。
                        方块 = 方块.rotate(旋转);

                        区段.setBlockState(格内X, 段内Y, 格内Z, 方块, false);
                        地表图.update(格内X, 世界Y, 格内Z, 方块);
                        表面图.update(格内X, 世界Y, 格内Z, 方块);
                    }
                }
            } finally {
                区段.release();
            }
        }
    }

    // ==================== 原版要求实现但结界不需要的钩子 ====================

    /**
     * 洞穴与峡谷雕刻——<b>刻意留空</b>。
     *
     * <p>雕刻器会在地形里挖出随机洞穴。结界的内容是精确设计的
     * （「标志性建筑一定在我要它出现的方向上」），让随机雕刻在上面打洞
     * 等于把设计交给种子。要洞就由内容自己在 {@code 求方块} 里返回空气。</p>
     */
    @Override
    public void applyCarvers(WorldGenRegion 区域, long 种子, RandomState 随机态,
                             BiomeManager 群系管理, StructureManager 结构管理,
                             ChunkAccess 区块, GenerationStep.Carving 阶段) {
        // 故意留空
    }

    /**
     * 表层替换（草方块盖泥土那一步）——<b>刻意留空</b>。
     *
     * <p>原版靠它把石头顶层换成群系对应的土壤。结界内容直接指定了每一格
     * 是什么方块，再套一层替换只会让内容作者写下的东西被改掉。</p>
     */
    @Override
    public void buildSurface(WorldGenRegion 区域, StructureManager 结构管理,
                             RandomState 随机态, ChunkAccess 区块) {
        // 故意留空
    }

    /**
     * 首次生成时的原生刷怪——<b>刻意留空</b>。
     *
     * <p>结界是战斗或密室空间，「刚展开就自带一群僵尸」不是任何一种预期。
     * 需要怪物的内容应由技能层显式生成，那样数量与时机都可控。</p>
     */
    @Override
    public void spawnOriginalMobs(WorldGenRegion 区域) {
        // 故意留空
    }

    // ==================== 高度查询 ====================

    /**
     * 生成高度。
     *
     * <p>与 {@code dimension_type/kekkai.json} 的 {@code height} <b>必须一致</b>，
     * 故两处都指向 {@code 结界常量}——不一致会让区段索引与实际可建范围错位。</p>
     */
    @Override
    public int getGenDepth() {
        return 结界常量.维度高度;
    }

    @Override
    public int getMinY() {
        return 结界常量.维度最低Y;
    }

    /**
     * 海平面。结界没有海，返回站立面高度。
     *
     * <p>它影响的是「水下」判定与部分刷怪规则。给一个远低于地面的值
     * 会让某些机制以为整个结界都在高空。</p>
     */
    @Override
    public int getSeaLevel() {
        return 结界常量.维度最低Y;
    }

    /**
     * 某个 XZ 的地面高度。
     *
     * <p>由内容的 {@code 求地表局部Y} 给出，而不是真的去生成一列方块——
     * 后者会让每次「问地面在哪」都付出一列的生成代价，而这个问题
     * 被指南针、刷怪、传送落点校验频繁问到。</p>
     */
    @Override
    public int getBaseHeight(int 世界X, int 世界Z, Heightmap.Types 类型,
                             LevelHeightAccessor 高度访问, RandomState 随机态) {
        解析结果 解析 = 解析格(世界X, 世界Z);
        if (解析 == null) {
            return 高度访问.getMinBuildHeight();
        }
        int 局部X = 结界区域分配器.求局部X(世界X);
        int 局部Z = 结界区域分配器.求局部Z(世界Z);
        int 地表局部Y = 解析.内容().求地表局部Y(
                结界朝向.局部到内容X(局部X, 局部Z, 解析.朝向()),
                结界朝向.局部到内容Z(局部X, 局部Z, 解析.朝向()));
        // +1：本方法的语义是「最低的空气格」，而地表局部Y 是脚踩的那格地面之上的站立面。
        // 站立面本身就是空的，故直接换算即可。
        return 结界区域分配器.求世界Y(地表局部Y);
    }

    /**
     * 某个 XZ 的整列方块。
     *
     * <p>原版用它做「这里能不能放传送门 / 生成结构」之类的预检。
     * 必须与 {@link #fillFromNoise} 给出<b>相同</b>的结果，
     * 故走同一条解析与旋转路径，不另写一套。</p>
     */
    @Override
    public NoiseColumn getBaseColumn(int 世界X, int 世界Z,
                                     LevelHeightAccessor 高度访问, RandomState 随机态) {
        int 高度 = 高度访问.getHeight();
        BlockState[] 列 = new BlockState[高度];
        BlockState 空气 = Blocks.AIR.defaultBlockState();

        解析结果 解析 = 解析格(世界X, 世界Z);
        if (解析 == null) {
            java.util.Arrays.fill(列, 空气);
            return new NoiseColumn(高度访问.getMinBuildHeight(), 列);
        }

        int 局部X = 结界区域分配器.求局部X(世界X);
        int 局部Z = 结界区域分配器.求局部Z(世界Z);
        int 内容X = 结界朝向.局部到内容X(局部X, 局部Z, 解析.朝向());
        int 内容Z = 结界朝向.局部到内容Z(局部X, 局部Z, 解析.朝向());

        for (int i = 0; i < 高度; i++) {
            int 世界Y = 高度访问.getMinBuildHeight() + i;
            BlockState 方块 = 解析.内容().求方块(内容X,
                    结界区域分配器.求局部Y(世界Y), 内容Z);
            // 与 填充 走同一套旋转，否则原版的预检会看到一列
            // 与实际生成结果朝向不同的方块
            列[i] = 方块 == null ? 空气 : 方块.rotate(解析.旋转());
        }
        return new NoiseColumn(高度访问.getMinBuildHeight(), 列);
    }

    /**
     * F3 调试信息。
     *
     * <p>把「这里是第几格、用哪个模板、朝哪」直接摊在调试屏上。
     * 结界的绝大部分状态是无形的，而这三个值决定了眼前的一切地形——
     * 出问题时第一个要确认的就是它们。</p>
     */
    @Override
    public void addDebugScreenInfo(List<String> 行, RandomState 随机态, BlockPos 位置) {
        long 格号 = 结界区域分配器.求格号(位置.getX(), 位置.getZ());
        if (格号 < 0) {
            行.add("Kekkai: 无主空间");
            return;
        }
        结界空间 空间 = 结界空间册.查(格号);
        if (空间 == null) {
            行.add("Kekkai: 格 " + 格号 + "（未开辟）");
            return;
        }
        行.add("Kekkai: 格 " + 格号
                + " 模板=" + 空间.获取模板ID()
                + " 朝向=" + 空间.获取朝向()
                + " 局部=" + 结界区域分配器.求局部X(位置.getX())
                + "," + 结界区域分配器.求局部Y(位置.getY())
                + "," + 结界区域分配器.求局部Z(位置.getZ()));
    }

    // ==================== 解析 ====================

    /**
     * 「这个世界坐标该由哪份内容、按哪个朝向来长」。
     *
     * <p>{@code 旋转} 是 {@code 朝向} 的派生量，仍然存进来而不是每方块现算：
     * 它每个方块都要用一次，而 {@code 结界朝向#求旋转} 是个 switch。
     * 更要紧的是<b>两者必须来自同一个朝向</b>——分头取值会让坐标转了一个方向、
     * 方块转了另一个方向，而那种错位只在有朝向的方块上显形。</p>
     *
     * @param 内容 已经过注册表兜底，恒非 null
     * @param 朝向 内容正面朝哪（坐标反旋转用）
     * @param 旋转 内容 → 局部 的正向旋转量（方块自身朝向用）
     */
    private record 解析结果(I结界内容 内容, Direction 朝向, Rotation 旋转) {
    }

    /**
     * 世界 XZ → 解析结果；无主空间返回 {@code null}。
     *
     * <p>抽出来是因为四个方法（填充、高度、列、调试）都要走同一条路。
     * 若各自展开，任何一处对「格号怎么算、模板怎么兜底」的理解偏差
     * 都会表现为「地形和高度图对不上」这类难以归因的错乱。</p>
     */
    @Nullable
    private 解析结果 解析格(int 世界X, int 世界Z) {
        long 格号 = 结界区域分配器.求格号(世界X, 世界Z);
        if (格号 < 0) {
            return null;
        }
        结界空间 空间 = 结界空间册.查(格号);
        if (空间 == null) {
            return null;
        }
        结界模板 模板 = 结界模板注册表.获取或默认(空间.获取模板ID());
        return new 解析结果(结界内容注册表.获取或默认(模板.内容ID()),
                空间.获取朝向(), 结界朝向.求旋转(空间.获取朝向()));
    }
}
