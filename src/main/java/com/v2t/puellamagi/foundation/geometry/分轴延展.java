package com.v2t.puellamagi.foundation.geometry;

import net.minecraft.world.phys.Vec3;
import java.util.Optional;

/** 平铺时用落笔面定方向。倾斜后滚轮只改仰角，拖动只改实际长度。 */
public final class 分轴延展 {
    private static final double 每格角度=15;
    private final 定面延展 基准;
    private Vec3 水平;
    private double 仰角,长度;
    private Vec3 上次视线;
    private Vec3 平移原点;
    private Vec3 平移基线;

    public 分轴延展(定面延展 基准) {this(基准,null);}

    public 分轴延展(定面延展 基准,Vec3 初向) {
        this.基准=基准;
        上次视线=初向==null?null:初向.normalize();
        var 初=基准.初始向量();
        水平=初.multiply(1,0,1).normalize();
        仰角=Math.toDegrees(Math.atan2(初.y,初.horizontalDistance()));
        长度=初.length();
    }

    /** 水平是倾转平面的基向量，越过竖直后，投影沿基向量的反方向。 */
    public Vec3 倾向() {return 轴(水平,仰角);}

    private static Vec3 轴(Vec3 基向,double 角) {
        double 弧=Math.toRadians(角);
        // 正交位置使用精确分量，避免很长的竖段留下水平残量。
        double 横=Math.abs(角%180)==90?0:Math.cos(弧);
        double 高=角%180==0?0:Math.sin(弧);
        return 基向.scale(横).add(0,高,0);
    }

    private boolean 平铺() {return 仰角%180==0;}

    private Vec3 当前前方(Vec3 眼,Vec3 视线) {
        var 前=基准.起点().subtract(眼).multiply(1,0,1).normalize();
        if(前.lengthSqr()==0) 前=视线.multiply(1,0,1).normalize();
        return 前.lengthSqr()>0?前:水平.reverse();
    }

    public Optional<Vec3> 更新(Vec3 眼,Vec3 方向,double 卷动,double 预算,碰撞场景 场景) {
        var 视线=方向.normalize();
        if(水平.lengthSqr()==0) {
            水平=视线.multiply(1,0,1).normalize();
            if(水平.lengthSqr()==0) 水平=new Vec3(0,0,1);
        }
        if(平铺()) {
            var 输入=基准.水平输入(眼,方向);
            if(输入.isEmpty() && 卷动==0 && 平移基线==null) return Optional.empty();
            输入.ifPresent(指向->{
                if(平移基线!=null) {
                    if(平移原点==null) 平移原点=指向;
                    指向=平移基线.add(指向.subtract(平移原点));
                }
                if(指向.lengthSqr()>1e-8) 水平=指向.normalize().scale(仰角==0?1:-1);
                长度=可达长度(倾向(),Math.min(指向.length(),预算),场景);
            });
        } else if(上次视线!=null) {
            var 轴=倾向();
            double 增量=沿轴拖动(轴,眼,上次视线,视线);
            if(增量!=0) 长度=可达长度(轴,Math.clamp(长度+增量,0,预算),场景);
        }
        上次视线=视线;
        if(卷动!=0 && Double.isFinite(卷动)) {
            double 之前=仰角;
            转动(卷动,当前前方(眼,视线),场景);
            if(之前!=仰角 && 平铺()) {
                // 抬头时原来的地面可能已不在视野内。恢复平铺时从当前实长接手。
                平移原点=基准.水平输入(眼,方向).orElse(null);
                平移基线=倾向().scale(长度);
            }
        }
        return Optional.of(倾向().scale(长度));
    }

    /** 以观察角的变化量换算拖距，避免拖过地平线时透视投影发散。 */
    private double 沿轴拖动(Vec3 轴,Vec3 眼,Vec3 前,Vec3 后) {
        if(前.equals(后)) return 0;
        double 前角=Math.atan2(前.cross(轴).length(),前.dot(轴));
        double 后角=Math.atan2(后.cross(轴).length(),后.dot(轴));
        return (前角-后角)*Math.max(基准.半径(),眼.distanceTo(基准.起点()));
    }

    /** 每次只走到下一个正交方向。即使一次收到多格或小数格，也不会跳过换向处。 */
    private void 转动(double 卷动,Vec3 前方,碰撞场景 场景) {
        double 每圈=360/每格角度;
        // 同方向转过完整一圈后，后续整圈在同一场景中重复相同路径。
        double 余=(Math.abs(卷动)%每圈+(Math.abs(卷动)>=每圈?每圈:0))*每格角度;
        double 符号=Math.signum(卷动);
        while(余>1e-8) {
            double 进度=符号*仰角;
            double 到界=(Math.floor(进度/90)+1)*90-进度;
            double 步=Math.min(余,Math.min(到界,每格角度));
            double 目标=仰角+符号*步;
            if(Math.abs(目标-Math.rint(目标/90)*90)<1e-8) 目标=Math.rint(目标/90)*90;
            // 竖直时没有水平方位，向前滚就从玩家这一侧向外翻。反滚则朝自己这一侧翻。
            var 基向=Math.abs(仰角)==90?前方.reverse():水平;
            if(!可转到(基向,目标,场景)) break;
            水平=基向;
            仰角=Math.IEEEremainder(目标,360);
            余-=步;
        }
    }

    private boolean 可转到(Vec3 基向,double 目标,碰撞场景 场景) {
        double 试长=Math.max(长度,基准.半径());
        int 段数=Math.max(1,(int)Math.ceil(试长*Math.toRadians(Math.abs(目标-仰角))/基准.半径()));
        for(int i=1;i<=段数;i++) {
            double 角=仰角+(目标-仰角)*i/段数;
            if(可达长度(轴(基向,角),试长,场景)+球形摆放.间隙<试长) return false;
        }
        return true;
    }

    private double 可达长度(Vec3 方向,double 长,碰撞场景 场景) {
        if(长<=0) return 0;
        var 起=基准.起点();
        var 到=起.add(方向.scale(长));
        var 实际=沿程扫掠.可达(场景,起,到,基准.半径());
        return 实际.equals(到)?长:起.distanceTo(实际);
    }
}
