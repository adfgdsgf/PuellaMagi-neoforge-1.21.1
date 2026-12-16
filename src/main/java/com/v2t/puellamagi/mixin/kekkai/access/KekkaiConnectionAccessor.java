package com.v2t.puellamagi.mixin.kekkai.access;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * 开一个口子读写 {@code ClientPacketListener#level}。
 *
 * <h2>为什么必须有这个东西</h2>
 * 这是多世界客户端里<b>最隐蔽也最致命</b>的一处。直觉上"客户端当前是哪个世界"
 * 由 {@code Minecraft#level} 说了算，于是预热跨维度区块时只要临时把它指过去
 * 就能复用原版收包逻辑。但原版收包逻辑<b>根本不看 {@code mc.level}</b>：
 *
 * <p>{@code ClientPacketListener} 自己存了一份 {@code level} 字段，
 * {@code handleLevelChunkWithLight}、{@code applyLightData}、
 * {@code handleForgetLevelChunk} 这些方法一律操作 {@code this.level}。
 * 只换 {@code mc.level} 的话，推给结界维度的区块会<b>原封不动地落进宿主世界</b>
 * 的区块缓存里（坐标在几万格之外，玩家永远看不到），
 * 而结界世界那份缓存<b>始终是空的</b>。</p>
 *
 * <p>症状是"切进结界之后只剩天空盒，一个方块都没有"——看起来像渲染管线坏了，
 * 实际上渲染管线毫无问题，它忠实地画出了一个真的空无一物的世界。
 * 这类错误的排查成本极高，因为唯一的观测结果（黑屏）指向的是错误的子系统。</p>
 *
 * <h2>为什么用 Accessor 而不是把收包逻辑抄一遍</h2>
 * 另一条路是自己实现一套"往指定世界写区块"的逻辑。但区块反序列化、光照写入、
 * 方块实体重建这三件事的线格式是 MC 内部细节，每个小版本都在动。
 * 抄一份等于承诺跟着改，而一旦与原版出现细微差异，症状是"某些方块显示错误"，
 * 同样极难定位。
 *
 * <p>换字段则永远走原版那一份实现，不存在分叉的可能。代价只是必须<b>成对借还</b>
 * ——这一点由 {@code 客户端世界池} 用 try/finally 保证，且只有那一处需要看对。</p>
 */
@Mixin(ClientPacketListener.class)
public interface KekkaiConnectionAccessor {

    @Accessor("level")
    ClientLevel puellamagi$getLevel();

    @Accessor("level")
    void puellamagi$setLevel(ClientLevel 世界);
}
