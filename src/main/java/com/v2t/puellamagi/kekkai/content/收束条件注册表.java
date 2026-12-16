// 文件路径: src/main/java/com/v2t/puellamagi/kekkai/content/收束条件注册表.java

package com.v2t.puellamagi.kekkai.content;

import com.v2t.puellamagi.PuellaMagi;
import com.v2t.puellamagi.kekkai.api.收束条件类型;
import com.v2t.puellamagi.kekkai.api.collapse.存活状态条件;
import com.v2t.puellamagi.kekkai.api.collapse.持续时间条件;
import com.v2t.puellamagi.kekkai.api.collapse.离线状态条件;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Collections;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 类型 ID → {@link 收束条件类型} 的查表。<b>只在反序列化时用到</b>。
 *
 * <h2>为什么需要它</h2>
 * 存档里一条条件长这样：类型 ID + 一包参数。要把它变回对象，必须先由 ID 找到
 * "该用哪个读取函数"。这张表就是那次查找的唯一入口。
 *
 * <p>反过来，<b>构造</b>条件不需要经过本表：调用方直接
 * {@code new 持续时间条件(6000)} 就好。注册表只服务于"从字符串还原"这一个方向，
 * 这也是它比 {@code 结界模板注册表} 小得多的原因——那张表既管构造也管查询。</p>
 *
 * <h2>缺失时返回 null 而不是回落</h2>
 * 与 {@code 入口形态注册表} 的策略<b>相反</b>，理由是两者的回落后果不同：
 * 回落一个入口形态，最坏是"这个结界的进门方式变了"，人还进得去；
 * 而回落一个收束条件，得到的是一条<b>语义完全不同</b>的判据——
 * 例如把"展开者离线"读成"持续 0 秒"，结界当帧就自己收了。
 *
 * <p>故这里返回 {@code null}，由 {@code 收束判据#从NBT读取} 跳过那一条并记日志。
 * 跳过的后果是判据少一条，而"少一条"由持续时间那条兜底
 * （见 {@code 持续时间条件}：只有它一定会到）。</p>
 *
 * <h2>为什么用 ConcurrentHashMap</h2>
 * 写在模组初始化（主线程一次），读在服务端 tick 与读档两处。虽然目前都在
 * 服务端线程，但读档发生在 SavedData 加载期，那与 tick 不是同一条调用栈，
 * 且本项目的其他注册表已一律用它——保持一致比省几个字节重要。
 */
public final class 收束条件注册表 {

    private 收束条件注册表() {
        throw new UnsupportedOperationException("注册表类不可实例化");
    }

    private static final Map<ResourceLocation, 收束条件类型> 表 = new ConcurrentHashMap<>();

    /** 已警告过的缺失 ID。避免同一份坏存档每次读档都刷一屏。 */
    private static final Map<ResourceLocation, Boolean> 已警告 = new ConcurrentHashMap<>();

    public static void 注册(收束条件类型 类型) {
        收束条件类型 旧 = 表.put(类型.ID(), 类型);
        if (旧 != null) {
            PuellaMagi.LOGGER.warn("[结界] 收束条件类型 {} 被重复注册，后者生效", 类型.ID());
        }
    }

    /**
     * 按 ID 取类型。
     *
     * @return 类型；未注册时返回 {@code null}（理由见类注释）
     */
    @Nullable
    public static 收束条件类型 获取(@Nullable ResourceLocation id) {
        if (id == null) {
            return null;
        }
        收束条件类型 类型 = 表.get(id);
        if (类型 == null && 已警告.putIfAbsent(id, Boolean.TRUE) == null) {
            PuellaMagi.LOGGER.error("[结界] 收束条件类型 {} 未注册，该条判据被丢弃", id);
        }
        return 类型;
    }

    /** 全部已注册 ID（供命令补全与调试输出）。 */
    public static Collection<ResourceLocation> 获取全部ID() {
        return Collections.unmodifiableCollection(表.keySet());
    }

    /**
     * 注册内置三种。
     *
     * <p>这三种正对应"结界为什么会结束"的三类原因：时间到了、人死了、人离线了。
     * 后续新增的条件基本都是这三类的细化（"护盾破碎"是存活状态的变体，
     * "内部敌人全灭"是存活状态的组合），故它们同时也是实现新条件时的参照。</p>
     *
     * <p>注意这里<b>没有</b>扣费类条件：维持结界的代价（扣什么资源、扣多少、
     * 何时开始扣）属于技能层——技能按自己的节奏扣费，结界只收
     * "该不该收束"的纯查询。需要"付不起就收"时，由技能传一条纯查询的
     * 余额条件，或由技能直接调用收束。</p>
     */
    public static void 注册内置() {
        注册(持续时间条件.类型);
        注册(存活状态条件.类型);
        注册(离线状态条件.类型);
        PuellaMagi.LOGGER.info("[结界] 已注册 {} 种收束条件", 表.size());
    }
}
