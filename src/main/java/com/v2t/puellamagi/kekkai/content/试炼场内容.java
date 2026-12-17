// 文件路径: src/main/java/com/v2t/puellamagi/kekkai/content/试炼场内容.java

package com.v2t.puellamagi.kekkai.content;

import com.v2t.puellamagi.kekkai.api.I结界内容;
import net.minecraft.world.phys.Vec3;
import com.v2t.puellamagi.foundation.data.资源工具;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 验证用内容：一片深板岩地面，<b>正后方 10 格</b>立着一座塔，塔正面对着你的背。
 *
 * <h2>它就是那个需求的字面实现</h2>
 * 需求原话：「我设定好了，进去之后塔的正面一定会在玩家的背面，相距 10 格；
 * 进去之前无论我面朝哪、人在什么位置，进去之后都是这样。」
 *
 * <p>落成两个常量：塔摆在 {@code +Z} 的 {@value #塔心Z} 格处，
 * 入场朝向是 {@code 180}（面朝北，即背对 {@code +Z}）。
 * 两者都是<b>绝对</b>值，不参与任何旋转，故结果与进入前的状态无关。</p>
 *
 * <h2>它能验证什么</h2>
 * <ol>
 *   <li><b>方位恒定</b>——从任意位置、任意视角、任意方向进来，
 *       抬头就该是空地，回头就该是塔。任何一次不是，说明入场锚点
 *       没有被真正应用（例如某条进入路径仍在用纯平移落点）。</li>
 *   <li><b>惰性生成</b>——塔有 24 格高、跨两个区块，一眼能看全。
 *       若它是分块冒出来的，说明生成被什么东西推着写而非按需生成。</li>
 * </ol>
 *
 * <p>它同时是「不对称内容」的样本：黑石平原那种平坦内容无法暴露方位错误
 * （四面八方都一样），必须有个偏在一侧的东西才能看出来。</p>
 *
 * <h2>为什么塔是实心的、开一个门洞</h2>
 * 实心最省判断，而门洞是为了确认「内容可以有空腔」这条约定成立——
 * {@code 求方块} 返回空气不该被生成器当成「这里没定义」。
 * 门开在<b>朝向格中心</b>的那一面，于是回头就正对着门。
 */
public final class 试炼场内容 implements I结界内容 {

    public static final ResourceLocation ID = 资源工具.本mod("trial_ground");

    public static final 试炼场内容 实例 = new 试炼场内容();

    // ---- 地面 ----
    private static final int 厚度 = 64;
    private static final int 表层厚度 = 2;

    // ---- 塔 ----
    /**
     * 塔心离格中心多远（沿 {@code +Z}）。
     *
     * <p>取 10 与需求描述一致（「相距 10 格」）。它与 {@link #求入场朝向()}
     * 是一对：改这个值不改朝向，塔就不再在背后了。</p>
     */
    private static final int 塔心Z = 10;
    /** 塔的半宽。2 → 5×5 的塔身。 */
    private static final int 塔半宽 = 2;
    private static final int 塔高 = 24;
    /** 门洞高度（从地面起）。 */
    private static final int 门高 = 3;

    private static final BlockState 基岩 = Blocks.BEDROCK.defaultBlockState();
    private static final BlockState 深板岩 = Blocks.DEEPSLATE.defaultBlockState();
    private static final BlockState 磨制深板岩 = Blocks.POLISHED_DEEPSLATE.defaultBlockState();
    private static final BlockState 塔身 = Blocks.OBSIDIAN.defaultBlockState();
    private static final BlockState 塔顶 = Blocks.SEA_LANTERN.defaultBlockState();
    private static final BlockState 空气 = Blocks.AIR.defaultBlockState();

    private 试炼场内容() {
    }

    @Override
    public ResourceLocation 获取ID() {
        return ID;
    }

    @Override
    public BlockState 求方块(int 局部X, int 局部Y, int 局部Z) {
        // ---- 地面以下 ----
        if (局部Y < 0) {
            if (局部Y == -厚度) {
                return 基岩;
            }
            return 局部Y >= -表层厚度 ? 磨制深板岩 : 深板岩;
        }

        // ---- 地面以上：只有那座塔 ----
        if (局部Y >= 塔高) {
            return 空气;
        }
        int dx = Math.abs(局部X);
        int dz = Math.abs(局部Z - 塔心Z);
        if (dx > 塔半宽 || dz > 塔半宽) {
            return 空气;
        }

        // 门洞开在朝向格中心的那一面（即 -Z 侧），这样人一进结界就正对着门。
        // 判据用 局部Z 的原值而不是 dz：dz 是对称的，会在塔的两面各开一个洞。
        if (局部Y < 门高 && 局部Z == 塔心Z - 塔半宽 && dx <= 1) {
            return 空气;
        }

        return 局部Y == 塔高 - 1 ? 塔顶 : 塔身;
    }

    @Override
    public int 求填充下界() {
        return -厚度;
    }

    @Override
    public int 求填充上界() {
        return 塔高 - 1;
    }

    /**
     * 地表恒为 0：塔不算地表。
     *
     * <p>若把塔顶算进来，刷怪与「地面在哪」的判定会认为塔那一片的地面在 24 格高处，
     * 于是怪物刷在塔顶。塔是建筑而不是地形，故不参与地表高度。</p>
     */
    @Override
    public int 求地表局部Y(int 局部X, int 局部Z) {
        return 0;
    }

    // ==================== 入场 ====================

    /**
     * 站在格中心。
     *
     * <p>{@code +0.5} 让人落在方块正中而不是四格交界处——贴着交界站会因为
     * 碰撞箱同时压在两格上而被挤向某一侧，看起来像"进去时被推了一下"。</p>
     */
    @Override
    public Vec3 求入场点局部() {
        return new Vec3(0.5D, 0.0D, 0.5D);
    }

    /**
     * 面朝北（背对 {@code +Z}）——于是摆在 {@code +Z} 的塔恰好在正后方。
     *
     * <p>这一个返回值就是「塔在我背后」的全部实现。</p>
     */
    @Override
    public float 求入场朝向() {
        return 180.0F;
    }
}
