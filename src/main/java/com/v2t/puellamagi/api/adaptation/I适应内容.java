package com.v2t.puellamagi.api.adaptation;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import java.util.List;
import java.util.Optional;

/** 一个适应现象的内容模块。 */
public interface I适应内容 {
    适应现象描述 获取现象描述();
    default ResourceLocation 获取现象ID() { return 获取现象描述().ID(); }
    default String 获取现象名称键() { return "adaptation.phenomenon." + 获取现象ID().getNamespace() + "." + 获取现象ID().getPath(); }
    default String 获取成果名称键(ResourceLocation 成果ID) { return "adaptation.result." + 成果ID.getNamespace() + "." + 成果ID.getPath() + ".name"; }
    default String 获取成果描述键(ResourceLocation 成果ID) { return "adaptation.result." + 成果ID.getNamespace() + "." + 成果ID.getPath() + ".description"; }

    /** 每个解法独立走满一条路线后才交付。 */
    default boolean 独立解法() { return false; }

    default boolean 是否由专用事件接管() { return false; }

    default double 获取成果进度(ResourceLocation 成果ID, 适应快照 状态) {
        return 状态.已获得成果().contains(成果ID) ? 1.0D : 0.0D;
    }

    default boolean 匹配证据(I适应证据 证据) {
        ResourceLocation ID = 证据.获取现象ID();
        return ID != null && ID.equals(获取现象ID());
    }

    default List<I适应路线> 获取候选路线(Player 玩家, 适应快照 状态, I适应证据 证据) { return List.of(); }

    /** 玩家主动探索时才查询。返回值同时用于界面提示与服务端启动校验。 */
    default Optional<I适应路线> 获取探索路线(Player 玩家, 适应快照 状态) {
        return Optional.empty();
    }

    /** 本次完成的路线可参与转动的成果。常规转动强化已有方向，并解锁满足条件的新方向。 */
    default List<I适应成果> 获取转动成果(Player 玩家, 适应快照 状态, 适应事实快照 事实,
                                     ResourceLocation 完成路线) {
        var 参与成果 = new java.util.ArrayList<I适应成果>();
        for (var 方向ID : 状态.已获得方向()) {
            获取成果(方向ID).ifPresent(参与成果::add);
        }
        for (var 成果 : 获取全部成果()) {
            if (!状态.已获得方向(成果.获取ID()) && 可解锁(成果, 玩家, 状态, 事实)) {
                参与成果.add(成果);
            }
        }
        return List.copyOf(参与成果);
    }

    default boolean 可解锁(I适应成果 成果, Player 玩家, 适应快照 状态, 适应事实快照 事实) {
        return 成果.方向等级() <= 获取现象描述().级别() && 成果.满足额外解锁条件(玩家, 状态, 事实);
    }

    /** 默认只有存在未获得方向或未满级方向时才允许继续转动。 */
    default boolean 是否存在可继续转动(Player 玩家, 适应快照 状态) {
        if (获取全部成果().isEmpty()) return true;
        return 获取全部成果().stream().anyMatch(成果 ->
                !状态.已获得方向(成果.获取ID()) || 成果.获取进度(状态) < 1.0D);
    }

    default List<I适应路线> 获取全部路线() { return List.of(); }
    default Optional<I适应路线> 获取路线(ResourceLocation 路线ID) { return Optional.empty(); }
    default Optional<I适应成果> 获取成果(ResourceLocation 成果ID) { return Optional.empty(); }
    default List<I适应成果> 获取全部成果() { return List.of(); }
    default List<适应数值贡献> 获取数值贡献(Player 玩家, 适应快照 状态) { return List.of(); }

    Optional<适应推进结果> 处理遭遇(Player 玩家, 适应快照 状态, I适应证据 证据);
    Optional<适应推进结果> 持续解析(Player 玩家, 适应快照 状态);
    default void 能力开启(Player 玩家, 适应快照 状态) {}
    default void 能力关闭(Player 玩家, 适应快照 状态, boolean 保留成果) {}
    default void 状态更新(Player 玩家, 适应快照 状态) {}
    default void 现象轮次完成(Player 玩家, 适应快照 状态) {}
    default 适应结果判定 判定结果(Player 玩家, 适应结算上下文 上下文, 适应快照 状态) { return 适应结果判定.有效(); }
    default void 应用成果(Player 玩家, ResourceLocation 成果ID, 适应快照 状态) {}
    default void 移除成果(Player 玩家, ResourceLocation 成果ID, 适应快照 状态) {}
    default void 更新成果(Player 玩家, ResourceLocation 成果ID, 适应快照 旧状态, 适应快照 新状态) {}
}
