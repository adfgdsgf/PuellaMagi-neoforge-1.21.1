// 文件路径: src/main/java/com/v2t/puellamagi/kekkai/api/收束判据.java

package com.v2t.puellamagi.kekkai.api;

import com.v2t.puellamagi.PuellaMagi;
import com.v2t.puellamagi.kekkai.content.收束条件注册表;
import com.v2t.puellamagi.kekkai.结界常量;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 一次展开的<b>收束判据</b>：若干条件 + 需要满足几条。
 *
 * <h2>为什么是「N 条中满足 M 条」而不是固定的 AND / OR</h2>
 * 需求原话是「具体数值是多少，需要达成几个都由调用方填入」。而 AND 与 OR
 * 恰好是这个模型的两端：{@code M = N} 就是 AND，{@code M = 1} 就是 OR。
 * 于是不需要引入布尔表达式树——那会带来嵌套、优先级、序列化递归三件事，
 * 而目前没有任何一个玩法需要「(A 或 B) 且 C」。
 *
 * <p>需要那种结构的那天，加一种<b>条件</b>（"子判据条件"）即可，
 * 不必改动本类：那正是把条件做成可注册接口的回报。</p>
 *
 * <h2>为什么全部条件都跑一遍，不做短路</h2>
 * 条件都是<b>纯查询</b>（见 {@link I收束条件}），短路与否不影响正确性。
 * 仍然跑完全部再比计数，是因为"满足几条"的语义不依赖条件在列表里的位置，
 * 而条件数是个位数，省下那几次判断没有任何可感知的收益。
 *
 * <h2>为什么它属于「这次展开」，而不是模板</h2>
 * 同一款结界可以被不同技能、不同等级用不同的收束规则开出来：一级技能持续 5 分钟，
 * 满级持续 15 分钟。若判据写在模板里，那就得为每一档复制一个模板，
 * 而模板本该只回答"这一款结界怎么运作"（多大、能不能挖、驻不驻留）。
 *
 * <p>判据是<b>调用方在展开那一刻的决定</b>，故它跟着 {@code 结界实例} 走。</p>
 *
 * @param 条件表     全部条件；<b>可以为空</b>（表示"只能手动收束"，见 {@link #永不}）
 * @param 所需满足数 需要同时满足几条才收束。构造时会被夹紧到 {@code [1, 条件表大小]}
 */
public record 收束判据(List<I收束条件> 条件表, int 所需满足数) {

    /**
     * 规范化构造。
     *
     * <h3>为什么要夹紧 {@code 所需满足数}</h3>
     * 它来自调用方，而两种越界都会产生<b>静默的错误行为</b>：
     * <ul>
     *   <li>{@code <= 0}：一条都不用满足 ⇒ 结界展开那一刻立刻收束</li>
     *   <li>{@code > 条件表大小}：永远凑不够 ⇒ 结界永不收束，正是本次要解决的问题</li>
     * </ul>
     * 两者都不会抛异常、也不会留下日志，故必须在入口处夹住。
     *
     * <p>条件表另存一份不可变副本：本对象要被长期持有并跨阶段反复读取，
     * 若沿用调用方传进来的那个 List，调用方之后往里加东西会<b>改变一个已展开
     * 结界的收束条件</b>——那种远距离修改极难追查。</p>
     */
    public 收束判据(List<I收束条件> 条件表, int 所需满足数) {
        this.条件表 = List.copyOf(条件表);
        this.所需满足数 = this.条件表.isEmpty()
                ? 0
                : Math.max(1, Math.min(所需满足数, this.条件表.size()));
    }

    /**
     * 「只能手动收束」——只能靠 {@code /kekkai collapse} 或 {@code dispose} 结束。
     *
     * <p>留给"我就是要它待在那儿别动"的场合，例如一处常驻的仪式场所。
     * <b>技能层不该用它</b>：那会把「战斗结界永久停在闭合、它占的那一格永远
     * 不被回收」这个问题原样带回来。</p>
     *
     * <p>注意 {@code /kekkai expand} 也<b>不</b>用它，走的是
     * {@code 结界管理器#默认判据()}——命令是验证自动收束的主要手段，
     * 若它开出来的结界永不收束，那条路径就永远测不到。</p>
     */
    public static 收束判据 永不() {
        return new 收束判据(Collections.emptyList(), 0);
    }

    /** 单条件的便捷构造（{@code M = N = 1}）。 */
    public static 收束判据 任一(List<I收束条件> 条件表) {
        return new 收束判据(条件表, 1);
    }

    public boolean 是否为空() {
        return 条件表.isEmpty();
    }

    /**
     * 此刻是否该收束。
     *
     * <p>条件是纯查询（见 {@link I收束条件}），本方法可以安全调用；
     * 服务端路径每 tick 调一次。想看判据内容请用 {@link #描述()}。</p>
     */
    public boolean 是否该收束(收束上下文 上下文) {
        if (条件表.isEmpty()) {
            return false;
        }
        int 已满足 = 0;
        // 不短路，理由见类注释
        for (I收束条件 条件 : 条件表) {
            if (条件.是否满足(上下文)) {
                已满足++;
            }
        }
        return 已满足 >= 所需满足数;
    }

    /** 给人看的一行，例如「满足 1/2：持续 300.0 秒 | 展开者死亡」。 */
    public String 描述() {
        if (条件表.isEmpty()) {
            return "仅手动收束";
        }
        return "满足 " + 所需满足数 + "/" + 条件表.size() + "："
                + 条件表.stream().map(I收束条件::描述).collect(Collectors.joining(" | "));
    }

    // ==================== 持久化 ====================

    /**
     * 写入 NBT。
     *
     * <p>类型 ID 由<b>本层</b>写，条件自己只写参数（见 {@link I收束条件#写入NBT}）。
     * 这样"类型标记放在哪个键"只有一处定义，而两处各写一份就可能不一致。</p>
     */
    public CompoundTag 写入NBT() {
        CompoundTag tag = new CompoundTag();
        ListTag 列表 = new ListTag();
        for (I收束条件 条件 : 条件表) {
            CompoundTag 项 = new CompoundTag();
            项.putString(结界常量.NBT_条件类型, 条件.获取类型ID().toString());
            条件.写入NBT(项);
            列表.add(项);
        }
        tag.put(结界常量.NBT_条件表, 列表);
        tag.putInt(结界常量.NBT_所需满足数, 所需满足数);
        return tag;
    }

    /**
     * 从 NBT 还原。
     *
     * <h3>坏条目跳过而不是整体失败</h3>
     * 一条读不出来（类型未注册、参数非法）就丢那一条，其余照读。理由是替代方案更糟：
     * 整体失败会得到一个<b>没有任何判据</b>的结界，也就是永不收束——
     * 而那正是本次要消灭的状态。跳过则最多让判据宽松一点，
     * 且持续时间那条一定会到（见 {@code 持续时间条件}）。
     *
     * <p>注意 {@code 所需满足数} 会被构造函数按<b>实际读到的条数</b>重新夹紧：
     * 原本"3 条里满足 2 条"若丢了一条，就变成"2 条里满足 2 条"。
     * 这比保留 2 更安全——保留原值在丢了两条时会变成"1 条里满足 2 条"，即永不收束。</p>
     */
    public static 收束判据 从NBT读取(CompoundTag tag) {
        ListTag 列表 = tag.getList(结界常量.NBT_条件表, Tag.TAG_COMPOUND);
        List<I收束条件> 条件表 = new ArrayList<>(列表.size());
        for (int i = 0; i < 列表.size(); i++) {
            CompoundTag 项 = 列表.getCompound(i);
            ResourceLocation 类型ID = ResourceLocation.tryParse(项.getString(结界常量.NBT_条件类型));
            收束条件类型 类型 = 收束条件注册表.获取(类型ID);
            if (类型 == null) {
                continue;
            }
            I收束条件 条件 = 类型.从NBT读取().apply(项);
            if (条件 == null) {
                PuellaMagi.LOGGER.error("[结界] 收束条件 {} 的参数无效，该条被丢弃", 类型ID);
                continue;
            }
            条件表.add(条件);
        }
        return new 收束判据(条件表, tag.getInt(结界常量.NBT_所需满足数));
    }
}
