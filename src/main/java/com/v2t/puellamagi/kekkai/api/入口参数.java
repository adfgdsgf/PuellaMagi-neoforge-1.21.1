// 文件路径: src/main/java/com/v2t/puellamagi/kekkai/api/入口参数.java

package com.v2t.puellamagi.kekkai.api;

import com.v2t.puellamagi.kekkai.system.面组装器;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * 摆一组入口面所需的<b>全部</b>输入——{@link I入口形态} 的唯一参数。
 *
 * <h2>为什么要打包成一个 record</h2>
 * 形态方法本来需要八个参数，其中连续四个是 {@code Vec3 / double / Direction}。
 * 平铺传参时，把「宿主中心」和「结界中心」传反<b>编译期抓不到</b>，
 * 而症状是"窗口画在结界维度那一侧、宿主这边什么都没有"——
 * 看起来与"形态没生效"完全一样，极难归因。
 *
 * <p>打包之后调用点是具名的，传反会立刻被读出来。更要紧的是<b>新增形态
 * 需要新的输入时，只加字段即可</b>，已有形态不必改签名——这正是
 * 「以后还要加很多种展开方式」这个需求对接口提出的要求。</p>
 *
 * <h2>本 record 只装事实，不装决定</h2>
 * 这里没有"法向朝哪""切不切片""开多大"。那些是<b>形态自己的决定</b>，
 * 若混进参数里，调用方（管理器与渲染器）就又要知道每种形态的细节，
 * 等于把刚拆开的耦合重新粘回去。
 *
 * @param 宿主维度 结界展开在哪个世界（面就摆在这个世界里）
 * @param 宿主中心 施法点。<b>注意这是脚底</b>（来自 {@code Entity#position}），
 *                 需要眼高的形态自己加偏移——把"脚底还是眼睛"的换算留给形态，
 *                 是因为门要贴地而盒子要居中，两者对同一个点的用法不同
 * @param 结界维度 穿过去到哪个世界
 * @param 结界中心 该结界在结界维度里的 cell 中心
 * @param 半边长   cell 的半边长。形态<b>可以不用它</b>（例如门只有两三格高），
 *                 但凡是要与内部循环盒对齐的形态都必须用它
 * @param 朝向     施法者的水平朝向（已吸附到四个基本方向，见 {@link 结界朝向}）。
 *                 只有"有正面"的形态才用得上，例如门要立在这个方向上
 * @param 阶段     当前阶段。可穿越/可透视由它推出（见 {@link 结界阶段}），
 *                 形态<b>不得</b>自行决定这两个布尔值——那份唯一真相在阶段枚举里
 * @param 侵蚀     切片参数；{@code null} 表示整张不切。
 *                 是否理会它由形态自己定：窥视窗需要侵蚀，而门不需要
 *                 （一道被啃得残缺的门没有意义，且会出现"门框在但走不过去"）
 */
public record 入口参数(ResourceKey<Level> 宿主维度,
                       Vec3 宿主中心,
                       ResourceKey<Level> 结界维度,
                       Vec3 结界中心,
                       double 半边长,
                       Direction 朝向,
                       结界阶段 阶段,
                       @Nullable 面组装器.侵蚀设置 侵蚀) {

    /**
     * 宿主 → 结界 的平移量。
     *
     * <p>放在这里而不是让每个形态自己减一次：这个量是<b>无缝的定义</b>
     * （保持相对中心的偏移不变），而且渲染器依赖"同一结界的所有片共用同一个平移"
     * 这条性质来做「整帧只渲染一次」的优化（见 {@code 传送面渲染器} 类注释）。
     * 若某个形态自己算出了一个不同的偏移，那条优化会静默失效——
     * 表现为窗口里的景象错位，而不是报错。</p>
     */
    public Vec3 求偏移() {
        return 结界中心.subtract(宿主中心);
    }

    /** 此刻能不能穿过去。转发给阶段，不在形态里重写（理由见 {@code 阶段} 参数说明）。 */
    public boolean 可穿越() {
        return 阶段.外侧可进入();
    }

    /** 此刻要不要把里面画出来。同上。 */
    public boolean 可透视() {
        return 阶段.外侧可窥视();
    }
}
