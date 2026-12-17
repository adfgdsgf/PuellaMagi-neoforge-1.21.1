package com.v2t.puellamagi.system.soulgem.item;

import com.v2t.puellamagi.system.contract.契约管理器;
import com.v2t.puellamagi.foundation.item.绑定物品数据;
import com.v2t.puellamagi.api.contract.I契约;
import com.v2t.puellamagi.api.类型定义.魔法少女类型;
import com.v2t.puellamagi.system.series.impl.灵魂宝石系列;
import com.v2t.puellamagi.system.transformation.魔法少女类型注册表;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.player.Player;
import java.util.Optional;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * 灵魂宝石NBT数据读写工具
 *
 * 基于通用绑定物品数据，添加灵魂宝石特有字段：
 * - SoulGemAbility: 发放时契约的固有能力，决定物品外观
 * - State: 状态（冗余存储，方便客户端显示）
 *
 * 通用字段（委托给绑定物品数据）：
 * - OwnerUUID: 所有者UUID
 * - OwnerName: 所有者名称
 * - Timestamp: 有效时间戳
 */
public final class 灵魂宝石数据 {

    // 特有字段的NBT键名
    private static final String TAG_能力 = "SoulGemAbility";
    private static final String TAG_STATE = "State";

    private 灵魂宝石数据() {}

    //==================== 通用字段（委托）====================

    @Nullable
    public static UUID 获取所有者UUID(ItemStack stack) {
        return 绑定物品数据.获取所有者UUID(stack);
    }

    @Nullable
    public static String 获取所有者名称(ItemStack stack) {
        return 绑定物品数据.获取所有者名称(stack);
    }

    public static long 获取时间戳(ItemStack stack) {
        return 绑定物品数据.获取时间戳(stack);
    }

    public static void 设置所有者(ItemStack stack, UUID uuid, String name) {
        绑定物品数据.设置所有者(stack, uuid, name);
    }

    public static void 设置时间戳(ItemStack stack, long timestamp) {
        绑定物品数据.设置时间戳(stack, timestamp);
    }

    public static boolean 是已绑定宝石(ItemStack stack) {
        return 绑定物品数据.是已绑定(stack);
    }

    public static boolean 是空白宝石(ItemStack stack) {
        return !绑定物品数据.是已绑定(stack);
    }

    public static boolean 属于玩家(ItemStack stack, UUID playerUUID) {
        return 绑定物品数据.属于玩家(stack, playerUUID);
    }

    // ==================== 特有字段（状态）====================

    public static 灵魂宝石状态 获取状态(ItemStack stack) {
        var tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (tag != null && tag.contains(TAG_STATE)) {
            return 灵魂宝石状态.fromString(tag.getString(TAG_STATE));
        }
        return 灵魂宝石状态.NORMAL;
    }

    public static void 设置状态(ItemStack stack, 灵魂宝石状态 state) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putString(TAG_STATE, state.getSerializeName()));
    }

    /** 固有能力来自契约类型，未变身时也可解析，借来的技能不改变宝石。 */
    public static Optional<ResourceLocation> 契约造型(Player player) {
        return 契约管理器.获取契约(player)
                .filter(I契约::是否已契约)
                .filter(c -> 灵魂宝石系列.ID.equals(c.获取系列ID()))
                .map(I契约::获取类型ID)
                .flatMap(魔法少女类型注册表::获取)
                .filter(t -> 灵魂宝石系列.ID.equals(t.获取所属系列()))
                .map(魔法少女类型::获取固有能力ID);
    }

    @Nullable
    public static ResourceLocation 获取造型(ItemStack stack) {
        var data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? null : 解析造型(data.copyTag());
    }

    @Nullable
    static ResourceLocation 解析造型(net.minecraft.nbt.CompoundTag tag) {
        String key = tag.getString(TAG_能力);
        return key.isBlank() ? null : ResourceLocation.tryParse(key);
    }

    public static void 写入造型(ItemStack stack, ResourceLocation ability) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putString(TAG_能力, ability.toString()));
    }

    /** 仅在服务端校验有效时间戳后调用，所有者离线时等待下次检查。 */
    public static boolean 补录旧造型(ItemStack stack, MinecraftServer server) {
        if (获取造型(stack) != null) return false;
        UUID owner = 获取所有者UUID(stack);
        if (owner == null) return false;
        var ability = 契约造型(server.getPlayerList().getPlayer(owner));
        ability.ifPresent(id -> 写入造型(stack, id));
        return ability.isPresent();
    }

    public static void 初始化(ItemStack stack, Player owner, long timestamp) {
        绑定物品数据.初始化绑定(stack, owner.getUUID(), owner.getName().getString(), timestamp);
        设置状态(stack, 灵魂宝石状态.NORMAL);
        契约造型(owner).ifPresent(id -> 写入造型(stack, id));
    }
}
