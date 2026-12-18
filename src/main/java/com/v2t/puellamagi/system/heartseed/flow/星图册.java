package com.v2t.puellamagi.system.heartseed.flow;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.v2t.puellamagi.core.network.packets.s2c.星图同步包;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.foundation.network.网络工具;
import com.v2t.puellamagi.system.heartseed.魔力技能;
import com.v2t.puellamagi.system.skill.技能条目;
import com.v2t.puellamagi.system.skill.技能管理器;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import java.util.*;

/** 图册随角色保存。当前使用的编号单独同步，切换时无需再发送画稿。 */
public final class 星图册 {
    public record 图页(ResourceLocation 编号, String 名称, 魔力构型 图) {
        public static final Codec<图页> 编码 = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("id").forGetter(图页::编号),
                Codec.string(1,技能条目.名称长度).fieldOf("name").forGetter(图页::名称),
                魔力构型.编码.fieldOf("chart").forGetter(图页::图)).apply(i,图页::new));
    }
    public static final Codec<星图册> 编码 = 图页.编码.listOf().xmap(星图册::new, 星图册::全部).fieldOf("pages").codec();
    private final Map<ResourceLocation,图页> 图集 = new LinkedHashMap<>();
    private final Map<ResourceLocation,String> 名录 = new LinkedHashMap<>();
    private final Map<ResourceLocation,String> 名册 = Collections.unmodifiableMap(名录);
    private long 修订;

    public 星图册() {}
    private 星图册(List<图页> 初始) { 合入(false,初始,Optional.empty()); }

    public static 星图册 读取(Player p) { return p.getData(模组附件.个人星图); }
    public static ResourceLocation 基础() { return 魔力技能.INSTANCE.获取ID(); }
    public static ResourceLocation 当前(Player p) {
        return p.getExistingData(模组附件.使用星图).orElseGet(星图册::基础);
    }

    public long 修订() { return 修订; }
    public List<图页> 全部() { return List.copyOf(图集.values()); }
    public Map<ResourceLocation,String> 名册() { return 名册; }
    public 魔力构型 构型(ResourceLocation id) {
        var 页 = 图集.get(id);
        return 页 == null ? 魔力构型.默认 : 页.图();
    }

    public void 合入(boolean 重置,List<图页> 新页,Optional<ResourceLocation> 移除) {
        if (重置) {
            图集.clear();
            名录.clear();
        }
        移除.ifPresent(id -> {
            图集.remove(id);
            名录.remove(id);
        });
        for (var 页 : 新页) {
            图集.put(页.编号(),页);
            名录.put(页.编号(),页.名称());
        }
        修订++;
    }

    public static void 同步(ServerPlayer 玩家) {
        var 所有 = 读取(玩家).全部();
        int 每批 = 星图同步包.每批;
        for (int i=0; i<所有.size() || i==0; i+=每批)
            网络工具.发送给玩家(玩家,new 星图同步包(i==0,所有.subList(i,Math.min(i+每批,所有.size())),Optional.empty()));
    }

    public void 编辑(ServerPlayer 玩家, ResourceLocation id, String 名称, Optional<魔力构型> 图) {
        if (!技能管理器.获取可用技能(玩家).contains(基础())) return;
        boolean 新建 = id.equals(基础());
        if (!新建 && !图集.containsKey(id)) return;
        if (图.isEmpty()) {
            if (新建) return;
            if (id.equals(当前(玩家))) {
                魔力技能.INSTANCE.关闭时(玩家,玩家.level());
                玩家.removeData(模组附件.使用星图);
            }
            技能条目.卸下(玩家,id);
            更新(玩家,List.of(),Optional.of(id));
            return;
        }
        if (!技能条目.可命名(名册,id,名称)) {
            玩家.displayClientMessage(Component.translatable("flow.duplicate"),true);
            return;
        }
        var 编号 = 新建 ? 技能条目.编号(基础(),UUID.randomUUID()) : id;
        更新(玩家,List.of(new 图页(编号,名称,图.get())),Optional.empty());
        if (!魔力技能.INSTANCE.是否开启(玩家) && 图.get().路().可用()) 玩家.setData(模组附件.使用星图,编号);
    }

    private void 更新(ServerPlayer 玩家,List<图页> 写入,Optional<ResourceLocation> 移除) {
        合入(false,写入,移除);
        网络工具.发送给玩家(玩家,new 星图同步包(false,写入,移除));
    }
}
