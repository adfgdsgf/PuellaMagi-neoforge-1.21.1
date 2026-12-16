package com.v2t.puellamagi.system.adaptation.content.darkness;

import com.v2t.puellamagi.常量;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.AirBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/** 独立的可替换光源，避免清理时误删原版光源。区块重新载入后由计划刻回收失去持有者的光源。 */
public final class 随身光源 extends AirBlock {
    private static final DeferredRegister.Blocks 方块 = DeferredRegister.createBlocks(常量.MOD_ID);
    private static final Supplier<随身光源> 光源 = 方块.register("personal_light", 随身光源::new);
    private static final BooleanProperty 洞穴空气 = BooleanProperty.create("cave_air");
    private static final int 检查间隔 = 20;
    private static final int 更新标志 = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private record 位置(ServerLevel 世界, BlockPos 坐标) {}
    private record 光照(位置 目标, int 亮度) {}
    private static final Map<UUID, 光照> 持有光源 = new HashMap<>();

    public static void 注册(IEventBus 总线) {
        方块.register(总线);
    }

    private 随身光源() {
        super(Properties.of().noCollission().noOcclusion().replaceable().noLootTable()
                .noTerrainParticles().pushReaction(PushReaction.DESTROY)
                .lightLevel(LightBlock.LIGHT_EMISSION));
        registerDefaultState(defaultBlockState().setValue(LightBlock.LEVEL, LightBlock.MAX_LEVEL));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(洞穴空气, LightBlock.LEVEL);
    }

    private static boolean 可放置(BlockState 状态) {
        return 状态.is(Blocks.AIR) || 状态.is(Blocks.CAVE_AIR) || 状态.is(光源.get());
    }

    static void 跟随(ServerPlayer 玩家, int 亮度) {
        ServerLevel 世界 = 玩家.serverLevel();
        BlockPos 坐标 = BlockPos.containing(玩家.getEyePosition());
        if (!可放置(世界.getBlockState(坐标))) 坐标 = 玩家.blockPosition();
        BlockState 原状态 = 世界.getBlockState(坐标);
        位置 目标 = new 位置(世界, 坐标);
        UUID 玩家ID = 玩家.getUUID();
        var 之前 = 持有光源.get(玩家ID);
        var 当前 = new 光照(目标, 亮度);
        if (当前.equals(之前) && 原状态.is(光源.get())) return;
        if (亮度 <= 0 || !可放置(原状态)) {
            撤回(玩家ID);
            return;
        }
        持有光源.put(玩家ID, 当前);
        if (之前 != null && !之前.目标.equals(目标)) 刷新(之前.目标);
        刷新(目标);
    }

    public static void 撤回(UUID 玩家ID) {
        var 之前 = 持有光源.remove(玩家ID);
        if (之前 != null) 刷新(之前.目标);
    }

    /** 同格光源取最高出力，最亮的玩家离开时恢复其余玩家的亮度。 */
    private static int 刷新(位置 目标) {
        var 世界 = 目标.世界;
        var 坐标 = 目标.坐标;
        if (!世界.getChunkSource().hasChunk(SectionPos.blockToSectionCoord(坐标.getX()),
                SectionPos.blockToSectionCoord(坐标.getZ()))) return 0;
        int 亮度 = 0;
        for (var 光 : 持有光源.values()) {
            if (光.目标.equals(目标)) 亮度 = Math.max(亮度, 光.亮度);
        }
        if (亮度 == 0) {
            恢复空气(世界, 坐标);
            return 0;
        }
        var 原状态 = 世界.getBlockState(坐标);
        if (!可放置(原状态)) return 0;
        var 发光 = 原状态.is(光源.get()) ? 原状态 :
                光源.get().defaultBlockState().setValue(洞穴空气, 原状态.is(Blocks.CAVE_AIR));
        发光 = 发光.setValue(LightBlock.LEVEL, 亮度);
        if (发光 != 原状态) 世界.setBlock(坐标, 发光, 更新标志);
        return 亮度;
    }

    public static void 清理全部() {
        for (UUID id : java.util.List.copyOf(持有光源.keySet())) 撤回(id);
    }

    private static void 恢复空气(ServerLevel 世界, BlockPos 坐标) {
        BlockState 状态 = 世界.getBlockState(坐标);
        if (!状态.is(光源.get())) return;
        Block 空气 = 状态.getValue(洞穴空气) ? Blocks.CAVE_AIR : Blocks.AIR;
        世界.setBlock(坐标, 空气.defaultBlockState(), 更新标志);
    }

    @Override
    protected void onPlace(BlockState 状态, net.minecraft.world.level.Level 世界, BlockPos 坐标,
                           BlockState 原状态, boolean 移动) {
        if (!世界.isClientSide) 世界.scheduleTick(坐标, this, 检查间隔);
    }

    @Override
    protected void tick(BlockState 状态, ServerLevel 世界, BlockPos 坐标, RandomSource 随机) {
        if (刷新(new 位置(世界, 坐标)) > 0) {
            世界.scheduleTick(坐标, this, 检查间隔);
        }
    }
}
