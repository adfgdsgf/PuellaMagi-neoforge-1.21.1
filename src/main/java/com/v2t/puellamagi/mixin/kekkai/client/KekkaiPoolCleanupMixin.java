package com.v2t.puellamagi.mixin.kekkai.client;

import com.v2t.puellamagi.kekkai.client.客户端世界池;
import com.v2t.puellamagi.kekkai.client.客户端穿越管理器;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 原版一旦<b>自己</b>换掉 {@code mc.level}，就把整个世界池作废——本系统缺掉的那道闸。
 *
 * <h2>它修的是什么</h2>
 * 症状：在结界内登录 → 用指令退出到宿主世界 → 再召唤 B 门，此时
 * <b>宿主世界的画面变成纯天空盒</b>，下一帧又恢复，再操作一次又变。
 *
 * <h3>因果链</h3>
 * <ol>
 *   <li>在结界内登录时，{@code 登录时恢复结界状态} 让客户端走
 *       {@code 客户端世界池#登记当前世界}。那一刻 {@code mc.level} 是<b>结界</b>，
 *       于是池里记下一条：<b>kekkai → 原版那份 LevelRenderer</b>
 *       （{@code 渲染器自建=false}）。这条记录本身是对的。</li>
 *   <li>指令退出走原版换维度（{@code 结界管理器#原版送回}）。原版
 *       {@code handleRespawn} → {@code Minecraft#setLevel} 会
 *       <b>复用同一个 LevelRenderer 实例</b>并对它 {@code setLevel(新的宿主世界)}。</li>
 *   <li>池子对此毫不知情，仍然认为「那份 renderer 属于 kekkai」。
 *       <b>同一个对象此刻有了两个互相矛盾的身份</b>：原版拿它画主画面，
 *       我们拿它当结界的专属渲染器。</li>
 *   <li>于是召唤 B 门、离屏渲染窗口时，{@code 以离屏渲染} 把
 *       <b>正在画主画面的那一份</b>借走，按两万多格外的相机跑了一遍
 *       {@code setupRender}。它的 {@code visibleSections} 被写成
 *       一批「宿主世界里根本不存在」的区块。</li>
 *   <li>本帧稍后主画面用同一份 renderer 画宿主世界 ⇒ 可见表里一个有网格的
 *       区块都没有 ⇒ <b>只剩天空盒</b>。而下一帧那张表会被重新填对，画面又正常
 *       —— 这正是「好一下坏一下」的由来。</li>
 * </ol>
 *
 * <h2>为什么必须在这里拦，而不是在别处判一下</h2>
 * 池的不变式是「一个条目持有的 world 与 renderer 始终配对」。上面那条链条
 * 破坏的正是这条不变式，而<b>破坏者是原版</b>——它有权换掉 {@code mc.level}，
 * 并不需要通知谁。既然如此，唯一可靠的做法就是<b>在它换的那一刻把池作废</b>：
 * 池里所有条目的前提（"这些 world/renderer 与当前会话配对"）都已不再成立。
 *
 * <p>在调用点逐个判断"这个 renderer 是不是已经被原版改嫁了"是行不通的：
 * 没有任何可读的字段能告诉我们这件事，而且判断点会散布在每一处借用上，
 * 漏掉一处的症状就是上面那种「时好时坏」——最难归因的一类。</p>
 *
 * <h2>沉浸式传送门是同一形状</h2>
 * 它在 {@code MixinMinecraft#onSetWorld} 对同一个方法下 HEAD 注入，
 * 直接 {@code clientCleanupSignal.emit()}，而那个信号连着
 * {@code ClientWorldLoader#cleanUp}（清空 clientWorldMap / worldRendererMap /
 * renderHelperMap）以及 {@code ClientTeleportationManager} 的
 * {@code lastPlayerEyePos = null}。
 *
 * <p>本类两件事都做：清池 + 清穿越基准。后者不清的话，重建世界后的第一帧会拿
 * <b>上一个世界</b>的眼位与新位置连成一条几万格的假线段去求交
 * （见 {@code 客户端穿越管理器} 的类注释）。</p>
 *
 * <h2>为什么注入 {@code updateLevelInEngines} 而不是 {@code setLevel}</h2>
 * {@code updateLevelInEngines} 是<b>唯一</b>的汇合点：{@code setLevel}（登录、
 * 换维度）与 {@code disconnect}/{@code clearLevel}（退出到标题界面）都会走到它，
 * 且都是"世界指针即将被原版整体替换"这同一个事实。拦两个方法则要各写一遍，
 * 将来原版新增第三条路径时会漏。
 *
 * <h3>为什么它不会误伤无缝切换</h3>
 * 无缝切换<b>从不</b>经过原版换维度：{@code KekkaiRespawnSuppressMixin} 把那个
 * respawn 包拦掉了，客户端根本不知道维度变过，{@code setLevel} 一次也不会被调。
 * 故本注入只在"真的由原版接管世界"时触发，那时清池正是我们要的。
 */
@Mixin(Minecraft.class)
public class KekkaiPoolCleanupMixin {

    @Inject(method = "updateLevelInEngines(Lnet/minecraft/client/multiplayer/ClientLevel;)V",
            at = @At("HEAD"))
    private void puellamagi$原版接管世界时作废池(ClientLevel 新世界, CallbackInfo ci) {
        // 顺序：先清池（它内部会把 mc.levelRenderer 还给原版那一份），再清穿越基准。
        // 反过来也不会错，但清池是有可能抛异常的那一个，放前面能保证它不被跳过。
        客户端世界池.清除全部();
        客户端穿越管理器.清除();
    }
}
