package com.v2t.puellamagi.system.skill;

import com.v2t.puellamagi.core.event.核心事件;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.api.I技能;
import com.v2t.puellamagi.api.可定制技能;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** 槽位记录玩家自己的条目 ID。运行时只解析到注册过的基础技能，不向全局注册表写入玩家数据。 */
public final class 技能条目 {
    private 技能条目() {}
    private static final String 分隔 = "/custom/";

    public static final int 名称长度 = 12;

    public static boolean 可命名(java.util.Map<ResourceLocation,String> 名册, ResourceLocation id, String name) {
        return !name.isBlank() && name.length()<=名称长度 && name.equals(name.strip())
                && name.codePoints().noneMatch(c -> Character.isISOControl(c) || c == '§' || Character.getType(c)==Character.FORMAT)
                && 名册.entrySet().stream().noneMatch(e -> !e.getKey().equals(id) && e.getValue().equalsIgnoreCase(name));
    }

    public static void 卸下(net.minecraft.server.level.ServerPlayer p,ResourceLocation id) {
        for (var preset : p.getData(模组附件.技能能力).获取所有预设())
            for (var slot : preset.获取槽位列表()) if (id.equals(slot.获取技能ID())) slot.清空();
        核心事件.同步技能能力(p);
    }

    public static ResourceLocation 编号(ResourceLocation base,UUID key) {
        return base.withSuffix(分隔+key);
    }

    public static List<ResourceLocation> 可装备(Player p) {
        var entries = new ArrayList<ResourceLocation>();
        for (var base : 技能管理器.获取可用技能(p)) {
            entries.add(base);
            if (技能注册表.获取实例(base).orElse(null) instanceof 可定制技能 skill)
                entries.addAll(skill.变体(p).keySet());
        }
        return List.copyOf(entries);
    }

    public static Optional<ResourceLocation> 基础(Player p,ResourceLocation id) {
        int index = id.getPath().indexOf(分隔);
        if (index < 0) return Optional.of(id);
        if (index==0 || p==null) return Optional.empty();
        var base = id.withPath(id.getPath().substring(0,index));
        if (技能注册表.获取实例(base).orElse(null) instanceof 可定制技能 skill && skill.变体(p).containsKey(id))
            return Optional.of(base);
        return Optional.empty();
    }

    public static boolean 匹配(Player p,I技能 skill,ResourceLocation id) {
        return 当前(p,skill,id) && 基础(p,id).filter(skill.获取ID()::equals).isPresent();
    }

    public static boolean 当前(Player p,I技能 skill,ResourceLocation id) {
        return !(skill instanceof 可定制技能 variants) || variants.当前变体(p).equals(id) || variants.基础跟随选用() && skill.获取ID().equals(id);
    }

    public static String 名称(Player p,I技能 skill,ResourceLocation id) {
        return skill instanceof 可定制技能 variants ? variants.变体(p).get(id) : null;
    }

    public static String 简记(Player p,I技能 skill,ResourceLocation id) {
        var name = 名称(p,skill,id);
        return name == null ? skill.获取简记() : name.substring(0,name.offsetByCodePoints(0,1));
    }
}
