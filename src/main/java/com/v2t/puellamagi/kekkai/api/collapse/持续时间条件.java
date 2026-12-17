// 文件路径: src/main/java/com/v2t/puellamagi/kekkai/api/collapse/持续时间条件.java

package com.v2t.puellamagi.kekkai.api.collapse;

import com.v2t.puellamagi.kekkai.api.I收束条件;
import com.v2t.puellamagi.kekkai.api.收束上下文;
import com.v2t.puellamagi.kekkai.api.收束条件类型;
import com.v2t.puellamagi.kekkai.结界常量;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import com.v2t.puellamagi.foundation.data.资源工具;

/**
 * 「活够这么久就收」。
 *
 * <h2>为什么比的是 {@code 已存续} 而不是阶段计时</h2>
 * 结界的一生跨四个阶段，而{@linkplain com.v2t.puellamagi.kekkai.api.I结界#获取阶段起始时刻
 * 阶段起始时刻}每换一个阶段就被重置。拿它减出来的是"本阶段过了多久"，
 * 用它做存续判断的症状是<b>永远不满足</b>——展开走完计时清零，闭合从 0 重新开始数，
 * 而闭合期间没有任何阶段推进去重置它，于是它确实会涨上去……
 * 但只要中途有任何一次阶段变化（例如被别的逻辑推了一下），计时就归零重来。
 *
 * <p>{@code 已存续} 由 {@code 收束上下文} 从「这次展开的创建时刻」算出，跨阶段累计，
 * 不受阶段推进影响。这也是为什么 {@code 结界实例} 要单独存一个创建时刻
 * （见 {@code 结界常量#NBT_创建时刻}）。</p>
 *
 * <h2>它是唯一「一定会到」的条件</h2>
 * 其余条件都可能永远不满足：拥有者一直不死、资源一直够用、里面的人一直不出去。
 * 只有时间必然流逝。故默认判据里<b>必须</b>有它，否则「战斗结界永久留在存档里」
 * 这个问题只是从一种形式换成另一种形式。
 *
 * @param 存续上限 多少 tick 之后满足（20 tick = 1 秒）
 */
public record 持续时间条件(int 存续上限) implements I收束条件 {

    public static final ResourceLocation 类型ID = 资源工具.本mod("lifetime");

    /**
     * 本类型。
     *
     * <p>读取时对缺失键取到 0——而 0 意味着<b>立刻满足</b>，即结界一展开就收束。
     * 这不是可接受的兜底，故显式判掉：读到非正值返回 {@code null}，
     * 让调用方跳过这一条（跳过的后果是"这个结界少了一条收束条件"，
     * 比"所有结界一展开就消失"容易诊断得多）。</p>
     */
    public static final 收束条件类型 类型 = new 收束条件类型(类型ID, tag -> {
        int 上限 = tag.getInt(结界常量.NBT_存续上限);
        return 上限 > 0 ? new 持续时间条件(上限) : null;
    });

    @Override
    public 收束条件类型 获取类型() {
        return 类型;
    }

    @Override
    public boolean 是否满足(收束上下文 上下文) {
        return 上下文.已存续() >= 存续上限;
    }

    @Override
    public void 写入NBT(CompoundTag tag) {
        tag.putInt(结界常量.NBT_存续上限, 存续上限);
    }

    @Override
    public String 描述() {
        return "持续 " + 求秒数文本() + " 秒";
    }

    /**
     * 秒数（一位小数）。
     *
     * <p>用 tick 报给人看会逼每个读日志的人心算除以 20，而那是<b>每次</b>都要做的
     * 一步转换——放在这里做一次。</p>
     */
    private String 求秒数文本() {
        return String.format("%.1f", 存续上限 / 20.0D);
    }
}
