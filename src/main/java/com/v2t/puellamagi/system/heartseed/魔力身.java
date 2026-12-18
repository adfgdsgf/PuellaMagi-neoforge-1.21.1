package com.v2t.puellamagi.system.heartseed;

import com.v2t.puellamagi.system.contract.契约管理器;
import com.v2t.puellamagi.api.series.变身供能;
import com.v2t.puellamagi.system.ability.玩家能力;
import com.v2t.puellamagi.api.death.I死亡抑制源;
import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.core.registry.模组附件;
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
import com.v2t.puellamagi.api.destruction.残缺数据;

/** 当前身体沿用原版生命和残缺系统。仅在换身时交换休眠身体的快照。 */
public enum 魔力身 implements I死亡抑制源 {
    INSTANCE;

    private static final String 原身 = "OriginalBody", 形态 = "MagicBody";
    private static final int 修复间隔 = 5;
    private static final String 消散="Dissipated";

    /** 归零是一次已经发生的状态变化。同一刻回流不能复原已经失去维持的形态。 */
    public static void 失去供能(ServerPlayer p) {
        if (生效中(p) && !资源管理器.是否豁免资源消耗(p,魔力值.ID))
            契约数据(p).putBoolean(消散,true);
    }

    private static CompoundTag 契约数据(ServerPlayer p) {
        return p.getData(模组附件.契约能力).获取额外数据();
    }

    public static boolean 生效中(net.minecraft.world.entity.player.Player p) {
        return 玩家能力.是否已变身(p) && 契约管理器.属于系列(p,心之种系列.ID);
    }

    public static boolean 本相生效(ServerPlayer 玩家) {
        return 生效中(玩家) && 开华阶段.当前(玩家).已构建本相();
    }

    public static boolean 本相已破碎(ServerPlayer p) {
        return 本相生效(p) && 本体生命(p)<=0;
    }

    @Override public ResourceLocation 获取ID() { return 本相.ID; }
    @Override public boolean 是否抑制死亡(ServerPlayer p) {
        // 只看本体是否仍存活。保护命中之后耗尽魔力，不得追溯性致死。
        return p.getHealth()<=0 && 本相生效(p) && 本体生命(p)>0;
    }
    @Override public net.minecraft.world.phys.Vec3 重构基点(ServerPlayer p) {
        var fallback=I死亡抑制源.super.重构基点(p);
        return com.v2t.puellamagi.compat.curios.契约饰品.查找(p,stack -> 心之种物品.有效(stack,p))
                .map(item -> item.位置(p,fallback)).orElse(fallback);
    }
    @Override public boolean 生命独立于身体(ServerPlayer p) {
        return 本相生效(p) && 本体生命(p)>0 && 有魔力(p);
    }
    private static final net.minecraft.tags.TagKey<net.minecraft.world.damagesource.DamageType> 直击本相 =
            net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.DAMAGE_TYPE,
                    com.v2t.puellamagi.foundation.data.资源工具.本mod("hits_essence"));

    @Override public java.util.OptionalDouble 受击本体生命(ServerPlayer p,net.minecraft.world.damagesource.DamageSource source) {
        if (!本相生效(p)) return java.util.OptionalDouble.empty();
        boolean direct=source.is(直击本相) || source.is(net.minecraft.world.damagesource.DamageTypes.GENERIC_KILL);
        return 本相规则.伤及本相(!有魔力(p),direct)
                ? java.util.OptionalDouble.of(本体生命(p)) : java.util.OptionalDouble.empty();
    }

    public static 变身供能 供能状态(ServerPlayer p) {
        if (资源管理器.是否豁免资源消耗(p, 魔力值.ID)) return 变身供能.充足;
        if (契约数据(p).getBoolean(消散)) return 变身供能.耗尽;
        // 用完整容量作分母，预留额度不能把接近枯竭的魔力伪装成满值。
        double capacity = 资源管理器.获取基础上限(p, 魔力值.ID);
        return capacity > 0 ? new 变身供能(资源管理器.获取当前值(p, 魔力值.ID) / capacity) : 变身供能.耗尽;
    }

    public static boolean 有魔力(ServerPlayer p) {
        return 供能状态(p).能维持();
    }

    private static 残缺数据 伤口(ServerPlayer p) {
        return p.getData(模组附件.残缺能力).获取残缺数据();
    }

    public static float 本体生命(ServerPlayer p) {
        var tag=契约数据(p);
        if (!tag.contains(原身)) return p.getHealth();
        return tag.getCompound(原身).getFloat("Health");
    }

    /** 当前形态只拥有自己的伤口。本体的切面在变身时并入可见层并锁定，解除时再分离。 */
    public static void 变身(ServerPlayer p) {
        if (!本相生效(p)) return;
        var data=契约数据(p);
        if (data.contains(原身)) return;
        var body=new CompoundTag();
        body.putFloat("Health",p.getHealth());
        data.put(原身,body);
        var form=data.getCompound(形态);
        var combined=new 残缺数据();
        combined.从NBT读取(form.getCompound("Cuts"));
        combined.继承(伤口(p));
        data.remove(形态);
        切换(p,combined,p.getMaxHealth()-form.getFloat("Missing"));
        同步本相(p,body.getFloat("Health"));
    }

    private static void 切换(ServerPlayer p,残缺数据 wounds,float hp) {
        // 换身引起的生命变化不是治疗，先卸下原记录。
        伤口(p).清空();
        p.setHealth(hp);
        破坏服务.恢复快照(p,wounds.写入NBT());
    }

    public static void 解除(ServerPlayer p) {
        var data=契约数据(p);
        data.remove(消散);
        if (!data.contains(原身)) return;
        float health=本体生命(p);
        var original=伤口(p).分层(true);
        var form=new CompoundTag();
        form.put("Cuts",伤口(p).分层(false).写入NBT());
        form.putFloat("Missing",Math.max(0,p.getMaxHealth()-p.getHealth()));
        data.put(形态,form);
        if (health>0) 切换(p,original,health);
        data.remove(原身);
    }

    public static void 恢复状态(ServerPlayer p) {
        var data=契约数据(p);
        if (!生效中(p)) {
            data.remove(原身);
            data.remove(消散);
        } else if (!本相生效(p)) {
            if (data.contains(原身)) 解除(p);
        } else if (!data.contains(原身)) 变身(p);
        else {
            // 旧存档单独保存原身切面。首次加载将其迁入当前可见层。
            var body=data.getCompound(原身);
            if (body.contains("Cuts")) {
                var legacy=new 残缺数据();
                legacy.从NBT读取(body.getCompound("Cuts"));
                伤口(p).继承(legacy);
                body.remove("Cuts");
                破坏服务.恢复快照(p,伤口(p).写入NBT());
            }
        }
        同步本相(p,本体生命(p));
    }

    /** 原身生命是本相完整度的来源；HUD 和出力只读取比例，不再写生命上限。 */
    private static void 同步本相(ServerPlayer p,float health) {
        if (!开华阶段.当前(p).已构建本相()) return;
        float max=资源管理器.获取有效上限(p,本相.ID);
        float value=max*Math.clamp(health/p.getMaxHealth(),0,1);
        if (Math.abs(value-资源管理器.获取当前值(p,本相.ID))<1e-5) return;
        资源管理器.强制设置(p,本相.ID,value);
        资源管理器.确保资源就绪(p,出力占用.ID);
        出力管理器.更新(p);
        资源管理器.同步(p);
    }

    public static float 受创后(ServerPlayer p,float damage,net.minecraft.world.damagesource.DamageSource source) {
        var exposed=INSTANCE.受击本体生命(p,source);
        return exposed.isEmpty() ? 本体生命(p) : Math.max(0,(float)exposed.getAsDouble()-damage);
    }

    public static void 本体受击(ServerPlayer p,float damage,net.minecraft.world.damagesource.DamageSource source) {
        float health=受创后(p,damage,source);
        if (health==本体生命(p)) return;
        契约数据(p).getCompound(原身).putFloat("Health",health);
        同步本相(p,health);
    }

    public static void tick(ServerPlayer p) {
        if (p.tickCount % 修复间隔 != 0) return;
        if (!生效中(p)) {
            同步本相(p,p.getHealth());
            return;
        }
        if (本体生命(p)<=0 || !有魔力(p)) return;
        if (!com.v2t.puellamagi.system.destruction.结构损伤.允许自然恢复(p)) return;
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
    }
}
