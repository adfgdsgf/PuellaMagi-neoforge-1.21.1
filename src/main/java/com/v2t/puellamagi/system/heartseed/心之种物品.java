package com.v2t.puellamagi.system.heartseed;

import com.v2t.puellamagi.system.heartseed.meditation.灵思;
import com.v2t.puellamagi.api.item.I绑定物品;
import com.v2t.puellamagi.core.registry.模组物品;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.foundation.item.绑定物品数据;
import com.v2t.puellamagi.system.contract.契约管理器;
import com.v2t.puellamagi.system.series.impl.心之种系列;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import java.util.UUID;
import com.v2t.puellamagi.system.magic.波动物品;
import com.v2t.puellamagi.foundation.magic.魔力波动;
import com.v2t.puellamagi.foundation.magic.波动采样;

/** 每份契约只签发一次。物品只携带归属和外观，不能写回开华阶段或本相。 */
public final class 心之种物品 extends Item implements I绑定物品, 波动物品 {
    private static final String 签发记录 = "HeartSeedIssued";

    @Override public void 发出波动(ServerLevel 世界, ItemEntity 掉落, 波动采样 接收) {
        var 栈 = 掉落.getItem();
        var 归属 = 获取所有者UUID(栈);
        if (归属 == null) return;
        var 所有者 = 世界.getServer().getPlayerList().getPlayer(归属);
        if (所有者 != null && 有效(栈, 所有者))
            接收.接收(new 魔力波动(魔力波动.原生波纹(归属), 掉落.position(), 1));
    }

    public 心之种物品() {
        super(new Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant());
    }

    public static void 首次发放(ServerPlayer p) {
        if (!契约管理器.属于系列(p, 心之种系列.ID)) return;
        var data = p.getData(模组附件.契约能力).获取额外数据();
        if (data.contains(签发记录)) return;

        var stack = new ItemStack(模组物品.HEART_SEED.get());
        // 签发凭证只做相等校验，连续重签即便发生在同一毫秒也要区分。
        long stamp = UUID.randomUUID().getMostSignificantBits();
        绑定物品数据.初始化绑定(stack, p.getUUID(), p.getGameProfile().getName(), stamp);
        更新外观(stack, p);
        // 创造模式背包满时 Inventory.add 会直接销毁物品并返回成功。
        var inv = p.getInventory();
        if (inv.getFreeSlot() < 0 || !inv.add(stack)) {
            var drop = new ItemEntity(p.level(), p.getX(), p.getY(), p.getZ(), stack);
            drop.setTarget(p.getUUID());
            if (!p.level().addFreshEntity(drop)) return;
        }
        data.putLong(签发记录, stamp);
    }

    public static boolean 有效(ItemStack stack, ServerPlayer p) {
        return stack.is(模组物品.HEART_SEED.get()) && 绑定物品数据.属于玩家(stack, p.getUUID())
                && 签发匹配(stack, p);
    }

    private static boolean 签发匹配(ItemStack stack, ServerPlayer owner) {
        if (!契约管理器.属于系列(owner, 心之种系列.ID)) return false;
        var data = owner.getData(模组附件.契约能力).获取额外数据();
        return data.contains(签发记录) && data.getLong(签发记录) == 绑定物品数据.获取时间戳(stack);
    }

    private static boolean 更新外观(ItemStack stack, ServerPlayer owner) {
        var stage = 开华阶段.当前(owner);
        if (stack.getOrDefault(DataComponents.CUSTOM_MODEL_DATA, CustomModelData.DEFAULT).value() == stage.ordinal()) {
            return false;
        }
        stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(stage.ordinal()));
        return true;
    }

    /** 解约会清掉对应的签发记录。离线时保留上次外观，待能核对契约时再更新。 */
    private boolean 核对(ItemStack stack, ServerLevel level) {
        UUID id = 获取所有者UUID(stack);
        if (id == null) return false;
        var owner = level.getServer().getPlayerList().getPlayer(id);
        if (owner == null) return false;
        if (签发匹配(stack, owner)) return 更新外观(stack, owner);
        当无效消失时(stack, id);
        return true;
    }

    @Override public void inventoryTick(ItemStack stack, Level level, Entity holder, int slot, boolean selected) {
        if (level instanceof ServerLevel server) 核对(stack, server);
    }

    @Override public boolean onEntityItemUpdate(ItemStack stack, ItemEntity entity) {
        if (entity.level() instanceof ServerLevel server && 核对(stack, server)) entity.setItem(stack.copy());
        return false;
    }

    @Override public InteractionResultHolder<ItemStack> use(Level 世界, Player 玩家, InteractionHand 手) {
        var 物品 = 玩家.getItemInHand(手);
        if (!魔力身.生效中(玩家) || !玩家.getUUID().equals(获取所有者UUID(物品)))
            return InteractionResultHolder.pass(物品);
        if (玩家 instanceof ServerPlayer 主体 && !灵思.捧起(主体, 物品)) return InteractionResultHolder.pass(物品);
        if (灵思.可引导(玩家)) 玩家.startUsingItem(手);
        return InteractionResultHolder.consume(物品);
    }

    @Override public int getUseDuration(ItemStack 物品, LivingEntity 主体) { return 72000; }

    @Override public void releaseUsing(ItemStack 物品, Level 世界, LivingEntity 主体, int 剩余刻数) {
        if (主体 instanceof ServerPlayer 玩家) 灵思.松手(玩家, 物品, getUseDuration(物品, 主体) - 剩余刻数);
    }

    @Override public Component getName(ItemStack stack) {
        String name = 获取所有者名称(stack);
        int 外观 = stack.getOrDefault(DataComponents.CUSTOM_MODEL_DATA, CustomModelData.DEFAULT).value();
        String 键 = 开华阶段.读取(外观) == 开华阶段.芽 ? "item.puellamagi.heart_sprout" : getDescriptionId();
        return name == null ? Component.translatable(键) : Component.translatable(键 + ".named", name);
    }

    @Override public String 获取绑定类型() { return 心之种系列.ID.getPath(); }
    @Override public @Nullable UUID 获取所有者UUID(ItemStack stack) { return 绑定物品数据.获取所有者UUID(stack); }
    @Override public @Nullable String 获取所有者名称(ItemStack stack) { return 绑定物品数据.获取所有者名称(stack); }
    @Override public long 获取时间戳(ItemStack stack) { return 绑定物品数据.获取时间戳(stack); }
    @Override public boolean 是否受删除保护(ItemStack stack) { return 是已绑定(stack); }
}
