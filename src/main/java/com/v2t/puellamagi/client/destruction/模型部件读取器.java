// 文件路径: src/main/java/com/v2t/puellamagi/client/destruction/模型部件读取器.java

package com.v2t.puellamagi.client.destruction;

import com.v2t.puellamagi.PuellaMagi;
import com.v2t.puellamagi.mixin.access.ModelPartAccessor;
import com.v2t.puellamagi.mixin.access.ModelPartVertexAccessor;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * 模型部件读取器——把 MC 的 ModelPart 几何读成本系统的中立数据（客户端）
 *
 * 职责单一：把一个 {@link ModelPart} 自身的几何（cubes → polygons → vertices）
 * 读成一组 {@link 残缺多边形}，并提供子部件遍历。
 * 不做任何裁剪/坐标换算——那是几何捕获器与换算器的事（各司其职）。
 *
 * 读取手段（混合，各取最可靠方式）：
 * - cubes / children：走 {@link ModelPartAccessor}（Mixin Accessor，AP 可解析、运行时自动处理混淆）。
 * - pos / u / v：走 {@link ModelPartVertexAccessor}（同上）。
 * - polygons / vertices / normal：走【反射】。原因——前两者是「元素类型为 MC 包私有内部类
 *   （Polygon / Vertex）的数组字段」，Mixin AP 无法解析其数组描述符的 SRG 映射（会报
 *   "Could not locate @Accessor target"）。反射这里【不靠字段名】，而是按「类里唯一的数组字段」
 *   定位（Cube 仅 polygons 一个数组字段、Polygon 仅 vertices 一个数组字段），
 *   从根上规避 dev(Mojmap) 与生产(SRG) 字段名差异，两端都可靠。
 *
 * 坐标与单位：
 * - MC 的 Vertex.pos 是【像素单位】（一个方块 = 16 像素）。本读取器统一 /16 转【方块单位】，
 *   与 initialPose 平移、破坏切面同单位，后续换算/裁剪全程方块单位，避免单位混用。
 * - 读出的顶点坐标处于【该部件自己的本地空间】（不含任何父级/动画/视角变换）。
 *
 * 线程：客户端渲染线程访问；反射 Field 懒加载用 synchronized 防并发首次初始化。
 */
public final class 模型部件读取器 {
    private 模型部件读取器() {}

    /** 像素 → 方块的换算系数（MC 模型固定 16 像素 = 1 方块）。 */
    private static final float 像素转方块 = 1.0f / 16.0f;

    // ==================== 反射字段缓存（按类型定位，不靠字段名） ====================

    /** ModelPart.Cube 的 polygons 字段（该类唯一的数组字段）。 */
    private static volatile Field cube_polygons字段;
    /** ModelPart.Polygon 的 vertices 字段（该类唯一的数组字段）。 */
    private static volatile Field polygon_vertices字段;
    /** ModelPart.Polygon 的 normal 字段（该类唯一的 Vector3f 字段）。 */
    private static volatile Field polygon_normal字段;
    /** 反射初始化是否已失败过（失败后不再重试，避免每帧刷异常日志）。 */
    private static volatile boolean 反射失败 = false;

    /**
     * 读取某部件【自身】的所有面（不含子部件），转成残缺多边形列表（部件本地空间，方块单位）。
     *
     * @param part 模型部件
     * @return 该部件自身的多边形列表；无 cube 或反射不可用时返回空列表
     */
    public static List<残缺多边形> 读取自身多边形(ModelPart part) {
        return 读取分块(part).stream().flatMap(List::stream).toList();
    }

    public static List<List<残缺多边形>> 读取分块(ModelPart part) {
        List<List<残缺多边形>> 结果 = new ArrayList<>();

        if (反射失败) {
            return 结果;
        }

        List<ModelPart.Cube> cubes = ((ModelPartAccessor) (Object) part).puella$getCubes();
        if (cubes == null || cubes.isEmpty()) {
            return 结果;
        }

        try {
            for (ModelPart.Cube cube : cubes) {
                确保Cube字段(cube.getClass());
                Object[] polygons = (Object[]) cube_polygons字段.get(cube);
                if (polygons == null) {
                    continue;
                }
                var faces = new ArrayList<残缺多边形>();
                结果.add(faces);
                for (Object 面 : polygons) {
                    if (面 == null) {
                        continue;
                    }
                    确保Polygon字段(面.getClass());
                    Object[] 顶点数组 = (Object[]) polygon_vertices字段.get(面);
                    Vector3f 法线源 = (Vector3f) polygon_normal字段.get(面);
                    if (顶点数组 == null) {
                        continue;
                    }
                    List<残缺顶点> 顶点列表 = new ArrayList<>(顶点数组.length);
                    for (Object 顶对象 : 顶点数组) {
                        if (顶对象 == null) {
                            continue;
                        }
                        // Vertex 包私有：强转 Mixin 注入的访问接口读 pos/u/v（这条链 AP 可解析）。
                        ModelPartVertexAccessor 顶 = (ModelPartVertexAccessor) 顶对象;
                        Vector3f pos = 顶.puella$getPos();
                        顶点列表.add(new 残缺顶点(
                                pos.x() * 像素转方块,
                                pos.y() * 像素转方块,
                                pos.z() * 像素转方块,
                                顶.puella$getU(),
                                顶.puella$getV()));
                    }
                    // 拷贝一份法线，避免共享 MC 内部对象。
                    Vector3f 法线 = (法线源 != null) ? new Vector3f(法线源) : new Vector3f(0, 0, 1);
                    faces.add(new 残缺多边形(顶点列表, 法线));
                }
            }
        } catch (Throwable e) {
            反射失败 = true;
            PuellaMagi.LOGGER.error("[模型部件读取器] 反射读取模型几何失败，本系统视觉将退化为不裁剪", e);
            return new ArrayList<>();
        }
        return 结果;
    }

    /**
     * 获取某部件的子部件映射（部件名 → 子部件），供几何捕获器递归遍历整棵模型树。
     *
     * @param part 模型部件
     * @return 子部件映射（只读）；无子部件时返回空 Map
     */
    public static Map<String, ModelPart> 读取子部件(ModelPart part) {
        Map<String, ModelPart> 子 = ((ModelPartAccessor) (Object) part).puella$getChildren();
        if (子 == null || 子.isEmpty()) {
            return Collections.emptyMap();
        }
        return 子;
    }

    // ==================== 反射字段定位（按类型，不靠字段名） ====================

    /** 确保 Cube 的 polygons 字段已解析（唯一数组字段）。 */
    private static void 确保Cube字段(Class<?> cube类) throws NoSuchFieldException {
        if (cube_polygons字段 != null) {
            return;
        }
        synchronized (模型部件读取器.class) {
            if (cube_polygons字段 == null) {
                cube_polygons字段 = 找唯一数组字段(cube类);
            }
        }
    }

    /** 确保 Polygon 的 vertices（唯一数组字段）与 normal（唯一 Vector3f 字段）已解析。 */
    private static void 确保Polygon字段(Class<?> polygon类) throws NoSuchFieldException {
        if (polygon_vertices字段 != null && polygon_normal字段 != null) {
            return;
        }
        synchronized (模型部件读取器.class) {
            if (polygon_vertices字段 == null) {
                polygon_vertices字段 = 找唯一数组字段(polygon类);
            }
            if (polygon_normal字段 == null) {
                polygon_normal字段 = 找唯一类型字段(polygon类, Vector3f.class);
            }
        }
    }

    /**
     * 在某类中找出【唯一的数组字段】并开放访问。
     * 用于规避 SRG/Mojmap 字段名差异：Cube 仅 polygons、Polygon 仅 vertices 是数组字段。
     */
    private static Field 找唯一数组字段(Class<?> 类) throws NoSuchFieldException {
        for (Field f : 类.getDeclaredFields()) {
            if (f.getType().isArray()) {
                f.setAccessible(true);
                return f;
            }
        }
        throw new NoSuchFieldException("未找到唯一数组字段: " + 类.getName());
    }

    /**
     * 在某类中找出【唯一指定类型的字段】并开放访问。
     * 用于按类型定位 normal（Polygon 中唯一 Vector3f 字段）。
     */
    private static Field 找唯一类型字段(Class<?> 类, Class<?> 目标类型) throws NoSuchFieldException {
        for (Field f : 类.getDeclaredFields()) {
            if (f.getType() == 目标类型) {
                f.setAccessible(true);
                return f;
            }
        }
        throw new NoSuchFieldException("未找到类型为 " + 目标类型.getSimpleName() + " 的字段: " + 类.getName());
    }
}
