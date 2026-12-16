// 文件路径: src/main/java/com/v2t/puellamagi/core/network/packets/s2c/受控投射物同步包.java

package com.v2t.puellamagi.core.network.packets.s2c;

import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.api.projectile.I受控投射物;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 告诉客户端「这发投射物被接管了 / 放开了」。
 *
 * <h2>这个包是消除"被弹走"观感的关键，而不是可选的锦上添花</h2>
 * 服务端把投射物冻住之后，客户端<b>并不知道</b>这件事，它会照常自行模拟那支箭
 * 继续飞。位置同步每隔几 tick 才来一次，于是画面上是"飞出去→被拽回→再飞出去"。
 *
 * <p>只要客户端不知道它被冻住了，<b>服务端怎么改都没用</b>——这正是此前两次
 * 修正（改钉点、改约束）都没能消掉抖动的原因：两次修的都是服务端。
 * 有了这个包，两端读的是<b>同一个判据</b>（{@link I受控投射物#puellamagi$是否受控()}），
 * 各自的 tick 都在入口处停住，不再有"谁纠正谁"的竞争。</p>
 *
 * <h2>为什么包里只有一个布尔，没有位置</h2>
 * 位置由原版实体追踪（{@code ServerEntity}）负责下发：我们每 tick 用
 * {@code setPos} 把它摆到该在的地方，原版发现位置变了就会发移动包。
 * 自己再带一份位置属于重复真相，两份还会因发送时机不同而互相打架。
 *
 * <h2>为什么要按间隔重播</h2>
 * 这是<b>状态</b>而非事件：中途才进入视野（新登录、跨区块、重连）的玩家
 * 收不到接管那一刻的包，会看到一支自行乱飞的箭。故服务端每隔一段时间重播一次，
 * 内容幂等，重复收到无副作用。释放包同理会重播若干次以确保送达
 * ——漏掉释放包的后果更严重：客户端会把它永久冻在半空。
 */
public class 受控投射物同步包 implements CustomPacketPayload {
    public static final Type<受控投射物同步包> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(常量.MOD_ID, "s2c/controlled_projectiles"));

    @Override
    public Type<受控投射物同步包> type() {
        return TYPE;
    }

    private final int 实体ID;
    private final boolean 受控;

    public 受控投射物同步包(int 实体ID, boolean 受控) {
        this.实体ID = 实体ID;
        this.受控 = 受控;
    }

    public static void encode(受控投射物同步包 packet, FriendlyByteBuf buf) {
        buf.writeVarInt(packet.实体ID);
        buf.writeBoolean(packet.受控);
    }

    public static 受控投射物同步包 decode(FriendlyByteBuf buf) {
        return new 受控投射物同步包(buf.readVarInt(), buf.readBoolean());
    }

    public static void handle(受控投射物同步包 packet, IPayloadContext ctx) {
        客户端处理.应用(packet);
    }

    private static class 客户端处理 {
        private static void 应用(受控投射物同步包 packet) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) {
                return;
            }
            Entity 实体 = mc.level.getEntity(packet.实体ID);
            if (!(实体 instanceof Projectile 投射物)) {
                return;
            }

            I受控投射物 受控访问 = (I受控投射物) 投射物;
            if (packet.受控) {
                // 客户端只需要"是否受控"这一个事实：它不做物理决策，
                // 只是据此停止自行模拟。捕获快照是服务端释放时才用的东西，
                // 下发给客户端毫无用处，反而多一份可能不一致的真相。
                受控访问.puellamagi$设置受控(true);
                投射物.setDeltaMovement(0, 0, 0);
                投射物.setNoGravity(true);
            } else {
                // 释放：清掉受控事实即可，速度与重力由服务端的位置/速度同步接管。
                // 客户端不自行还原重力——猜错会让它先诡异地坠一下再被拉回。
                受控访问.puellamagi$清除受控状态();
            }
        }
    }
}
