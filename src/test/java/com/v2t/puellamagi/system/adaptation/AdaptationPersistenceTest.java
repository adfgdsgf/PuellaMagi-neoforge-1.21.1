package com.v2t.puellamagi.system.adaptation;

import com.v2t.puellamagi.api.技能关闭原因;
import com.v2t.puellamagi.api.adaptation.适应推进结果;
import com.v2t.puellamagi.system.skill.impl.适应技能;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import java.util.Set;
import org.junit.Test;
import static org.junit.Assert.*;

public class AdaptationPersistenceTest {
    @Test public void 轮次完成后仍能找到下一轮并行方向() {
        var 内容 = new com.v2t.puellamagi.system.adaptation.content.fire.火焰适应内容();
        var 路线 = 内容.获取全部路线().get(0).获取ID();
        var 原记录 = new 适应记录(内容.获取现象ID());
        原记录.应用(new 适应推进结果(路线, false, new CompoundTag(),
                new CompoundTag(), Set.of(), 300, 150), null);
        var 重载 = 适应记录.加载(原记录.保存());
        assertNull(重载.获取快照(null).玩家方向());
        var 成果状态 = new CompoundTag();
        成果状态.putDouble("fireBurnDurationProgress", 0.1D);
        assertTrue(重载.应用(new 适应推进结果(路线, true, 成果状态,
                new CompoundTag(), Set.of(), 0, 0), null));
        var 完成后 = 重载.获取快照(null);
        assertEquals(1, 完成后.已完成总轮数());
        assertFalse(内容.获取候选路线(null, 完成后, null).isEmpty());
    }

    @Test public void 明确选择的会话方向重载后保持主路线筛选() {
        var 内容 = new com.v2t.puellamagi.system.adaptation.content.fire.火焰适应内容();
        var 主路线 = 内容.获取全部路线().get(0);
        var 存档 = new CompoundTag();
        存档.putString("direction", 主路线.获取ID().toString());
        var 方向 = 适应存档.读取可选ID(存档, "direction");
        assertEquals(主路线.获取ID(), 方向);
        var 记录 = new 适应记录(内容.获取现象ID());
        assertEquals(java.util.List.of(主路线), 内容.获取候选路线(null, 记录.获取快照(方向), null));
    }

    @Test public void 无当前路线的记录重载后仍无路线() {
        var 原记录 = new 适应记录(ResourceLocation.fromNamespaceAndPath("test", "fire"));
        var 重载 = 适应记录.加载(原记录.保存());
        assertNull(重载.获取快照(null).当前路线ID());
        assertFalse(重载.是否适应中());
    }

    @Test public void 未指定方向的进行中路线重载后仍不锁定方向() {
        var 原记录 = new 适应记录(ResourceLocation.fromNamespaceAndPath("test", "fire"));
        var 路线 = ResourceLocation.fromNamespaceAndPath("test", "route");
        原记录.应用(new 适应推进结果(路线, false, new CompoundTag(),
                new CompoundTag(), Set.of(), 300, 0), null);
        var 重载 = 适应记录.加载(原记录.保存());
        assertNull(重载.获取快照(null).玩家方向());
        重载.推进时间();
        assertEquals(1, 重载.获取快照(null).本轮已用时间());
    }

    @Test public void 存档往返保留成果开关方向轮次和未完成进度() {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("test", "fire");
        ResourceLocation route = ResourceLocation.fromNamespaceAndPath("test", "route");
        ResourceLocation effect = ResourceLocation.fromNamespaceAndPath("test", "effect");
        适应记录 r = new 适应记录(id);
        CompoundTag results = new CompoundTag();
        results.putDouble("progress", 0.2);
        r.记录观察到的DPS(10, 0);
        r.应用(new 适应推进结果(route, true, results, new CompoundTag(), Set.of(effect), 0, 0), null);
        r.设置成果启用(effect, false);
        r.记录观察到的DPS(20, 2000);
        r.应用(new 适应推进结果(route, false, results, new CompoundTag(), Set.of(), 300, 0), route);
        for (int i=0;i<70;i++) r.推进时间();
        var before = r.获取快照(null);
        var restored = 适应记录.加载(r.保存());
        assertEquals(before, restored.获取快照(null));
        restored.推进时间();
        assertEquals(71, restored.获取快照(null).本轮已用时间());
        assertEquals(10, restored.获取快照(null).已提交最高DPS(), 0);
        assertEquals(20, restored.获取快照(null).待提交最高DPS(), 0);
        restored.关闭(false);
        assertTrue(restored.是否为空());
        assertEquals(0, restored.获取快照(null).已提交最高DPS(), 0);
    }

    @Test public void 请求关闭仅在非豁免原因时调用关闭回调() {
        int[] 调用次数 = {0};
        var skill = new com.v2t.puellamagi.foundation.skill.抽象基类技能("close_policy_test") {
            @Override public 按键类型 获取按键类型() { return 按键类型.切换; }
            @Override public int 获取冷却时间() { return 0; }
            @Override public boolean 可以使用(net.minecraft.world.entity.player.Player p) { return true; }
            @Override public void 执行(net.minecraft.world.entity.player.Player p, net.minecraft.world.level.Level l) {}
            @Override public java.util.Set<技能关闭原因> 获取关闭豁免原因() {
                return java.util.Set.of(技能关闭原因.退出游戏, 技能关闭原因.服务器停止);
            }
            @Override public void 关闭时(net.minecraft.world.entity.player.Player p, net.minecraft.world.level.Level l) {
                调用次数[0]++;
            }
        };
        assertFalse(skill.请求关闭(null, null, 技能关闭原因.退出游戏));
        assertFalse(skill.请求关闭(null, null, 技能关闭原因.服务器停止));
        assertEquals(0, 调用次数[0]);
        assertTrue(skill.请求关闭(null, null, 技能关闭原因.玩家主动));
        assertTrue(skill.请求关闭(null, null, 技能关闭原因.资源不足));
        assertTrue(skill.请求关闭(null, null, 技能关闭原因.死亡));
        assertTrue(skill.请求关闭(null, null, 技能关闭原因.强制效果));
        assertEquals(4, 调用次数[0]);
    }

    @Test public void 适应只豁免退出和关服其他原因默认关闭() {
        适应技能 skill = new 适应技能();
        assertTrue(skill.允许关闭(技能关闭原因.玩家主动));
        assertTrue(skill.允许关闭(技能关闭原因.资源不足));
        for (技能关闭原因 原因 : 技能关闭原因.values()) {
            if (!skill.获取关闭豁免原因().contains(原因)) assertTrue(skill.允许关闭(原因));
        }
        assertFalse(skill.允许关闭(技能关闭原因.退出游戏));
        assertFalse(skill.允许关闭(技能关闭原因.服务器停止));
        assertTrue(skill.允许关闭(技能关闭原因.死亡));
        assertTrue(skill.允许关闭(技能关闭原因.强制效果));
    }
}
