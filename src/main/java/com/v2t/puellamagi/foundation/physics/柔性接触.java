package com.v2t.puellamagi.foundation.physics;

import com.v2t.puellamagi.foundation.geometry.滑移碰撞;
import com.v2t.puellamagi.foundation.geometry.球体扫掠;
import com.v2t.puellamagi.foundation.geometry.球组;
import com.v2t.puellamagi.foundation.geometry.碰撞场景;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.function.IntToDoubleFunction;
import java.util.List;

/**
 * 由材料样本求一个物体的平移和形变。形变是在自由轮廓上的残差，移动或转向不会改写自由轮廓。
 * 一次收集整段行程的地形，各样本独立扫掠，再按份额合成阻力。
 */
public final class 柔性接触 {
    private static final double 间隙=1e-6;
    private final List<AABB> 地形=new ArrayList<>();
    private final 球组 期望;
    private final Vec3 位移,到;
    private Vec3 参照中心;
    private 球组 参照形;
    private final double 回复;
    private final double[] 半径;
    private final Vec3[] 起点,目标,落点,受阻;

    public record 结果(Vec3 位置,球组 形,Vec3 速度) {}

    public 柔性接触(碰撞场景 场景,Vec3 从,Vec3 到,球组 现状,球组 原形,球组 期望,double 回复) {
        this.回复=回复;
        this.到=到;
        位移=到.subtract(从);
        约束原形(到,期望);
        this.期望=期望;
        int n=期望.各球().size();
        半径=new double[n];
        起点=new Vec3[n];
        目标=new Vec3[n];
        落点=new Vec3[n];
        受阻=new Vec3[n];
        var 范围=现状.范围(从).minmax(期望.范围(到));
        double 最大径=0;
        for(int i=0;i<n;i++) {
            var 材料=现状.各球().get(i);
            起点[i]=从.add(材料.偏移());
            半径[i]=材料.半径();
            var 残差=材料.偏移().subtract(原形.各球().get(i).偏移()).scale(1-回复);
            var 新=期望.各球().get(i);
            目标[i]=到.add(新.偏移());
            if(残差.lengthSqr()>间隙*间隙) {
                目标[i]=目标[i].add(残差);
                范围=范围.minmax(new AABB(目标[i],目标[i]).inflate(新.半径()));
            }
            最大径=Math.max(最大径,新.半径());
        }
        场景.收集(范围.inflate(最大径+间隙),地形::add);
    }

    /** 摆放关系定义哪些重叠是创作时有意保留的，不能从已经受挤的形状反推。 */
    public 柔性接触 约束原形(Vec3 支点,球组 形) {
        参照中心=支点;
        参照形=形;
        return this;
    }

    private Vec3 参考点(int i) {return 参照中心.add(参照形.各球().get(i).偏移());}

    private Vec3 滑动(int i,Vec3 起,Vec3 终) {
        double 径=半径[i];
        for(int k=0;k<滑移碰撞.最大接触次数;k++) {
            if(起.distanceToSqr(终)<1e-20) return 起;
            var 路=new 球体扫掠(起,终,径);
            var 碰=路.new 最近接触<Void>();
            var 区=路.范围();
            for(var 盒:地形) if(区.intersects(盒)) 碰.检查(盒,null);
            if(!碰.命中()) return 终;
            var 法=碰.外法向();
            if(法.lengthSqr()==0) return 起;
            var 剩=滑移碰撞.沿面分量(终.subtract(碰.位置()),法);
            起=碰.位置().add(法.scale(间隙));
            终=起.add(剩);
        }
        return 起;
    }

    /** 压入的行程可以沿接触面释放。只向附近仍能前进的材料让位，整面受压时没有侧滑方向。 */
    private Vec3 让位(int i,double 流动性) {
        var 压=受阻[i];
        double 长=压.length();
        if(长<=间隙) return 落点[i];
        var 法=压.scale(1/长);
        // 只有外界实际压向表面的行程能驱动侧流。材料想恢复原厚度产生的法向反力不能再转换成侧向动力。
        double 压入=Math.min(长,Math.max(0,-位移.dot(法)));
        if(压入<=间隙) return 落点[i];
        double 最近=Double.POSITIVE_INFINITY;
        Vec3 方向=Vec3.ZERO;
        var 样本=期望.各球();
        for(int j=0;j<目标.length;j++) {
            if(受阻[j].dot(法)>间隙) continue;
            double 距离=样本.get(j).偏移().distanceToSqr(样本.get(i).偏移());
            if(距离>=最近) continue;
            var 差=目标[j].subtract(起点[i]).subtract(位移);
            var 切向=差.subtract(法.scale(法.dot(差)));
            if(切向.lengthSqr()<间隙*间隙) continue;
            // 邻居可能已经绕到了障碍背面。只有该切向出口在接触面上确实畅通，才能继续导流。
            var 出口=起点[i].add(切向);
            var 路=new 球体扫掠(出口,目标[j],样本.get(i).半径());
            if(地形.stream().anyMatch(盒->Double.isFinite(路.首次接触(盒)))) continue;
            最近=距离;
            方向=切向;
        }
        if(方向.lengthSqr()==0) return 落点[i];
        // 碰撞立刻止住穿透，压力沿面释放则在若干步内完成，初触时让位量从零平滑增加。
        double 径=半径[i];
        double 挤压比=Math.min(1,压入/径);
        double 上限=流动性*回复*长*挤压比*(-Math.expm1(-长/径));
        // 同一面上仍受压时，禁用向障碍内部回弹的切向分量，避免每步都把让位撤销。
        var 已移=落点[i].subtract(起点[i]).subtract(位移);
        var 侧向=方向.normalize();
        double 回拉=Math.min(0,侧向.dot(已移))*挤压比;
        var 末=落点[i].add(侧向.scale(Math.min(方向.length(),上限)-回拉));
        return 滑动(i,落点[i],末);
    }

    /** 受挤的表面仍须留在参照物外侧。主动摆到体内的样本保留原有穿入量。 */
    private Vec3 约束参照(int i,Vec3 实际,AABB 参照) {
        if(参照==null) return 实际;
        if(参照.distanceToSqr(实际)>=半径[i]*半径[i]) return 实际;
        var 自由点=参考点(i);
        // 保留摆放时主动选取的重叠；新挤入的部分沿最短可达路径退出。
        double 径=Math.min(半径[i],Math.sqrt(参照.distanceToSqr(自由点)));
        if(径<=间隙) return 实际;
        var 法=球体扫掠.离盒向量(实际,参照);
        double 间距=法.length();
        if(间距>=径) return 实际;
        if(间距<间隙) 法=球体扫掠.离盒向量(自由点,参照);
        return 滑动(i,实际,实际.add(法.normalize().scale(径-间距)));
    }

    /** 受夹时把不足的空间均摊到截面两侧。挤薄不扣份量，离开障碍才有空间恢复。 */
    private void 调整厚度(int i,AABB 参照,贴面约束 切面) {
        var 自由=期望.各球().get(i);
        double 径=半径[i];
        double 应有=径+(自由.半径()-径)*回复;
        if(自由.半径()-应有<间隙) 应有=自由.半径();
        if(切面!=null) {
            var 贴合=切面.受夹(参考点(i),自由.半径(),落点[i],径,应有,地形);
            if(贴合!=null) {
                落点[i]=贴合.偏移();
                半径[i]=贴合.半径();
                return;
            }
        }
        var 点=落点[i]=约束参照(i,落点[i],参照);
        if(参照!=null && 参照.distanceToSqr(参考点(i))>=自由.半径()*自由.半径()-1e-8) {
            var 外=球体扫掠.离盒向量(点,参照);
            double 距=外.length();
            if(距<径-间隙 && 距>间隙) {
                // 沿外法线移动半个缺口，收缩半径后不会在另一侧侵入新物体。
                double 压=(径-距)*.5;
                点=点.add(外.scale(压/距));
                落点[i]=点;
                距+=压;
            }
            应有=Math.min(应有,Math.max(间隙,距));
        }
        if(应有!=径) {
            for(var 块:地形) 应有=Math.min(应有,Math.sqrt(块.distanceToSqr(点))-间隙);
        }
        半径[i]=Math.max(间隙,应有);
    }

    public 结果 推进(Vec3 速度,double 恢复系数,IntToDoubleFunction 流动性,AABB 参照) {
        int n=目标.length;
        var 阻力=Vec3.ZERO;
        var 偏差=Vec3.ZERO;
        boolean 变形=false;
        for(int i=0;i<n;i++) {
            落点[i]=地形.isEmpty()?目标[i]:滑动(i,起点[i],目标[i]);
            受阻[i]=落点[i].subtract(目标[i]);
            if(受阻[i].lengthSqr()>间隙*间隙) {
                var 法=受阻[i].normalize();
                if(法.lengthSqr()>0) {
                    var 余速=接触运动.计算(速度,Vec3.ZERO,法).离面速度(法,恢复系数);
                    阻力=阻力.add(余速.subtract(速度).scale(期望.占比(i)));
                }
            }
            变形|=参照!=null && 参照.distanceToSqr(落点[i])<半径[i]*半径[i]-1e-10 && 参照.distanceToSqr(参考点(i))>=半径[i]*半径[i]-1e-8;
            变形|=半径[i]!=期望.各球().get(i).半径() || !落点[i].equals(到.add(期望.各球().get(i).偏移()));
        }
        if(!变形) return new 结果(到,期望,速度);
        for(int i=0;i<n;i++) 落点[i]=让位(i,流动性.applyAsDouble(i));
        var 弯曲=形变传递.分担(期望,到,落点,流动性,回复);
        var 切面=参照==null?null:贴面约束.取(参照,参考点(0),参照形.各球().getFirst().半径(),间隙);
        for(int i=0;i<n;i++) {
            落点[i]=滑动(i,落点[i],弯曲[i]);
            调整厚度(i,参照,切面);
            var 差=落点[i].subtract(到.add(期望.各球().get(i).偏移()));
            偏差=偏差.add(差.scale(期望.占比(i)));
        }
        var 中=到.add(偏差);
        boolean 局部=false;
        for(int i=0;i<n;i++) {
            var 原=期望.各球().get(i).偏移();
            var 点=落点[i].subtract(中);
            局部|=半径[i]!=期望.各球().get(i).半径();
            if(点.distanceToSqr(原)<1e-24) 点=原;
            else 局部=true;
            落点[i]=点;
        }
        return new 结果(中,局部?期望.变形(落点,半径):期望,速度.add(阻力));
    }
}
