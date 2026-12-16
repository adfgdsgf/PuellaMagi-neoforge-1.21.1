// 文件路径: src/main/java/com/v2t/puellamagi/client/destruction/身体地图.java

package com.v2t.puellamagi.client.destruction;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 身体地图——把一具身体拆成【一组有位置有大小的区域】（客户端）
 *
 * 这是阶段4判定的地基，也是它与之前所有失败方案的分界线。
 *
 * 为什么需要它（前几轮全部碰壁的根因）：
 * 原版一个实体只有【一个轴对齐大方盒】（{@code EntityType.sized(宽,高)}），盒里哪一层是腿、
 * 哪一块是头，盒子自己不知道。于是判定只能去猜比例（"底部20%算腿"），一遇到长腿/长条/
 * 匀质生物就崩——这正是 plans/肢体破坏-阶段4判定-方案与边界档案.md 里被逐个打死的那些方案。
 * GeckoLib 也不改变这件事：它只管渲染与动画，碰撞箱依旧是那一个方盒。
 *
 * 而客户端手上本来就有真几何：模型部件的顶点。把每个部件的顶点在实体脚底空间量成一个盒，
 * 就得到一张"这具身体由哪些区域组成"的地图——不读部件名（免疫混淆与各国语言命名）、
 * 不读动画（免疫静止取样失效）、不猜比例。
 *
 * <h2>一、区域 ≠ 模型部件（共位合并）</h2>
 * 一个解剖学区域可能由【多个模型部件】画出来：羊的身体 = 本体 body + 羊毛层 body，
 * 村民的躯干 = 本体 body + 职业服饰层 body，戴盔甲的生物更是每处都叠一层。
 * 这些层部件与本体部件【几乎共位】（层稍大一圈，包在外面）。
 * 若把它们当成独立区域，会同时坏掉两件事：
 * - 体积占比重复计数（一具身体被算成近两倍）。
 * - 邻接关系爆炸：头除了挨着躯干，还挨着"层的头""层的躯干" → 靠数邻居判"突出物"必然失效。
 * 所以本类先做【共位合并】：两个盒互相覆盖比例超过阈值即视为同一区域，取并集盒。
 * 判据是纯几何的重叠比例，不看名字、不看是主模型还是层模型，任何 mod 的叠加层自动并入。
 *
 * <h2>二、角色如何从盒子自己浮出来（零硬编码、零特殊用例）</h2>
 * - 支撑：盒底贴近全体最低底面 —— 不管它叫腿、爪、轮子还是触手，它就是撑地的那部分。
 *   蛇整条身子贴地 → 全身都是支撑 → 砍尾巴仍能爬（正确）；长腿生物腿盒照样在最下面（正确）。
 * - 主体：体积最大的区域。
 * - 末端：【突出于自己邻居之外】的区域 —— 头突在邻居上方、手臂突在侧面、尾巴突在后方。
 *   用"突出"而不是"只挨着一个邻居"：后者对容差极敏感（头与手臂盒擦到一点就失效），
 *   而突出是稳定的形状事实。
 * - 中间：其余。
 *
 * <h2>三、诚实记录局限</h2>
 * 盒子是方的，弯曲的尾巴用一个方盒装会包住空气；匀质生物（史莱姆）本就只有一个区域，
 * 横切竖劈仍无法区分；角色是单值的，而蛇的身子同时是支撑又是主体。
 * 这三点不是本类能解决的，属已知边界（见上述档案）。
 *
 * 坐标空间：区域盒存在【实体脚底空间】（原点=脚底，坐标轴不含身体偏航），与 {@link 几何捕获器}
 * 粗筛所用空间一致。要画进世界须经 {@link #部件点转世界}。
 */
public final class 身体地图 {
    private 身体地图() {}

    /** 触地判定容差（格）：盒底与全体最低底面之差在此以内即视为撑地。 */
    private static final double 触地容差 = 0.10;

    /** 区域相邻容差（格）：模型相邻部件常严丝合缝或略有重叠，放宽一点吸收浮点误差。 */
    private static final double 邻接容差 = 0.05;

    /**
     * 共位合并阈值：两盒相交体积占【较小者】体积的比例超过此值，即视为同一解剖区域。
     * 叠加层（羊毛/衣服/盔甲）几乎完整包住本体部件，比例接近 1；
     * 真正相邻的两个部件（头与躯干）只在接缝处相交，比例很小。
     */
    private static final double 共位比例 = 0.5;

    /** 突出判定：某方向上超出邻居并集的深度，需达到本区域该轴尺寸的这个比例。 */
    private static final double 突出比例 = 0.2;

    /** 突出判定的绝对下限（格）：避免极小部件因尺寸小而被浮点噪声判成突出。 */
    private static final double 突出下限 = 0.02;

    /** 一个区域在身体里担的角色（由盒子的位置与大小推导，不读名字）。 */
    public enum 角色 {
        支撑, 主体, 末端, 中间
    }

    /**
     * 一个区域 = 一处解剖位置（可能由多个共位的模型部件合并而成）。
     *
     * @param 部件名     代表名（成员中体积最大者），仅作标识，语义不从它来
     * @param 有几何父名 代表部件沿模型树向上最近的有几何祖先；顶级为 null
     * @param 盒         本区域全部成员顶点在实体脚底空间的轴对齐包围盒（并集）
     * @param 体积       盒体积（格³）
     * @param 成员s      合并进本区域的全部部件名（含叠加层部件）
     */
    public record 区域(String 部件名, String 有几何父名, AABB 盒, double 体积, List<String> 成员s) {}

    /**
     * 一具身体的地图。
     *
     * @param 区域s     全部区域（已共位合并）
     * @param 角色表    代表名 → 角色
     * @param 相邻表    代表名 → 与它相邻的代表名集合
     * @param 全体最低  所有盒底的最小值（脚底空间）
     * @param 全体最高  所有盒顶的最大值
     * @param 总体积    所有区域盒体积之和（用于算某块占全身多少）
     */
    public record 地图(List<区域> 区域s,
                      Map<String, 角色> 角色表,
                      Map<String, List<String>> 相邻表,
                      double 全体最低,
                      double 全体最高,
                      double 总体积) {

        public 角色 取角色(String 部件名) {
            return 角色表.getOrDefault(部件名, 角色.中间);
        }

        /** 某区域体积占全身的比例。 */
        public double 占比(区域 区) {
            return 总体积 > 1.0e-9 ? 区.体积() / 总体积 : 0.0;
        }
    }

    /** entityId → 该实体的身体地图（同种生物模型相同，但姿态不同，故按实体存）。 */
    private static final Map<Integer, 地图> 地图表 = new ConcurrentHashMap<>();

    /**
     * 构建（或刷新）某实体的身体地图。
     *
     * @param entityId       实体网络ID
     * @param 顶级部件       模型全部顶级部件（主模型 + 各层模型）
     * @param 名字映射       部件实例 → 唯一名（与切割/渲染共用同一份权威映射）
     * @param 渲染器静态矩阵 渲染链捕获的静态变换（部件根空间 → 实体脚底空间）
     */
    public static void 构建(int entityId, Collection<ModelPart> 顶级部件,
                           IdentityHashMap<ModelPart, String> 名字映射,
                           Matrix4f 渲染器静态矩阵) {
        if (顶级部件 == null || 名字映射 == null || 渲染器静态矩阵 == null) {
            return;
        }
        List<区域> 原始 = new ArrayList<>();
        Matrix4f 基矩阵 = new Matrix4f(渲染器静态矩阵);
        for (ModelPart 顶级 : 顶级部件) {
            递归收集(顶级, 基矩阵, 名字映射, null, 原始);
        }
        if (原始.isEmpty()) {
            地图表.remove(entityId);
            return;
        }
        地图表.put(entityId, 推导角色(合并共位(原始)));
    }

    /** 取某实体的身体地图；未构建过时返回 null。 */
    public static 地图 获取(int entityId) {
        return 地图表.get(entityId);
    }

    /** 清除某实体的地图（实体移除/破坏恢复时）。 */
    public static void 清除(int entityId) {
        地图表.remove(entityId);
    }

    /** 清除全部（客户端断开连接时）。 */
    public static void 清除全部() {
        地图表.clear();
    }

    /**
     * 把一个【实体脚底空间】的点转到世界坐标。
     *
     * 旋转量取自渲染链本身而非猜测：{@link 残缺渲染上下文} 捕获静态变换时用的关系是
     * {@code B = A0 · R_y(180°−yaw) · X}，其中 X 把部件空间送到脚底空间。
     * 故脚底空间 → 世界方向就是同一个 {@code R_y(180°−yaw)}，yaw 取身体偏航的渲染插值
     * （与渲染器同一口径）。
     *
     * @param 点          脚底空间坐标
     * @param 实体        该实体
     * @param partialTick 渲染插值系数
     * @return 世界坐标
     */
    public static Vec3 部件点转世界(Vec3 点, LivingEntity 实体, float partialTick) {
        float yaw = net.minecraft.util.Mth.rotLerp(partialTick, 实体.yBodyRotO, 实体.yBodyRot);
        double 弧度 = Math.toRadians(180.0 - yaw);
        double cos = Math.cos(弧度), sin = Math.sin(弧度);
        double x = 点.x * cos + 点.z * sin;
        double z = -点.x * sin + 点.z * cos;
        double px = net.minecraft.util.Mth.lerp(partialTick, 实体.xOld, 实体.getX());
        double py = net.minecraft.util.Mth.lerp(partialTick, 实体.yOld, 实体.getY());
        double pz = net.minecraft.util.Mth.lerp(partialTick, 实体.zOld, 实体.getZ());
        return new Vec3(px + x, py + 点.y, pz + z);
    }

    // ==================== 内部：收集 ====================

    /** 深度优先遍历模型树，把每个"有自身几何"的部件记成一个原始区域。 */
    private static void 递归收集(ModelPart 部件, Matrix4f 父累积,
                                IdentityHashMap<ModelPart, String> 名字映射,
                                String 有几何父名, List<区域> 区域s) {
        Matrix4f 本累积 = new Matrix4f(父累积);
        部件空间换算器.应用当前姿态(本累积, 部件);

        String 部件名 = 名字映射.get(部件);
        String 传下父名 = 有几何父名;
        if (部件名 != null) {
            List<残缺多边形> 原始 = 模型部件读取器.读取自身多边形(部件);
            if (!原始.isEmpty()) {
                传下父名 = 部件名;
                AABB 盒 = 算盒(原始, 本累积);
                区域s.add(new 区域(部件名, 有几何父名, 盒, 体积(盒), List.of(部件名)));
            }
        }
        for (ModelPart 子 : 模型部件读取器.读取子部件(部件).values()) {
            递归收集(子, 本累积, 名字映射, 传下父名, 区域s);
        }
    }

    /** 一组多边形在实体脚底空间的轴对齐包围盒。 */
    private static AABB 算盒(List<残缺多边形> 多边形s, Matrix4f 部件累积) {
        double minX = Double.POSITIVE_INFINITY, minY = Double.POSITIVE_INFINITY, minZ = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY, maxY = Double.NEGATIVE_INFINITY, maxZ = Double.NEGATIVE_INFINITY;
        for (残缺多边形 多边形 : 多边形s) {
            for (残缺顶点 顶 : 多边形.顶点列表) {
                Vec3 p = 部件空间换算器.部件点转实体空间(顶.x, 顶.y, 顶.z, 部件累积);
                minX = Math.min(minX, p.x); minY = Math.min(minY, p.y); minZ = Math.min(minZ, p.z);
                maxX = Math.max(maxX, p.x); maxY = Math.max(maxY, p.y); maxZ = Math.max(maxZ, p.z);
            }
        }
        return new AABB(minX, minY, minZ, maxX, maxY, maxZ);
    }

    private static double 体积(AABB 盒) {
        return Math.max(0.0, 盒.maxX - 盒.minX)
                * Math.max(0.0, 盒.maxY - 盒.minY)
                * Math.max(0.0, 盒.maxZ - 盒.minZ);
    }

    /** 两盒相交体积（不相交为 0）。 */
    private static double 相交体积(AABB a, AABB b) {
        double dx = Math.min(a.maxX, b.maxX) - Math.max(a.minX, b.minX);
        double dy = Math.min(a.maxY, b.maxY) - Math.max(a.minY, b.minY);
        double dz = Math.min(a.maxZ, b.maxZ) - Math.max(a.minZ, b.minZ);
        if (dx <= 0 || dy <= 0 || dz <= 0) {
            return 0.0;
        }
        return dx * dy * dz;
    }

    // ==================== 内部：共位合并 ====================

    /**
     * 把【几乎共位】的原始区域合并成一个解剖区域（叠加层并入本体，见类注释 §一）。
     *
     * 判据：相交体积 / 较小者体积 > {@link #共位比例}。纯几何，与"是不是层模型"无关。
     * 合并用并查集，故 A 包 B、B 包 C 这样的连锁（本体+羊毛+盔甲）会正确并成一个。
     */
    private static List<区域> 合并共位(List<区域> 原始) {
        int n = 原始.size();
        int[] 父 = new int[n];
        for (int i = 0; i < n; i++) {
            父[i] = i;
        }
        for (int i = 0; i < n; i++) {
            for (int j = i + 1; j < n; j++) {
                double 交 = 相交体积(原始.get(i).盒(), 原始.get(j).盒());
                if (交 <= 0.0) {
                    continue;
                }
                double 小 = Math.min(原始.get(i).体积(), 原始.get(j).体积());
                if (小 > 1.0e-12 && 交 / 小 > 共位比例) {
                    合并(父, i, j);
                }
            }
        }

        Map<Integer, List<区域>> 组 = new LinkedHashMap<>();
        for (int i = 0; i < n; i++) {
            组.computeIfAbsent(查找(父, i), k -> new ArrayList<>()).add(原始.get(i));
        }

        List<区域> 结果 = new ArrayList<>(组.size());
        for (List<区域> 成员 : 组.values()) {
            区域 代表 = 成员.get(0);
            AABB 并 = 代表.盒();
            List<String> 名单 = new ArrayList<>(成员.size());
            for (区域 区 : 成员) {
                并 = 并.minmax(区.盒());
                名单.add(区.部件名());
                if (区.体积() > 代表.体积()) {
                    代表 = 区;
                }
            }
            结果.add(new 区域(代表.部件名(), 代表.有几何父名(), 并, 体积(并), 名单));
        }
        return 结果;
    }

    private static int 查找(int[] 父, int i) {
        while (父[i] != i) {
            父[i] = 父[父[i]];
            i = 父[i];
        }
        return i;
    }

    private static void 合并(int[] 父, int a, int b) {
        int ra = 查找(父, a), rb = 查找(父, b);
        if (ra != rb) {
            父[ra] = rb;
        }
    }

    // ==================== 内部：角色推导 ====================

    /**
     * 由一组（已合并的）区域的位置与大小推导各自角色（规则见类注释 §二）。
     */
    private static 地图 推导角色(List<区域> 区域s) {
        double 全体最低 = Double.POSITIVE_INFINITY;
        double 全体最高 = Double.NEGATIVE_INFINITY;
        double 总体积 = 0.0;
        区域 最大者 = null;
        for (区域 区 : 区域s) {
            全体最低 = Math.min(全体最低, 区.盒().minY);
            全体最高 = Math.max(全体最高, 区.盒().maxY);
            总体积 += 区.体积();
            if (最大者 == null || 区.体积() > 最大者.体积()) {
                最大者 = 区;
            }
        }

        // 相邻表：盒相接/相交即相邻（几何邻接，不看名字、不看父子关系）。
        Map<String, List<String>> 相邻表 = new LinkedHashMap<>();
        for (区域 区 : 区域s) {
            相邻表.put(区.部件名(), new ArrayList<>());
        }
        for (int i = 0; i < 区域s.size(); i++) {
            for (int j = i + 1; j < 区域s.size(); j++) {
                区域 a = 区域s.get(i), b = 区域s.get(j);
                if (a.盒().inflate(邻接容差).intersects(b.盒())) {
                    相邻表.get(a.部件名()).add(b.部件名());
                    相邻表.get(b.部件名()).add(a.部件名());
                }
            }
        }

        Map<String, AABB> 盒表 = new HashMap<>();
        for (区域 区 : 区域s) {
            盒表.put(区.部件名(), 区.盒());
        }

        Map<String, 角色> 角色表 = new HashMap<>();
        for (区域 区 : 区域s) {
            角色 角;
            if (区.盒().minY <= 全体最低 + 触地容差) {
                角 = 角色.支撑;                                    // 撑地的那部分
            } else if (最大者 != null && 区.部件名().equals(最大者.部件名())) {
                角 = 角色.主体;                                    // 体积最大
            } else if (是否突出(区, 相邻表.get(区.部件名()), 盒表)) {
                角 = 角色.末端;                                    // 突出于邻居之外的突出物
            } else {
                角 = 角色.中间;
            }
            角色表.put(区.部件名(), 角);
        }
        return new 地图(区域s, 角色表, 相邻表, 全体最低, 全体最高, 总体积);
    }

    /**
     * 本区域是否【突出】于自己全部邻居的并集之外。
     *
     * 六个方向逐一比对：只要有一个方向超出邻居并集足够深，就是突出物
     * （头突在上、手臂突在侧、尾巴突在后）。无邻居的孤立区域直接算突出。
     *
     * 深度阈值取"本区域该轴尺寸的一定比例"而非固定值：大生物的头和小生物的头
     * 用同一条相对标准，故无需按物种调参。
     */
    private static boolean 是否突出(区域 区, List<String> 邻居s, Map<String, AABB> 盒表) {
        if (邻居s == null || 邻居s.isEmpty()) {
            return true;
        }
        AABB 并 = null;
        for (String 名 : 邻居s) {
            AABB b = 盒表.get(名);
            if (b == null) {
                continue;
            }
            并 = (并 == null) ? b : 并.minmax(b);
        }
        if (并 == null) {
            return true;
        }
        AABB 我 = 区.盒();
        return 超出(我.maxY - 并.maxY, 我.maxY - 我.minY)
                || 超出(并.minY - 我.minY, 我.maxY - 我.minY)
                || 超出(我.maxX - 并.maxX, 我.maxX - 我.minX)
                || 超出(并.minX - 我.minX, 我.maxX - 我.minX)
                || 超出(我.maxZ - 并.maxZ, 我.maxZ - 我.minZ)
                || 超出(并.minZ - 我.minZ, 我.maxZ - 我.minZ);
    }

    /** 某方向超出深度是否达标（相对本区域该轴尺寸，且不低于绝对下限）。 */
    private static boolean 超出(double 深度, double 本轴尺寸) {
        return 深度 > Math.max(突出下限, 本轴尺寸 * 突出比例);
    }
}
