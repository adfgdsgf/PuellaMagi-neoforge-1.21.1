package com.v2t.puellamagi.foundation.operation;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import java.util.Optional;
import java.util.function.Consumer;

/** 持久的是已经形成的结构。按键、当前帧、会话版本与支付回调不写进世界。 */
public interface 留存规则<C,S> extends 运用规则<C,S> {
    default boolean 已形成(S 状态) { return true; }
    void 写入(S 状态, FriendlyByteBuf 存档);
    /** 引用对象尚未加载时保留原记录，稍后再恢复。 */
    Optional<S> 读取(C 主体, FriendlyByteBuf 存档);
    /** 没有独立世界坐标的结构等待宿主返回，不让空区块为它常驻。 */
    void 位置(S 状态, Consumer<Vec3> 收集);
}
