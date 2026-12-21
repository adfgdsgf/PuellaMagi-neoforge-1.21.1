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
            .validate(v->v.超量()?DataResult.error(()->"每发弹道过多"):v.有重合()?DataResult.error(()->"放出方向重合"):DataResult.success(v));

    public int 弹道数() {return 各点.size()*节奏.每道弹数();}
    public boolean 超量() {return 弹道数()>最大分支;}

    public boolean 有重合() {
        for(int i=0;i<各点.size();i++) for(int j=0;j<i;j++)
            if(各点.get(i).同向(各点.get(j))) return true;
        return false;
    }
    public 放出阵列 {各点=List.copyOf(各点);}

    /** 星位只描述相对方向，服务器与画面分别使用施放时或渲染时的同一组基向量。 */
    public record 朝向(Vec3 前,Vec3 右,Vec3 上) {
        public static 朝向 取(Vec3 前,float 偏航) {
            var 水平=Vec3.directionFromRotation(0,偏航);
            var 上=new Vec3(-水平.z,0,水平.x).cross(前).normalize();
            return new 朝向(前.normalize(),前.cross(上).normalize(),上);
        }
        public Vec3 方向(int 横,int 纵) {
            return 前.add(右.scale(横*张角比例)).add(上.scale(纵*张角比例)).normalize();
        }
    }

    public List<魔力弹道.分支> 分支(Vec3 前,float 偏航) {
        var 基准=朝向.取(前,偏航);
        return 各点.stream().map(点->new 魔力弹道.分支(基准.方向(点.右,点.上),点.份数)).toList();
    }
}
