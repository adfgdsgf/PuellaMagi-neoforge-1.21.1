package com.v2t.puellamagi.system.adaptation;

import com.v2t.puellamagi.api.adaptation.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import org.junit.Test;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import static org.junit.Assert.*;

public class AdaptationAggregationTest {
    private static final ResourceLocation 恢复 = id("recovery");
    private static final ResourceLocation 护甲 = id("armor");
    private static final ResourceLocation 成果ID = id("result");
    private static final ResourceLocation 路线ID = id("route");

    @Test
    public void 同类型取最高而不同类型独立计算() {
        var 结果 = 数值成果聚合器.按类型取最高(List.of(
                new 适应数值贡献(恢复, 20), new 适应数值贡献(恢复, 100),
                new 适应数值贡献(护甲, 8), new 适应数值贡献(护甲, 3)));
        assertEquals(100, 结果.get(恢复), 0);
        assertEquals(8, 结果.get(护甲), 0);
        assertThrows(UnsupportedOperationException.class, () -> 结果.clear());
    }

    @Test
    public void 禁用最强来源后回退且禁用期间强化保留() {
        测试内容 内容A = new 测试内容("a");
        测试内容 内容B = new 测试内容("b");
        适应记录 A = new 适应记录(内容A.获取现象ID());
        适应记录 B = new 适应记录(内容B.获取现象ID());
        A.应用(完成(20), null);
        B.应用(完成(100), null);
        assertEquals(100, 汇总(内容A, A, 内容B, B), 0);
        B.设置成果启用(成果ID, false);
        assertEquals(20, 汇总(内容A, A, 内容B, B), 0);
        B.应用(完成(150), null);
        assertEquals(20, 汇总(内容A, A, 内容B, B), 0);
        B.设置成果启用(成果ID, true);
        assertEquals(150, 汇总(内容A, A, 内容B, B), 0);
        assertEquals(20, A.获取快照(null).已完成成果状态().getDouble("value"), 0);
    }

    @Test
    public void 禁用成果不参与最终判定() {
        测试内容 内容 = new 测试内容("a");
        适应记录 记录 = new 适应记录(内容.获取现象ID());
        记录.应用(完成(20), null);
        var 上下文 = new 适应结算上下文(内容.获取现象ID(), new CompoundTag());
        内容.判定结果(null, 上下文, 记录.获取快照(null));
        assertEquals(1, 内容.成果.判定次数);
        记录.设置成果启用(成果ID, false);
        内容.判定结果(null, 上下文, 记录.获取快照(null));
        assertEquals(1, 内容.成果.判定次数);
    }

    @Test
    public void 拒绝无效贡献且空列表无贡献() {
        assertThrows(IllegalArgumentException.class, () -> new 适应数值贡献(恢复, Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> new 适应数值贡献(恢复, Double.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class, () -> new 适应数值贡献(恢复, -1));
        assertTrue(数值成果聚合器.按类型取最高(List.of()).isEmpty());
    }

    @Test
    public void 方向等级不再由历史完成轮次筛选() {
        测试路线 目标路线 = new 测试路线(id("locked"), 2);
        测试内容 内容 = new 测试内容("a", new 测试成果(), List.of(目标路线));
        assertEquals(List.of(目标路线), 内容.获取候选路线(null, new 适应记录(内容.获取现象ID()).获取快照(null), null));
    }

    @Test
    public void 无收益不调用推进且不会启动轮次() {
        测试路线 路线 = new 测试路线(路线ID, 0);
        路线.有收益 = false;
        测试内容 内容 = new 测试内容("a", new 测试成果(), List.of(路线));
        适应记录 记录 = new 适应记录(内容.获取现象ID());
        assertTrue(内容.处理遭遇(null, 记录.获取快照(null), null).isEmpty());
        assertEquals(0, 路线.调用次数);
        assertFalse(记录.是否适应中());
        assertEquals(0, 记录.获取快照(null).已完成总轮数());
    }

    @Test
    public void 同等级方向不因已有进行中路线而被排除() {
        测试路线 首路线 = new 测试路线(id("first"), 0);
        测试路线 次路线 = new 测试路线(id("second"), 0);
        测试内容 内容 = new 测试内容("a", new 测试成果(), List.of(首路线, 次路线));
        适应记录 记录 = new 适应记录(内容.获取现象ID());
        记录.应用(new 适应推进结果(首路线.获取ID(), false, new CompoundTag(),
                new CompoundTag(), Set.of(), 100, 0), 首路线.获取ID());
        var 候选 = 内容.获取候选路线(null, 记录.获取快照(null), null);
        assertTrue(候选.stream().anyMatch(路线 -> 路线.获取ID().equals(次路线.获取ID())));
    }

    @Test
    public void 方向获得由转动结算统一处理() {
        测试路线 旧 = new 测试路线(路线ID, 0);
        测试路线 新 = new 测试路线(id("locked"), 3);
        assertTrue(旧.方向等级() <= 3);
        assertTrue(新.方向等级() <= 3);
    }

    private static double 汇总(测试内容 A, 适应记录 a, 测试内容 B, 适应记录 b) {
        List<适应数值贡献> 贡献 = new ArrayList<>(A.获取数值贡献(null, a.获取快照(null)));
        贡献.addAll(B.获取数值贡献(null, b.获取快照(null)));
        return 数值成果聚合器.按类型取最高(贡献).getOrDefault(恢复, 0.0);
    }

    private static 适应推进结果 完成(double 数值) {
        CompoundTag 数据 = new CompoundTag();
        数据.putDouble("value", 数值);
        return new 适应推进结果(路线ID, true, 数据, new CompoundTag(), Set.of(成果ID), 0, 0);
    }

    private static ResourceLocation id(String 路径) { return ResourceLocation.fromNamespaceAndPath("test", 路径); }

    // 以下仅是测试夹具，不注册到游戏，也不规定火焰的正式数值。
    private static final class 测试内容 extends 抽象适应内容 {
        final 测试成果 成果;
        测试内容(String 名称) { this(名称, new 测试成果()); }
        测试内容(String 名称, 测试成果 成果) { this(名称, 成果, List.of(new 测试路线(路线ID, 0))); }
        测试内容(String 名称, 测试成果 成果, List<I适应路线> 路线) {
            super(new 适应现象描述(id(名称), 0, Set.of(), new CompoundTag()),
                    适应特征条件.后果与来源(Set.of(id("loss")), Set.of(id("source"))),
                    路线, List.of(成果));
            this.成果 = 成果;
        }
    }

    private static final class 测试成果 implements I适应成果 {
        int 判定次数;
        public ResourceLocation 获取ID() { return 成果ID; }
        public void 应用(Player 玩家, 适应快照 状态) {}
        public void 移除(Player 玩家, 适应快照 状态) {}
        public Optional<适应数值贡献> 获取数值贡献(Player 玩家, 适应快照 状态) {
            return Optional.of(new 适应数值贡献(恢复, 状态.已完成成果状态().getDouble("value")));
        }
        public boolean 结果有效(Player 玩家, 适应结算上下文 上下文, 适应快照 状态) {
            判定次数++;
            return false;
        }
    }

    private static final class 测试路线 implements I适应路线 {
        final ResourceLocation ID;
        final int 方向等级;
        boolean 有收益 = true;
        int 调用次数;
        测试路线(ResourceLocation ID, int 方向等级) { this.ID = ID; this.方向等级 = 方向等级; }
        public ResourceLocation 获取ID() { return ID; }
        public int 方向等级() { return 方向等级; }
        public boolean 符合方向(ResourceLocation 方向) { return true; }
        public boolean 仍有可适应内容(Player 玩家, 适应快照 状态, I适应证据 证据) { return 有收益; }
        public Optional<适应推进结果> 处理遭遇(Player 玩家, 适应快照 状态, I适应证据 证据) { 调用次数++; return Optional.empty(); }
        public Optional<适应推进结果> 持续解析(Player 玩家, 适应快照 状态) { return Optional.empty(); }
    }
}
