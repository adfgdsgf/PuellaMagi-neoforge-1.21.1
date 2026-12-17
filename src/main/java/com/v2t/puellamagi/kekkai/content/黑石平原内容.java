// 文件路径: src/main/java/com/v2t/puellamagi/kekkai/content/黑石平原内容.java

package com.v2t.puellamagi.kekkai.content;

import com.v2t.puellamagi.kekkai.api.I结界内容;
import com.v2t.puellamagi.foundation.data.资源工具;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 默认内容：一望无际的黑石平原。
 *
 * <h2>它存在的意义不只是「默认值」</h2>
 * 这份内容<b>逐方块复刻</b>了原先 {@code kekkai.json} 里那个超平坦生成器的结果
 * （基岩 1 + 黑石 125 + 磨制黑石 2，地表恰好落在格基准 Y）。
 * 于是换用自定义生成器这件事，对已有存档与已有观感是<b>零变化</b>的——
 * 若换过去之后画面不一样，那说明生成器本身写错了，而不是「内容不同」。
 *
 * <p>换句话说它同时是回归基线：任何新内容出问题时，切回这一份即可判断
 * 「是生成器坏了还是那份内容坏了」。</p>
 *
 * <h2>为什么厚度是 128 而不是「挖到世界底」</h2>
 * 128 是原先超平坦配置的层数总和，保留它就保留了「往下挖能挖很久」这件事。
 * 而写成「一直到维度最低点」会让厚度随 {@code dimension_type} 的 {@code min_y}
 * 变化——那时改一个不相干的维度参数会静默改变所有结界的地下深度。
 */
public final class 黑石平原内容 implements I结界内容 {

    public static final ResourceLocation ID = 资源工具.本mod("blackstone_plain");

    /** 单例：内容是无状态纯函数，没有理由存在第二个实例。 */
    public static final 黑石平原内容 实例 = new 黑石平原内容();

    /**
     * 地面往下的总厚度。
     *
     * <p>最底下那一层是基岩，故 {@code -厚度} 处是基岩、往上到 {@code -3} 是黑石。</p>
     */
    private static final int 厚度 = 128;

    /** 表层（磨制黑石）的厚度。取 2 与原超平坦配置一致。 */
    private static final int 表层厚度 = 2;

    // 方块状态提前取好：求方块 每区块要被调用上万次，
    // 在里面走 Blocks.X.defaultBlockState() 等于每次都做一次字段读 + 虚调用。
    private static final BlockState 基岩 = Blocks.BEDROCK.defaultBlockState();
    private static final BlockState 黑石 = Blocks.BLACKSTONE.defaultBlockState();
    private static final BlockState 磨制黑石 = Blocks.POLISHED_BLACKSTONE.defaultBlockState();

    private 黑石平原内容() {
    }

    @Override
    public ResourceLocation 获取ID() {
        return ID;
    }

    @Override
    public BlockState 求方块(int 局部X, int 局部Y, int 局部Z) {
        if (局部Y == -厚度) {
            return 基岩;
        }
        if (局部Y >= -表层厚度) {
            return 磨制黑石;
        }
        return 黑石;
    }

    @Override
    public int 求填充下界() {
        return -厚度;
    }

    /**
     * 地面以上什么都没有，故上界是「最后一层实心方块」所在的 {@code -1}。
     *
     * <p>返回 0 会让生成器多扫一层全是空气的 Y——无害但白做。</p>
     */
    @Override
    public int 求填充上界() {
        return -1;
    }
}
