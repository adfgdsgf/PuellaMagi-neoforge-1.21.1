package com.v2t.puellamagi.system.destruction;

import com.v2t.puellamagi.system.death.死亡抑制管理器;
import com.v2t.puellamagi.api.destruction.关键连接;
import com.v2t.puellamagi.api.death.I死亡抑制源;
import java.util.List;
import java.util.Optional;
import net.minecraft.world.phys.Vec3;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.常量;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

/** 一次命中只发起一次 hurt。沿用原攻击者、伤害类型、取消、死亡保护、战利品和统计流程。 */
@EventBusSubscriber(modid=常量.MOD_ID)
public final class 结构损伤 extends DamageSource {
    private final LivingEntity target;
    private final List<关键连接> links;
    private boolean newlySevered;
    private boolean penetrated, inherited;
    boolean 累及本体() { return inherited; }
    private I死亡抑制源 core;
    private Vec3 root;
    private final Optional<Vec3> contact;

    Optional<Vec3> 接触点(LivingEntity body) { return target==body ? contact : Optional.empty(); }

    Optional<Vec3> 体外重构位置() {
        if (core==null || !newlySevered || !(target instanceof ServerPlayer player)
                || player.isDeadOrDying() || !core.生命独立于身体(player)) return Optional.empty();
        var data=player.getData(模组附件.残缺能力).获取残缺数据();
        return data.正在重构() ? Optional.empty() : core.体外重构位置(player);
    }

    Vec3 重构基点() { return root != null ? root : target.getBoundingBox().getCenter(); }

    结构损伤(ServerPlayer owner,LivingEntity target,List<关键连接> links,Optional<Vec3> contact) {
        super(target.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(切割结算.类型),owner);
        this.target=target;
        this.links=links;
        this.contact=contact;
    }

    /** 被动恢复沿用本次命中的原版保护期。没有独立倒计时，治疗、图腾和读档不走这里。 */
    public static boolean 允许自然恢复(LivingEntity body) {
        return body.invulnerableTime<=0 || !(body.getLastDamageSource() instanceof 结构损伤 hit)
                || hit.target!=body || !hit.penetrated;
    }

    boolean 命中(float damage) {
        return target.hurt(this,damage) && penetrated;
    }

    @SubscribeEvent(priority=EventPriority.LOW)
    public static void 结算(LivingDamageEvent.Pre event) {
        if (!(event.getSource() instanceof 结构损伤 source) || source.target!=event.getEntity()) return;
        var body=event.getEntity();
        float absorbed=body.getAbsorptionAmount();
        if (!(event.getNewDamage()>absorbed)) return;
        // 同一次伤害的生存判定和几何分界使用命中当刻的同一份依据。
        var inner=死亡抑制管理器.受击本体生命(body,source);
        source.inherited=inner.isPresent();
        var data=body.getData(模组附件.残缺能力).获取残缺数据();
        source.newlySevered=source.links.stream().anyMatch(link -> !data.已断开(link,source.inherited));
        source.core=source.inherited ? null : 死亡抑制管理器.生命核心(body).orElse(null);
        if (source.core!=null) source.root=source.core.重构基点((ServerPlayer)body);
        if (!source.newlySevered || source.core!=null) return;
        float exposed=Math.max(body.getHealth(),(float)inner.orElse(0));
        event.setNewDamage(Math.max(event.getNewDamage(),exposed+absorbed));
    }

    /** 后续事件仍可减伤或改变吸收量，只有实际扣血才留下切面。 */
    @SubscribeEvent
    public static void 确认(LivingDamageEvent.Post event) {
        if (event.getSource() instanceof 结构损伤 source && source.target==event.getEntity())
            source.penetrated=event.getNewDamage()>0;
    }
}
