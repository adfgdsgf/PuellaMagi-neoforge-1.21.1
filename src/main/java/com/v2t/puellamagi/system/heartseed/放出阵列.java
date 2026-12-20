package com.v2t.puellamagi.system.heartseed;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.phys.Vec3;
import java.util.List;

/** 星位是准星前方参考平面上的方向，不保存实体、命中坐标或客户端计算的威力。 */
public record 放出阵列(List<星位> 各点,放出节奏 节奏) {
    public 放出阵列(List<星位> 各点) {this(各点,放出节奏.默认);}
    public 放出阵列 改星位(List<星位> 新) {return new 放出阵列(新,节奏);}
    // 一次下发的各支会独立扫掠与干涉。只限制单次施放的工作量，不限制保存的作品数。
    public static final int 最大分支=32;
    public static final int 盘径=96,最大份数=64;
    private static final double 张角比例=Math.tan(Math.toRadians(30))/盘径;
    public static final 放出阵列 单发=new 放出阵列(List.of(new 星位(0,0,1)));

    public record 星位(int 右,int 上,int 份数) {
        public boolean 同向(星位 另) {return 右==另.右 && 上==另.上;}
        private static final Codec<Integer> 坐标=Codec.intRange(-盘径,盘径);
        private static final Codec<星位> 编码=RecordCodecBuilder.<星位>create(i->i.group(
                坐标.fieldOf("x").forGetter(星位::右),坐标.fieldOf("y").forGetter(星位::上),
                Codec.intRange(1,最大份数).fieldOf("weight").forGetter(星位::份数)
        ).apply(i,星位::new)).validate(v->v.右*v.右+v.上*v.上<=盘径*盘径
                ?DataResult.success(v):DataResult.error(()->"放出方向超出星盘"));
    }

    private static final Codec<List<星位>> 点列=星位.编码.listOf(1,最大分支);
    private static final Codec<放出阵列> 作品=RecordCodecBuilder.create(i->i.group(
            点列.fieldOf("stars").forGetter(放出阵列::各点),
            放出节奏.编码.fieldOf("flow").forGetter(放出阵列::节奏)
    ).apply(i,放出阵列::new));
    public static final Codec<放出阵列> 编码=Codec.withAlternative(作品,点列,放出阵列::new)
            .validate(v->v.有重合()?DataResult.error(()->"放出方向重合"):DataResult.success(v));

    public boolean 有重合() {
        for(int i=0;i<各点.size();i++) for(int j=0;j<i;j++)
            if(各点.get(i).同向(各点.get(j))) return true;
        return false;
    }
    public 放出阵列 {各点=List.copyOf(各点);}

    /** 与视线一同转动。仰望或俯视时仍以玩家偏航确定左右。 */
    public List<魔力弹道.分支> 分支(Vec3 前,float 偏航) {
        // 与原版视线使用同一套角度换算，再以实际视线正交化，防止竖直瞄准时翻转。
        var 水平=Vec3.directionFromRotation(0,偏航);
        var 上=new Vec3(-水平.z,0,水平.x).cross(前).normalize();
        var 右=前.cross(上).normalize();
        var 轴=前.normalize();
        return 各点.stream().map(点->{
            var 向=轴.add(右.scale(点.右*张角比例)).add(上.scale(点.上*张角比例));
            return new 魔力弹道.分支(向.normalize(),点.份数);
        }).toList();
    }
}
