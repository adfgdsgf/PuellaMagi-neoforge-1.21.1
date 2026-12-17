package com.v2t.puellamagi.foundation.world;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 方块硬置工具 —— 把「已知的确定状态」写进世界，且<b>不让 vanilla 再去推导任何东西</b>
 *
 * <h3>为什么需要它（根因，非风格问题）</h3>
 * <p>回放/回滚/快照还原这类场景，<b>每一格的目标状态都是已知且确定的</b>（来自录像或快照）。
 * 此时若用常规的 {@code setBlockAndUpdate} 或 {@code setBlock(pos, state, 3)}，
 * flag 里带着 {@code UPDATE_NEIGHBORS}(1) —— 即<b>请 vanilla 顺便通知邻居、让邻居自行反应</b>。
 * 这就等于在「按记录还原」之外引入了<b>第二个执行者</b>，而它的反应不在记录里：</p>
 * <ul>
 *   <li>两格方块（门/床/高草/海带）：支撑那半格先被设成空气 → 另半格收到邻居更新 →
 *       发现无支撑 → <b>自行执行破坏</b>，连带破坏音与碎裂粒子（实测症状：回放开头出现门被破坏的动画）；</li>
 *   <li>附着物（火把/告示牌/藤蔓/按钮）：同理弹落；</li>
 *   <li>流体：水/岩浆开始蔓延，往记录之外的格子流。</li>
 * </ul>
 * <p>这些后果<b>都不在记录里</b>，于是世界偏离记录 → 下一帧账本再纠、再触发邻居更新 → 持续发散。</p>
 *
 * <h3>本工具的做法</h3>
 * <p>用 {@code UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE | UPDATE_SUPPRESS_DROPS}：</p>
 * <ul>
 *   <li><b>不含 UPDATE_NEIGHBORS</b> → 邻居不被通知、不会自毁/弹落/流水；</li>
 *   <li><b>UPDATE_KNOWN_SHAPE</b> → 告诉 vanilla「形状已知，别再做连接推导」
 *       （否则栅栏/玻璃板/红石线仍会依邻居改自身状态）；</li>
 *   <li><b>UPDATE_SUPPRESS_DROPS</b> → 被覆盖的旧方块不掉落物品
 *       （掉落物由实体快照负责还原，两边都掉会重复）；</li>
 *   <li><b>含 UPDATE_CLIENTS</b> → 仍然通知客户端，玩家能看到变化。</li>
 * </ul>
 *
 * <p><b>不怕漏更新</b>：还原/回放会把范围内<b>每一格</b>都显式写成记录值，
 * 本来就不依赖任何邻居推导来补全。这正是「确定性还原」与「玩家操作世界」的本质区别——
 * 后者只知道一格的变化、必须让 vanilla 推导其余；前者全知，推导只会添乱。</p>
 *
 * <h3>使用场景</h3>
 * <p>任何「按记录/快照把方块摆成某个确定状态」的地方：世界快照回滚、回放帧方块修正、
 * 回放校验器纠偏、时间倒流、存档点还原。</p>
 */
public final class 方块硬置工具 {

    /**
     * 确定性硬置用的 flag 组合：通知客户端 + 形状已知(不推导连接) + 抑制掉落，<b>不含邻居更新</b>。
     */
    private static final int 确定性标志 =
            Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

    private 方块硬置工具() {}

    /**
     * 把一格硬置为确定状态（不触发邻居连锁）。
     *
     * @param level 目标世界
     * @param pos   目标位置
     * @param state 该位置的确定目标状态
     * @return 是否发生了实际写入（与 vanilla setBlock 返回值一致）
     */
    public static boolean 硬置(Level level, BlockPos pos, BlockState state) {
        return level.setBlock(pos, state, 确定性标志);
    }
}
