// 文件路径: src/main/java/com/v2t/puellamagi/core/registry/ModWorldGen.java

package com.v2t.puellamagi.core.registry;

import com.mojang.serialization.MapCodec;
import com.v2t.puellamagi.kekkai.worldgen.结界区块生成器;
import com.v2t.puellamagi.常量;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import java.util.function.Supplier;

/**
 * 世界生成相关的注册表——目前只有结界的区块生成器。
 *
 * <h2>为什么区块生成器必须注册 codec</h2>
 * 维度 JSON 里的 {@code "generator": { "type": "..." }} 那个 type
 * 查的就是这张注册表。没注册的话数据包加载时会报「未知生成器类型」，
 * 而症状是<b>整个维度不存在</b>——结界展开会一路失败到
 * {@code 结界管理器#展开} 里那句「结界维度不存在」。
 *
 * <h2>为什么用 DeferredRegister 而不是直接往注册表里塞</h2>
 * {@code Registries.CHUNK_GENERATOR} 是原版注册表，在 Forge 下必须
 * 通过注册事件写入。DeferredRegister 把「什么时候写」交给 Forge，
 * 与本项目其余注册表（{@link ModItems}、{@link ModEntities}）保持同一套写法。
 *
 * <p>注册名 {@code kekkai} 与维度 JSON 里的 {@code puellamagi:kekkai} 对应。
 * 改名等于让已有存档的维度读不出生成器，故等同弃档。</p>
 */
public class ModWorldGen {

    public static final DeferredRegister<MapCodec<? extends ChunkGenerator>> CHUNK_GENERATORS =
            DeferredRegister.create(Registries.CHUNK_GENERATOR, 常量.MOD_ID);

    /**
     * 结界区块生成器。
     *
     * <p>它取代了原先 {@code kekkai.json} 里的 {@code minecraft:flat}。
     * 换掉的理由是超平坦生成器<b>只认坐标</b>，无法回答「这一格属于谁、
     * 那个人展开时朝哪边」——而那正是内容分派与朝向对齐的前提
     * （见 {@code 结界区块生成器} 的类注释）。</p>
     */
    public static final Supplier<MapCodec<? extends ChunkGenerator>> KEKKAI =
            CHUNK_GENERATORS.register("kekkai", () -> 结界区块生成器.CODEC);

    public static void register(IEventBus modEventBus) {
        CHUNK_GENERATORS.register(modEventBus);
    }
}
