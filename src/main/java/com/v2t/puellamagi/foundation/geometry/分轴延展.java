package com.v2t.puellamagi.foundation.geometry;

import net.minecraft.world.phys.Vec3;
import java.util.Optional;
import java.util.function.DoubleFunction;

/** 伸缩、转向互斥。每刻都更新拖动参照，切换时不补算上一种操作的位移。 */
public final class 分轴延展 {
    private static final double 每格角度=15;
    private final 定面延展 基准;
    private Vec3 水平;
    private double 仰角,长度;
    private Vec3 上次视线,上次眼位;
    private boolean 起笔中;

    public 分轴延展(定面延展 基准) {this(基准,null);}

    public 分轴延展(定面延展 基准,Vec3 初向) {this(基准,初向,null);}

    public 分轴延展(定面延展 基准,Vec3 初向,Vec3 初眼) {
        this.基准=基准;
        上次眼位=初眼;
        上次视线=初向==null?null:初向.normalize();
        var 初=基准.初始向量();
        水平=初.multiply(1,0,1).normalize();
        仰角=Math.toDegrees(Math.atan2(初.y,初.horizontalDistance()));
        长度=初.length();
        起笔中=长度==0;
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

    /** 参照活动端自己的运动范围。背景的地面、墙面不参与瞄准，仍参与转动碰撞。 */
    public Vec3 对准(Vec3 眼,Vec3 方向,double 卷动,碰撞场景 场景) {
        var 视线=方向.normalize();
        boolean 拖动=上次视线==null || 上次视线.distanceToSqr(视线)>1e-16;
        采样(眼,视线,卷动,场景);
        if(基准.成段(长度)) 起笔中=false;
        var 端=倾向().scale(长度);
        if(!拖动 || 端.horizontalDistance()==0) return 端;
        // 贴面起笔时准星抓的是表面触点，重新选取时抓的是魔力本身。
        var 支点=平铺() && 基准.平面().贴面()?基准.平面().原点():基准.起点();
        var 圆心=支点.add(0,端.y,0);
        var 瞄准=new 端点瞄准(圆心.subtract(眼),视线,端.multiply(1,0,1));
        double 转角=瞄准.转角();
        if(转角==0) return 端;
        var 初=水平;
        double 比例=可转比例(倾向().horizontalDistance()*Math.abs(转角),
                t->轴(端点瞄准.横转(初,转角*t),仰角),场景);
        水平=端点瞄准.横转(初,转角*比例).normalize();
        return 倾向().scale(长度);
    }

    public Optional<Vec3> 更新(Vec3 眼,Vec3 方向,double 卷动,double 预算,碰撞场景 场景) {
        return 更新(眼,方向,卷动,预算,场景,false);
    }

    public Optional<Vec3> 更新(Vec3 眼,Vec3 方向,double 卷动,double 预算,碰撞场景 场景,boolean 主动走位) {
        var 视线=方向.normalize();
        boolean 走位=主动走位 && 上次眼位!=null && 上次眼位.distanceToSqr(眼)>1e-12;
        boolean 跟看=走位 && (卷动!=0 || !起笔中 && 看住支点(眼,视线));
        if(!跟看 && 平铺()) {
            if(上次视线!=null) {
                平面伸缩(基准.水平拖距(眼,上次视线,视线),预算,场景);
            } else {
                var 落点=基准.水平输入(眼,视线);
                if(落点.isPresent()) 平面伸缩(落点.get().subtract(基准.初始向量()),预算,场景);
                else if(卷动==0) {
                    采样(眼,视线,卷动,场景);
                    return Optional.empty();
                }
            }
        } else if(!跟看 && 上次视线!=null) {
            伸缩(纵拖(眼,视线),预算,场景);
        }
        采样(眼,视线,卷动,场景);
        return Optional.of(倾向().scale(长度));
    }

    /** 围着固定端换站位时允许一直看住它。离开起点后，按着移动键也能主动拖。 */
    private boolean 看住支点(Vec3 眼,Vec3 视线) {
        var 相对=基准.起点().subtract(眼);
        return 相对.dot(视线)>0 && 相对.cross(视线).lengthSqr()<=基准.半径()*基准.半径();
    }

    private void 采样(Vec3 眼,Vec3 视线,double 卷动,碰撞场景 场景) {
        上次眼位=眼;
        上次视线=视线;
        if(水平.lengthSqr()==0) {
            水平=视线.multiply(1,0,1).normalize();
            if(水平.lengthSqr()==0) 水平=new Vec3(0,0,1);
        }
        if(卷动!=0 && Double.isFinite(卷动)) 转动(卷动,当前前方(眼,视线),场景);
    }

    private void 平面伸缩(Vec3 位移,double 预算,碰撞场景 场景) {
        if(位移.lengthSqr()<1e-20) return;
        if(!起笔中) {
            伸缩(位移.dot(倾向()),预算,场景);
            return;
        }
        // 手势还在起点的体积内时，方向来自整段净位移。受阻后只留下实际走到的位置。
        var 净=倾向().scale(长度).add(位移);
        double 距=净.length();
        if(距>1e-10) 水平=净.scale((仰角==0?1:-1)/距);
        长度=可达长度(倾向(),Math.min(距,预算),场景);
        if(长度>=基准.半径()) 起笔中=false;
    }

    private void 伸缩(double 增量,double 预算,碰撞场景 场景) {
        if(Math.abs(增量)<=1e-10) return;
        长度=可达长度(倾向(),Math.clamp(长度+增量,0,预算),场景);
        起笔中=!基准.成段(长度);
    }

    /** 只读俯仰变化，鼠标水平转过多远都不改变长度。抓下端时向下拖为伸长。 */
    private double 纵拖(Vec3 眼,Vec3 视线) {
        double 前=Math.atan2(上次视线.y,上次视线.horizontalDistance());
        double 后=Math.atan2(视线.y,视线.horizontalDistance());
        return (后-前)*Math.signum(仰角)*Math.max(基准.半径(),眼.distanceTo(基准.起点()));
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
