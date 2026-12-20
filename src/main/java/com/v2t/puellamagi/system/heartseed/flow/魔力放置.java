package com.v2t.puellamagi.system.heartseed.flow;

import com.v2t.puellamagi.foundation.geometry.定面延展;
import com.v2t.puellamagi.foundation.geometry.分轴延展;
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
        if(方向.dot(法)>0) 法=法.reverse();
        // 抓取面与射线近平行、或活动端高过视线时，改用经过实际抓点的正对平面。
        var 面=new 绘制平面(动,法,false);
        var 抓点=面.指向(眼,方向);
        var 参照=抓点.isEmpty() || Math.abs(方向.dot(法))<.05
                ?new 绘制平面(选.命中点(),方向.normalize().reverse(),false)
                :new 绘制平面(抓点.get(),法,false);
        return new 魔力放置(new 定面延展(参照,定,选.项().雾().姿态().形().半径(),动.subtract(定)));
    }

    /** 预览使用已经同步的资源与实际长度。最终可用的预付额和支付由服务端决定。 */
    public static double 可延展(Player 人,long 编号) {
        var id=com.v2t.puellamagi.system.resource.impl.魔力值.ID;
        if(资源管理器.是否豁免资源消耗(人,id)) return Double.POSITIVE_INFINITY;
        var 项=雾群快照.读取(人).各团().get(编号);
        double 长=项==null?0:项.雾().姿态().形().路径长度();
        int 份数=项==null?1:项.作用().各项().size();
        var 计量=魔力掌控.计量(人,魔力技能.INSTANCE.获取ID().getPath());
        double 每格=计量.消耗(魔力用量.每份().总量());
        return 长+资源管理器.获取当前值(人,id)/(每格*份数);
    }

    /** 贴着方块时朝外，空中时顺着视线。延展平面正反不影响固定端。 */
    public Vec3 放置方向() {
        var 面=延展.平面();
        return 面.贴面()?面.法向():面.法向().reverse();
    }

    public 临场造型 点放() {
        return new 临场造型(延展.起点(),魔力造型.点(延展.半径()));
    }

    public Optional<临场造型> 延至(Vec3 眼,Vec3 方向,碰撞场景 场景) {
        return new 分轴延展(延展).更新(眼,方向,0,Double.POSITIVE_INFINITY,场景).map(this::成形);
    }

    public 临场造型 成形(Vec3 向量) {
        double 径=延展.半径();
        var 起点=延展.起点();
        if(!延展.成段(向量.length())) return 点放();
        return 临场造型.取(List.of(new 球组.球(起点,径),new 球组.球(起点.add(向量),径)));
    }
}
