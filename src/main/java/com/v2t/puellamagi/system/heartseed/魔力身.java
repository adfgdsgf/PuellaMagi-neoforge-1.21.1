package com.v2t.puellamagi.system.heartseed;

import com.v2t.puellamagi.system.contract.契约管理器;
import com.v2t.puellamagi.system.ability.玩家能力;
import com.v2t.puellamagi.api.death.I死亡抑制源;
import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.core.registry.ModCapabilities;
import com.v2t.puellamagi.system.destruction.破坏服务;
import com.v2t.puellamagi.system.resource.impl.出力占用;
import com.v2t.puellamagi.system.resource.impl.本相;
import com.v2t.puellamagi.system.resource.impl.魔力值;
import com.v2t.puellamagi.system.resource.出力管理器;
import com.v2t.puellamagi.system.resource.资源管理器;
import com.v2t.puellamagi.system.series.impl.心之种系列;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** 当前身体沿用原版生命和残缺系统。仅在换身时交换休眠身体的快照。 */
public enum 魔力身 implements I死亡抑制源 {
    INSTANCE;

    private static final String 原身 = "OriginalBody", 形态 = "MagicBody";
    private static final int 修复间隔 = 5;

    private static CompoundTag 契约数据(ServerPlayer p) {
        return p.getData(ModCapabilities.契约能力).获取额外数据();
    }

    public static boolean 生效中(ServerPlayer p) {
        return 玩家能力.是否已变身(p) && 契约管理器.属于系列(p,心之种系列.ID);
    }

    public static boolean 本相已破碎(ServerPlayer p) {
        return 生效中(p) && 资源管理器.是否拥有资源(p, 本相.ID) && 资源管理器.是否耗尽(p, 本相.ID);
    }

    @Override public ResourceLocation 获取ID() { return 本相.ID; }
    @Override public boolean 是否抑制死亡(ServerPlayer p) {
        return p.getHealth() <= 0 && 生效中(p) && 资源管理器.获取当前值(p, 本相.ID) > 0;
    }

    private static CompoundTag 快照(ServerPlayer p) {
        var tag = new CompoundTag();
        tag.put("Cuts", p.getData(ModCapabilities.残缺能力).获取残缺数据().写入NBT());
        return tag;
    }

    private static void 恢复(ServerPlayer p, CompoundTag tag, float health) {
        p.setHealth(health);
        破坏服务.恢复快照(p, tag.getCompound("Cuts"));
    }

    public static void 变身(ServerPlayer p) {
        var data = 契约数据(p);
        if (data.contains(原身)) return;
        var body = 快照(p);
        body.putFloat("Health", p.getHealth());
        data.put(原身, body);
        应用损伤(p);
        var form = data.getCompound(形态);
        恢复(p, form, p.getMaxHealth() - form.getFloat("Missing"));
        data.remove(形态);
    }

    public static void 解除(ServerPlayer p) {
        var data = 契约数据(p);
        var form = 快照(p);
        form.putFloat("Missing", Math.max(0, p.getMaxHealth() - p.getHealth()));
        data.put(形态, form);
        身体能力.修正(p, Attributes.MAX_HEALTH, 本相.ID, 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        if (data.contains(原身) && 资源管理器.获取当前值(p, 本相.ID) > 0) {
            var body = data.getCompound(原身);
            恢复(p, body, body.getFloat("Health"));
        }
        data.remove(原身);
    }

    public static void 恢复状态(ServerPlayer p) {
        if (生效中(p)) {
            // 重登时保存的是正在使用的形态，不能用它覆盖变身前的身体。
            应用损伤(p);
        } else {
            契约数据(p).remove(原身);
        }
    }

    private static void 应用损伤(ServerPlayer p) {
        float ratio = 资源管理器.获取百分比(p, 本相.ID);
        身体能力.修正(p, Attributes.MAX_HEALTH, 本相.ID, ratio - 1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    }

    /** 返回本相是否破碎。伤害事件尚未扣血，不能在这里先按上限夹紧生命再挨一次伤害。 */
    public static boolean 受击(ServerPlayer p, float damage, boolean direct) {
        float before = 资源管理器.获取当前值(p, 本相.ID);
        float after = 本相规则.受创后(before, damage, 资源管理器.是否耗尽(p, 魔力值.ID), direct);
        if (after != before) {
            资源管理器.强制设置(p, 本相.ID, after);
            应用损伤(p);
            资源管理器.确保资源就绪(p, 出力占用.ID);
            出力管理器.更新(p);
            资源管理器.同步(p);
        }
        return after <= 0;
    }

    public static void tick(ServerPlayer p) {
        if (p.tickCount % 修复间隔 != 0 || !生效中(p) || 资源管理器.是否耗尽(p, 本相.ID)) return;
        float missing = p.getMaxHealth() - p.getHealth();
        if (missing > 0) {
            float available = 资源管理器.是否豁免资源消耗(p, 魔力值.ID)
                    ? Float.MAX_VALUE : 资源管理器.获取当前值(p, 魔力值.ID);
            var repair = 本相规则.计算修复(missing, 心之种配置.修复速度.get().floatValue() * 修复间隔 / 20,
                    心之种配置.修复耗魔.get().floatValue(), available);
            if (repair.生命() <= 0 || !资源管理器.尝试消耗(p, 魔力值.ID, repair.魔力())) return;
            p.setHealth(p.getHealth() + repair.生命());
            资源管理器.同步(p);
        }
        if (p.getHealth() >= p.getMaxHealth() && p.hasData(ModCapabilities.残缺能力)
                && !p.getData(ModCapabilities.残缺能力).获取残缺数据().是否为空()) 破坏服务.清除破坏(p);
    }
}
