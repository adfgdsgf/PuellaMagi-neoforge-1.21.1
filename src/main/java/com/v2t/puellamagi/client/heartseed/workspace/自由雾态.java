package com.v2t.puellamagi.client.heartseed.workspace;

import com.v2t.puellamagi.foundation.geometry.滑移碰撞;
import com.v2t.puellamagi.foundation.geometry.球体扫掠;
import com.v2t.puellamagi.foundation.geometry.球组;
import com.v2t.puellamagi.foundation.world.方块碰撞;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.List;

/** 外层薄雾不承担载荷。沿附近真实碰撞面移动光密度，保留中间可抓取的实体轮廓。 */
final class 自由雾态 {
    private final double 相位;
    自由雾态(long 种子) {
        相位=new java.util.Random(种子).nextDouble()*Math.TAU;
    }
    private record 贴面(Vec3 法向,double 强度) {}
    private List<贴面> 接触=List.of();
    private long 上次=Long.MIN_VALUE;
    private Vec3 位置;

    void 更新(Player 人,Vec3 中,球组.球 球) {
        long 刻=人.level().getGameTime();
        if(刻==上次 || 中.equals(位置) && 刻-上次<4) return;
        上次=刻;
        位置=中;
        var 新=new ArrayList<贴面>();
        double 径=球.半径(),宽=球.横径();
        var 范围=new AABB(中,中).inflate(宽,径,宽).inflate(径*.5);
        new 方块碰撞(人).收集(范围,盒->{
            var 差=球体扫掠.离盒向量(中,盒);
            if(差.lengthSqr()==0) return;
            var 法=差.normalize();
            double 距=Math.sqrt(法.horizontalDistanceSqr()*宽*宽+法.y*法.y*径*径);
            double 量=1-Math.clamp((差.length()-距)/(径*.5),0,1);
            if(量<=0) return;
            for(int i=0;i<新.size();i++) {
                var 旧=新.get(i);
                if(旧.法向.dot(法)>.99) {
                    if(旧.强度<量) 新.set(i,new 贴面(法,量));
                    return;
                }
            }
            新.add(new 贴面(法,量));
        });
        接触=新;
    }

    /** 在世界坐标中连续地重新分配薄雾。不同方向的伸展不同步，旋转镜头不改变雾的朝向。 */
    void 流动(工坊光绘.云 云,Vec3 中,double 径,double 宽,double 亮,float 色,double 时) {
        double t=时/20;
        double a=t*.71+相位,b=t*.47-相位;
        double x=1+.37*Math.sin(a)+.18*Math.sin(b*1.7);
        double y=1+.39*Math.sin(b+1.5)-.17*Math.sin(a);
        double z=1+.29*Math.cos(a-.4)-.24*Math.sin(b);
        double 转=.56*Math.sin(b*.82)+相位;
        double cos=Math.cos(转),sin=Math.sin(转);
        for(int i=0;i<24;i++) {
            double u=i*2.399963+相位;
            double 漂=a*.62+u;
            double 绕=u+.56*Math.sin(漂)+.64*Math.cos(b+u*2);
            double 伸=.74+.34*Math.sin(u*3+b)+.18*Math.cos(漂*2);
            double 起伏=Math.sin(u*1.58+a*.63);
            double 横=Math.cos(绕)*伸*x,纵=Math.sin(绕)*伸*z;
            double 高=(起伏*.64+.36*Math.sin(绕+b))*y;
            var 偏=new Vec3((横*cos-纵*sin)*宽,高*径,(纵*cos+横*sin)*宽);
            for(var 面:接触) {
                var 向=面.法向;
                double 深=-偏.dot(向);
                if(深<=0) continue;
                var 切=滑移碰撞.沿面分量(偏,向);
                var 贴=切.add(切.normalize().scale(深*.55)).subtract(向.scale(Math.min(深,径*.66)));
                偏=偏.lerp(贴,面.强度);
            }
            double 团径=径*(.37+.11*Math.sin(漂*1.3));
            // 连续的内层连起外缘，避免在转向时看见分离的小珠子。
            云.落点(中.add(偏.scale(.42)),团径*1.17,团径*2.7,0,亮*.18,色);
            云.落点(中.add(偏),团径,团径*2.34,0,亮*.30,色);
        }
    }

    /** 触面时一部分亮雾沿切面散开，朝向空中的一侧仍然自由起伏。 */
    void 贴面微光(工坊光绘.云 云,Vec3 中,double 径,double 宽,double 亮,float 色,double 时) {
        for(var 面:接触) {
            var 法=面.法向;
            var 轴=Math.abs(法.y)<.9?new Vec3(0,1,0):new Vec3(1,0,0);
            var 横=法.cross(轴).normalize();
            var 纵=法.cross(横);
            var 底=中.subtract(法.multiply(宽,径,宽).scale(.79));
            for(int i=0;i<12;i++) {
                double 相位=i*2.399963+时*.013;
                double 距=.72+.15*Math.sin(时*.076+i);
                var 外=横.scale(Math.cos(相位)).add(纵.scale(Math.sin(相位))).scale(距);
                for(var 邻:接触) 外=滑移碰撞.沿面分量(外,邻.法向);
                云.落点(底.add(外.multiply(宽,径,宽)),径*.26,径*.74,0,亮*.34*面.强度,色);
            }
        }
    }
}
