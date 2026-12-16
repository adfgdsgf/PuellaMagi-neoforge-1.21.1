// 文件路径: src/main/java/com/v2t/puellamagi/kekkai/api/结界快照.java

package com.v2t.puellamagi.kekkai.api;

import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * 一个结界在<b>客户端</b>的只读副本。{@link I结界} 的不可变实现。
 *
 * <h2>为什么客户端需要一个独立类型，而不是复用 {@code 结界实例}</h2>
 * {@code 结界实例} 带着成员表、归还位置、NBT 读写——这些客户端一概用不上，
 * 而其中「谁在这个结界里、他从哪来」属于<b>其他玩家的位置信息</b>，
 * 没有理由下发给每个客户端。
 *
 * <p>更实质的理由是<b>可变性</b>：服务端实例的阶段会被推进、宿主中心会移动，
 * 而客户端这份是"某一时刻收到的事实"。做成 record 后，渲染线程读它时
 * 不可能读到半更新的状态（例如阶段已换、起始时刻还没换——那会让进度瞬间跳到 1）。
 * 收到新包就整个替换，替换是原子的。</p>
 *
 * <h2>客户端拿这几个标量做什么</h2>
 * 只做一件事：交给 {@code 面组装器} 算出窗口面，然后把结界维度的景象画在那些面上。
 * 因为两端用的是<b>同一个组装器</b>，客户端画出来的面与服务端判穿越的面
 * 必然严丝合缝——玩家看到自己"碰到了那层膜"的同一瞬间，服务端也判定他穿了过去。
 *
 * <h2>阶段起始时刻是「本地」时钟</h2>
 * 构造时由收包处传入客户端 gameTime，<b>绝不使用服务端下发的时刻</b>。
 * 两端时钟各自推进，用服务端时刻减本地时钟可能得负值，
 * 整段动画会被判成"还没开始"而一帧不画（本项目已在护盾受击上踩过一次）。
 *
 * <p>代价是客户端看到的阶段进度会比服务端晚约半个 RTT。这对纯视觉的
 * 窥视/消散完全无碍——反正判定权在服务端。</p>
 *
 * @param id           结界 ID（客户端缓存的键）
 * @param 拥有者       展开者；可为 null
 * @param 宿主维度     结界在哪个世界展开
 * @param 宿主中心     宿主世界里的中心（窗口盒画在这里）
 * @param 结界维度     这个结界的空间开在<b>哪个</b>维度里。<b>必须随包下发</b>：
 *                     客户端要拿它去世界池取那份 {@code ClientLevel} 来做离屏取景，
 *                     也要拿它作为穿越后的切换目标。若让客户端按模板查，
 *                     就要求客户端也持有模板表——而模板可能来自只装在服务端的
 *                     附属模组，那时客户端会回落到默认维度，于是窗口里显示的是
 *                     另一个世界的景象，而服务端把人送去了正确的地方。
 *                     与坐标同属「下发事实而不是算事实的材料」
 * @param 结界中心     结界维度里的 cell 中心（窥视时从这里取景）
 * @param 半边长       窗口盒的半边长
 * @param 竖直循环     内部竖直方向是否循环（客户端仅用于调试可视化）
 * @param 入口形态ID   用哪种 {@code I入口形态} 摆面。<b>必须随包下发</b>：
 *                     它决定法向朝内还是朝外，而法向同时决定"从哪一侧能穿过去"
 *                     与"站在哪一侧看得见"。两端若用了不同形态，就会出现
 *                     "看得见却穿不过去"——而那种分裂无法从画面上归因
 * @param 朝向         施法者当时的水平朝向。有正面的形态（例如门）要用它，
 *                     故必须与形态 ID 一起下发，否则客户端画的门与服务端判定的门
 *                     会朝着不同方向
 * @param 阶段         当前阶段
 * @param 阶段起始时刻 <b>本地</b> gameTime，收包时打戳
 * @param 阶段时长     该阶段总 tick 数（随包下发，见 {@link #获取阶段时长}）
 */
public record 结界快照(UUID id,
                       @Nullable UUID 拥有者,
                       ResourceKey<Level> 宿主维度,
                       Vec3 宿主中心,
                       ResourceKey<Level> 结界维度,
                       Vec3 结界中心,
                       double 半边长,
                       boolean 竖直循环,
                       ResourceLocation 入口形态ID,
                       Direction 朝向,
                       结界阶段 阶段,
                       long 阶段起始时刻,
                       int 阶段时长) implements I结界 {

    @Override
    public UUID 获取ID() {
        return id;
    }

    @Override
    @Nullable
    public UUID 获取拥有者() {
        return 拥有者;
    }

    @Override
    public ResourceKey<Level> 获取宿主维度() {
        return 宿主维度;
    }

    @Override
    public Vec3 获取宿主中心() {
        return 宿主中心;
    }

    @Override
    public ResourceKey<Level> 获取结界维度() {
        return 结界维度;
    }

    @Override
    public Vec3 获取结界中心() {
        return 结界中心;
    }

    @Override
    public double 获取半边长() {
        return 半边长;
    }

    @Override
    public boolean 是否竖直循环() {
        return 竖直循环;
    }

    /**
     * record 的自动访问器叫 {@code 入口形态ID()}，与接口约定的 {@code 获取入口形态ID()}
     * 不同名，故必须显式桥接一层。
     *
     * <p>不把接口方法改名成 {@code 入口形态ID()} 去迁就 record：接口的读方法统一
     * 以"获取"开头，是 {@code I结界} 一整套方法的既有约定，为一个实现类破例
     * 会让后续读代码的人无法从名字判断某个方法属于哪一层。</p>
     */
    @Override
    public ResourceLocation 获取入口形态ID() {
        return 入口形态ID;
    }

    @Override
    public Direction 获取朝向() {
        return 朝向;
    }

    @Override
    public 结界阶段 获取阶段() {
        return 阶段;
    }

    @Override
    public long 获取阶段起始时刻() {
        return 阶段起始时刻;
    }

    /**
     * 阶段时长——<b>随包下发</b>，而不是客户端自己读配置。
     *
     * <p>这与 {@code 结界实例} 的做法相反，理由是配置是 {@code COMMON} 类型：
     * 单人游戏里两端共用一份，联机时客户端那份可能与服务端不同。
     * 若客户端自行读配置，服务端 40 tick 展开完毕、客户端还以为要 60 tick，
     * 窥视窗口就会在结界早已闭合之后继续显示——外面的人看着一扇进不去的窗。</p>
     *
     * <p>时长是"这一次展开有多长"的事实，故属于包内容。</p>
     */
    @Override
    public int 获取阶段时长() {
        return 阶段时长;
    }

    /**
     * 换阶段——返回新快照（record 不可变）。
     *
     * <p>阶段决定窗口面的可穿越/可透视，故换阶段等价于"整组面的开关变了"。
     * 面本身不必存：下一帧渲染时由 {@code 面组装器} 现算。</p>
     *
     * @param 本地时刻 收包时的客户端 gameTime
     */
    public 结界快照 改阶段(结界阶段 新阶段, long 本地时刻, int 新时长) {
        return new 结界快照(id, 拥有者, 宿主维度, 宿主中心, 结界维度, 结界中心,
                半边长, 竖直循环, 入口形态ID, 朝向, 新阶段, 本地时刻, 新时长);
    }

    /** 换宿主中心（跟随型结界移动时）。 */
    public 结界快照 改宿主中心(Vec3 新中心) {
        return new 结界快照(id, 拥有者, 宿主维度, 新中心, 结界维度, 结界中心,
                半边长, 竖直循环, 入口形态ID, 朝向, 阶段, 阶段起始时刻, 阶段时长);
    }
}
