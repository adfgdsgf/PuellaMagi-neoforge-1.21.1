// 文件路径: src/main/java/com/v2t/puellamagi/system/ability/calamity/event/spawn/落雷灾厄.java

package com.v2t.puellamagi.system.ability.calamity.event.spawn;

import com.v2t.puellamagi.api.calamity.I灾厄事件;
import com.v2t.puellamagi.core.config.calamity.落雷配置;
import com.v2t.puellamagi.system.ability.calamity.灾厄伤害归属;
import com.v2t.puellamagi.system.ability.calamity.灾厄伤害计算;
import com.v2t.puellamagi.system.ability.calamity.灾厄锚点解析;
import com.v2t.puellamagi.foundation.data.资源工具;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 落雷灾厄（凭空生成型 · 用原版闪电实体）
 *
 * <h2>美学</h2>
 * 一道雷正好劈在你头上——这是真实 MC 现象（雷暴天本就可能被劈），符合灾厄"像你自己倒霉"的灵魂，
 * 不是凭空魔法直击。它和 {@link 天降铁砧灾厄} 互补：铁砧用<b>自定义实体</b>，落雷用<b>原版实体</b>，
 * 共同打通"凭空生成型"两种范式。
 *
 * <h2>纯表演闪电 + 统一伤害公式（零硬编码）</h2>
 * 召唤的闪电用 {@code setVisualOnly(true)}——只放电光与雷声，<b>不自带</b>原版的固定伤害/引燃，
 * 避免双重伤害与"绕过灾厄公式"。真正的伤害走统一 {@link 灾厄伤害计算}（与铁砧同一公式卡点），
 * 引燃秒数单列在 {@link 落雷配置}。所有参数（触发强度/权重/伤害/引燃/是否需露天）全读配置。
 *
 * <h2>情境（是否可发生）</h2>
 * 默认要求"目标头顶露天"（{@code canSeeSky}）——室内被雷劈太违和。该约束可在配置关闭。
 *
 * <h2>时停</h2>
 * 凭空天降新实体，时停中世界冻结、时停者影响不了 → {@code 时停中可发生 = false}。
 */
public class 落雷灾厄 implements I灾厄事件 {

    public static final ResourceLocation ID = 资源工具.本mod("lightning");

    @Override
    public ResourceLocation 获取ID() {
        return ID;
    }

    @Override
    public float 获取基础伤害() {
        return 落雷配置.获取基础伤害();
    }

    @Override
    public float 获取攻击力倍率() {
        return 落雷配置.获取技能倍率();
    }

    @Override
    public float 最低触发强度() {
        return 落雷配置.获取最低触发强度();
    }

    @Override
    public boolean 是否可发生(LivingEntity 目标, ServerLevel level) {
        // 露天要求：仅当目标头顶能看见天空时才落雷（可配关闭）
        if (落雷配置.是否需要露天()) {
            BlockPos pos = 目标.blockPosition();
            return level.canSeeSky(pos);
        }
        return true;
    }

    @Override
    public boolean 是否启用() {
        return 落雷配置.是否启用();
    }

    @Override
    public boolean 执行(LivingEntity 目标, ServerLevel level, float 强度) {
        // 1) 召唤纯表演闪电（电光+雷声，不自带原版伤害/引燃）
        LightningBolt 闪电 = EntityType.LIGHTNING_BOLT.create(level);
        if (闪电 == null) return false;
        闪电.moveTo(Vec3.atBottomCenterOf(目标.blockPosition()));
        闪电.setVisualOnly(true);
        level.addFreshEntity(闪电);

        // 2) 引燃（闪电纯表演不自带，按配置单独点燃）
        int 引燃秒数 = 落雷配置.获取引燃秒数();
        if (引燃秒数 > 0) {
            目标.igniteForSeconds(引燃秒数);
        }

        // 3) 伤害走统一公式：攻击力取元灾厄能力者（来源使用者）、动态倍率按贴近度缩放，
        //    与铁砧同一卡点 灾厄伤害计算，本类不重写任何公式。
        Entity 来源使用者 = 灾厄锚点解析.解析目标主来源使用者(目标, level.getServer());
        float 贴近度 = 灾厄锚点解析.解析目标主贴近度(目标, level.getServer());
        float 伤害 = 灾厄伤害计算.计算最终伤害(this, 目标, 来源使用者, 贴近度);
        if (伤害 > 0f) {
            // 以来源使用者身份施加：伤害源虽是环境(lightningBolt)，但本次是"该使用者通过灾厄造成"，
            // 盖章后受伤拦截才能在"仅使用者来源"档下识别归属、正确放大易损（见 灾厄伤害归属）。
            java.util.UUID 归属 = (来源使用者 != null) ? 来源使用者.getUUID() : null;
            灾厄伤害归属.以使用者施加(归属,
                    () -> 目标.hurt(level.damageSources().lightningBolt(), 伤害));
        }

        return true;
    }

    @Override
    public boolean 时停中可发生() {
        // 凭空天降新实体，时停中世界冻结 → 不可发生
        return false;
    }
}
