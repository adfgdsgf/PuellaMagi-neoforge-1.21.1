// 文件路径: src/main/java/com/v2t/puellamagi/client/destruction/掉落件推导器.java

package com.v2t.puellamagi.client.destruction;

import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 掉落件推导器——"哪些几何作为一个整体掉落"（通用肢体破坏系统，客户端，阶段2）
 *
 * 设计（见 plans/肢体布娃娃系统-设计.md §1，零登记、零硬编码部位表）：
 * - 每个被切面扫到的部件按几何分三种命运：完全丢弃（整件掉）、被剖（丢弃侧碎块掉）、未波及。
 * - 掉落几何合并成掉落件的判据【两条，缺一不可】：
 *   1) 模型树连通：父子部件之间若"有几何的最近祖先"也在丢弃侧，则同属一件
 *      （层级模型——多数 mod 生物——靠这条）。
 *   2) 几何邻接：两块丢弃侧碎块在实体空间的包围盒相接/相交则同属一件。
 *      原版人形模型（HumanoidModel 等）的 head/body/臂/腿是【平铺字段、彼此无父子关系】，
 *      只靠第 1 条永远合不起来——"砍脖子带下一小块身体，却只掉了头"就是这么来的。
 *      几何邻接不看名字、不看物种，只看刀切下来的碎块是否真的挨在一起，通用且不硬编码。
 *
 * 输入来自 几何捕获器 在切割过程中收集的【部件命运】（含碎块包围盒）；
 * 输出掉落件列表，供物化残肢实体使用。
 */
public final class 掉落件推导器 {
    private 掉落件推导器() {}

    /**
     * 几何邻接容差（方块单位）：模型相邻部件通常严丝合缝或略有重叠，
     * 放宽一点点吸收浮点误差与"刚好贴面"的情形。
     */
    private static final double 邻接容差 = 0.05;

    /**
     * 一个部件在一次切割中的命运（几何捕获器产出）。
     *
     * @param cutId      切割标识
     * @param 部件名     部件名（组合映射中的唯一名）
     * @param 有几何父名 沿模型树向上最近的【有自身几何】祖先的部件名；无则 null（顶级部件）
     * @param 完全丢弃   本部件全部几何落在丢弃侧（整件掉落）
     * @param 被剖       本部件被切面剖开（丢弃侧碎块掉落）
     * @param 碎块盒     本部件丢弃侧碎块在实体脚底空间的轴对齐盒（几何邻接判据）；无碎块时 null
     */
    public record 部件命运(int cutId, String 部件名, String 有几何父名,
                           boolean 完全丢弃, boolean 被剖, AABB 碎块盒) {}

    /**
     * 一个掉落件：一次切割中作为一个整体掉落的一组部件。
     *
     * @param cutId      切割标识
     * @param 部件名s    参与本掉落件的部件名（无序）
     * @param 含被剖部件 是否含被剖部件（含 = 该件只是部件的一部分，非整件掉落）
     */
    public record 掉落件(int cutId, List<String> 部件名s, boolean 含被剖部件) {}

    /**
     * 由一次切割的全部部件命运推导掉落件（并查集连通分组）。
     *
     * @param 命运列表 该 cutId 下被扫到的全部部件命运
     * @return 掉落件列表；无掉落则空列表
     */
    public static List<掉落件> 推导(List<部件命运> 命运列表) {
        List<掉落件> 结果 = new ArrayList<>();
        if (命运列表 == null || 命运列表.isEmpty()) {
            return 结果;
        }

        // —— 只对"有丢弃几何"的部件建集 ——
        List<部件命运> 丢弃项 = new ArrayList<>();
        Map<String, String> 父表 = new HashMap<>();
        Map<String, Boolean> 被剖表 = new HashMap<>();
        for (部件命运 命运 : 命运列表) {
            if (!命运.完全丢弃 && !命运.被剖) {
                continue;
            }
            丢弃项.add(命运);
            父表.putIfAbsent(命运.部件名, 命运.部件名);
            被剖表.put(命运.部件名, 命运.被剖);
        }
        if (丢弃项.isEmpty()) {
            return 结果;
        }

        // —— 判据1：模型树连通（与"有几何的最近祖先"同在丢弃侧则合并；组节点被该链自然跨过）——
        for (部件命运 命运 : 丢弃项) {
            String 父名 = 命运.有几何父名;
            if (父名 != null && 父表.containsKey(父名)) {
                合并(父表, 命运.部件名, 父名);
            }
        }

        // —— 判据2：几何邻接（碎块包围盒相接 → 同一块掉落物）——
        for (int i = 0; i < 丢弃项.size(); i++) {
            AABB 盒i = 丢弃项.get(i).碎块盒;
            if (盒i == null) {
                continue;
            }
            for (int j = i + 1; j < 丢弃项.size(); j++) {
                AABB 盒j = 丢弃项.get(j).碎块盒;
                if (盒j == null) {
                    continue;
                }
                if (盒i.inflate(邻接容差).intersects(盒j)) {
                    合并(父表, 丢弃项.get(i).部件名, 丢弃项.get(j).部件名);
                }
            }
        }

        // —— 按根分组 ——
        Map<String, List<String>> 根到成员 = new LinkedHashMap<>();
        for (String 名 : 父表.keySet()) {
            根到成员.computeIfAbsent(查找(父表, 名), k -> new ArrayList<>()).add(名);
        }
        int cutId = 命运列表.get(0).cutId;
        for (List<String> 成员 : 根到成员.values()) {
            boolean 含被剖 = false;
            for (String 名 : 成员) {
                if (被剖表.getOrDefault(名, false)) {
                    含被剖 = true;
                    break;
                }
            }
            结果.add(new 掉落件(cutId, 成员, 含被剖));
        }
        return 结果;
    }

    // ==================== 并查集 ====================

    private static String 查找(Map<String, String> 父表, String 名) {
        String 父 = 父表.get(名);
        if (!父.equals(名)) {
            父表.put(名, 查找(父表, 父));
        }
        return 父表.get(名);
    }

    private static void 合并(Map<String, String> 父表, String a, String b) {
        String 根a = 查找(父表, a);
        String 根b = 查找(父表, b);
        if (!根a.equals(根b)) {
            父表.put(根a, 根b);
        }
    }
}
