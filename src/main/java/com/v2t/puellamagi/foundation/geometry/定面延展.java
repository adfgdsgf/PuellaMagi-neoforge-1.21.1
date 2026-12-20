package com.v2t.puellamagi.foundation.geometry;

import net.minecraft.world.phys.Vec3;
import java.util.Optional;

/** 把落笔面的两条输入轴展开到 XZ 平面。鼠标不能写入高度。 */
public record 定面延展(绘制平面 平面, Vec3 起点, double 半径, Vec3 初始向量) {
    public 定面延展(绘制平面 平面,Vec3 起点,double 半径) {
        this(平面,起点,半径,Vec3.ZERO);
    }

    public static 定面延展 起于(绘制平面 面,double 半径,碰撞场景 场景) {
        var 心=面.支点(半径);
        var 落点=new 球形摆放(场景).靠近(心,心,半径).orElse(心);
        return new 定面延展(面,落点,半径);
    }

    /** 同一尺度决定何时能看见一段、何时仍能用点的位置重新起笔。 */
    public boolean 成段(double 长度) {return 长度>=半径/4;}

    public Optional<Vec3> 水平输入(Vec3 眼,Vec3 方向) {
        return 平面.指向(眼,方向).map(点->初始向量.multiply(1,0,1)
                .add(展平(点.subtract(平面.原点()),平面.法向(),平面.贴面())));
    }

    /** 两束视线共用当前眼位。接近掠射时透视拖距趋于无穷，平滑换到起笔深度的视平面。 */
    Vec3 水平拖距(Vec3 眼,Vec3 前,Vec3 后) {
        var 法=平面.法向();
        var 从=平面.指向(眼,前);
        var 到=平面.指向(眼,后);
        double 深度=Math.max(半径,眼.distanceTo(平面.原点()));
        if(从.isPresent() && 到.isPresent()) {
            var 贴面=展平(到.get().subtract(从.get()),法,平面.贴面());
            // 当交点远出当前操作范围才逐渐放弃射线。不能只看俯角，同样的角度也能正常编辑远处的段。
            double 远=Math.max(眼.distanceTo(从.get()),眼.distanceTo(到.get()));
            // 以抓点前后一倍景深为精确区，长度不参与灵敏度，保证往返沿同一条路。
            double 参照=2*深度;
            if(远<=参照) return 贴面;
            double 比=参照/远;
            // 投影导数含两次除法，权重须比入射余弦的平方更快趋零。
            return 视平拖距(前,后,深度).lerp(贴面,比*比*比*(4-3*比));
        }
        return 视平拖距(前,后,深度);
    }

    private static Vec3 视平拖距(Vec3 前,Vec3 后,double 深度) {
        var 中向=前.add(后).normalize();
        return 展平(后.subtract(前).scale(深度),中向.reverse(),false);
    }

    private static Vec3 展平(Vec3 差,Vec3 法,boolean 贴面) {
        double 横长=法.horizontalDistance();
        if(横长<1e-6) return new Vec3(差.x,0,差.z);
        var 正面=new Vec3(法.x/横长,0,法.z/横长);
        var 横=new Vec3(正面.z,0,-正面.x);
        var 纵=new Vec3(0,横长,0).subtract(正面.scale(法.y));
        var 纵深=贴面?正面:正面.reverse();
        return 横.scale(差.dot(横)).add(纵深.scale(差.dot(纵)));
    }
}
