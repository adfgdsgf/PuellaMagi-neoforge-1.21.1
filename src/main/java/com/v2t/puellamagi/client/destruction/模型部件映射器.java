// 文件路径: src/main/java/com/v2t/puellamagi/client/destruction/模型部件映射器.java

package com.v2t.puellamagi.client.destruction;

import com.v2t.puellamagi.PuellaMagi;
import com.v2t.puellamagi.mixin.access.ModelPartAccessor;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * 模型部件映射器——为一个 {@link EntityModel} 产出「部件实例 → 全局唯一部件名」的权威映射（客户端，步骤4）
 *
 * 为什么需要它（步骤4三大难点之二：命名唯一权威）：
 * - {@code ModelPart.compile} 只认得自己这个部件实例，既不知道 entityId、也不知道自己叫什么名。
 * - 几何捕获器【存】定型网格用的部件名，和渲染层 compile 反查网格用的部件名，
 *   必须来自【同一个映射】，否则"存进去的名"和"查出来的名"对不上 = 切了却搬不出来。
 * - 本映射器是这个唯一权威：双方都向它查名字，保证存/查绝对一致。
 *
 * 名字生成（全局唯一，杜绝重名覆盖）：
 * - 顶级部件：用反射扫到的字段名（如人形模型的 head/body/left_arm…）。
 * - 子部件：父路径 + "/" + children 映射里的 key（如 "head/hat"），保证全局唯一。
 *
 * 适配两类模型（步骤4难点之三：人形无单一根）：
 * - {@code HumanoidModel} 等：head/body/臂/腿是平铺的 public ModelPart 字段 → 反射扫字段当顶级。
 * - {@code HierarchicalModel} 等：只有一个 root 字段 → 同样被反射扫到，作唯一顶级。
 * 二者统一为"反射扫该 model 所有 ModelPart 类型字段当顶级部件"，无需区分模型种类。
 *
 * 反射不靠 MC 字段名（dev/生产差异）：只按【字段类型 == ModelPart】筛选，规避混淆映射。
 *
 * 缓存：同种生物所有实例共享同一个 EntityModel 实例，按实例缓存映射结果，避免每帧反射扫描。
 * 资源重载会换新 model 实例，旧 key 自然不再被查（留极少量内存，断连时由 {@link #清除全部} 清）。
 *
 * 线程：客户端渲染线程访问；缓存首建用 synchronized 防并发。
 */
public final class 模型部件映射器 {
    private 模型部件映射器() {}

    /**
     * 一个模型的部件映射结果。
     *
     * @param 顶级部件 模型的全部顶级部件（喂给几何捕获器遍历入口）
     * @param 名字映射 部件实例 → 全局唯一部件名（存网格/查网格共用）
     */
    public record 映射结果(Collection<ModelPart> 顶级部件,
                          IdentityHashMap<ModelPart, String> 名字映射, Collection<ModelPart> 主体根, java.util.Set<String> 主体名) {
        public 映射结果(Collection<ModelPart> roots, IdentityHashMap<ModelPart, String> names) {
            this(roots,names,roots,java.util.Set.copyOf(names.values()));
        }
    }

    /** EntityModel 实例 → 其映射结果（按实例缓存，避免每帧反射）。 */
    private static final IdentityHashMap<EntityModel<?>, 映射结果> 缓存 = new IdentityHashMap<>();

    /**
     * 获取（必要时构建并缓存）某实体渲染的【组合部件映射】：
     * 主模型 + 全部渲染层模型（叠加层），层模型部件名加 "layer{i}/" 前缀防重名。
     *
     * 为什么必须合并（单一真相）：
     * 渲染层可能持有独立模型（如羊毛层 SheepFurModel），其部件不在主模型映射里——
     * 若不纳入同一张映射，切割器切不到层部件、compile 也查不到层网格，层会"各管各的"
     * 保持完整地盖在被切的身体上。合并后主模型与层模型共用同一套切割/渲染管线。
     *
     * @param 主模型 实体主模型（来自 LivingEntityRenderer.getModel()）
     * @param 层模型s 渲染层持有的独立模型列表（不含主模型自身）
     * @return 组合映射结果；主模型为 null 时返回空映射
     */
    public static 映射结果 获取组合映射(EntityModel<?> 主模型, List<EntityModel<?>> 层模型s) {
        if (主模型 == null) {
            return new 映射结果(new ArrayList<>(), new IdentityHashMap<>());
        }
        映射结果 已有 = 缓存.get(主模型);
        if (已有 != null) {
            return 已有;
        }
        synchronized (模型部件映射器.class) {
            已有 = 缓存.get(主模型);
            if (已有 != null) {
                return 已有;
            }
            映射结果 结果 = 构建组合(主模型, 层模型s);
            缓存.put(主模型, 结果);
            return 结果;
        }
    }

    /**
     * 按【渲染器】取组合映射——"哪些模型参与该实体渲染"的唯一入口。
     *
     * 为什么必须由渲染器决定（历史缺陷的根修）：本类缓存键是主模型实例，
     * 若一个调用方传 emptyList、另一个传真实层模型，先到者会把不完整的映射写进缓存，
     * 另一方随后拿到错的映射（羊毛/村民衣服等层部件名整片缺失）。
     * 统一从渲染器自身取层列表后，活体切割路径与残肢渲染路径必然拿到同一份映射。
     *
     * 层列表按【类型】反射定位（LivingEntityRenderer 自身声明的唯一 List 字段），
     * 不依赖字段名，dev(Mojmap) 与生产(SRG) 两端都可靠——与 模型部件读取器 同一手法。
     *
     * @param 渲染器 该实体的活体渲染器
     * @return 主模型 + 全部层模型的组合映射
     */
    public static 映射结果 获取渲染器映射(LivingEntityRenderer<?, ?> 渲染器) {
        if (渲染器 == null) {
            return new 映射结果(new ArrayList<>(), new IdentityHashMap<>());
        }
        List<EntityModel<?>> 层模型s = new ArrayList<>();
        for (Object 层 : 取层列表(渲染器)) {
            if (!(层 instanceof RenderLayer<?, ?> 渲染层)) {
                continue;
            }
            for (EntityModel<?> 层模型 : 收集层持有模型(渲染层)) {
                if (层模型 != null && 层模型 != 渲染器.getModel() && !层模型s.contains(层模型)) {
                    层模型s.add(层模型);
                }
            }
        }
        return 获取组合映射(渲染器.getModel(), 层模型s);
    }

    /** LivingEntityRenderer 的渲染层列表字段（按类型定位一次后缓存）。 */
    private static volatile Field 层字段;

    /** 取渲染器持有的渲染层列表（按类型反射 LivingEntityRenderer 自身声明的唯一 List 字段）。 */
    private static List<?> 取层列表(LivingEntityRenderer<?, ?> 渲染器) {
        try {
            if (层字段 == null) {
                synchronized (模型部件映射器.class) {
                    if (层字段 == null) {
                        for (Field f : LivingEntityRenderer.class.getDeclaredFields()) {
                            if (List.class.isAssignableFrom(f.getType())) {
                                f.setAccessible(true);
                                层字段 = f;
                                break;
                            }
                        }
                    }
                }
            }
            if (层字段 != null && 层字段.get(渲染器) instanceof List<?> 列表) {
                return 列表;
            }
        } catch (Throwable e) {
            PuellaMagi.LOGGER.error("[模型部件映射器] 取渲染层列表失败，层模型将不参与破坏", e);
        }
        return java.util.Collections.emptyList();
    }

    /** 清除全部缓存（客户端断开连接时）。 */
    public static void 清除全部() {
        synchronized (模型部件映射器.class) {
            缓存.clear();
        }
    }

    // ==================== 构建 ====================

    /**
     * 反射扫描主模型与全部层模型，产出【组合】映射：
     * 顶级部件 = 主模型顶级 + 各层模型顶级；层模型部件名带 "layer{i}/" 前缀。
     */
    private static 映射结果 构建组合(EntityModel<?> 主模型, List<EntityModel<?>> 层模型s) {
        List<ModelPart> 顶级部件 = new ArrayList<>();
        IdentityHashMap<ModelPart, String> 名字映射 = new IdentityHashMap<>();

        扫描登记(主模型, "", 顶级部件, 名字映射);
        var 主体根 = List.copyOf(顶级部件);
        var 主体名 = java.util.Set.copyOf(名字映射.values());
        int 层索引 = 0;
        if (层模型s != null) {
            for (EntityModel<?> 层模型 : 层模型s) {
                扫描登记(层模型, "layer" + 层索引 + "/", 顶级部件, 名字映射);
                层索引++;
            }
        }
        return new 映射结果(顶级部件, 名字映射, 主体根, 主体名);
    }

    /**
     * 收集一个渲染层对象自身持有的全部 EntityModel（含父类链，按类型反射定位）。
     *
     * 为什么在这里（模型知识的唯一归属）：哪些模型参与了某实体的渲染、要纳入切割，
     * 是本映射器的职责。注意 RenderLayer.getParentModel() 返回的是渲染器的父模型
     * （= 主模型），不是层自己的模型——所以必须反射扫描层对象自身的 EntityModel 字段。
     * 反射失败只影响层模型切割（叠加层），主模型照常。
     *
     * @param 层 渲染层实例
     * @return 该层自己持有的模型列表（不含渲染器父模型）
     */
    public static List<EntityModel<?>> 收集层持有模型(RenderLayer<?, ?> 层) {
        List<EntityModel<?>> 结果 = new ArrayList<>();
        try {
            Class<?> 类 = 层.getClass();
            while (类 != null && 类 != Object.class) {
                for (Field f : 类.getDeclaredFields()) {
                    if (EntityModel.class.isAssignableFrom(f.getType())) {
                        f.setAccessible(true);
                        Object 值 = f.get(层);
                        if (值 instanceof EntityModel<?> 模型 && !结果.contains(模型)) {
                            结果.add(模型);
                        }
                    }
                }
                类 = 类.getSuperclass();
            }
        } catch (Throwable e) {
            // 反射不可用：放弃层模型切割（主模型照常），不阻塞渲染。
        }
        return 结果;
    }

    /**
     * 反射扫描一个模型的所有 ModelPart 顶级字段，递归 children，登记进组合映射。
     *
     * @param 模型     待扫描的模型
     * @param 名字前缀 该模型部件名的前缀（主模型为空串，层模型为 "layer{i}/"）
     * @param 顶级部件 累积写入的顶级部件列表
     * @param 名字映射 累积写入的组合名字映射
     */
    private static void 扫描登记(EntityModel<?> 模型, String 名字前缀,
                                List<ModelPart> 顶级部件,
                                IdentityHashMap<ModelPart, String> 名字映射) {
        try {
            // 顶级部件 = 该 model 类（含父类链）所有 ModelPart 类型字段。
            Class<?> 类 = 模型.getClass();
            while (类 != null && 类 != Object.class) {
                for (Field f : 类.getDeclaredFields()) {
                    if (ModelPart.class.isAssignableFrom(f.getType())) {
                        f.setAccessible(true);
                        Object 值 = f.get(模型);
                        if (值 instanceof ModelPart 部件 && !名字映射.containsKey(部件)) {
                            顶级部件.add(部件);
                            登记(部件, 名字前缀 + f.getName(), 名字映射);
                        }
                    }
                }
                类 = 类.getSuperclass();
            }
        } catch (Throwable e) {
            PuellaMagi.LOGGER.error("[模型部件映射器] 反射扫描模型部件失败，该模型将不支持肢体破坏", e);
        }
    }

    /**
     * 递归登记一个部件及其全部子孙，名字用「父路径/子key」保证全局唯一。
     *
     * @param 部件     当前部件
     * @param 路径名   当前部件的全局唯一名字
     * @param 名字映射 累积写入的映射
     */
    private static void 登记(ModelPart 部件, String 路径名,
                            IdentityHashMap<ModelPart, String> 名字映射) {
        名字映射.put(部件, 路径名);
        Map<String, ModelPart> 子 = ((ModelPartAccessor) (Object) 部件).puella$getChildren();
        if (子 == null || 子.isEmpty()) {
            return;
        }
        for (Map.Entry<String, ModelPart> 项 : 子.entrySet()) {
            ModelPart 子部件 = 项.getValue();
            if (子部件 != null && !名字映射.containsKey(子部件)) {
                登记(子部件, 路径名 + "/" + 项.getKey(), 名字映射);
            }
        }
    }
}