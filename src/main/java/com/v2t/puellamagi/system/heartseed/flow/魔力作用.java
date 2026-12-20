package com.v2t.puellamagi.system.heartseed.flow;

import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.system.magic.约束场;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import java.util.EnumSet;
import java.util.Set;

/** 每个放置物只保存一组作用。几何、所有权和供能沿用该放置物，重复添加不叠层。 */
public record 魔力作用(Set<种类> 各项) {
    public enum 种类 { 阻隔,施力,阻滞,约束,感应 }
    public static final 魔力作用 普通=单项(种类.阻隔);

    public 魔力作用 { 各项=Set.copyOf(各项); }
    public static 魔力作用 单项(种类 项) {return new 魔力作用(Set.of(项));}
    public boolean 有(种类 项) {return 各项.contains(项);}
    public boolean 实体化() {return 有(种类.阻隔);}
    public boolean 有施力或阻滞() {return 有(种类.施力)||有(种类.阻滞);}

    public 约束场 约束场() {
        if(!有(种类.约束)) return null;
        var 力=在场魔力团.推力(在场魔力团.原型.截面().份量());
        return new 约束场(力.每刻冲量(),力.巡航速度(),心之种配置.点约束半径.get());
    }

    public 魔力作用 调整(种类 项,boolean 添加) {
        if(有(项)==添加) return this;
        var 新=EnumSet.noneOf(种类.class);
        新.addAll(各项);
        if(添加) 新.add(项); else 新.remove(项);
        return new 魔力作用(新);
    }

    /** 一笔沿起点到末端，单点沿放置面的外法向。预览与施力都从原稿读取方向。 */
    public Vec3 方向(魔力造型 形,Vec3 法向) {
        if(!有(种类.施力)) return Vec3.ZERO;
        var 轴=形.截点().getLast().偏移();
        return (轴.lengthSqr()>0?轴:法向).normalize();
    }

    void 写入(FriendlyByteBuf b) {b.writeEnumSet(EnumSet.copyOf(各项),种类.class);}
    static 魔力作用 读入(FriendlyByteBuf b) {
        var 项=b.readEnumSet(种类.class);
        if(项.isEmpty()) throw new IllegalArgumentException("缺少魔力作用");
        return new 魔力作用(项);
    }
}
