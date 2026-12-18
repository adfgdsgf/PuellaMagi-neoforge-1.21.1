package com.v2t.puellamagi.system.destruction;

import com.v2t.puellamagi.api.destruction.破坏意图;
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

    public boolean 受伤(ServerPlayer owner,float damage) {
        if (!(damage>0) || !目标.isAlive() || 目标 == owner ||
                目标 instanceof Player p && (p.isCreative() || !owner.canHarmPlayer(p))) return false;
        return 目标.hurt(伤害源(目标.level(),owner),damage);
    }

    public void 提交(区间 hit) {
        var box = 目标.getBoundingBox();
        破坏服务.提交(new 破坏意图(目标,刀面.投影(box.getCenter()),刀面.法线(),刀面.覆盖(box,hit),来源),分离);
    }
}
