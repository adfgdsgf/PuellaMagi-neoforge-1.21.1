package com.v2t.puellamagi.system.adaptation;

import com.v2t.puellamagi.api.adaptation.*;
import com.v2t.puellamagi.system.adaptation.content.darkness.黑暗适应内容;
import com.v2t.puellamagi.system.adaptation.evidence.环境适应证据;
import com.v2t.puellamagi.system.adaptation.content.fire.火焰适应内容;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import org.junit.Test;

import java.util.List;
import java.util.Set;

import static org.junit.Assert.*;

public class AdaptationExplorationTest {
    private static final ResourceLocation 问题 = id("problem");
    private static final ResourceLocation 首解 = id("first");
    private static final ResourceLocation 次解 = id("second");
    private static final I适应证据 遭遇 = new I适应证据() {
        @Override public ResourceLocation 获取现象ID() { return 问题; }
    };
    private final 探索型适应内容 内容 = new 探索型适应内容(
            new 适应现象描述(问题, 1, Set.of(), new CompoundTag()),
            适应特征条件.后果与来源(Set.of(), Set.of()),
            List.of(new 解法(id("locked"), 2), new 解法(首解, 0), new 解法(次解, 0)));

    @Test public void 首解自然形成后只允许主动探索并保留原解法() {
        var 记录 = new 适应记录(问题);
        assertTrue(内容.匹配证据(遭遇));
        assertTrue(内容.获取探索路线(null, 记录.获取快照(null)).isEmpty());
        记录.应用(内容.处理遭遇(null, 记录.获取快照(null), 遭遇).orElseThrow(), null);
        assertTrue(记录.获取快照(null).已获得成果().isEmpty());
        assertTrue(内容.获取探索路线(null, 记录.获取快照(null)).isEmpty());
        完成解法(记录, 内容);
        var 已解决 = 记录.获取快照(null);
        assertEquals(Set.of(首解), 已解决.已获得成果());
        assertTrue(内容.获取候选路线(null, 已解决, null).isEmpty());
        assertTrue(内容.获取候选路线(null, 已解决, 遭遇).isEmpty());

        记录.设置成果启用(首解, false);
        var 状态 = 记录.获取快照(null);
        var 路线 = 内容.获取探索路线(null, 状态).orElseThrow();
        记录.应用(路线.处理遭遇(null, 状态, null).orElseThrow(), null);
        记录.推进时间();
        var 恢复 = 适应记录.加载(记录.保存());
        var 解析中 = 恢复.获取快照(null);
        assertEquals(次解, 解析中.当前路线ID());
        assertEquals(1, 解析中.本轮已用时间());
        assertEquals(Set.of(首解), 解析中.已获得成果());
        assertTrue(内容.获取探索路线(null, 解析中).isEmpty());
        assertTrue(内容.持续解析(null, 解析中).isEmpty());
        完成解法(恢复, 内容);
        var 结束 = 恢复.获取快照(null);
        assertEquals(2 * 适应轮次.满轮数(), 结束.已完成总轮数());
        assertEquals(Set.of(首解, 次解), 结束.已获得成果());
        assertFalse(结束.成果已启用(首解));
        assertEquals(1, 结束.已完成成果状态().getInt(首解.toString()));
        assertTrue(结束.成果已启用(次解));
        assertTrue(内容.获取探索路线(null, 结束).isEmpty());
    }

    @Test public void 低照度才会触发黑暗且夜视后需要主动探索照明() {
        var 黑暗 = new 黑暗适应内容();
        var 记录 = new 适应记录(黑暗.获取现象ID());
        var 其他视觉障碍 = new 环境适应证据(new 适应证据描述(Set.of(适应事实键.后果_视觉受限),
                Set.of(适应事实键.来源_环境), Set.of(), new CompoundTag()));
        assertFalse(黑暗.匹配证据(其他视觉障碍));
        assertTrue(环境适应证据.从光照提取(8, 7).isEmpty());
        var 证据 = 环境适应证据.从光照提取(7, 7).orElseThrow();
        assertTrue(黑暗.匹配证据(证据));
        记录.应用(黑暗.处理遭遇(null, 记录.获取快照(null), 证据).orElseThrow(), null);
        assertTrue(记录.获取快照(null).已获得成果().isEmpty());
        完成解法(记录, 黑暗);
        var 首轮 = 记录.获取快照(null);
        var 夜视 = 黑暗适应内容.解法.夜视.获取ID();
        var 照明 = 黑暗适应内容.解法.随身照明.获取ID();
        assertEquals(Set.of(夜视), 首轮.已获得成果());
        assertTrue(黑暗.获取候选路线(null, 首轮, 证据).isEmpty());
        assertTrue(黑暗.获取候选路线(null, 首轮, null).isEmpty());
        记录 = 适应记录.加载(记录.保存());
        记录.校准轮次(黑暗);
        首轮 = 记录.获取快照(null);
        assertFalse(首轮.是否适应中());
        assertTrue(黑暗.获取候选路线(null, 首轮, 证据).isEmpty());
        assertTrue(黑暗.获取候选路线(null, 首轮, null).isEmpty());
        var 探索 = 黑暗.获取探索路线(null, 首轮).orElseThrow();
        记录.应用(探索.处理遭遇(null, 首轮, null).orElseThrow(), null);
        assertFalse(记录.获取快照(null).成果已启用(照明));
        int 亮度 = 0;
        for (int i = 1; i <= 适应轮次.满轮数(); i++) {
            完成(记录, 黑暗);
            var 现状 = 记录.获取快照(null);
            assertTrue(现状.成果已启用(照明));
            assertTrue(黑暗适应内容.照明亮度(现状) > 亮度);
            亮度 = 黑暗适应内容.照明亮度(现状);
            if (i < 适应轮次.满轮数()) {
                记录.应用(黑暗.处理遭遇(null, 现状, null).orElseThrow(), null);
                记录 = 适应记录.加载(记录.保存());
                记录.校准轮次(黑暗);
                assertEquals(i, 记录.获取快照(null).完成轮数(照明));
            }
        }
        assertEquals(15, 亮度);
        记录.设置出力(照明, 50);
        assertEquals(8, 黑暗适应内容.照明亮度(记录.获取快照(null)));
        assertTrue(记录.衰减(黑暗, 1));
        assertEquals(7, 黑暗适应内容.照明亮度(记录.获取快照(null)));
        var 恢复 = 适应记录.加载(记录.保存()).获取快照(null);
        assertFalse(恢复.成果已启用(夜视));
        assertTrue(恢复.成果已启用(照明));
        assertTrue(黑暗.获取探索路线(null, 恢复).isEmpty());
    }

    @Test public void 黑暗两解在不同轮次同步回退并独立恢复() {
        var 黑暗 = new 黑暗适应内容();
        var 夜视 = 黑暗适应内容.解法.夜视.获取ID();
        var 照明 = 黑暗适应内容.解法.随身照明.获取ID();
        var 记录 = new 适应记录(黑暗.获取现象ID());
        记录.应用转动结算(new CompoundTag(), Set.of(夜视));
        记录.校准轮次(黑暗);
        var 初始 = 记录.获取快照(null);
        记录.应用(黑暗.获取探索路线(null, 初始).orElseThrow().处理遭遇(null, 初始, null).orElseThrow(), null);
        完成(记录, 黑暗);
        double 每刻 = 适应轮次.每刻衰减(1);
        assertTrue(记录.衰减(黑暗, 每刻));
        var 退后 = 记录.获取快照(null);
        assertFalse(退后.成果已启用(夜视));
        assertFalse(退后.成果已启用(照明));
        var 词条 = 适应管理器.界面成果(黑暗, 记录, 退后, false, 每刻);
        assertEquals(2, 词条.size());
        assertTrue(词条.stream().allMatch(项 -> 项.每刻变化() == -每刻));
        var 恢复 = 适应记录.加载(记录.保存());
        恢复.校准轮次(黑暗);
        assertEquals(适应轮次.满轮数() - 每刻, 恢复.路线进度(夜视), 1e-8);
        assertEquals(1 - 每刻, 恢复.路线进度(照明), 1e-8);
        恢复.推进时间();
        for (var id : List.of(夜视, 照明)) {
            var 路线 = 黑暗.获取路线(id).orElseThrow();
            var 结果 = 路线.持续解析(null, 恢复.获取快照(id, null)).orElseThrow();
            assertTrue(恢复.应用(结果, null, 黑暗.独立解法()));
            适应管理器.结算转动(null, 黑暗, 恢复, 恢复.获取快照(null), id, 适应事实快照.空());
            assertTrue(恢复.获取快照(null).成果已启用(id));
        }
        assertTrue(记录.衰减(黑暗, 1));
        assertEquals(1, 适应管理器.界面成果(黑暗, 记录, 记录.获取快照(null), false, 每刻).size());
        assertFalse(记录.衰减(黑暗, 适应轮次.满轮数()));
    }

    @Test public void 渐进内容继续自动强化所有方向() {
        var 火焰 = new 火焰适应内容();
        var 记录 = new 适应记录(火焰.获取现象ID());
        for (int i = 0; i < 2; i++) {
            var 快照 = 记录.获取快照(null);
            assertTrue(火焰.获取探索路线(null, 快照).isEmpty());
            记录.应用(火焰.处理遭遇(null, 快照, null).orElseThrow(), null);
            完成(记录, 火焰);
            assertEquals(2, 记录.获取快照(null).已获得成果().size());
            for (var 成果 : 火焰.获取全部成果()) {
                assertTrue(成果.获取进度(记录.获取快照(null)) > 成果.获取进度(快照));
            }
        }
    }

    private static void 完成解法(适应记录 记录, I适应内容 内容) {
        var 初始 = 记录.获取快照(null);
        var id = 初始.当前路线ID();
        for (int i = 初始.完成轮数(id); i < 适应轮次.满轮数(); i++) {
            完成(记录, 内容);
            var 快照 = 记录.获取快照(null);
            assertEquals(i + 1, 快照.完成轮数(id));
            if (i + 1 < 适应轮次.满轮数()) {
                assertEquals(内容.获取成果(id).orElseThrow().逐轮增强(), 快照.已获得成果().contains(id));
                var 续轮 = 内容.获取候选路线(null, 快照, null);
                assertEquals(1, 续轮.size());
                assertEquals(id, 续轮.getFirst().获取ID());
                记录.应用(续轮.getFirst().处理遭遇(null, 快照, null).orElseThrow(), null);
            }
        }
    }

    @Test public void 布尔成果回退到末轮中途后能自动补全并保留开关() {
        var 记录 = new 适应记录(问题);
        记录.应用(内容.处理遭遇(null, 记录.获取快照(null), 遭遇).orElseThrow(), null);
        完成解法(记录, 内容);
        记录.设置出力(首解, 0);
        assertTrue(记录.衰减(内容, 0.1));
        var 恢复 = 适应记录.加载(记录.保存());
        var 状态 = 恢复.获取快照(null);
        assertFalse(状态.已获得成果().contains(首解));
        assertEquals(适应轮次.满轮数() - 1, 状态.完成轮数(首解));
        assertEquals(0.9, 状态.本轮完成比例(), 1e-6);
        完成解法(恢复, 内容);
        assertTrue(恢复.获取快照(null).已获得成果().contains(首解));
        assertFalse(恢复.获取快照(null).成果已启用(首解));
        assertFalse(恢复.衰减(内容, 适应轮次.满轮数()));
    }

    @Test public void 渐进出力不改变成长且衰减包含本轮计时() {
        var 火焰 = new 火焰适应内容();
        var 记录 = new 适应记录(火焰.获取现象ID());
        for (int i = 0; i < 3; i++) {
            记录.应用(火焰.处理遭遇(null, 记录.获取快照(null), null).orElseThrow(), null);
            if (i < 2) 完成(记录, 火焰);
        }
        var 成果 = 火焰.获取全部成果().getLast();
        assertTrue(记录.设置出力(成果.获取ID(), 50));
        assertFalse(记录.设置出力(成果.获取ID(), 101));
        var 恢复 = 适应记录.加载(记录.保存());
        var 状态 = 恢复.获取快照(null);
        assertEquals(0.2, 成果.获取进度(状态), 1e-6);
        assertEquals(0.1, 火焰适应内容.获取火焰伤害进度(状态), 1e-6);
        for (int i = 0; i < 状态.本轮目标时长() / 2; i++) 恢复.推进时间();
        assertTrue(恢复.衰减(火焰, 0.75));
        var 回退 = 恢复.获取快照(null);
        assertEquals(1, 回退.已完成总轮数());
        assertEquals(0.75, 回退.本轮完成比例(), 1e-6);
        assertEquals(0.05, 火焰适应内容.获取火焰伤害进度(回退), 1e-6);
        assertFalse(恢复.衰减(火焰, 2));
    }

    @Test public void 旧版双解法恢复为两条满轮路线且同步回退() {
        var 记录 = new 适应记录(问题);
        记录.应用转动结算(new CompoundTag(), Set.of(首解, 次解));
        记录.校准轮次(内容);
        assertEquals(2 * 适应轮次.满轮数(), 记录.获取快照(null).已完成总轮数());
        assertTrue(记录.衰减(内容, 0.25));
        var 状态 = 记录.获取快照(null);
        assertFalse(状态.成果已启用(首解));
        assertFalse(状态.成果已启用(次解));
        assertEquals(适应轮次.满轮数() - 0.25, 记录.路线进度(首解), 1e-8);
        assertEquals(记录.路线进度(首解), 记录.路线进度(次解), 1e-8);
        assertTrue(内容.获取探索路线(null, 状态).isEmpty());
    }

    @Test public void 生命恢复按完整轮次封顶并遵守出力设置() {
        var 生存 = new com.v2t.puellamagi.system.adaptation.content.survival.生存适应内容();
        var 记录 = new 适应记录(生存.获取现象ID());
        记录.记录观察到的DPS(5, 0);
        for (int i = 0; i < 适应轮次.满轮数(); i++) {
            记录.应用(生存.处理遭遇(null, 记录.获取快照(null), null).orElseThrow(), null);
            完成(记录, 生存);
        }
        var 满级 = 记录.获取快照(null);
        assertTrue(生存.获取候选路线(null, 满级, null).isEmpty());
        var 恢复 = 生存.获取全部成果().getFirst();
        assertEquals(1, 恢复.获取进度(满级), 0);
        记录.设置出力(恢复.获取ID(), 0);
        assertTrue(生存.获取数值贡献(null, 记录.获取快照(null)).isEmpty());
        记录.设置出力(恢复.获取ID(), 100);
        assertEquals(生存.获取数值贡献(null, 满级), 生存.获取数值贡献(null, 记录.获取快照(null)));
    }

    @Test public void 满轮按百分比向上取整且衰减随难度增加() {
        assertEquals(10, 适应轮次.满轮数(0.1));
        assertEquals(4, 适应轮次.满轮数(0.3));
        assertEquals(0.1, 适应轮次.衰减轮数(1, 0.01, 1.5), 1e-6);
        assertEquals(0.225, 适应轮次.衰减轮数(3, 0.01, 1.5), 1e-6);
    }

    private static void 完成(适应记录 记录, I适应内容 内容) {
        var 状态 = 记录.获取快照(null);
        for (long i = 状态.本轮已用时间(); i < 状态.本轮目标时长(); i++) 记录.推进时间();
        var 结果 = 内容.持续解析(null, 记录.获取快照(null)).orElseThrow();
        assertTrue(记录.应用(结果, null));
        适应管理器.结算转动(null, 内容, 记录, 记录.获取快照(null), 结果.路线ID(), 适应事实快照.空());
    }

    private record 解法(ResourceLocation 获取ID, int 方向等级) implements I适应成果 {
        @Override public void 应用(Player 玩家, 适应快照 状态) {}
        @Override public void 移除(Player 玩家, 适应快照 状态) {}
        @Override public void 强化(Player 玩家, 适应快照 状态, CompoundTag 成果状态) {
            String 键 = 获取ID.toString();
            成果状态.putInt(键, 成果状态.getInt(键) + 1);
        }
    }

    private static ResourceLocation id(String 名称) {
        return ResourceLocation.fromNamespaceAndPath("test", 名称);
    }
}
