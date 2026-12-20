package com.v2t.puellamagi.foundation.geometry;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.phys.Vec3;

/** 只描述想维持的相对位置。取哪个对象、外部输入、实际运动和碰撞由外层负责。 */
public record 相对布置(Vec3 落点, boolean 随位置, boolean 随方向, boolean 贴面) {
    public 相对布置(Vec3 落点, boolean 随位置, boolean 随方向) {
        this(落点,随位置,随方向,false);
    }

    private static final Codec<Vec3> 坐标 = Vec3.CODEC.validate(v ->
            Double.isFinite(v.lengthSqr()) ? DataResult.success(v) : DataResult.error(()->"无效空间坐标"));
    public static final Codec<相对布置> 编码 = RecordCodecBuilder.create(i->i.group(
            坐标.fieldOf("point").forGetter(相对布置::落点),
            Codec.BOOL.fieldOf("follow").forGetter(相对布置::随位置),
            Codec.BOOL.fieldOf("turn").forGetter(相对布置::随方向),
            Codec.BOOL.optionalFieldOf("surface",false).forGetter(相对布置::贴面)).apply(i,相对布置::new));

    public 空间参照 解析(空间参照 初始, 空间参照 当前) {
        var 方向=随方向 ? 当前 : 初始;
        var 位置=随位置 ? 当前 : 初始;
        return new 空间参照(位置.中心(),贴面 ? 位置.半轴() : 初始.半轴(),方向.偏航(),方向.俯仰());
    }

    public Vec3 局部(空间参照 参照) { return 参照.还原(落点); }
    /** 自由点指定球心。贴面点只指定方位，实际间距由参照边界和球体半径决定。 */
    public Vec3 目标偏移(空间参照 参照, double 半径) {
        var 向量=参照.转到世界(局部(参照));
        return 贴面 ? 球形摆放.贴面(向量,半径,参照.局部边界()) : 向量;
    }

    public Vec3 朝向(空间参照 参照,double 半径) {
        var 偏移=目标偏移(参照,半径);
        return 偏移.lengthSqr()>1e-16?偏移.scale(1/偏移.length()):参照.转到世界(new Vec3(0,0,1));
    }

    public Vec3 世界(空间参照 参照, double 半径) { return 参照.中心().add(目标偏移(参照,半径)); }
}
