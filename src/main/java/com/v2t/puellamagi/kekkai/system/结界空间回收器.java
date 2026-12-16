// 文件路径: src/main/java/com/v2t/puellamagi/kekkai/system/结界空间回收器.java

package com.v2t.puellamagi.kekkai.system;

import com.v2t.puellamagi.PuellaMagi;
import com.v2t.puellamagi.kekkai.config.结界配置;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * 把<b>再也没人能去的那些格子</b>从存档里删掉。
 *
 * <h2>为什么必须有这个东西</h2>
 * 格号{@linkplain 结界区域分配器 只增不减}，而战斗款<b>每次展开都要一个新格号</b>。
 * 于是每打一场，存档里就多留一片区块——那片地形此后永远无人可达
 * （没有驻留指针指向它，也不会再有实例占用它），却照样占着磁盘。
 *
 * <p>开发时无感，正式版跑几百场就是可观的体积。而且这件事<b>不能靠手动命令</b>：
 * 玩家不会去执行清理，而「存档越玩越大且没人知道为什么」是个很糟的结局。</p>
 *
 * <h2>什么叫「再也没人能去」</h2>
 * 两个条件<b>同时</b>成立，缺一不可：
 * <ul>
 *   <li><b>没有驻留指针指向它</b>。有指针就说明某人的口袋空间在那儿，
 *       他下次进去要看到自己搭的东西。删了等于静默删档。</li>
 *   <li><b>此刻没有实例占用它</b>。占用说明结界正开着，里面可能还有人。</li>
 * </ul>
 *
 * <p>两个条件分别来自 {@code 结界空间册.驻留索引} 与 {@code 结界世界数据.占用索引}——
 * 而这正是{@linkplain 结界空间 空间与展开事件分离}之后才能干净表达的判据：
 * 旧结构下「一块地方」没有独立身份，无从判断它是否仍被需要。</p>
 *
 * <h2>为什么按 region 文件整个删，而不是逐区块删</h2>
 * 一格的地盘是 {@code 格间距} 见方（默认 4096），而 region 文件覆盖 512 见方。
 * 默认配置下 {@code 4096 = 8×512} 且半间距 {@code 2048 = 4×512}，
 * 于是<b>格边界与 region 边界严格对齐</b>：一格恰好独占 8×8 = 64 个 region 文件，
 * 不与任何邻格共享文件。此时删文件是最干净的做法——
 * 逐区块删要打开 region、改写条目表、再写回，而那要么动 IOWorker
 * （异步，关服时序难保证），要么自己解析 region 格式（一份必须与原版永远一致的实现）。
 *
 * <p>对齐<b>不成立</b>时（有人把 {@code cellSpacing} 调成了非 512 的倍数）
 * 本类<b>什么都不做</b>并记一条警告。宁可不清理，也绝不能删掉一个可能
 * 装着邻格数据的文件——那是不可逆的数据损失。</p>
 *
 * <h2>为什么三个文件夹都要删</h2>
 * {@code region/} 只是方块。{@code entities/} 与 {@code poi/} 用<b>完全相同</b>的
 * region 分片布局，各自存着实体与兴趣点。只删第一个，那片空间下次被访问时
 * 会把上一场战斗遗留的实体<b>原样召回</b>——而方块已经没了，
 * 表现为「空中凭空出现一群怪」。
 *
 * <h2>为什么在关服之后做，而不是运行中</h2>
 * 运行中那些 region 文件<b>正被原版的 IOWorker 持有</b>，删文件要么失败
 * （Windows 上文件被占用），要么删掉之后被尚未落盘的写入重新创建出半个文件。
 *
 * <p>故分两步：{@link #标记待回收} 在关服<b>开始</b>时跑（此时空间册还在，
 * SavedData 还会被保存，故记录的删除与存档内容一致），
 * {@link #执行回收} 在服务器<b>完全停止</b>后跑（文件已关闭）。</p>
 *
 * <h3>两步之间崩溃会怎样</h3>
 * 无论断在哪一侧都<b>不会损坏存档</b>，这是本设计刻意保证的：
 * <ul>
 *   <li>只删了记录、没删文件：那片地形还在磁盘上但无人可达，
 *       等于「这次清理没成功」，下次也不会再尝试。是浪费，不是错误。</li>
 *   <li>只删了文件、没删记录：记录描述一块空地，同样无人可达，无害。</li>
 * </ul>
 * <p>正因为两个方向都无害，才不需要事务或日志式的两阶段提交。</p>
 *
 * <h2>已知局限</h2>
 * 长期不重启的服务器不会触发回收。要覆盖那种场景得走
 * {@code ChunkStorage#write(pos, null)} 那条运行时删除路径，
 * 而它是逐区块的、异步的，需要一套配额调度才不会在某一 tick 里卡住主线程。
 * 那是另一件事，不该塞进本类——本类的语义是「关服时把垃圾倒掉」。
 */
public final class 结界空间回收器 {

    private 结界空间回收器() {
        throw new UnsupportedOperationException("工具类不可实例化");
    }

    /** region 文件覆盖的边长（方块）：32 区块 × 16 方块。原版格式常量。 */
    private static final int REGION边长 = 512;

    /**
     * 一次待删除的 region 文件方阵。
     *
     * @param 格号     仅用于日志——出问题时要能对上是哪一格
     * @param 维度目录 该结界维度在存档里的文件夹
     * @param 起R X/Z 两个方向的 region 起始编号（含）
     * @param 止R X/Z 两个方向的 region 结束编号（含）
     */
    private record 待删方阵(long 格号, Path 维度目录,
                            long 起RX, long 止RX, long 起RZ, long 止RZ) {
    }

    /**
     * 关服开始时算出来的待删清单。
     *
     * <p>静态字段而非持久数据：它的寿命只有「关服开始 → 完全停止」这一小段。
     * 存进 SavedData 反而会让一次异常退出留下一条永久的删除指令，
     * 而那条指令下次启动时指向的格号可能已经被别的用途占了
     * （不会——格号不回收；但依赖这一点来保证安全性是脆弱的）。</p>
     */
    private static final List<待删方阵> 待删清单 = new ArrayList<>();

    // ==================== 第一步：关服开始时标记 ====================

    /**
     * 找出所有无人可达的格子，从空间册摘掉，并记下它们的文件位置。
     *
     * <p>必须在空间册被清空<b>之前</b>调用（见 {@code 结界事件#服务器关闭} 的顺序）。</p>
     *
     * @return 被标记的格数；对齐条件不成立时恒为 0
     */
    public static int 标记待回收(MinecraftServer server) {
        待删清单.clear();

        if (!是否可按文件回收()) {
            PuellaMagi.LOGGER.warn(
                    "[结界] 格间距 {} / 半间距 {} 未与 region 边界（{}）对齐，跳过空间回收。"
                            + "调回 512 的倍数即可恢复自动清理。",
                    结界配置.获取格间距(), 结界配置.获取格间距() / 2, REGION边长);
            return 0;
        }

        结界世界数据 数据 = 结界世界数据.获取(server);
        List<结界空间> 可回收 = new ArrayList<>();

        for (结界空间 空间 : 结界空间册.获取全部空间()) {
            // 有主的不动——那是某人的口袋空间，删了等于静默删档
            if (结界空间册.是否被驻留(空间.获取格号())) {
                continue;
            }
            // 正开着的不动——里面可能还有人
            if (数据.查询占用(空间.获取格号()) != null) {
                continue;
            }
            可回收.add(空间);
        }

        for (结界空间 空间 : 可回收) {
            Path 维度目录 = 求维度目录(server, 空间.获取结界维度());
            if (维度目录 == null) {
                continue;
            }
            待删清单.add(建方阵(空间.获取格号(), 维度目录));
            // 记录与文件一起走：留着描述一片已被删掉的地形，
            // 会让那格边缘若被补生成时长出与"已无地形"矛盾的内容
            结界空间册.移除(空间.获取格号());
        }

        if (!可回收.isEmpty()) {
            数据.标记已修改();
            PuellaMagi.LOGGER.info("[结界] 标记 {} 块无主空间待回收（关服后删除）", 可回收.size());
        }
        return 可回收.size();
    }

    // ==================== 第二步：完全停止后删除 ====================

    /**
     * 真正删文件。只该在服务器<b>完全停止</b>后调用（理由见类注释）。
     *
     * <p>单个文件删除失败只记警告、继续删下一个：清理是尽力而为的事，
     * 失败的后果只是那片垃圾多留一阵，不值得中断整轮。</p>
     */
    public static void 执行回收() {
        if (待删清单.isEmpty()) {
            return;
        }
        int 已删 = 0;
        for (待删方阵 方阵 : 待删清单) {
            已删 += 删一格(方阵);
        }
        PuellaMagi.LOGGER.info("[结界] 空间回收完成：{} 块地方，共删除 {} 个 region 文件",
                待删清单.size(), 已删);
        待删清单.clear();
    }

    /** 删掉一格名下的全部 region 文件（三个文件夹各一份）。 */
    private static int 删一格(待删方阵 方阵) {
        int 计数 = 0;
        for (long rx = 方阵.起RX(); rx <= 方阵.止RX(); rx++) {
            for (long rz = 方阵.起RZ(); rz <= 方阵.止RZ(); rz++) {
                String 文件名 = "r." + rx + "." + rz + ".mca";
                // 三个都要删，否则实体会在没有地形的空间里复活（见类注释）
                计数 += 删一个(方阵.维度目录().resolve("region").resolve(文件名));
                计数 += 删一个(方阵.维度目录().resolve("entities").resolve(文件名));
                计数 += 删一个(方阵.维度目录().resolve("poi").resolve(文件名));
            }
        }
        return 计数;
    }

    private static int 删一个(Path 文件) {
        try {
            return Files.deleteIfExists(文件) ? 1 : 0;
        } catch (IOException e) {
            PuellaMagi.LOGGER.warn("[结界] 删除 {} 失败：{}", 文件, e.getMessage());
            return 0;
        }
    }

    // ==================== 几何 ====================

    /**
     * 格边界是否与 region 边界对齐——<b>按文件删除的前提</b>。
     *
     * <p>两个都要判：间距决定格与格的相对位置，半间距决定一格地盘的起点。
     * 只判间距的话，{@code 间距=1024、半间距=512} 能过，
     * 而 {@code 间距=768} 这种奇数倍会让每一格的起点错开半个文件。</p>
     */
    private static boolean 是否可按文件回收() {
        int 间距 = 结界配置.获取格间距();
        return 间距 % REGION边长 == 0 && (间距 / 2) % REGION边长 == 0;
    }

    /**
     * 算出一格独占的 region 编号范围。
     *
     * <p>地盘取自 {@code 结界区域分配器#求格号} 的逆：一格管
     * {@code [中心-半间距, 中心+半间距-1]}。右端<b>减一</b>是关键——
     * 不减就会多算进邻格地盘的第一个文件，而那个文件里装着邻居的数据。</p>
     */
    private static 待删方阵 建方阵(long 格号, Path 维度目录) {
        int 半间距 = 结界配置.获取格间距() / 2;
        var 中心 = 结界区域分配器.求格中心方块(格号);

        long 起X = (long) 中心.getX() - 半间距;
        long 止X = (long) 中心.getX() + 半间距 - 1;
        long 起Z = (long) 中心.getZ() - 半间距;
        long 止Z = (long) 中心.getZ() + 半间距 - 1;

        return new 待删方阵(格号, 维度目录,
                Math.floorDiv(起X, REGION边长), Math.floorDiv(止X, REGION边长),
                Math.floorDiv(起Z, REGION边长), Math.floorDiv(止Z, REGION边长));
    }

    /**
     * 某个维度在存档里的文件夹。
     *
     * <p>自己拼路径而不是问 {@code LevelStorageAccess}：那个对象在
     * {@code MinecraftServer} 上是私有的，而拿它的公开途径
     * （{@code getWorldPath}）只给存档根目录。</p>
     *
     * <p>拼法遵循原版对<b>自定义维度</b>的约定：
     * {@code <存档>/dimensions/<命名空间>/<路径>}。结界维度必然是自定义维度
     * （它由本模组的数据包定义），故不必处理主世界/下界/末地那三个特例——
     * 那三个若出现在这里，说明有人把结界开在了原版维度上，
     * 而那种情况下删文件会毁掉玩家的主世界，所以下面明确排除。</p>
     *
     * @return 维度目录；遇到原版三维度或目录不存在时返回 {@code null}
     */
    private static Path 求维度目录(MinecraftServer server, ResourceKey<Level> 维度) {
        // 绝不碰原版三维度：结界不该住在那儿，而万一住了，删它的 region
        // 就是删玩家的主世界。这道判断是本类唯一的不可逆操作前的最后一关。
        if (维度.equals(Level.OVERWORLD) || 维度.equals(Level.NETHER) || 维度.equals(Level.END)) {
            PuellaMagi.LOGGER.error("[结界] 拒绝回收原版维度 {} 的区块文件", 维度.location());
            return null;
        }

        Path 目录 = server.getWorldPath(LevelResource.ROOT)
                .resolve("dimensions")
                .resolve(维度.location().getNamespace())
                .resolve(维度.location().getPath());

        if (!Files.isDirectory(目录)) {
            // 那个维度从未被写盘过（没人进去过）。没有文件要删，也不是错误。
            return null;
        }
        return 目录;
    }

    // ==================== 观测 ====================

    /**
     * 现在有多少块地方是可回收的——供命令做<b>预演</b>，不产生任何副作用。
     *
     * <p>与 {@link #标记待回收} 用同一组判据但不改任何状态：
     * 判据若分成两份实现，预演报出的数字就会与实际删掉的不一致，
     * 而那会让人不敢信任这个功能。</p>
     */
    public static int 统计可回收(MinecraftServer server) {
        结界世界数据 数据 = 结界世界数据.获取(server);
        int 计数 = 0;
        for (结界空间 空间 : 结界空间册.获取全部空间()) {
            if (结界空间册.是否被驻留(空间.获取格号())) {
                continue;
            }
            if (数据.查询占用(空间.获取格号()) != null) {
                continue;
            }
            计数++;
        }
        return 计数;
    }

    /** 本轮是否能按文件回收（供命令告知用户为什么没清理）。 */
    public static boolean 可按文件回收() {
        return 是否可按文件回收();
    }
}
