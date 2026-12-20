package com.v2t.puellamagi.system.heartseed.flow;

import com.v2t.puellamagi.foundation.geometry.定面延展;
import com.v2t.puellamagi.foundation.geometry.球组;
import com.v2t.puellamagi.foundation.geometry.碰撞场景;
import com.v2t.puellamagi.foundation.geometry.绘制平面;
import com.v2t.puellamagi.foundation.world.方块碰撞;
import com.v2t.puellamagi.system.resource.资源管理器;
import com.v2t.puellamagi.system.heartseed.cost.魔力掌控;
import com.v2t.puellamagi.system.heartseed.魔力技能;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import java.util.List;
import java.util.Optional;

/** 一次放置只决定起点和当前末端。面板点放与技能槽按住共用同一个起点。 */
public record 魔力放置(定面延展 延展) {
    public static long 新编号() {return java.util.concurrent.ThreadLocalRandom.current().nextLong(1,Long.MAX_VALUE);}

    public static 魔力放置 瞄准(Player 人) {
        var 眼=人.getEyePosition();
        var 向=人.getLookAngle().normalize();
        double 范围=布置空间.射程();
        var 碰=人.level().clip(new ClipContext(眼,眼.add(向.scale(范围)),
                ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,人));
        var 面=碰.getType()==HitResult.Type.BLOCK
                ? new 绘制平面(碰.getLocation(),Vec3.atLowerCornerOf(碰.getDirection().getNormal()),true)
                : 绘制平面.空中(眼,向,Math.min(布置空间.空中初距,范围));
        return new 魔力放置(定面延展.起于(面,魔力造型.初始半径,new 方块碰撞(人)));
    }

    /** 以抓取点到活动端的差为偏移。抓在中段也不会在按下时把半段直接截掉。 */
    public static 魔力放置 接手(魔力选取 选,Vec3 眼,Vec3 方向) {
        var 动=选.活动端();
        var 定=选.固定端();
        var 法=选.项().法向();
        if(Math.abs(方向.dot(法))<.05) {
            var 轴=动.subtract(定).normalize();
            法=方向.subtract(轴.scale(方向.dot(轴))).normalize();
            if(法.lengthSqr()<.5) 法=方向.normalize();
        }
        if(方向.dot(法)>0) 法=法.reverse();
        var 面=new 绘制平面(动,法,false);
        var 抓点=面.指向(眼,方向).orElse(动);
        var 参照=new 绘制平面(抓点,法,false);
        return new 魔力放置(new 定面延展(参照,定,选.项().雾().姿态().形().半径(),动.subtract(定)));
    }

    /** 滚轮只积累实际能走的高度，撞到地面或天花板后立即可以反向。 */
    public double 可升降(Vec3 末端,double 步,碰撞场景 场景) {
        double 高=末端.y+步*延展.半径();
        return 延展.止于接触(末端,new Vec3(末端.x,高,末端.z),场景).y-末端.y;
    }

    /** 预览使用已经同步的资源与实际长度。最终可用的预付额和支付由服务端决定。 */
    public static double 可延展(Player 人,long 编号) {
        var id=com.v2t.puellamagi.system.resource.impl.魔力值.ID;
        if(资源管理器.是否豁免资源消耗(人,id)) return Double.POSITIVE_INFINITY;
        var 旧=雾群快照.读取(人).取(编号);
        var 计量=魔力掌控.计量(人,魔力技能.INSTANCE.获取ID().getPath());
        double 每格=计量.消耗(魔力用量.每份().总量());
        return 旧.姿态().形().路径长度()+资源管理器.获取当前值(人,id)/每格;
    }

    public 临场造型 点放() {
        return new 临场造型(延展.起点(),魔力造型.点(延展.半径()));
    }

    public Optional<临场造型> 延至(Vec3 眼,Vec3 方向,碰撞场景 场景) {
        return 延至(眼,方向,场景,0);
    }

    public Optional<临场造型> 延至(Vec3 眼,Vec3 方向,碰撞场景 场景,double 升降) {
        return 延至(眼,方向,场景,升降,Double.POSITIVE_INFINITY);
    }

    public Optional<临场造型> 延至(Vec3 眼,Vec3 方向,碰撞场景 场景,double 升降,double 可用长度) {
        return 延展.末端(眼,方向,可用长度,场景,new Vec3(0,升降,0)).map(末端->{
            double 径=延展.半径();
            var 起点=延展.起点();
            if(末端.distanceTo(起点)<径/4) return 点放();
            return 临场造型.取(List.of(new 球组.球(起点,径),new 球组.球(末端,径)));
        });
    }
}
