package com.v2t.puellamagi.system.soulgem.survival;

import com.v2t.puellamagi.system.soulgem.data.宝石登记信息;
import com.v2t.puellamagi.system.soulgem.data.灵魂宝石世界数据;
import com.v2t.puellamagi.system.soulgem.effect.持有状态;
import com.v2t.puellamagi.system.soulgem.item.灵魂宝石数据;
import com.v2t.puellamagi.system.soulgem.util.灵魂宝石距离计算;
import com.v2t.puellamagi.system.soulgem.灵魂宝石管理器;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;

import java.util.Optional;

/** 只查询已加载世界。调用者决定何时重构，返回值是站立时的脚底坐标。 */
public final class 宝石重构位置 {
    private 宝石重构位置() {}

    public static Optional<Vec3> 寻找(ServerPlayer p) {
        var server=p.serverLevel().getServer();
        var info=灵魂宝石世界数据.获取(server).获取登记信息(p.getUUID()).orElse(null);
        if (info==null || !info.获取状态().是否有效() || !灵魂宝石距离计算.可以退出假死(p,info,server))
            return Optional.empty();
        // 物品的定期汇报可能晚于拾取或换手。
        if (灵魂宝石管理器.查找玩家背包中的灵魂宝石(p)!=null || 有效宝石(p,p.containerMenu.getCarried()))
            return Optional.empty();
        return 实物位置(p,info)
                .filter(pos -> !持有状态.fromDistance(p.position().distanceTo(pos)).需要假死())
                .flatMap(pos -> 安全落点(p,pos));
    }

    private static boolean 有效宝石(ServerPlayer p,ItemStack stack) {
        return 灵魂宝石管理器.是有效灵魂宝石(stack,p) && 灵魂宝石数据.获取状态(stack).是否有效();
    }

    private static Optional<Vec3> 实物位置(ServerPlayer p,宝石登记信息 info) {
        var level=p.serverLevel();
        return switch (info.获取存储类型枚举()) {
            case 未知 -> Optional.empty();
            case 玩家背包 -> {
                var id=info.获取当前持有者UUID();
                if (id==null || id.equals(p.getUUID())) yield Optional.empty();
                var holder=level.getServer().getPlayerList().getPlayer(id);
                if (holder==null || holder.isRemoved() || holder.serverLevel()!=level ||
                        (!holder.getInventory().hasAnyMatching(stack -> 有效宝石(p,stack))
                        && com.v2t.puellamagi.compat.curios.契约饰品.查找(holder,stack -> 有效宝石(p,stack)).isEmpty())) yield Optional.empty();
                yield Optional.of(holder.position());
            }
            case 掉落物 -> {
                var range=new AABB(p.blockPosition()).inflate(持有状态.超出范围.获取最小距离());
                var items=level.getEntitiesOfClass(ItemEntity.class,range,
                        item -> item.isAlive() && 有效宝石(p,item.getItem()));
                yield items.size()==1 ? Optional.of(items.getFirst().position()) : Optional.empty();
            }
            case 容器 -> {
                var pos=info.获取方块坐标();
                if (pos==null) yield Optional.empty();
                var chunk=level.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(pos.getX()),
                        SectionPos.blockToSectionCoord(pos.getZ()));
                if (chunk==null || !(chunk.getBlockEntity(pos) instanceof Container container)) yield Optional.empty();
                // 旧容器被替换后，查询不能触发新容器的战利品生成。
                if (container instanceof RandomizableContainer loot && loot.getLootTable()!=null) yield Optional.empty();
                yield container.hasAnyMatching(stack -> 有效宝石(p,stack)) ? Optional.of(Vec3.atCenterOf(pos)) : Optional.empty();
            }
        };
    }

    private static Optional<Vec3> 安全落点(ServerPlayer p,Vec3 anchor) {
        var level=p.serverLevel();
        var origin=BlockPos.containing(anchor);
        if (!level.isInWorldBounds(origin) || !level.getWorldBorder().isWithinBounds(anchor.x,anchor.z))
            return Optional.empty();
        var standing=p.getDimensions(Pose.STANDING);
        // 只试宝石所在格及直接相邻的格子，避免沿整列下探到地下或上探到屋顶。
        for (var pos:BlockPos.withinManhattan(origin,1,1,1)) {
            if (!level.isInWorldBounds(pos) || !已加载(level,standing.makeBoundingBox(Vec3.atBottomCenterOf(pos)))) continue;
            var feet=DismountHelper.findSafeDismountLocation(p.getType(),level,pos,true);
            if (feet==null) continue;
            if (pos.equals(origin)) {
                var exact=new Vec3(anchor.x,feet.y,anchor.z);
                if (可站立(p,standing.makeBoundingBox(exact))) return Optional.of(exact);
            }
            if (可站立(p,standing.makeBoundingBox(feet))) return Optional.of(feet);
        }
        return Optional.empty();
    }

    private static boolean 可站立(ServerPlayer p,AABB box) {
        var level=p.serverLevel();
        if (box.minY<level.getMinBuildHeight() || box.maxY>level.getMaxBuildHeight() ||
                !level.getWorldBorder().isWithinBounds(box) || !已加载(level,box) ||
                !level.noCollision(p,box) || !level.isUnobstructed(p,Shapes.create(box))) return false;
        var floor=new AABB(box.minX,box.minY-Mth.EPSILON,box.minZ,box.maxX,box.minY,box.maxZ);
        if (level.findSupportingBlock(p,floor).isEmpty()) return false;
        return level.getBlockStates(box.minmax(floor)).noneMatch(state -> !state.getFluidState().isEmpty()
                || p.getType().isBlockDangerous(state) || state.is(BlockTags.INVALID_SPAWN_INSIDE));
    }

    /** 原版碰撞查询还会读取包围盒外一格的突出碰撞形状。 */
    private static boolean 已加载(ServerLevel level,AABB box) {
        var area=box.inflate(1+Mth.EPSILON);
        for (int x=SectionPos.blockToSectionCoord(area.minX);x<=SectionPos.blockToSectionCoord(area.maxX);x++)
            for (int z=SectionPos.blockToSectionCoord(area.minZ);z<=SectionPos.blockToSectionCoord(area.maxZ);z++)
                if (level.getChunkSource().getChunkNow(x,z)==null) return false;
        return true;
    }
}
