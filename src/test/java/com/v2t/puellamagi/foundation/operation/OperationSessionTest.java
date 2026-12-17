package com.v2t.puellamagi.foundation.operation;

import com.v2t.puellamagi.foundation.input.拖动输入;
import net.minecraft.world.phys.Vec3;
import net.minecraft.network.chat.Component;
import org.junit.Test;

import java.util.Map;
import java.util.Optional;

import static org.junit.Assert.*;

/** 用独立的透镜能力检验通用层，不加载玩家、魔力、出力、技能或丝线。 */
public class OperationSessionTest {
    private static final class 环境 {
        boolean 解锁 = true, 可维持 = true, 拒付;
        int 结算, 显现, 结束, 衰减;
        Runnable 撤销;
    }

    private static class 透镜 implements 运用规则<环境, Integer> {
        @Override public Integer 初态() { return 0; }
        @Override public Map<String, 操作<环境, Integer>> 操作表() {
            return Map.of("focus", (c, n) -> Optional.of(n + 1),
                    "split", (c, n) -> n == 0 ? Optional.empty() : Optional.of(n * 2),
                    "clear", (c, n) -> Optional.of(0));
        }
        @Override public 技巧 默认操作(Integer n) { return 技巧.组合("focus"); }
        @Override public Optional<Component> 限制(环境 c) {
            return c.解锁 ? Optional.empty() : Optional.of(Component.literal("locked"));
        }
        @Override public Optional<Component> 结算(环境 c, Integer before, Integer after, Runnable revoke) {
            if (c.拒付) return Optional.of(Component.literal("denied"));
            c.结算++;
            c.撤销 = revoke;
            return Optional.empty();
        }
        @Override public Integer 拖动(环境 c, Integer state, int target, 拖动输入 speed) { return state + 1; }
        @Override public Integer 调整投入(环境 c, Integer state, int target) { return target; }
        @Override public void 生效(环境 c, Integer state) { c.显现++; }
        @Override public Integer 推进(环境 c, Integer state) { return c.可维持 ? Math.max(0, state - c.衰减) : 初态(); }
        @Override public void 结束(环境 c, Integer previous) { c.结束++; c.撤销.run(); }
    }

    private final 环境 ctx = new 环境();
    private final 运用会话<环境, Integer> session = new 运用会话<>(new 透镜());
    private final 技巧 combo = 技巧.组合("focus", "split", "focus");

    @Test public void 延后提交不能覆盖同刻新指令或恢复已经关闭的会话() {
        class 延迟透镜 extends 透镜 {
            本刻<Integer> pending;
            @Override public void 调度(环境 c, Integer state, 本刻<Integer> step) { pending=step; }
        }
        var rules=new 延迟透镜();
        var deferred=new 运用会话<>(rules);
        deferred.执行(ctx,combo);
        deferred.tick(ctx);
        assertTrue(rules.pending.有效().getAsBoolean());
        deferred.执行(ctx,技巧.组合("focus"));
        assertFalse(rules.pending.有效().getAsBoolean());
        rules.pending.提交().accept(2);
        assertEquals(4,deferred.状态().intValue());
        deferred.tick(ctx);
        deferred.结束(ctx);
        rules.pending.提交().accept(1);
        assertFalse(deferred.使用中());
    }

    @Test public void 顺序组合只提交一次() {
        assertTrue(session.执行(ctx, combo).isEmpty());
        assertEquals(3, session.状态().intValue());
        assertEquals(1, ctx.结算);
        assertEquals(1, ctx.显现);
    }

    @Test public void 中途失败未知操作和空转都没有副作用() {
        assertTrue(session.执行(ctx, 技巧.组合("focus", "clear", "split")).isPresent());
        assertTrue(session.执行(ctx, 技巧.组合("focus", "foreign")).isPresent());
        assertTrue(session.执行(ctx, 技巧.组合("focus", "clear")).isEmpty());
        assertFalse(session.使用中());
        assertEquals(0, ctx.结算 + ctx.显现 + ctx.结束);
    }

    @Test public void 拒绝新投入保留原状态和撤销权() {
        session.执行(ctx, combo);
        ctx.拒付 = true;
        assertTrue(session.执行(ctx, combo).isPresent());
        assertEquals(3, session.状态().intValue());
        assertEquals(1, ctx.显现);
        ctx.撤销.run();
        assertFalse(session.使用中());
    }

    @Test public void 连续输入不能自动起手重复推进或越界() {
        session.拖动(ctx, 1, new 拖动输入(new Vec3(1,0,0)), 1);
        assertFalse(session.使用中());
        session.执行(ctx, combo);
        session.拖动(ctx, 1, new 拖动输入(new Vec3(Float.NaN,0,0)), 2);
        session.拖动(ctx, 1, new 拖动输入(new Vec3(1,0,0),Double.NaN), 2);
        session.拖动(ctx, 1, new 拖动输入(new Vec3(1,0,0),-1), 2);
        session.拖动(ctx, 1, new 拖动输入(new Vec3(2,0,0)), 2);
        session.拖动(ctx, 1, new 拖动输入(new Vec3(.8,.8,0)), 2);
        session.拖动(ctx, 1, new 拖动输入(new Vec3(0,0,Double.POSITIVE_INFINITY)), 2);
        assertEquals(3, session.状态().intValue());
        session.拖动(ctx, 1, new 拖动输入(new Vec3(.5f,0,0)), 2);
        session.拖动(ctx, 1, new 拖动输入(new Vec3(1,0,0)), 2);
        assertEquals(4, session.状态().intValue());
        ctx.拒付 = true;
        assertTrue(session.拖动(ctx, 1, new 拖动输入(new Vec3(1,0,0)), 3).isPresent());
        assertEquals(4, session.状态().intValue());
    }

    @Test public void 调整投入不自动起手且拒付后保留旧状态() {
        session.调整投入(ctx, 3);
        assertFalse(session.使用中());
        session.执行(ctx, combo);
        assertTrue(session.调整投入(ctx, 2).isEmpty());
        assertEquals(2, session.状态().intValue());
        ctx.拒付 = true;
        assertTrue(session.调整投入(ctx, 4).isPresent());
        assertEquals(2, session.状态().intValue());
        ctx.撤销.run();
        assertFalse(session.使用中());
    }

    @Test public void 旧回调不能清除新效果且释放可重入() {
        session.执行(ctx, combo);
        var stale = ctx.撤销;
        session.执行(ctx, combo);
        stale.run();
        assertTrue(session.使用中());
        ctx.撤销.run();
        session.结束(ctx);
        assertEquals(1, ctx.结束);
        session.执行(ctx, combo);
        stale.run();
        assertTrue(session.使用中());
    }

    @Test public void 组合只替代起手且不同玩家互相独立() {
        var other = new 运用会话<>(new 透镜());
        other.按键(new 环境(), Optional.empty());
        session.按键(ctx, Optional.of(combo));
        session.按键(ctx, Optional.of(combo));
        assertEquals(4, session.状态().intValue());
        assertEquals(1, other.状态().intValue());
        session.执行(ctx, 技巧.组合("clear"));
        assertFalse(session.使用中());
        assertTrue(other.使用中());
    }

    @Test public void 失效的旧配方不阻塞默认操作() {
        var old = 技巧.组合("missing");
        assertFalse(session.可作起手(old));
        session.按键(ctx, Optional.of(old));
        assertEquals(1, session.状态().intValue());
    }

    @Test public void 世界触发的状态转换按差额结算且不保留无效状态() {
        session.执行(ctx, combo);
        session.tick(ctx);
        assertEquals(1, ctx.结算);
        ctx.衰减 = 1;
        session.tick(ctx);
        assertEquals(2, session.状态().intValue());
        assertEquals(2, ctx.结算);
        assertEquals(2, ctx.显现);
        ctx.拒付 = true;
        session.tick(ctx);
        assertFalse(session.使用中());
        assertEquals(1, ctx.结束);
    }

    @Test public void 解锁限制与维持失败均释放() {
        session.执行(ctx, combo);
        ctx.解锁 = false;
        session.tick(ctx);
        assertFalse(session.使用中());
        assertTrue(session.执行(ctx, combo).isPresent());
        ctx.解锁 = true;
        session.执行(ctx, combo);
        ctx.可维持 = false;
        session.tick(ctx);
        assertFalse(session.使用中());
        assertEquals(2, ctx.结束);
    }
}
