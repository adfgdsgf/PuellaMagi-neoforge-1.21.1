package com.v2t.puellamagi.mixin.kekkai;

import com.v2t.puellamagi.kekkai.client.结界区块存储;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Supplier;

/**
 * 把每个 {@link ClientLevel} 的区块存储换成 {@link 结界区块存储}。
 *
 * <h2>为什么必须在构造时换，而不是事后替换</h2>
 * {@code chunkSource} 是 {@code final}，且世界一建好就会立刻被收包逻辑使用。
 * 事后替换意味着存在一个"旧存储已经收了几个区块、新存储却是空的"的窗口，
 * 那几个区块从此不可见也不可卸载。构造末尾替换则不存在这个窗口。
 *
 * <h2>为什么对<b>所有</b>世界替换，而不只是结界世界</h2>
 * 直觉上只有结界世界需要"存得下远处区块"。但受害者其实是<b>宿主世界</b>：
 * 服务端把玩家搬进结界后会发一个 {@code SetChunkCacheCenter}（结界坐标），
 * 而原版的 {@code updateViewCenter} 会把新中心视距外的区块全部丢弃——
 * 这个包若落在宿主世界的存储上，宿主的地形就被整片清空，
 * 且服务端不会重发（它认为客户端早有），于是"出来之后只剩天空"且无法自愈。
 *
 * <p>故两边都得换。只换一边等于只修一半，而剩下那一半的症状
 * （出来只剩天空）看起来与结界渲染毫无关系，极难归因。</p>
 *
 * <h2>代价</h2>
 * 原版靠"数组把远处区块挤出去"隐式控制内存；换成 Map 之后这条隐式路径没有了，
 * 卸载完全依赖服务端显式发来的 {@code ForgetLevelChunk} 包。
 * 这在协议上是成立的（原版服务端一定会发），且把"何时卸载"收成了唯一来源；
 * 但若某个服务端实现不发那个包，客户端内存会持续增长。
 * 这是与沉浸式传送门同源的取舍。
 */
@Mixin(ClientLevel.class)
public abstract class KekkaiClientChunkSourceMixin {

    @Mutable
    @Shadow
    @Final
    private ClientChunkCache chunkSource;

    /**
     * 构造末尾替换。
     *
     * <p>参数用裸类型（{@code ResourceKey} / {@code Holder} / {@code Supplier}）：
     * 泛型在字节码里已被擦除，Mixin 只按擦除后的描述符匹配。写成带泛型的形式
     * 反而会因为导入不同的类型参数而在不同映射下失配。</p>
     */
    @Inject(method = "<init>", at = @At("RETURN"))
    private void puellamagi$替换区块存储(
            ClientPacketListener 连接,
            ClientLevel.ClientLevelData 世界数据,
            ResourceKey 维度,
            Holder 维度类型,
            int 加载距离,
            int 模拟距离,
            Supplier 性能分析器,
            LevelRenderer 渲染器,
            boolean 调试世界,
            long 群系种子,
            CallbackInfo ci) {
        ClientLevel 世界 = (ClientLevel) (Object) this;
        this.chunkSource = new 结界区块存储(世界, 加载距离);
    }
}
