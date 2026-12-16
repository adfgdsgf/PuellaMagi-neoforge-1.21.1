// 文件路径: src/main/java/com/v2t/puellamagi/kekkai/api/收束上下文.java

package com.v2t.puellamagi.kekkai.api;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * 判定「这个结界该不该收束」时，条件能看到的全部东西。
 *
 * <h2>为什么把它做成一个参数对象，而不是给条件传四个参数</h2>
 * 条件是<b>可注册扩展</b>的（见 {@code 收束条件注册表}）：将来会有条件需要
 * 现在还不存在的信息（例如「内部敌人全部死亡」需要结界维度的实体列表）。
 * 若接口签名是四个散参数，新增一项信息就要改 {@link I收束条件} 的签名，
 * 于是所有已实现的条件——包括附属模组里的——统统编译失败。
 *
 * <p>参数对象则只需加一个字段与一个访问器，老条件不受影响。</p>
 *
 * <h2>为什么 {@link #已存续} 是传进来的，而不是条件自己算</h2>
 * 「已存续多久」= 此刻 − 这次展开的创建时刻，而创建时刻住在 {@code 结界实例} 上，
 * {@link I结界} 里<b>没有</b>它（客户端的 {@code 结界快照} 也实现 {@link I结界}，
 * 而客户端不需要知道这件事，为它加一个字段就得连带扩同步包）。
 *
 * <p>由服务端算好一次传进来，则每个条件拿到的是<b>同一个</b>值——若各条件自己
 * 去减，一旦有谁误用了{@linkplain I结界#获取阶段起始时刻 阶段起始时刻}
 * （那个每换阶段就被重置），症状是「设了 5 分钟却永远不收束」。</p>
 *
 * @param server   服务端（取玩家、取世界都要它）
 * @param 结界     被判定的那个结界
 * @param 此刻     宿主世界的 gameTime。<b>由调用方统一传入</b>，
 *                 使同一 tick 内所有结界、所有条件用的是同一个时刻值
 * @param 已存续   这次展开已经存在了多少 tick（跨阶段累计）
 */
public record 收束上下文(MinecraftServer server,
                         I结界 结界,
                         long 此刻,
                         long 已存续) {

    /**
     * 拥有者对应的在线玩家。
     *
     * @return 玩家；<b>无主结界</b>（命令生成）或<b>拥有者当前离线</b>时返回
     *         {@code null}。两种情况都返回 null 是刻意的：条件想区分它们的话可以
     *         自己看 {@code 结界.获取拥有者()}，而绝大多数条件对两者的处理相同
     *         （都是"这一条现在无从判断，别触发"）。
     */
    @Nullable
    public ServerPlayer 求拥有者玩家() {
        UUID 拥有者 = 结界.获取拥有者();
        if (拥有者 == null) {
            return null;
        }
        return server.getPlayerList().getPlayer(拥有者);
    }
}
