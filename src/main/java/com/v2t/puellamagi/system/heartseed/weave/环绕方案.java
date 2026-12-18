package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.system.heartseed.cost.魔力掌控;
import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.core.network.packets.s2c.变身同步包;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.foundation.network.网络工具;
import com.v2t.puellamagi.system.skill.技能管理器;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import java.util.List;

/** 存档只含玩家的原图。世界中的断线、张力和占用均不写回原图。 */
public record 环绕方案(int 选中, List<环绕图> 图稿) {
    public static final int 数量 = 3;
    private static final String 键 = "puellamagi:weave_patterns";
    public 环绕方案 {
        图稿 = List.copyOf(图稿);
        if (选中 < 0 || 选中 >= 数量 || 图稿.size() != 数量) throw new IllegalArgumentException("Invalid plan slot");
    }
    public 环绕图 当前() { return 图稿.get(选中); }

    public static 环绕方案 读取(Player player) {
        var tag = player.getData(模组附件.变身能力).获取能力数据().getCompound(键);
        var plans = new java.util.ArrayList<环绕图>();
        for (int i = 0; i < 数量; i++) {
            try { plans.add(环绕图.解码(tag.getIntArray(String.valueOf(i)))); }
            catch (IllegalArgumentException ignored) { plans.add(环绕图.空); }
        }
        return new 环绕方案(Math.clamp(tag.getInt("selected"),0,数量-1),plans);
    }

    public static double 标准高度(Player player) { return player.getDimensions(net.minecraft.world.entity.Pose.STANDING).height(); }
    public static double 标准半径(Player player) { return 环绕图.半径(player.getDimensions(net.minecraft.world.entity.Pose.STANDING).width()); }

    static 线材.注入 注入(Player player) { return new 线材.注入(1,环绕技能.INSTANCE.获取投入档位(player)); }
    public static double 线径() { return new 线材.注入(1,1).凝成().直径(); }

    public static 环绕线组 排布(Player player,环绕图 draft) {
        return 排布(player,draft,线径());
    }

    static 环绕线组 排布(Player player,环绕图 draft,double diameter) {
        return 环绕线组.布置(draft,标准半径(player),标准高度(player),diameter);
    }

    /** 切换整幅图稿时可复用当前环绕占用。上限取资源池同步值，含本相受损带来的变化。 */
    public static 布线余量 余量(Player p) {
        var id = com.v2t.puellamagi.system.resource.impl.出力占用.ID;
        if (com.v2t.puellamagi.system.resource.资源管理器.是否豁免资源消耗(p,id)) return 布线余量.无限;
        var material = 注入(p);
        int current = p.getExistingData(模组附件.环绕显现).map(环绕线组::净占用).orElse(0);
        var pool = p.getData(模组附件.资源池能力);
        var 计量 = 魔力掌控.计量(p,魔力掌控.织命);
        double 比例 = 丝线掌控.需求比例(魔力掌控.修习(p),丝线参数.默认,1);
        return 布线余量.计算(pool.获取有效上限(id),pool.获取当前值(id),current,material.占用(1),
                心之种配置.每段长度.get(),计量.塑形(比例));
    }

    public void 保存(ServerPlayer p) {
        if (!技能管理器.获取可用技能(p).contains(环绕技能.INSTANCE.获取ID())) return;
        var cap = p.getData(模组附件.变身能力);
        var tag = new net.minecraft.nbt.CompoundTag();
        tag.putInt("selected",选中);
        for (int i = 0; i < 数量; i++) tag.putIntArray(String.valueOf(i),图稿.get(i).编码());
        cap.获取能力数据().put(键,tag);
        网络工具.发送给玩家(p, new 变身同步包(p.getUUID(),cap.写入NBT()));
    }
}
