package com.v2t.puellamagi.system.heartseed;

import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.foundation.physics.有限推力;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

/** 服务端在取得飞行出力时提供运动参数。疾跑只改变基准推进份额。 */
public record 飞行供给(double 冲量, double 普通推进, double 疾跑推进) {
    public static final StreamCodec<FriendlyByteBuf, 飞行供给> 编码 = StreamCodec.of(
            (包, 值) -> { 包.writeDouble(值.冲量); 包.writeDouble(值.普通推进); 包.writeDouble(值.疾跑推进); },
            包 -> new 飞行供给(包.readDouble(), 包.readDouble(), 包.readDouble()));

    public static 飞行供给 读取() {
        return new 飞行供给(基础技能.飞行.标称出力(1) * 心之种配置.单位推力.get(),
                心之种配置.普通推进.get(), 心之种配置.疾跑推进.get());
    }

    public 有限推力 分配(boolean 加速, 飞行调配 方案) {
        return 方案.分配(冲量, 加速 ? 疾跑推进 : 普通推进, .12);
    }
}
