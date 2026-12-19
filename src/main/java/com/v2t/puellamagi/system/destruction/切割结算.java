package com.v2t.puellamagi.system.destruction;

import com.v2t.puellamagi.api.destruction.破坏意图;
import com.v2t.puellamagi.api.destruction.关键连接;
import com.v2t.puellamagi.core.registry.模组附件;
import java.util.List;
import com.v2t.puellamagi.foundation.data.资源工具;
import com.v2t.puellamagi.foundation.geometry.切割带;
import com.v2t.puellamagi.foundation.geometry.区间;
import com.v2t.puellamagi.foundation.physics.分离运动;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** 同一次切割可以有多个可见区间，只受伤一次。取消伤害也取消后续的几何破坏。 */
public final class 切割结算 {
    public static final ResourceKey<DamageType> 类型 = ResourceKey.create(Registries.DAMAGE_TYPE,资源工具.本mod("slash"));
    private final LivingEntity 目标;
    private final 切割带 刀面;
    private final String 来源;
    private final 分离运动 分离;

    public 切割结算(LivingEntity target,切割带 blade,String source) {
        this(target,blade,source,null);
    }

    public 切割结算(LivingEntity target,切割带 blade,String source,Vec3 origin) {
        目标 = target;
        刀面 = blade;
        来源 = source;
        // hurt 会给本体附加原版击退。掉落件继承刀接触前的速度，切割冲量另算一次。
        double turn = Math.toRadians(Mth.wrapDegrees(target.yBodyRotO-target.yBodyRot));
        分离 = new 分离运动(target.getDeltaMovement(),new Vec3(0,turn,0),blade.前向(),
                origin==null ? null : origin.subtract(target.position()));
    }

    public static DamageSource 伤害源(net.minecraft.world.level.Level level,net.minecraft.world.entity.Entity owner) {
        var type = level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(类型);
        return new DamageSource(type,owner);
    }

    public void 命中(ServerPlayer owner,float damage,List<区间> hits) {
        if (hits.isEmpty() || !(damage>0) || !目标.isAlive() || 目标==owner ||
                目标 instanceof Player p && (p.isCreative() || !owner.canHarmPlayer(p))) return;
        var box=目标.getBoundingBox();
        var links=hits.stream().map(hit -> 关键连接.判定(box,目标.getEyeY(),刀面,hit)).toList();
        // 遮挡分开的多段没有单一落点，不能把中间的空隙判成被切中。
        var contact=hits.size()==1 ? java.util.Optional.of(刀面.投影(刀面.包围盒(hits.getFirst()).intersect(box).getCenter()))
                : java.util.Optional.<Vec3>empty();
        var damageSource=new 结构损伤(owner,目标,links.stream().flatMap(java.util.Optional::stream).distinct().toList(),contact);
        if (!damageSource.命中(damage)) return;
        var rebirth=damageSource.体外重构位置();
        for (int i=0;i<hits.size();i++) {
            var split=刀面.划分(box,hits.get(i),damageSource.重构基点());
            var intent=new 破坏意图(目标,split.平面点(),split.保留方向(),split.覆盖(),来源);
            破坏服务.提交(intent,分离,links.get(i).orElse(null),i==hits.size()-1 && rebirth.isPresent(),damageSource.累及本体());
        }
        rebirth.ifPresent(point -> {
            var player=(ServerPlayer)目标;
            player.teleportTo(point.x,point.y,point.z);
            player.setDeltaMovement(Vec3.ZERO);
            player.fallDistance=0;
            player.hurtMarked=true;
        });
    }
}
