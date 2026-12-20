package com.v2t.puellamagi.system.skill;

import com.v2t.puellamagi.core.event.核心事件;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.api.I技能;
import com.v2t.puellamagi.api.可定制技能;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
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

    /** 同一轮枚举产生列表和各作品集的只读快照，界面可据此识别任意技能的增删、改名。 */
    public record 清单(List<ResourceLocation> 条目, Map<可定制技能,Map<ResourceLocation,String>> 名册) {
        public static final 清单 空=new 清单(List.of(),Map.of());

        public boolean 已变更(Player p) {
            for (var 组:名册.entrySet()) {
                if(!组.getValue().equals(组.getKey().变体(p))) return true;
            }
            return false;
        }
    }

    public static 清单 装备清单(Player p) {
        var entries = new ArrayList<ResourceLocation>();
        var groups = new LinkedHashMap<可定制技能,Map<ResourceLocation,String>>();
        for (var base : 技能管理器.获取可用技能(p)) {
            entries.add(base);
            if (技能注册表.获取实例(base).orElse(null) instanceof 可定制技能 skill) {
                var names=skill.变体(p);
                groups.put(skill,names);
                entries.addAll(names.keySet());
            }
        }
        return new 清单(List.copyOf(entries),Map.copyOf(groups));
    }

    public static List<ResourceLocation> 可装备(Player p) { return 装备清单(p).条目(); }

    private static ResourceLocation 来源(ResourceLocation id) {
        int index = id.getPath().indexOf(分隔);
        return index > 0 ? id.withPath(id.getPath().substring(0,index)) : id;
    }

    /** 所有自定义作品继承基础技能的开放范围，不需要读取玩家的作品集。 */
    static boolean 仅留存(ResourceLocation id) {
        return id != null && 技能注册表.仅留存(来源(id));
    }

    public static Optional<ResourceLocation> 基础(Player p,ResourceLocation id) {
        if (id == null || id.getPath().startsWith(分隔)) return Optional.empty();
        var base = 来源(id);
        if (技能注册表.仅留存(base)) return Optional.empty();
        if (base.equals(id)) return Optional.of(id);
        if (p==null) return Optional.empty();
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
