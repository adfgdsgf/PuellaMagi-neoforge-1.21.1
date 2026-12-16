// 文件路径: src/main/java/com/v2t/puellamagi/kekkai/api/收束条件类型.java

package com.v2t.puellamagi.kekkai.api;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

/**
 * 一<b>种</b>收束条件：它的 ID，以及怎么从 NBT 把它读回来。
 *
 * <h2>为什么需要这一层，而不是让条件自己带一个静态读取方法</h2>
 * 反序列化时手里只有一个字符串 ID 和一包参数，<b>还没有实例</b>——
 * 无法调任何实例方法。而 Java 的接口静态方法不参与多态，
 * 也就没法"按 ID 找到对应类的静态方法"。
 *
 * <p>故必须有一个可以放进 Map 的<b>值</b>来代表"某一种条件"，本类就是它。
 * 注册表存的是 ID → 本类型，读档时查表拿到类型，再由它造出实例。</p>
 *
 * <h2>为什么把 ID 和读取函数绑在同一个对象里</h2>
 * 若注册表分成两张表（ID→读取函数、条件→ID），那两张表可能不一致：
 * 写入时用了 A 的 ID，读取时却走了 B 的函数，读出来的参数结构对不上，
 * 而 NBT 的 {@code getXxx} 对缺失键<b>返回默认值而不报错</b>——
 * 症状是"重启后所有条件的参数都变成 0"，且完全静默。
 *
 * <p>绑在一起则"这个 ID 对应哪个读取函数"只有一处定义。</p>
 *
 * @param ID       注册 ID。会被写进存档，发布后不可改名
 * @param 从NBT读取 把一包参数还原成条件；<b>读不出来时返回 {@code null}</b>
 *                  （调用方跳过该条，理由见 {@code 收束判据#从NBT读取}）
 */
public record 收束条件类型(ResourceLocation ID,
                           Function<CompoundTag, @Nullable I收束条件> 从NBT读取) {
}
