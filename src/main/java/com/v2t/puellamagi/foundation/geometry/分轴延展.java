package com.v2t.puellamagi.foundation.geometry;

import net.minecraft.world.phys.Vec3;
import java.util.Optional;
import java.util.function.DoubleFunction;

/** 平铺时按落笔面拖动。倾斜后绕行改变方位，滚轮改变仰角，拖动改变长度。 */
public final class 分轴延展 {
    private static final double 每格角度=15;
    private final 定面延展 基准;
    private Vec3 水平;
    private double 仰角,长度;
    private Vec3 上次视线,上次前方;
    private double 相对方位;
    private Vec3 平移原点;
    private Vec3 平移基线;

    public 分轴延展(定面延展 基准) {this(基准,null);}

    public 分轴延展(定面延展 基准,Vec3 初向) {this(基准,初向,null);}

    public 分轴延展(定面延展 基准,Vec3 初向,Vec3 初眼) {
        this.基准=基准;
        上次视线=初向==null?null:初向.normalize();
        var 初=基准.初始向量();
        水平=初.multiply(1,0,1).normalize();
        仰角=Math.toDegrees(Math.atan2(初.y,初.horizontalDistance()));
        长度=初.length();
        if(初眼!=null) 记录方位(当前前方(初眼,初向));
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
        if(前.lengthSqr()==0 && 上次前方!=null) return 上次前方;
        if(前.lengthSqr()==0 && 视线!=null) 前=视线.multiply(1,0,1).normalize();
        return 前.lengthSqr()>0?前:水平.reverse();
    }

    /** 接手时保留原来相对玩家的偏角，避免斜着抓取时直接跳到正前方。 */
    private void 记录方位(Vec3 前方) {
        相对方位=方位差(前方,水平);
        上次前方=前方;
    }

    public boolean 发生绕行(Vec3 眼) {
        return !平铺() && Math.abs(仰角)!=90 && 上次前方!=null
                && 上次前方.distanceToSqr(当前前方(眼,上次视线))>1e-12;
    }

    private static double 方位差(Vec3 从,Vec3 到) {
        return Math.atan2(从.z*到.x-从.x*到.z,从.x*到.x+从.z*到.z);
    }

    private static Vec3 横转(Vec3 向量,double 弧) {
        double 正=Math.sin(弧),余=Math.cos(弧);
        return new Vec3(向量.x*余+向量.z*正,向量.y,向量.z*余-向量.x*正);
    }

    private void 绕行(Vec3 前方,碰撞场景 场景) {
        var 目标=横转(前方,相对方位);
        double 弧=方位差(水平,目标);
        if(Math.abs(弧)<1e-10 || Math.abs(仰角)==90) return;
        var 初=水平;
        double 比例=可转比例(倾向().horizontalDistance()*Math.abs(弧),
                t->轴(横转(初,弧*t),仰角),场景);
        水平=比例==1?目标:横转(初,弧*比例);
    }

    public Optional<Vec3> 更新(Vec3 眼,Vec3 方向,double 卷动,double 预算,碰撞场景 场景) {
        var 视线=方向.normalize();
        if(水平.lengthSqr()==0) {
            水平=视线.multiply(1,0,1).normalize();
            if(水平.lengthSqr()==0) 水平=new Vec3(0,0,1);
        }
        var 前方=当前前方(眼,视线);
        if(上次前方==null) 记录方位(前方);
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
        } else {
            绕行(前方,场景);
            if(上次视线!=null && !上次视线.equals(视线)) {
                // 绕行时视线也可以一起转。去掉两者共有的偏航，避免盯着固定端走一圈改变长度。
                double 走=方位差(上次前方,前方);
                double 随动=Math.clamp(方位差(上次视线,视线),Math.min(0,走),Math.max(0,走));
                double 增量=沿轴拖动(倾向(),眼,横转(上次视线,随动),视线);
                if(Math.abs(增量)>1e-10) 长度=可达长度(倾向(),Math.clamp(长度+增量,0,预算),场景);
            }
        }
        上次前方=前方;
        上次视线=视线;
        if(卷动!=0 && Double.isFinite(卷动)) {
            double 之前=仰角;
            转动(卷动,前方,场景);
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
            double 差=目标-仰角;
            if(可转比例(Math.abs(Math.toRadians(差)),t->轴(基向,仰角+差*t),场景)<1) break;
            水平=基向;
            if(平铺() || Math.abs(仰角)==90) 记录方位(前方);
            仰角=Math.IEEEremainder(目标,360);
            余-=步;
        }
    }

    /** 横转和俯仰共用扫掠。按最远端走过的弧长采样，每次都检查整段的厚度。 */
    private double 可转比例(double 单位弧长,DoubleFunction<Vec3> 方向,碰撞场景 场景) {
        double 试长=Math.max(长度,基准.半径());
        int 段数=Math.max(1,(int)Math.ceil(试长*单位弧长/基准.半径()));
        for(int i=1;i<=段数;i++) {
            if(可达长度(方向.apply((double)i/段数),试长,场景)+球形摆放.间隙<试长)
                return (double)(i-1)/段数;
        }
        return 1;
    }

    private double 可达长度(Vec3 方向,double 长,碰撞场景 场景) {
        if(长<=0) return 0;
        var 起=基准.起点();
        var 到=起.add(方向.scale(长));
        var 实际=沿程扫掠.可达(场景,起,到,基准.半径());
        return 实际.equals(到)?长:起.distanceTo(实际);
    }
}
