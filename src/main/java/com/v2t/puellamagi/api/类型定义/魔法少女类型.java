package com.v2t.puellamagi.api.类型定义;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import org.jetbrains.annotations.Nullable;

/**
 * 魔法少女类型定义
 *
 * 定义一种魔法少女的基本属性：
 * - 所属系列
 * - 绑定的固有能力
 * - 默认模型
 *
 * 变身时通过类型ID查找对应的能力并激活
 */
public class 魔法少女类型 {

    private final ResourceLocation id;           // 类型ID，如puellamagi:time_manipulator
    private final ResourceLocation 所属系列;      // 系列ID，如 puellamagi:soul_gem
    private final ResourceLocation 固有能力ID;    // 绑定的能力ID
    private final ResourceLocation 默认模型;      // 默认模型路径
    private final ResourceLocation 变身所需物品;  // null表示不需要手持物品
    private final I变身条件 变身条件;
    private final String 名称键;                  // 本地化键名
    private final String 描述键;                  // 本地化键名

    /**
     * 完整构造器。
     */
    public 魔法少女类型(ResourceLocation id,
                        ResourceLocation 所属系列,
                        ResourceLocation 固有能力ID,
                        @Nullable ResourceLocation 默认模型,
                        @Nullable ResourceLocation 变身所需物品,
                        String 名称键,
                        String 描述键) {
        this(id, 所属系列, 固有能力ID, 默认模型, 变身所需物品,
                变身所需物品 == null
                        ? I变身条件.无条件()
                        : 玩家 -> 手持物品匹配(变身所需物品, 玩家),
                名称键, 描述键);
    }

    private 魔法少女类型(ResourceLocation id,
                          ResourceLocation 所属系列,
                          ResourceLocation 固有能力ID,
                          @Nullable ResourceLocation 默认模型,
                          @Nullable ResourceLocation 变身所需物品,
                          I变身条件 变身条件,
                          String 名称键,
                          String 描述键) {
        this.id = id;
        this.所属系列 = 所属系列;
        this.固有能力ID = 固有能力ID;
        this.默认模型 = 默认模型;
        this.变身所需物品 = 变身所需物品;
        this.变身条件 = 变身条件;
        this.名称键 = 名称键;
        this.描述键 = 描述键;
    }

    /**
     * 兼容不需要手持物品的简化构造器。
     */
    public 魔法少女类型(
            ResourceLocation id,
            ResourceLocation 所属系列,
            ResourceLocation 固有能力ID,
            @Nullable ResourceLocation 默认模型) {
        this(id, 所属系列, 固有能力ID, 默认模型, (ResourceLocation) null);
    }

    /**
     * 使用自定义变身条件的简化构造器。
     */
    public 魔法少女类型(
            ResourceLocation id,
            ResourceLocation 所属系列,
            ResourceLocation 固有能力ID,
            @Nullable ResourceLocation 默认模型,
            I变身条件 变身条件) {
        this(id, 所属系列, 固有能力ID, 默认模型, null, 变身条件,
                "girl_type." + id.getNamespace() + "." + id.getPath(),
                "girl_type." + id.getNamespace() + "." + id.getPath() + ".desc");
    }

    /**
     * 带手持物品要求的简化构造器。
     */
    public 魔法少女类型(
            ResourceLocation id,
            ResourceLocation 所属系列,
            ResourceLocation 固有能力ID,
            @Nullable ResourceLocation 默认模型,
            @Nullable ResourceLocation 变身所需物品) {
        this(id, 所属系列, 固有能力ID, 默认模型, 变身所需物品,
                "girl_type." + id.getNamespace() + "." + id.getPath(),
                "girl_type." + id.getNamespace() + "." + id.getPath() + ".desc");
    }

    //==================== Getter ====================

    public ResourceLocation 获取ID() {
        return id;
    }

    public ResourceLocation 获取所属系列() {
        return 所属系列;
    }

    public ResourceLocation 获取固有能力ID() {
        return 固有能力ID;
    }

    @Nullable
    public ResourceLocation 获取默认模型() {
        return 默认模型;
    }

    @Nullable
    public ResourceLocation 获取变身所需物品() {
        return 变身所需物品;
    }

    public Component 获取名称() {
        return Component.translatable(名称键);
    }

    public Component 获取描述() {
        return Component.translatable(描述键);
    }

    public String 获取名称键() {
        return 名称键;
    }

    public String 获取描述键() {
        return 描述键;
    }

    /**
     * 判断玩家当前是否满足类型要求的手持物品条件。
     * 未配置物品要求时允许直接变身；配置后主手或副手任一匹配即可。
     */
    public boolean 满足变身物品条件(Player 玩家) {
        return 变身条件.满足(玩家);
    }

    public String 变身条件提示键() {
        return 变身条件.失败提示键();
    }

    public boolean 满足变身条件(Player 玩家) {
        return 变身条件.满足(玩家);
    }

    private boolean 手持物品匹配(ItemStack 物品) {
        return 匹配物品(变身所需物品, 物品);
    }

    private static boolean 手持物品匹配(ResourceLocation 所需物品, Player 玩家) {
        return 匹配物品(所需物品, 玩家.getMainHandItem())
                || 匹配物品(所需物品, 玩家.getOffhandItem());
    }

    private static boolean 匹配物品(ResourceLocation 所需物品, ItemStack 物品) {
        return 所需物品 != null
                && !物品.isEmpty()
                && 所需物品.equals(BuiltInRegistries.ITEM.getKey(物品.getItem()));
    }

    // ==================== 工具方法 ====================

    @Override
    public String toString() {
        return "魔法少女类型{" +
                "id=" + id +
                ", 系列=" + 所属系列 +
                ", 能力=" + 固有能力ID +
                '}';
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        魔法少女类型 that = (魔法少女类型) o;
        return id.equals(that.id);
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }
}
