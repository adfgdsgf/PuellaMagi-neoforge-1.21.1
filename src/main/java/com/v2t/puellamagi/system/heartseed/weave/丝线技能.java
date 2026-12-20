package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.foundation.data.资源工具;
import com.v2t.puellamagi.foundation.input.技能交互;
import com.v2t.puellamagi.foundation.input.拖动轴;
import com.v2t.puellamagi.foundation.operation.技巧;
import com.v2t.puellamagi.foundation.operation.运用会话;
import com.v2t.puellamagi.core.network.packets.s2c.造物显现包;
import com.v2t.puellamagi.system.development.拖动技能;
import com.v2t.puellamagi.system.development.运用入口;
import com.v2t.puellamagi.system.heartseed.cost.投入选择;
import com.v2t.puellamagi.常量;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;

public enum 丝线技能 implements 拖动技能, 投入选择, com.v2t.puellamagi.api.可定制技能 {
    INSTANCE;

    private final ResourceLocation id = 资源工具.本mod("weave");

    @Override public Map<ResourceLocation,String> 变体(Player p) { return 丝线开发.读取(p).名册(); }
    @Override public ResourceLocation 当前变体(Player p) { return 丝线开发.读取(p).当前(); }
    @Override public void 选用(ServerPlayer p, ResourceLocation key) {
        var old = 丝线开发.读取(p);
        var next = old.选用(key);
        if (old != next) p.setData(模组附件.丝线开发记录,next);
    }

    @Override public 造物显现包 远处显现(ServerPlayer 来源,java.util.UUID 编号) {
        var 线=来源.getExistingData(模组附件.丝线显现).orElse(null);
        if (线!=null) {
            var 各线=线.各线().stream().filter(l -> l.编号()!=0 && !l.轨迹().手持()).toList();
            线=各线.isEmpty()?null:new 线组快照(各线,false);
        }
        var 尾=来源.getExistingData(模组附件.连线悬丝).orElse(null);
        return new 造物显现包(来源.level().dimension().location(),编号,来源.getUUID(),
                com.v2t.puellamagi.system.heartseed.魔力底色.读取(来源).值(),Vec3.ZERO,null,线,尾);
    }

    @Override public ResourceLocation 获取ID() { return id; }
    @Override public Component 获取名称() { return Component.translatable(id.toLanguageKey("skill")); }
    @Override public Component 获取描述() {
        return 获取描述(Component.translatable("gui.puellamagi.slot_key"));
    }
    @Override public Component 获取描述(Component slot) {
        var key = id.toLanguageKey("skill") + ".desc";
        var modifier = Component.keybind(常量.技能修饰键标识);
        return Component.empty().append(slot.copy().withStyle(net.minecraft.ChatFormatting.AQUA))
                .append(Component.translatable(key)).append("\n")
                .append(modifier.withStyle(net.minecraft.ChatFormatting.AQUA))
                .append(Component.translatable(key + ".modified",slot))
                .append("\n").append(Component.translatable(id.toLanguageKey("skill")+".guide")
                        .withStyle(net.minecraft.ChatFormatting.GRAY,net.minecraft.ChatFormatting.ITALIC));
    }
    @Override public ResourceLocation 获取图标() { return 资源工具.技能图标(id.getPath()); }
    @Override public boolean 接收交互(Player p, 技能交互 input) {
        if (input == 技能交互.中键)
            return p.getExistingData(模组附件.丝线显现).map(group -> group.各线().stream().anyMatch(l -> l.轨迹().手持())).orElse(false);
        return 拖动技能.super.接收交互(p,input);
    }
    @Override public OptionalInt 拖动目标(Player p) {
        return 牵引选取.瞄准(p, p.getExistingData(模组附件.丝线显现).orElse(线组快照.准备));
    }
    @Override public boolean 可继续拖动(Player p,int handle) {
        return 牵引选取.可拖动(p,p.getExistingData(模组附件.丝线显现).orElse(线组快照.准备),handle);
    }
    @Override public double 平移行程(Player p,int handle) {
        var group = p.getExistingData(模组附件.丝线显现).orElse(线组快照.准备);
        for (var entry : group.各线()) {
            if (entry.编号() == handle && entry.多支点())
                return 心之种配置.摆动限速.get();
        }
        return 0;
    }

    @Override public Vec3 读取拖动(拖动轴 axis, double interval) { return axis.取平面甩速(interval); }
    @Override public OptionalInt 跟拍实体(Player p, int handle) {
        var group = p.getExistingData(模组附件.丝线显现).orElse(null);
        if (group != null && group.操纵中()) {
            for (var line : group.各线()) {
                if (line.编号() == handle && line.甩动中() && line.轨迹().目标实体() != 0)
                    return OptionalInt.of(line.轨迹().目标实体());
            }
        }
        return OptionalInt.empty();
    }
    @Override public boolean 支持修饰键() { return true; }
    @Override public Optional<Component> 应用投入(ServerPlayer p, int next) {
        return 是否开启(p) ? 运用入口.会话(p, this).调整投入(p, next) : Optional.empty();
    }
    @Override public Map<技能交互, 技巧> 交互表() { return 织命运用.交互表; }
    @Override public 运用会话<ServerPlayer, ?> 创建会话() { return 织命运用.创建(); }
}
