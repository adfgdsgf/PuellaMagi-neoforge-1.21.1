package com.v2t.puellamagi.foundation.client.render;

import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 渲染类型工具 —— 把任意实体渲染类型换成「同贴图的半透明版」，并告知 alpha 是否生效
 *
 * <h3>为什么需要它（问题的物理本质）</h3>
 * <p>原版的「半透明」不是一个可以随手调的参数，而是<b>绑在渲染类型上的固定状态</b>：</p>
 * <ul>
 *   <li>玩家基础模型走 {@code entityTranslucent} 一类 → 混合模式开启 → 顶点 alpha 有效；</li>
 *   <li><b>盔甲、以及其它 mod 给玩家加的部件</b>（犄角/尾巴/饰品）多走 {@code entityCutoutNoCull} 一类
 *       → 其混合状态是 {@code NO_TRANSPARENCY}（直接 {@code disableBlend}），
 *       且着色器只做「alpha 低于阈值就整片丢弃」的二值判断 →
 *       <b>给它任何中间 alpha 都无效</b>，只能全显或全不显。</li>
 * </ul>
 * <p>所以要让「玩家身上任何东西，无论哪个 mod 加的」都半透明，唯一通用解是
 * <b>把该层的渲染类型整个换成半透明版</b>，而换的前提是知道它用的<b>贴图</b>。</p>
 *
 * <h3>为什么返回值要带「alpha 是否生效」（血的教训·第二次）</h3>
 * <p>曾经本类只返回渲染类型，由调用方用「返回的对象是否和传入的不是同一个」来判断要不要施加 alpha。
 * 结果<b>玩家身体不透明、只有手持物品半透明</b>。</p>
 *
 * <p>原因是那个判据是<b>替代判据</b>而非真判据：玩家基础模型的类型<b>本来就是</b>
 * {@code entityTranslucent}（{@code PlayerModel} 构造时就传的它），于是算出的候选与传入的是
 * <b>同一个对象</b>（原版按贴图做了记忆化），调用方据此以为「没换成」，便跳过了 alpha。
 * 而手持物品用的是 {@code itemEntityTranslucentCull}，候选与它不同，alpha 就施加了。</p>
 *
 * <p>教训：<b>「对象是否被换掉」和「alpha 是否生效」是两个不同的问题</b>，
 * 前者不能代表后者。故本类改为直接回答后者——由掌握判据的一方给出结论，
 * 而不是让调用方从间接线索里猜（符合禁硬编码原则：差异由返回值表达，调用方统一处理）。</p>
 *
 * <h3>为什么用「按类型反射」而不是 Mixin Accessor</h3>
 * <p>贴图藏在 {@code RenderType(CompositeRenderType).state → CompositeState.textureState
 * → TextureStateShard.cutoutTexture()} 这条链上，三层都不对外开放。
 * Mixin Accessor 需要<b>写死字段名</b>，而字段名在正式环境会被混淆成 SRG，
 * 写错就是「编译通过、运行崩」——本项目已在此类猜名上反复失败。</p>
 *
 * <p>本类改用<b>按类型查找</b>：「在这个类里找出类型是 X 的那个字段」。
 * 依据是一条确定的结构事实——<b>Forge 1.20.1 的类名不混淆</b>（沿用 Mojang 官方类名），
 * 只有字段名与方法名混淆。故「类型」是稳定的锚点，字段叫什么都无所谓。
 * 这不是碰运气，是把不稳定的锚点（名字）换成稳定的锚点（类型）。</p>
 *
 * <h3>性能</h3>
 * <p>反射只在<b>每个渲染类型第一次出现时</b>各跑一次，结果全程缓存
 * （原版+mod 的渲染类型总数是几十个量级，且渲染类型对象本身是全局复用的单例）。
 * 之后每帧只有一次 map 查表，无反射开销。</p>
 *
 * <h3>失败时的行为</h3>
 * <p>任何一层取不到（mod 自定义了非复合渲染类型、未来版本结构变动等），
 * 就返回「原类型 + alpha 无效」——该层保持不透明，其余层照常半透明。
 * 即优雅降级，绝不抛异常打断渲染。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class 渲染类型工具 {

    private static final Logger LOGGER = LoggerFactory.getLogger(渲染类型工具.class);

    /**
     * 半透明化的结论。
     *
     * @param 类型     应当实际使用的渲染类型（可能就是传入的那个）
     * @param alpha有效 该类型下写入顶点 alpha 是否真能产生半透明。
     *                 为 false 时调用方<b>不可</b>施加 alpha——那类类型做的是二值丢弃，
     *                 给低 alpha 的结果是该层<b>整片消失</b>，比保持不透明更糟。
     */
    public record 半透明结果(RenderType 类型, boolean alpha有效) {}

    /** 渲染类型 → 其半透明化结论。并发表：渲染线程之外也可能有预热调用，写入幂等。 */
    private static final Map<RenderType, 半透明结果> 结论缓存 = new ConcurrentHashMap<>();

    /** 「这个类里类型为 CompositeState 的字段」的缓存，避免每次遍历字段表 */
    private static Field 复合状态字段;

    /** 「CompositeState 里类型为 EmptyTextureStateShard 的字段」的缓存 */
    private static Field 贴图状态字段;

    /** {@code TextureStateShard.cutoutTexture()}（protected，需放开可见性） */
    private static Method 取贴图方法;

    /** 反射链是否已判定不可用（判定一次即止，避免每个类型都重试一遍失败路径） */
    private static boolean 反射已失败 = false;

    private 渲染类型工具() {}

    // ==================== 对外唯一入口 ====================

    /**
     * 求某渲染类型的半透明化结论。
     *
     * @param 原类型 任意渲染类型（基础模型/盔甲/手持物品/mod 部件皆可）
     * @return 结论；无法半透明化时为「原类型 + alpha 无效」
     */
    public static 半透明结果 求半透明版(RenderType 原类型) {
        if (原类型 == null) {
            return new 半透明结果(null, false);
        }
        return 结论缓存.computeIfAbsent(原类型, 渲染类型工具::计算结论);
    }

    // ==================== 内部实现 ====================

    /**
     * 实际推导：取出贴图 → 用贴图构造半透明实体渲染类型 → 校验顶点格式。
     *
     * <p>{@code entityTranslucent} 的混合状态为 {@code TRANSLUCENT_TRANSPARENCY}、
     * 着色器为普通 alpha 混合，故顶点 alpha 生效——这正是「盔甲不吃透明度」的解法。</p>
     *
     * <p>注意：当传入的类型<b>本来就是</b> {@code entityTranslucent} 时，候选与它是同一个对象。
     * 这是正常且期望的情形，结论仍是「alpha 有效」——这一点正是上一版判据错误的所在。</p>
     *
     * <h3>为什么必须校验顶点格式（血的教训·第一次）</h3>
     * <p>曾因缺这一步直接崩游戏：{@code IllegalStateException: Not filled all elements of the vertex}。</p>
     *
     * <p>原因是<b>「能提取到贴图」并不等于「可以换成实体类型」</b>——这是两件无关的事。
     * 实体名字标签的文字（{@code RenderType.text}）同样是复合类型、同样有贴图（字体图集），
     * 于是贴图提取<b>成功</b>，被换成了实体半透明类型。但两者<b>顶点格式不同</b>：</p>
     * <ul>
     *   <li>文字：位置 + 颜色 + UV + 光照</li>
     *   <li>实体：位置 + 颜色 + UV + <b>覆盖层</b> + 光照 + <b>法线</b></li>
     * </ul>
     * <p>字形按「文字格式」写完顶点即 {@code endVertex}，而缓冲区按「实体格式」校验，
     * 发现少填两项 → 抛异常崩溃。</p>
     *
     * <p>故此处加一条<b>通用正确性约束</b>：顶点格式不一致就不换。
     * 这不是给文字写特判——文字、线条、粒子、以及任何 mod 自定义的非实体格式类型
     * <b>全部自动放行</b>，无需逐个认识它们。判据是结构性的，不是枚举性的。</p>
     */
    private static 半透明结果 计算结论(RenderType 原类型) {
        半透明结果 结论 = 推导结论(原类型);
        记录一次(原类型, 结论);
        return 结论;
    }

    /**
     * 纯推导，不含日志（便于单独阅读判定逻辑）。
     */
    private static 半透明结果 推导结论(RenderType 原类型) {
        Optional<ResourceLocation> 贴图 = 提取贴图(原类型);
        if (贴图.isEmpty()) {
            // 取不到贴图：保持原类型且不许施加 alpha，不影响其它层
            return new 半透明结果(原类型, false);
        }

        RenderType 候选 = RenderType.entityTranslucent(贴图.get());

        // 顶点格式必须一致，否则写入方与缓冲区对不上 → 崩溃（见方法注释）
        if (!原类型.format().equals(候选.format())) {
            return new 半透明结果(原类型, false);
        }

        return new 半透明结果(候选, true);
    }

    /**
     * 每个渲染类型只记一行的诊断日志。
     *
     * <p>为什么留着它：本类的判定<b>无法从游戏画面反推</b>——「某个部件没了」这一个现象，
     * 可能是该层压根没经过本工具、也可能经过了但被判为不可半透明、也可能换成功了而问题在别处。
     * 三者的修法完全不同，靠猜必然做无用功（本功能已因此返工两轮）。</p>
     *
     * <p>成本可忽略：调用点在 {@code computeIfAbsent} 内，故每个渲染类型<b>全局只执行一次</b>，
     * 渲染类型总数是几十个量级，不是每帧开销。</p>
     */
    private static void 记录一次(RenderType 原类型, 半透明结果 结论) {
        LOGGER.debug("[虚影半透明] 原类型={} → 换成={} alpha有效={}",
                原类型, 结论.类型(), 结论.alpha有效());
    }

    /**
     * 沿 {@code RenderType → CompositeState → TextureStateShard → texture} 取出贴图。
     *
     * <p>三层全部按<b>类型</b>定位，不依赖任何字段名。</p>
     */
    private static Optional<ResourceLocation> 提取贴图(RenderType 原类型) {
        if (反射已失败) {
            return Optional.empty();
        }
        try {
            Object 复合状态 = 读取按类型匹配的字段(原类型, RenderType.CompositeState.class, () -> 复合状态字段, f -> 复合状态字段 = f);
            if (复合状态 == null) {
                // 非复合渲染类型（少见，如某些 mod 自定义类型）：不是错误，静默降级
                return Optional.empty();
            }

            Object 贴图状态 = 读取按类型匹配的字段(复合状态, RenderStateShard.EmptyTextureStateShard.class, () -> 贴图状态字段, f -> 贴图状态字段 = f);
            if (贴图状态 == null) {
                return Optional.empty();
            }

            if (取贴图方法 == null) {
                取贴图方法 = RenderStateShard.EmptyTextureStateShard.class.getDeclaredMethod("cutoutTexture");
                取贴图方法.setAccessible(true);
            }

            Object 结果 = 取贴图方法.invoke(贴图状态);
            if (结果 instanceof Optional<?> opt && opt.isPresent() && opt.get() instanceof ResourceLocation 路径) {
                return Optional.of(路径);
            }
            // 空贴图状态（NO_TEXTURE）：合法情形，无贴图可换
            return Optional.empty();

        } catch (Throwable t) {
            // 结构变动/安全限制等：整条链判定不可用，全部层退回不透明
            反射已失败 = true;
            LOGGER.warn("渲染类型工具：贴图提取链不可用，虚影的盔甲与mod部件将保持不透明", t);
            return Optional.empty();
        }
    }

    /**
     * 在 {@code 宿主} 的类里找出「类型可赋给 目标类型」的字段并读出其值。
     *
     * <p>字段引用经 {@code 取缓存/存缓存} 复用，故遍历只发生一次。</p>
     *
     * @param 宿主     被读取的对象
     * @param 目标类型 要找的字段类型（稳定锚点）
     * @param 取缓存   读出已缓存的字段引用
     * @param 存缓存   写入字段引用
     * @return 字段值；找不到该类型的字段时返回 null
     */
    private static Object 读取按类型匹配的字段(Object 宿主,
                                        Class<?> 目标类型,
                                        java.util.function.Supplier<Field> 取缓存,
                                        java.util.function.Consumer<Field> 存缓存) throws Exception {
        Field 字段 = 取缓存.get();

        // 缓存的字段可能属于另一个宿主类（如 mod 自定义渲染类型），需校验适用性
        if (字段 == null || !字段.getDeclaringClass().isInstance(宿主)) {
            字段 = 查找字段(宿主.getClass(), 目标类型);
            if (字段 == null) {
                return null;
            }
            字段.setAccessible(true);
            存缓存.accept(字段);
        }

        return 字段.get(宿主);
    }

    /**
     * 沿继承链逐层查找「类型可赋给 目标类型」的第一个字段。
     *
     * <p>逐层向上是必要的：{@code CompositeRenderType} 的字段可能声明在父类。</p>
     */
    private static Field 查找字段(Class<?> 起始类, Class<?> 目标类型) {
        for (Class<?> 当前 = 起始类; 当前 != null && 当前 != Object.class; 当前 = 当前.getSuperclass()) {
            for (Field f : 当前.getDeclaredFields()) {
                if (目标类型.isAssignableFrom(f.getType())) {
                    return f;
                }
            }
        }
        return null;
    }
}
