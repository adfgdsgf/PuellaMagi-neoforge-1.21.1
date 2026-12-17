// 文件路径: src/main/java/com/v2t/puellamagi/client/destruction/几何捕获器.java

package com.v2t.puellamagi.client.destruction;

import com.v2t.puellamagi.api.destruction.破坏切面;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * 几何捕获器——「切，只切一次」的落地处（客户端核心，重建步骤3）
 *
 * 职责：给定一个模型的全部顶级部件 + 该实体当前的全部破坏切面，
 * 递归遍历整棵模型树，对【每个被切面真正扫到的部件】，
 * 在【该部件自己的本地空间】把所有相关切面各切一次（方案B：各部件独立精细裁剪），
 * 把定型后的多边形写进 {@link 残缺网格缓存}。之后渲染层每帧只搬不切。
 *
 * 命名唯一权威（步骤4关键）：
 * - 每个部件存网格用的「部件名」全部向传入的 {@code 名字映射} 查（由 {@link 模型部件映射器} 统一产出）。
 *   渲染层 compile 反查网格时也查同一个映射 → 存/查名字绝对一致，杜绝"切了却搬不出来"。
 *
 * 为什么这样不飘（设计 §5）：
 * - 切发生在「收到切面那一刻」，在「部件本地空间」，只用 initialPose 静止姿态换算，
 *   全程不含摄像机、不含动画 → 没有重算 = 没有飘。
 * - 残缺网格活在部件本地空间，部件怎么动，MC 自动把姿态矩阵套上去，残缺自动跟随（活体跟随）。
 *
 * 方案B（跨关节切口，设计 §6）：每个部件独立处理所有切面、各自沿真实刀口斜切、各自存网格，
 * 切口横跨多部件时各块都按真实刀口切，保留刀口真实形态；代价是大幅动作时接缝可能轻微错开。
 *
 * 渲染器静态变换（如 LivingEntityRenderer 的 scale/translate）由 {@link 残缺渲染上下文}
 * 在渲染链上捕获后传入（不再硬编码猜测，任意 mod 渲染器自动正确）；
 * 每条切面再按自身 {@code 存储偏航} 旋入部件空间——切面焊死在命中那一刻的身体朝向上。
 */
public final class 几何捕获器 {
    private 几何捕获器() {}

    /** 顶点落在切面覆盖盒内的容差（实体本地空间，方块单位），略放宽避免边界漏切。 */
    private static final double 覆盖容差 = 0.02;

    /**
     * 对某实体执行一次几何捕获（脏时由渲染层调用一次，捕获完清脏）。
     *
     * @param entityId     实体网络ID
     * @param 顶级部件     模型的全部顶级部件（人形模型平铺、层级模型为单 root，都适配）
     * @param 名字映射     部件实例 → 部件名 的唯一权威映射（与渲染层 compile 共用）
     * @param 切面列表     该实体当前全部破坏切面（实体本地空间）
     * @param 渲染器静态矩阵 渲染器施加在模型上的静态变换（捕获自渲染链，部件根空间 → 无偏航脚底空间）
     */
    public static void 捕获(int entityId, Collection<ModelPart> 顶级部件,
                            IdentityHashMap<ModelPart, String> 名字映射,
                            List<破坏切面> 切面列表,
                            Matrix4f 渲染器静态矩阵) {
        if (顶级部件 == null || 名字映射 == null || 切面列表 == null || 切面列表.isEmpty()) {
            return;
        }
        Matrix4f 基矩阵 = new Matrix4f(渲染器静态矩阵);
        // 身体地图：这具身体由哪些区域组成、各担什么角色（阶段4判定的地基）。
        // 与切割同一时刻、同一份映射、同一个空间构建 —— 判定与视觉看到的是同一具身体。
        身体地图.构建(entityId, 顶级部件, 名字映射, 渲染器静态矩阵);
        List<掉落件推导器.部件命运> 命运收集 = new ArrayList<>();
        for (ModelPart 顶级 : 顶级部件) {
            递归捕获(entityId, 顶级, 基矩阵, 名字映射, 切面列表, null, 命运收集);
        }

        // 阶段2/3：按切面分组推导掉落件（模型树连通性），并物化（C2S 请求服务端生成残肢实体）。
        Map<Integer, List<掉落件推导器.部件命运>> 按切面 = new HashMap<>();
        for (掉落件推导器.部件命运 命运 : 命运收集) {
            按切面.computeIfAbsent(命运.cutId(), k -> new ArrayList<>()).add(命运);
        }
        for (Map.Entry<Integer, List<掉落件推导器.部件命运>> 项 : 按切面.entrySet()) {
            // 掉落【只由新切面驱动】：一条切面一生只掉落一次。
            //
            // 为什么必须以"切面是否处理过"为闸门，而不是以"掉落件签名"去重（历史缺陷的根修）：
            // 本方法每次标脏都对【全部切面】重跑一遍（活体的定型网格必须含所有刀口，这是必需的）。
            // 于是旧切面的掉落件会被反复推导出来。签名去重看似能挡住，实则挡不住——
            // 掉落件分组用到 碎块盒（几何邻接判据），而碎块盒由【当前动画姿态】算出：
            // 目标动一下，同一条旧切面的分组就可能裂成/合成不同的件 → 签名变了 → 重新物化，
            // 掉出一块带着【第一刀切口】的旧碎块。闸门放在"切面"这个不变量上，此路彻底封死。
            if (!已处理切面.add(entityId + ":" + 项.getKey())) {
                continue;
            }
            for (掉落件推导器.掉落件 件 : 掉落件推导器.推导(项.getValue())) {
                请求物化(entityId, 件, 切面列表);
            }
        }
    }

    /** 已产出过掉落件的 "entityId:cutId"（客户端会话内；掉落只由新切面驱动）。 */
    private static final java.util.Set<String> 已处理切面 = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** 忘掉某实体的切面处理记录（该实体移除/破坏恢复时；恢复后再砍应重新产生掉落）。 */
    public static void 清除实体(int entityId) {
        String 前缀 = entityId + ":";
        已处理切面.removeIf(键 -> 键.startsWith(前缀));
    }

    /** 忘掉全部（客户端断开连接时）。 */
    public static void 清除全部() {
        已处理切面.clear();
    }

    /**
     * 对一个掉落件发起物化请求（阶段3：服务端实体——可扩展正路）。
     * 初速度沿该切面的丢弃侧（= 法线反方向），由切面的存储空间法线按存储偏航转回世界方向。
     *
     * @param entityId 被切生物的网络ID
     * @param 件       掉落件
     * @param 切面列表 该实体全部破坏切面（取对应 cutId 的法线与偏航）
     */
    private static void 请求物化(int entityId, 掉落件推导器.掉落件 件, List<破坏切面> 切面列表) {
        破坏切面 切面 = null;
        for (破坏切面 候 : 切面列表) {
            if (候.cutId() == 件.cutId()) {
                切面 = 候;
                break;
            }
        }
        if (切面 == null) {
            return;
        }
        // 存储空间法线（指向保留侧）→ 世界方向（换算封装在破坏切面内）→ 丢弃侧 = 反方向。
        net.minecraft.world.phys.Vec3 初速度 =
                切面.存储向量转世界(切面.本地平面法线()).scale(-0.35).add(0, 0.15, 0);

        com.v2t.puellamagi.foundation.network.网络工具.发送到服务端(
                new com.v2t.puellamagi.core.network.packets.c2s.残肢物化请求包(
                        entityId, 件.cutId(), 件.部件名s(), 初速度));
    }

    /**
     * 深度优先遍历模型树，逐部件切一次。
     *
     * @param entityId   实体网络ID
     * @param 部件       本部件
     * @param 父累积     父级累积矩阵（部件本地空间 → 实体脚底空间）
     * @param 名字映射   部件实例 → 部件名 的唯一权威映射
     * @param 切面列表   全部破坏切面
     */
    private static void 递归捕获(int entityId, ModelPart 部件, Matrix4f 父累积,
                                  IdentityHashMap<ModelPart, String> 名字映射,
                                  List<破坏切面> 切面列表,
                                  String 有几何父名,
                                  List<掉落件推导器.部件命运> 命运收集) {
        // 本部件累积矩阵 = 父累积 ∘ 本部件【当前动画姿态】（伤口焊到刀真实碰到的材质位置）。
        Matrix4f 本累积 = new Matrix4f(父累积);
        部件空间换算器.应用当前姿态(本累积, 部件);

        // 部件名向唯一权威映射查（与渲染层 compile 共用，保证存/查一致）。
        String 部件名 = 名字映射.get(部件);
        // 传给子部件的"有几何父"：本部件若有自身几何，子部件以它为准；否则沿用父的。
        String 传下父名 = 有几何父名;
        if (部件名 != null) {
            // 处理本部件自身几何（不含子部件）。
            List<残缺多边形> 原始 = 模型部件读取器.读取自身多边形(部件);
            if (!原始.isEmpty()) {
                传下父名 = 部件名;
                部件切割结果 结果 = 切一次(原始, 本累积, 切面列表, entityId, 部件名);
                if (结果.定型网格 != null) {
                    残缺网格缓存.设置部件网格(entityId, 部件名, 结果.定型网格);
                }
                // 丢弃侧碎块：残肢实体渲染的唯一几何来源（"刀真正切下来的那块"）。
                Map<Integer, AABB> 碎块盒表 = new HashMap<>();
                for (切面碎块 碎 : 结果.各切面碎块) {
                    残肢碎块缓存.设置(entityId, 碎.cutId, 部件名, 碎.网格);
                    碎块盒表.put(碎.cutId, 碎.实体空间盒);
                }
                // 收集部件命运（掉落件推导的输入）：按切面逐一登记分类。
                for (切面命运 命运 : 结果.各切面命运) {
                    if (命运.完全丢弃 || 命运.被剖) {
                        命运收集.add(new 掉落件推导器.部件命运(
                                命运.cutId, 部件名, 有几何父名, 命运.完全丢弃, 命运.被剖,
                                碎块盒表.get(命运.cutId)));
                    }
                }
            }
        }

        // 递归子部件（子部件以本累积为父，继续累积）。
        Map<String, ModelPart> 子部件 = 模型部件读取器.读取子部件(部件);
        for (ModelPart 子 : 子部件.values()) {
            递归捕获(entityId, 子, 本累积, 名字映射, 切面列表, 传下父名, 命运收集);
        }
    }

    /**
     * 一个部件的一次切割结果。
     *
     * @param 定型网格   被接管时的定型多边形（保留面 + 截面盖板）；未被接管时为 null
     * @param 各切面命运 各生效切面对本部件的分类（掉落件推导的输入）
     */
    private record 部件切割结果(List<残缺多边形> 定型网格, List<切面命运> 各切面命运,
                                List<切面碎块> 各切面碎块) {}

    /**
     * 一个部件在某一刀【丢弃侧】的碎块（残肢实体渲染用）。
     *
     * @param cutId      切割标识
     * @param 网格       丢弃侧碎块多边形（部件本地空间，含截面盖板）
     * @param 实体空间盒 该碎块在实体脚底空间的轴对齐盒（掉落件几何邻接分组用）
     */
    private record 切面碎块(int cutId, List<残缺多边形> 网格, AABB 实体空间盒) {}

    /**
     * 一个切面对一个部件的命运分类。
     *
     * @param cutId   切割标识
     * @param 完全丢弃 该切面把本部件几何全部切落（保留侧无残留）
     * @param 被剖     该切面剖开本部件（保留侧有残留）
     */
    private record 切面命运(int cutId, boolean 完全丢弃, boolean 被剖) {}

    /** 生效切面项：切面标识 + 部件本地空间的平面（法线指向保留侧）+ 平面方程。 */
    private record 生效切面项(int cutId, 部件空间换算器.部件空间平面 平面, float[] 平面方程) {}

    /**
     * 对单个部件的全部原始多边形，把相关切面各切一次，产出定型多边形（含截面盖板）与逐切面命运。
     *
     * @param 原始     本部件自身的原始多边形（部件本地空间）
     * @param 部件累积 本部件累积矩阵（部件本地空间 → 实体脚底空间）
     * @param 切面列表 全部破坏切面（实体本地空间）
     * @param entityId 实体网络ID（诊断用）
     * @param 部件名   本部件名（诊断用）
     * @return 部件切割结果；未被接管时 定型网格 为 null
     */
    private static 部件切割结果 切一次(List<残缺多边形> 原始, Matrix4f 部件累积,
                                            List<破坏切面> 切面列表, int entityId, String 部件名) {
        // —— 部件级粗筛（修复"只砍前面、背面完好"的根因）——
        // 覆盖盒的职责是「这次破坏扫到了哪个部件范围」的【部件级粗筛】，绝不是【面级精筛】。
        // 旧实现对每个面单独判"顶点是否在覆盖盒内"：薄刃覆盖盒在厚度方向很薄，
        // 一个 cube 的前面顶点落在盒内被切、背面顶点在盒外被漏 → 只剩前面、没砍断。
        // 正确：用"本部件实体空间包围盒 ∩ 切面覆盖盒"做 AABB 相交粗筛（比"顶点在盒内"鲁棒，
        // 能正确处理薄盒夹在厚 cube 中间、所有顶点都在盒外的情况）；
        // 一旦本部件被某切面扫到，该切面的【无限延伸平面】就对本部件【所有面】生效，
        // 由平面决定每个面切不切——背面随之被同一平面正确切断（砍断盒子，而非只砍前面）。
        AABB 部件包围盒 = 算部件实体空间包围盒(原始, 部件累积);

        // 每条切面各自记录命中瞬间的身体偏航：按该偏航把本部件旋进该切面的存储空间后
        // 再与覆盖盒求交、并把切面换算到部件本地空间（切面焊死在命中那一刻的身体朝向上）。
        List<生效切面项> 生效切面 = new ArrayList<>();
        for (破坏切面 切面 : 切面列表) {
            float 旋转角 = (float) Math.toRadians(180.0 - 2.0 * 切面.存储偏航());
            AABB 旋后包围盒 = 盒绕Y旋转(部件包围盒, 旋转角);
            if (!部件包围盒相交(旋后包围盒, 切面.本地覆盖())) {
                continue; // 本切面没扫到本部件。
            }
            Matrix4f 旋后累积 = new Matrix4f().rotateY(旋转角).mul(部件累积);
            部件空间换算器.部件空间平面 平面 = 部件空间换算器.切面转部件空间(切面, 旋后累积);
            生效切面.add(new 生效切面项(切面.cutId(), 平面, new float[]{
                    平面.本地法线().x, 平面.本地法线().y, 平面.本地法线().z, 平面.D()}));
        }
        if (生效切面.isEmpty()) {
            return new 部件切割结果(null, new ArrayList<>(), new ArrayList<>()); // 本部件没被任何切面扫到。
        }

        // —— 最终定型网格：逐面多平面裁剪，并按平面分列交点（供截面盖板）——
        boolean 受影响 = false;
        List<残缺多边形> 输出 = new ArrayList<>(原始.size());
        List<List<残缺顶点>> 各平面交点汇总 = new ArrayList<>(生效切面.size());
        for (int i = 0; i < 生效切面.size(); i++) {
            各平面交点汇总.add(new ArrayList<>());
        }

        for (残缺多边形 多边形 : 原始) {
            // 在本部件生效切面里，挑出真正改变本多边形的（不完全处于保留侧的）平面。
            List<float[]> 裁剪平面 = new ArrayList<>();
            List<Integer> 平面索引s = new ArrayList<>();
            for (int i = 0; i < 生效切面.size(); i++) {
                生效切面项 项 = 生效切面.get(i);
                if (完全在保留侧(多边形, 项.平面)) {
                    continue; // 整面都在保留侧 → 此平面不改变本多边形。
                }
                裁剪平面.add(项.平面方程);
                平面索引s.add(i);
            }

            if (裁剪平面.isEmpty()) {
                输出.add(多边形); // 本多边形不被任何生效平面改变 → 原样保留。
                continue;
            }

            受影响 = true;
            残缺裁剪工具.分平面裁剪结果 结果 =
                    残缺裁剪工具.多平面裁剪并收集分平面交点(多边形.顶点列表, 裁剪平面);
            if (结果.保留顶点.size() >= 3) {
                输出.add(new 残缺多边形(结果.保留顶点, 多边形.法线));
            }
            // 保留顶点 < 3：本多边形被整面切掉，不加入输出（部件被破坏的一侧消失）。
            for (int k = 0; k < 平面索引s.size(); k++) {
                各平面交点汇总.get(平面索引s.get(k)).addAll(结果.各平面交点.get(k));
            }
        }

        if (!受影响) {
            return new 部件切割结果(null, new ArrayList<>(), new ArrayList<>()); // 被扫到但无面改变 → 不接管。
        }

        // —— 截面盖板（阶段2）：逐平面构建轮廓 → 用后续平面裁剪 → 贴回切口 ——
        for (int i = 0; i < 生效切面.size(); i++) {
            生效切面项 项 = 生效切面.get(i);
            残缺多边形 盖板 = 截面盖板生成器.构建盖板(各平面交点汇总.get(i), 项.平面.本地法线());
            if (盖板 == null) {
                continue;
            }
            List<残缺顶点> 盖板顶点 = new ArrayList<>(盖板.顶点列表);
            boolean 有效 = true;
            // 盖板只存在于后续平面的保留侧：依次用后续平面裁剪。
            for (int j = i + 1; j < 生效切面.size() && 有效; j++) {
                float[] 后平面 = 生效切面.get(j).平面方程;
                if (完全在保留侧(盖板顶点, 后平面)) {
                    continue;
                }
                残缺裁剪工具.裁剪结果 剪 = 残缺裁剪工具.裁剪并收集交点(
                        盖板顶点,
                        new org.joml.Vector3f(后平面[0], 后平面[1], 后平面[2]),
                        后平面[3]);
                if (剪.保留顶点.size() < 3) {
                    有效 = false;
                    break;
                }
                盖板顶点 = 剪.保留顶点;
            }
            if (有效 && 盖板顶点.size() >= 3) {
                输出.add(new 残缺多边形(盖板顶点, 盖板.法线));
            }
        }

        // —— 逐切面：命运分类（掉落件推导的输入）+ 丢弃侧碎块（残肢渲染的几何来源）——
        // 碎块 = 本平面丢弃侧 ∩ 各【前序】平面保留侧：多刀切同一部件时，
        // 每块几何归属"最早把它切下来的那一刀"，不会被两把刀重复认领。
        List<切面命运> 命运列表 = new ArrayList<>(生效切面.size());
        List<切面碎块> 碎块列表 = new ArrayList<>(生效切面.size());
        for (int i = 0; i < 生效切面.size(); i++) {
            生效切面项 项 = 生效切面.get(i);
            boolean 有保留面 = false;
            boolean 有被切面 = false;

            // 前序平面的保留侧（本刀之前仍连在身上的区域）——命运分类与碎块共用同一条约束，
            // 保证"谁掉下来"和"掉下来的是哪块几何"永远一致。
            List<float[]> 前序保留s = new ArrayList<>();
            for (int j = 0; j < i; j++) {
                前序保留s.add(生效切面.get(j).平面方程);
            }

            List<float[]> 碎块平面s = new ArrayList<>();
            碎块平面s.add(new float[]{-项.平面方程[0], -项.平面方程[1], -项.平面方程[2], -项.平面方程[3]});
            碎块平面s.addAll(前序保留s);
            List<残缺多边形> 碎块面s = new ArrayList<>();
            List<残缺顶点> 碎块交点 = new ArrayList<>();

            for (残缺多边形 多边形 : 原始) {
                // 本刀只认领"上一刀之后还连在身上"的几何：先用全部前序平面的保留侧过一遍。
                // 已经被前面某刀切落的面，与本刀无关——既不算保留、也不算被切。
                // 少了这道约束就会出现：羊已被腰斩，再砍它下半身，却又爆出一个上半身
                // （上半身在本刀平面的保留侧之外，被本刀重新认领成掉落件）。
                List<残缺顶点> 存活 = 多边形.顶点列表;
                if (!前序保留s.isEmpty()) {
                    存活 = 残缺裁剪工具.多平面裁剪并收集分平面交点(存活, 前序保留s).保留顶点;
                    if (存活.size() < 3) {
                        continue;
                    }
                }
                if (完全在保留侧(存活, 项.平面方程)) {
                    有保留面 = true;
                } else {
                    有被切面 = true;
                    残缺裁剪工具.裁剪结果 剪 = 残缺裁剪工具.裁剪并收集交点(
                            存活, 项.平面.本地法线(), 项.平面.D());
                    if (剪.保留顶点.size() >= 3) {
                        有保留面 = true;
                    }
                }
                残缺裁剪工具.分平面裁剪结果 碎 =
                        残缺裁剪工具.多平面裁剪并收集分平面交点(多边形.顶点列表, 碎块平面s);
                if (碎.保留顶点.size() >= 3) {
                    碎块面s.add(new 残缺多边形(碎.保留顶点, 多边形.法线));
                }
                碎块交点.addAll(碎.各平面交点.get(0));
            }

            // 碎块的截面朝向与活体保留侧相反（同一刀口的两个面），法线取反。
            残缺多边形 碎块盖板 = 截面盖板生成器.构建盖板(
                    碎块交点, new Vector3f(项.平面.本地法线()).negate());
            if (碎块盖板 != null) {
                碎块面s.add(碎块盖板);
            }

            命运列表.add(new 切面命运(项.cutId, 有被切面 && !有保留面, 有被切面 && 有保留面));
            if (!碎块面s.isEmpty()) {
                碎块列表.add(new 切面碎块(项.cutId, 碎块面s, 算部件实体空间包围盒(碎块面s, 部件累积)));
            }
        }

        return new 部件切割结果(输出, 命运列表, 碎块列表);
    }

    /**
     * 算本部件全部多边形在【实体脚底空间】的轴对齐包围盒。
     * 顶点先正变换回实体空间，再取各轴极值。用于与切面覆盖盒做 AABB 相交粗筛。
     */
    private static AABB 算部件实体空间包围盒(List<残缺多边形> 原始, Matrix4f 部件累积) {
        double minX = Double.POSITIVE_INFINITY, minY = Double.POSITIVE_INFINITY, minZ = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY, maxY = Double.NEGATIVE_INFINITY, maxZ = Double.NEGATIVE_INFINITY;
        for (残缺多边形 多边形 : 原始) {
            for (残缺顶点 顶 : 多边形.顶点列表) {
                Vec3 实体点 = 部件空间换算器.部件点转实体空间(顶.x, 顶.y, 顶.z, 部件累积);
                minX = Math.min(minX, 实体点.x);
                minY = Math.min(minY, 实体点.y);
                minZ = Math.min(minZ, 实体点.z);
                maxX = Math.max(maxX, 实体点.x);
                maxY = Math.max(maxY, 实体点.y);
                maxZ = Math.max(maxZ, 实体点.z);
            }
        }
        return new AABB(minX, minY, minZ, maxX, maxY, maxZ);
    }

    /**
     * 把一个轴对齐盒绕 Y 轴旋转后重建轴对齐盒（取 8 角点旋转后的极值）。
     * 用于把"无偏航空间"里的部件包围盒旋进某切面的存储空间，与覆盖盒对齐比较。
     *
     * @param 盒    待旋转的轴对齐盒
     * @param 弧度 绕 Y 旋转角（与切面 存储偏航 的换算由调用方给出）
     * @return 旋转后的轴对齐盒
     */
    private static AABB 盒绕Y旋转(AABB 盒, float 弧度) {
        Matrix4f r = new Matrix4f().rotateY(弧度);
        double minX = Double.POSITIVE_INFINITY, minY = Double.POSITIVE_INFINITY, minZ = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY, maxY = Double.NEGATIVE_INFINITY, maxZ = Double.NEGATIVE_INFINITY;
        double[] xs = {盒.minX, 盒.maxX};
        double[] ys = {盒.minY, 盒.maxY};
        double[] zs = {盒.minZ, 盒.maxZ};
        for (double x : xs) {
            for (double y : ys) {
                for (double z : zs) {
                    org.joml.Vector4f p = r.transform(new org.joml.Vector4f((float) x, (float) y, (float) z, 1.0f));
                    minX = Math.min(minX, p.x);
                    minY = Math.min(minY, p.y);
                    minZ = Math.min(minZ, p.z);
                    maxX = Math.max(maxX, p.x);
                    maxY = Math.max(maxY, p.y);
                    maxZ = Math.max(maxZ, p.z);
                }
            }
        }
        return new AABB(minX, minY, minZ, maxX, maxY, maxZ);
    }

    /**
     * 两个轴对齐包围盒是否相交（含覆盖容差放宽，避免边界擦碰漏判）。
     * 部件包围盒与切面覆盖盒任一轴不重叠即不相交。
     */
    private static boolean 部件包围盒相交(AABB 部件盒, AABB 覆盖盒) {
        return 部件盒.maxX + 覆盖容差 >= 覆盖盒.minX && 部件盒.minX - 覆盖容差 <= 覆盖盒.maxX
                && 部件盒.maxY + 覆盖容差 >= 覆盖盒.minY && 部件盒.minY - 覆盖容差 <= 覆盖盒.maxY
                && 部件盒.maxZ + 覆盖容差 >= 覆盖盒.minZ && 部件盒.minZ - 覆盖容差 <= 覆盖盒.maxZ;
    }

    /**
     * 多边形是否完全处于某平面的保留侧（所有顶点有符号距离 >= 0）。
     * 完全在保留侧的多边形不会被该平面改变，可跳过裁剪。
     */
    private static boolean 完全在保留侧(残缺多边形 多边形, 部件空间换算器.部件空间平面 平面) {
        Vector3f n = 平面.本地法线();
        float D = 平面.D();
        for (残缺顶点 顶 : 多边形.顶点列表) {
            float 距离 = n.x * 顶.x + n.y * 顶.y + n.z * 顶.z + D;
            if (距离 < 0) {
                return false;
            }
        }
        return true;
    }

    /** 顶点列表版：全部顶点是否在平面保留侧（盖板裁剪用）。 */
    private static boolean 完全在保留侧(List<残缺顶点> 顶点s, float[] 平面方程) {
        for (残缺顶点 顶 : 顶点s) {
            float 距离 = 平面方程[0] * 顶.x + 平面方程[1] * 顶.y + 平面方程[2] * 顶.z + 平面方程[3];
            if (距离 < 0) {
                return false;
            }
        }
        return true;
    }
}
