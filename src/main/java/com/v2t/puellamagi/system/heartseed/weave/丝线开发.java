package com.v2t.puellamagi.system.heartseed.weave;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.v2t.puellamagi.core.event.核心事件;
import com.v2t.puellamagi.core.registry.ModCapabilities;
import com.v2t.puellamagi.system.skill.技能条目;
import com.v2t.puellamagi.system.skill.技能管理器;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import java.util.*;

/** 玩家永久拥有的丝线技能。契约决定能否使用，不拥有也不清理这些记录。 */
public final class 丝线开发 {
    public static final int 名称长度 = 12;
    public record 记录(ResourceLocation id,String 名称,丝线参数 参数) {
        static final Codec<记录> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("id").forGetter(记录::id),
                Codec.string(1,名称长度).fieldOf("name").forGetter(记录::名称),
                丝线参数.CODEC.fieldOf("properties").forGetter(记录::参数)).apply(i,记录::new));
    }

    public static final Codec<丝线开发> CODEC = RecordCodecBuilder.create(i -> i.group(
            记录.CODEC.listOf().fieldOf("skills").forGetter(v -> List.copyOf(v.所有.values())),
            ResourceLocation.CODEC.fieldOf("selected").forGetter(丝线开发::当前)).apply(i,丝线开发::new));

    private final Map<ResourceLocation,记录> 所有;
    private final Map<ResourceLocation,String> 名册;
    private final ResourceLocation 当前;
    private static ResourceLocation 默认() { return 丝线技能.INSTANCE.获取ID(); }
    public static final 丝线开发 空 = new 丝线开发(List.of(),默认());

    private 丝线开发(List<记录> skills,ResourceLocation selected) {
        var records = new LinkedHashMap<ResourceLocation,记录>();
        var names = new LinkedHashMap<ResourceLocation,String>();
        for (var skill : skills) {
            records.put(skill.id,skill);
            names.put(skill.id,skill.名称);
        }
        所有 = Collections.unmodifiableMap(records);
        名册 = Collections.unmodifiableMap(names);
        当前 = records.containsKey(selected) ? selected : 默认();
    }

    public static 丝线开发 读取(Player p) {
        return p.getExistingData(ModCapabilities.丝线开发记录).orElse(空);
    }

    public Map<ResourceLocation,String> 名册() { return 名册; }
    public Optional<记录> 查找(ResourceLocation id) { return Optional.ofNullable(所有.get(id)); }
    public ResourceLocation 当前() { return 当前; }
    public 丝线参数 当前参数() { return 查找(当前).map(记录::参数).orElse(丝线参数.默认); }

    public boolean 可命名(ResourceLocation id,String name) {
        return !name.isBlank() && name.length()<=名称长度 && name.equals(name.strip())
                && name.codePoints().noneMatch(c -> Character.isISOControl(c) || c == '§' || Character.getType(c)==Character.FORMAT)
                && 名册.entrySet().stream().noneMatch(e -> !e.getKey().equals(id) && e.getValue().equalsIgnoreCase(name));
    }

    丝线开发 保存(ResourceLocation id,String name,丝线参数 settings) {
        if (!可命名(id,name)) return this;
        boolean create = id.equals(默认());
        if (!create && !所有.containsKey(id)) return this;
        var newId = create ? 技能条目.编号(默认(),UUID.randomUUID()) : id;
        var values = new LinkedHashMap<>(所有);
        values.put(newId,new 记录(newId,name,settings));
        return new 丝线开发(List.copyOf(values.values()),当前);
    }

    丝线开发 删除(ResourceLocation id) {
        if (!所有.containsKey(id)) return this;
        return new 丝线开发(所有.values().stream().filter(s -> !s.id.equals(id)).toList(),当前);
    }

    丝线开发 选用(ResourceLocation id) {
        if (当前.equals(id) || !(默认().equals(id) || 所有.containsKey(id))) return this;
        return new 丝线开发(List.copyOf(所有.values()),id);
    }

    public static void 编辑(ServerPlayer p,ResourceLocation id,String name,Optional<丝线参数> data) {
        if (!技能管理器.获取可用技能(p).contains(默认())) return;
        if (data.isPresent() && !丝线预算.读取(p).可保存(data.get())) {
            p.displayClientMessage(Component.translatable("thread.design.range"),true);
            return;
        }
        var old = 读取(p);
        var next = data.map(settings -> old.保存(id,name,settings)).orElseGet(() -> old.删除(id));
        if (next == old) {
            p.displayClientMessage(Component.translatable("thread.design.invalid"),true);
            return;
        }
        if (data.isEmpty()) {
            for (var preset : p.getData(ModCapabilities.技能能力).获取所有预设())
                for (var slot : preset.获取槽位列表()) if (id.equals(slot.获取技能ID())) slot.清空();
            核心事件.同步技能能力(p);
        }
        p.setData(ModCapabilities.丝线开发记录,next);
    }
}
