package com.v2t.puellamagi.client.adaptation;

import com.v2t.puellamagi.api.adaptation.适应快照;
import net.minecraft.resources.ResourceLocation;
import java.util.List;

/** 仅保存服务端确认已发现的个人适应状态。 */
public final class 客户端适应界面缓存 {
    private static List<条目> 条目列表 = List.of();
    private static long 客户端游戏刻;
    /** 界面最后选中的现象；按现象ID记忆，条目增减后仍指向同一现象。 */
    private static ResourceLocation 选中现象;
    private 客户端适应界面缓存() {}

    public static java.util.Optional<ResourceLocation> 获取选中现象() {
        return java.util.Optional.ofNullable(选中现象);
    }

    public static void 记录选中现象(ResourceLocation 现象ID) {
        选中现象 = 现象ID;
    }

    /** 只推算画面上的轮次，出力和解锁始终取自同步快照。 */
    public static List<条目> 获取条目(double 当前客户端游戏刻) {
        double 经过刻 = Math.max(0, 当前客户端游戏刻 - 客户端游戏刻);
        return 条目列表.stream().map(项 -> {
            var 可见 = 项.成果列表().stream().map(词条 -> 词条.推算(经过刻))
                    .filter(词条 -> 词条.轮数() > 0 || 词条.每刻变化() > 0).toList();
            return new 条目(项.现象ID(), 项.现象名称键(), 项.级别(), 项.状态(), 可见, 项.可探索(), 项.运行中());
        }).filter(项 -> !项.成果列表().isEmpty()).toList();
    }

    public static void 更新(List<条目> 新条目, long 新客户端游戏刻) {
        条目列表 = List.copyOf(新条目);
        客户端游戏刻 = 新客户端游戏刻;
    }
    public static void 清除() { 条目列表 = List.of(); 客户端游戏刻 = 0L; 选中现象 = null; }

    public record 条目(ResourceLocation 现象ID, String 现象名称键, int 级别, 适应快照 状态,
                       List<成果> 成果列表, boolean 可探索, boolean 运行中) {
        public 条目(ResourceLocation id, String 名称, int 级别, 适应快照 状态, List<成果> 成果列表, boolean 可探索) {
            this(id, 名称, 级别, 状态, 成果列表, 可探索, true);
        }

        public 条目(ResourceLocation 现象ID, String 现象名称键, int 级别, 适应快照 状态, List<成果> 成果列表) {
            this(现象ID, 现象名称键, 级别, 状态, 成果列表, false);
        }

        public 条目 {
            成果列表 = List.copyOf(成果列表);
        }
    }

    public record 成果(ResourceLocation ID, String 名称键, String 描述键, boolean 已启用, double 进度, boolean 可调,
                       double 轮数, double 每刻变化) {
        private 成果 推算(double 经过刻) {
            if (每刻变化 == 0 || 经过刻 == 0) return this;
            double 显示 = Math.clamp(轮数 + 每刻变化 * 经过刻, 0, Math.floor(轮数) + 1);
            return new 成果(ID, 名称键, 描述键, 已启用, 进度, 可调, 显示, 每刻变化);
        }

        public int 轮次() { return Math.max(1, (int) Math.ceil(轮数)); }

        public double 百分比() {
            return Math.floor((轮数 - (轮次() - 1)) * 10000) / 100;
        }

        public 成果(ResourceLocation ID, String 名称键, String 描述键, boolean 已启用, double 进度) {
            this(ID, 名称键, 描述键, 已启用, 进度, true, 0, 0);
        }
    }
}
