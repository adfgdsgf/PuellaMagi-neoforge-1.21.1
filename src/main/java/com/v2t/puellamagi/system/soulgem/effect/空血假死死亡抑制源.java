package com.v2t.puellamagi.system.soulgem.effect;

import com.v2t.puellamagi.system.ability.玩家能力;
import com.v2t.puellamagi.system.series.impl.灵魂宝石系列;
import com.v2t.puellamagi.api.death.I死亡抑制源;
import com.v2t.puellamagi.foundation.data.资源工具;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * 死亡抑制源 · 空血假死（灵魂宝石系）
 *
 * <h3>它替代了什么</h3>
 * <p>这套判据原先<b>直接写在</b> {@code EmptyHealthStateMixin} 的注入体里。抽成源之后，
 * 那个 Mixin 只问通用的 {@code 死亡抑制管理器}，不再认识"灵魂宝石"这个概念——
 * 于是预知（命运回滚）能用同一处拦截，而不必复制一份注入。</p>
 *
 * <h3>判据（与原实现逐条等价，刻意不改语义）</h3>
 * <ol>
 *   <li>是灵魂宝石系玩家——只有他们有"宝石活着人就不死"的设定。</li>
 *   <li>不该跳过限制（创造/旁观等）。</li>
 *   <li><b>没有</b>致命伤害标记——{@code /kill}、虚空这类绕过一切保护的伤害
 *       必须能真正杀死玩家，否则玩家永远无法死亡。</li>
 *   <li>血量已归零——血还在就没有"死"要抑制。</li>
 * </ol>
 *
 * <p>注意：这里查的是<b>致命伤害标记</b>而非重新判定伤害源，因为标记由
 * {@code FeignDeathHurtMixin} 在 {@code hurt} 入口打上，而本判定发生在
 * 之后的 {@code isDeadOrDying} 里，此刻已拿不到伤害源。</p>
 */
public final class 空血假死死亡抑制源 implements I死亡抑制源 {

    public static final ResourceLocation ID = 资源工具.本mod("empty_health_feign_death");

    public static final 空血假死死亡抑制源 INSTANCE = new 空血假死死亡抑制源();

    private 空血假死死亡抑制源() {}

    @Override
    public ResourceLocation 获取ID() {
        return ID;
    }

    @Override
    public net.minecraft.world.phys.Vec3 重构基点(ServerPlayer p) {
        var center=p.getBoundingBox().getCenter();
        return com.v2t.puellamagi.compat.curios.契约饰品.查找(p,stack ->
                com.v2t.puellamagi.system.soulgem.灵魂宝石管理器.是有效灵魂宝石(stack,p))
                .map(item -> item.位置(p,center)).orElse(center);
    }

    @Override
    public java.util.Optional<net.minecraft.world.phys.Vec3> 体外重构位置(ServerPlayer p) {
        return com.v2t.puellamagi.system.soulgem.survival.宝石重构位置.寻找(p);
    }

    @Override
    public boolean 是否抑制死亡(ServerPlayer 玩家) {
        return 玩家.getHealth()<=0 && 生命独立于身体(玩家);
    }

    @Override
    public boolean 生命独立于身体(ServerPlayer 玩家) {
        if (!灵魂宝石系列.是否属于(玩家)) return false;
        if (玩家能力.应该跳过限制(玩家)) return false;

        // 致命伤害（/kill、虚空）：放行，玩家必须能真的死
        if (假死状态处理器.是致命伤害中(玩家.getUUID())) return false;

        return true;
    }
}
