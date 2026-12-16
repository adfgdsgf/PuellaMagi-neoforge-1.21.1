package com.v2t.puellamagi.mixin.epitaph.client;

import com.v2t.puellamagi.api.access.ILivingEntityAccess;
import com.v2t.puellamagi.system.replay.client.客户端复刻管理器;
import com.v2t.puellamagi.client.clone.分身驱动器;
import com.v2t.puellamagi.client.phantom.客户端命运虚影缓存;
import com.v2t.puellamagi.client.phantom.命运身驱动器;
import com.v2t.puellamagi.system.replay.frame.实体帧数据;
import com.v2t.puellamagi.system.replay.frame.姿态语义;
import com.v2t.puellamagi.system.replay.frame.帧装备同步器;
import com.v2t.puellamagi.system.replay.frame.骑乘链维护器;
import com.v2t.puellamagi.system.replay.input.移动语义还原器;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.UUID;
import java.util.function.Consumer;

/**
 * 客户端Level层 — 复刻帧驱动
 *
 * 三种模式：
 *
 * 1. 被控制实体（怪物/投射物等）→ cancel tick + 帧数据完整驱动
 *    cancel tick后，由帧数据设置位置/朝向/NBT状态/WalkAnimationState
 *
 * 2. 本地玩家 → 不cancel tick，输入回放（KeyboardInput/Mouse Mixin劫持输入）
 *    MC自己计算bob/walkDist/手部位置等所有内部状态
 *
 * 3. 被锁定玩家（非本地）→ 完全不干预，让MC原生系统处理
 *    服务端对被锁定玩家正常tick（由输入帧驱动），位置通过sendChanges()发给客户端
 *    客户端通过原生lerp系统平滑移动 + calculateEntityAnimation()计算走路动画
 *    → 走路/挥手/使用物品等所有动画由MC自己处理，最稳妥
 *
 * <p><b>骑乘</b>：原版世界遍历<b>跳过所有乘客</b>，乘客的 tick 嵌在载具 tick 内部。
 * 故 cancel 载具后必须补跑乘客链（{@link 骑乘链维护器}），否则整棵乘客子树一次 tick 都收不到。
 * 决策统一走 {@link #epitaph$帧驱动被控制实体}，主路径与乘客路径共用同一份判断。</p>
 */
@Mixin(Level.class)
public abstract class EpitaphReplayClientLevelMixin {

    @Inject(method = "guardEntityTick", at = @At("HEAD"), cancellable = true)
    private void epitaph$clientReplayEntityTick(Consumer<Entity> consumer,
                                                Entity entity,
                                                CallbackInfo ci) {
        Level self = (Level) (Object) this;
        if (!self.isClientSide()) return;

        // ======== AI分身（§17 平滑版）：不 cancel，用"镜像玩家"命运帧喂平滑驱动 ========
        // 分身 UUID 是随机的、不在帧表里，必须在 实体是否被控制 之前用身份识别单独分流。
        // §19 修正：不再"cancel tick + 硬掰位置"（那样每秒20次硬掰、镜头怼着看就抖），
        // 改为像 MC 渲染其他真实玩家那样：喂 lerp 目标 + 让分身自己 tick 平滑插过去、自算动画。
        if (分身驱动器.是否是当前分身(entity) && entity instanceof LivingEntity 分身) {
            UUID 镜像UUID = 分身驱动器.获取镜像玩家UUID();
            if (镜像UUID != null) {
                实体帧数据 镜像当前帧 = 客户端复刻管理器.获取当前帧(镜像UUID);
                实体帧数据 镜像上一帧 = 客户端复刻管理器.获取上一帧(镜像UUID);
                if (镜像当前帧 != null) {
                    // 平滑驱动：lerpTo 喂目标 + 动作边沿触发（不 load、不碰 lerp 进度）
                    镜像当前帧.驱动分身平滑(分身, 镜像上一帧);
                    // 过程量还原（位置=结果已由上面驱动；以下是"结果之外、动画mod要读"的那部分）
                    epitaph$还原过程量(分身, 镜像当前帧, 镜像上一帧);
                }
                // 装备同步：每帧从镜像玩家本体轻量 copy（不经 load，故不冲掉 lerp）。
                // 替代原 load(NBT) 的装备恢复，保证录制中途换装/拉弓换手分身实时跟随。
                LocalPlayer 镜像本体 = Minecraft.getInstance().player;
                if (镜像本体 != null && 镜像本体.getUUID().equals(镜像UUID)) {
                    for (net.minecraft.world.entity.EquipmentSlot slot
                            : net.minecraft.world.entity.EquipmentSlot.values()) {
                        分身.setItemSlot(slot, 镜像本体.getItemBySlot(slot).copy());
                    }
                }
            }
            // 不 cancel —— 让分身.tick(=RemotePlayer.tick) 消费 lerp、平滑滑动、自算走路动画
            return;
        }

        // ======== 命运身（时删虚影）：与分身同一条平滑管线，帧源换成虚影缓存 ========
        // 命运身 UUID 随机、不在帧表里，同样必须在 实体是否被控制 之前按身份识别分流。
        // 帧源刻意<b>不用</b>复刻帧同步包的帧表：命运身帧若混进那张表，本体会被命运帧拖回
        // 命运位置（即"时删者位置被拉回"那个已修复的病根）。故走独立的 客户端命运虚影缓存。
        if (命运身驱动器.是否是命运身(entity) && entity instanceof LivingEntity 命运身) {
            UUID 时删者UUID = 命运身驱动器.获取镜像时删者UUID(entity);
            if (时删者UUID != null) {
                实体帧数据 命运当前帧 = 客户端命运虚影缓存.获取命运身当前帧(时删者UUID);
                实体帧数据 命运上一帧 = 客户端命运虚影缓存.获取命运身上一帧(时删者UUID);
                if (命运当前帧 != null) {
                    命运当前帧.驱动分身平滑(命运身, 命运上一帧);
                    // 过程量还原：与分身同源同理（见上）
                    epitaph$还原过程量(命运身, 命运当前帧, 命运上一帧);
                }

                // 装备同步：从<b>命运帧</b>取，不再从活着的真实身 copy（本轮治本）。
                //
                // 旧做法（已删）的根因错误：真实身在时删发生后已被回滚到节点状态，它手上是
                // "节点当时"那一件；而"命运里后来换成了斧头"只存在于命运帧 NBT 里，
                // 从真实身永远读不到 → 录制时空手起步、中途换斧头，则虚影全程空手。
                // 那条注释当时自称"语义近似、可接受"，实测证明不可接受：它不是精度问题，
                // 是<b>从一条已被抹掉的时间线上取当下值</b>，方向就错了。
                //
                // 槽位不逐个手写的理由、以及脏检查，见 帧装备同步器 类注释。
                if (命运当前帧 != null
                        && 命运身 instanceof net.minecraft.world.entity.player.Player 命运玩家) {
                    帧装备同步器.同步装备(命运当前帧, 命运玩家);
                }
            }
            // 不 cancel —— 同分身：让 RemotePlayer.tick 消费 lerp 并自算走路动画
            return;
        }

        // ======== 本地玩家 ========
        LocalPlayer localPlayer = Minecraft.getInstance().player;
        if (localPlayer != null && entity.getUUID().equals(localPlayer.getUUID())) {

            // 【本体纯帧实验·尝试I 定稿】本体精确帧驱动（不走输入回放、不生成分身）。
            //
            // 根因链（G/H/I 三次实测对照，MC 一个 tick 顺序：①tick前刷旧值=当前值 ②aiStep本地玩家lerpSteps=0+travel ③末尾算走路动画）：
            //   • H：cancel 整 tick → ③走路动画不跑 → 顿。
            //   • I初版：tick前手动设旧值 → ①立刻覆盖旧值=当前值 → 不插值 → 镜头/位置硬跳掉帧。
            //   • I-lerp：喂 lerpTo → ②本地玩家 lerpSteps=0 当帧清空 → 本体纹丝不动。lerp 对本体是死路。
            // → 定稿：驱动从"tick前"移到 LocalPlayer.aiStep 的 TAIL（见 EpitaphReplayLocalPlayerMixin），
            //   在那里成对设旧值(=getX=上一帧)+当前值(=本帧)，self-contained → 精确+平滑+走路动画全对。
            //
            // 故本分支不再在 tick 前设位置/朝向，只负责：不 cancel（让 ③走路动画跑）+ 清 lerp 残留（防干扰）。
            // travel(重力/碰撞)由 EpitaphReplayTravelMixin 挡掉，动作/精确位置由 aiStep TAIL 的 Mixin 接管。
            if (客户端复刻管理器.是否本体纯帧实验() && 客户端复刻管理器.实体是否被控制(entity.getUUID())) {
                if (localPlayer instanceof ILivingEntityAccess access) {
                    access.puellamagi$setLerpSteps(0);
                }
                // 不 ci.cancel()：tick 原生运行 → calculateEntityAnimation 自算走路动画 → 不顿。
                return;
            }

            // §19：分身回放/输入回放/时删——本体照常 tick，不 cancel
            if (客户端复刻管理器.本地玩家是否输入回放中()
                    || 客户端复刻管理器.是否时间删除自由()
                    || 客户端复刻管理器.是否分身回放模式()) {
                if (localPlayer instanceof ILivingEntityAccess access) {
                    access.puellamagi$setLerpSteps(0);
                }
                return;
            }
        }

        // ======== 被控制实体：统一决策（主路径） ========
        // 决策与"乘客链补跑"共用同一个方法，避免两条路径各写一套判断（见类注释）。
        if (!epitaph$帧驱动被控制实体(entity)) {
            return;
        }

        // 帧已完全接管该实体 → 掐掉它的原生 tick
        ci.cancel();

        // 掐掉 tick 的连带后果：它身上的乘客子树也一起被掐了（原版乘客 tick 嵌在载具 tick 内）。
        // 必须把这条链补跑回来，否则骑乘者一次 tick 都收不到 → 钉在原地。
        // 不认实体类型：马/矿车/船/mod载具/多层骑乘走的都是这条链，判据只是"有没有乘客"。
        骑乘链维护器.补跑乘客链(entity, EpitaphReplayClientLevelMixin::epitaph$帧驱动被控制实体);
    }

    /**
     * 帧驱动一个「被控制实体」，并回答「帧是否<b>完全接管</b>了它」
     *
     * <p>返回值即「该不该掐掉它的原生 tick」：</p>
     * <ul>
     *   <li>{@code true}：位置/状态已由帧硬设完毕，原生 tick 会覆盖它 → 调用方应掐掉；</li>
     *   <li>{@code false}：仍需要原生 tick 继续跑（消费 lerp、或由别处的 Mixin 驱动）→ 不可掐。</li>
     * </ul>
     *
     * <p><b>为什么抽成一个方法</b>：这份判断有两个入口——世界遍历（主路径）与乘客链补跑。
     * 若各写一套，将来必然出现"地上的怪按新规则、马背上的怪按旧规则"这种分裂。</p>
     *
     * @param entity 候选实体（可能不在帧表里，本方法自行甄别）
     * @return 帧是否完全接管
     */
    private static boolean epitaph$帧驱动被控制实体(Entity entity) {
        if (entity == null) {
            return false;
        }

        // 不在帧数据中 → 不干预
        if (!客户端复刻管理器.实体是否被控制(entity.getUUID())) {
            return false;
        }

        // 本地玩家本体：驱动在 LocalPlayer.aiStep 的 TAIL（见 EpitaphReplayLocalPlayerMixin），
        // <b>依赖原生 tick 继续跑</b>（走路动画也靠它）→ 绝不可接管。
        // 骑乘时世界遍历会跳过本体，只有乘客链补跑能走到这里，故这条判断是骑乘场景的关键。
        LocalPlayer localPlayer = Minecraft.getInstance().player;
        if (localPlayer != null && entity.getUUID().equals(localPlayer.getUUID())) {
            return false;
        }

        // ======== 被锁定玩家：完全不干预 ========
        // 服务端对被锁定玩家正常tick（由输入帧驱动），位置/状态通过MC原生的sendChanges()发给客户端
        // 客户端通过lerp平滑移动 + calculateEntityAnimation()正常计算走路动画 — MC自己的同步系统处理一切
        if (客户端复刻管理器.实体是否被锁定玩家(entity.getUUID())) {
            return false;
        }

        实体帧数据 当前帧 = 客户端复刻管理器.获取当前帧(entity.getUUID());
        实体帧数据 上一帧 = 客户端复刻管理器.获取上一帧(entity.getUUID());
        if (当前帧 == null) {
            return false;
        }

        if (entity instanceof LivingEntity living) {
            // —— 怪物：要挥手/受击等动画 → 帧数据硬设 + 掐 tick（动画靠服务端广播补，见帧驱动器）——
            //
            // 注：<b>不</b>在此还原过程量。判据是"缺不缺 + 写了会不会被误当真输入"，不是"是不是被帧驱动"：
            //   · 怪物的走路动画已由 应用到活体 内部手动推进（WalkAnimationState/walkDist），本就有腿部动作；
            //   · 且它 tick 在回放期被 cancel、回放结束后<b>恢复原生 tick</b>，残留的移动分量会被原版
            //     travel 当成真实输入消费 → 结束瞬间自己迈一步再被服务端拉回（坐骑同理，马读骑手分量）。
            // ⇒ 对怪物这些字段不是纯展示信息，写入即越界。详见 移动语义还原器 的"适用范围"。
            当前帧.应用到活体(living, 上一帧);
            if (living instanceof ILivingEntityAccess access) {
                access.puellamagi$setLerpSteps(0);  // 清 lerp 残留，纯帧驱动
            }
            return true;
        }

        // —— 投射物/掉落物：只要位置平滑、无复杂动画 → 复用 §19 分身 lerp 手法消除掉帧 ——
        // 需要原生 tick 继续跑：客户端该实体 tick 在 lerpSteps>0 时走 lerp 平滑插值、跳过自身物理。
        if (上一帧 == null) {
            // 首帧（刚 §15 生成出来）：用含 load 的应用设好持久态(发光/暴击等) + 初始位姿。
            当前帧.应用到普通实体(entity, null);
        } else {
            // 后续帧：只喂 lerp 目标(steps=3)，原生 lerp 平滑滑过去 → 精准且不掉帧。不再硬设/cancel。
            当前帧.平滑驱动普通实体(entity);
        }
        return false;
    }

    /**
     * 还原「位置之外的过程量」——分身与命运身共用
     *
     * <p><b>为什么这些要单独还原</b>：帧回放还原的是<b>结果</b>（位置被逐帧驱动），
     * 但动画mod选播哪个动画读的是<b>过程量</b>：在朝哪边移动、身体是什么姿态。
     * 这些量在回放期没有任何来源（自身物理不跑、输入被清零），全是默认值，
     * 于是人在动/在蹲，动画却按"站着不动"播。</p>
     *
     * <p>两条通道各自成类、判据各只有一处（{@code 移动语义还原器} 与 {@code 姿态语义}），
     * 本方法只做"按载体调用"这层转发，故不会出现某个载体漏还原、或三者判据不一致。</p>
     *
     * @param 载体   被帧数据驱动的活体（AI分身 / 命运身）
     * @param 当前帧 本帧数据
     * @param 上一帧 上一帧数据；首帧为 null
     */
    private static void epitaph$还原过程量(LivingEntity 载体,
                                          实体帧数据 当前帧,
                                          实体帧数据 上一帧) {
        // 移动语义：位移与朝向都由还原器从帧取，接口层面杜绝"错一拍"（见还原器类注释）
        移动语义还原器.还原(载体, 当前帧, 上一帧);

        // 姿态语义：潜行/冲刺/姿态。NBT 管不到它们，且分身路径明确不 load NBT。
        姿态语义 姿态 = 当前帧.获取姿态语义();
        if (姿态 != null) {
            姿态.应用到活体(载体);
        }
    }
}
