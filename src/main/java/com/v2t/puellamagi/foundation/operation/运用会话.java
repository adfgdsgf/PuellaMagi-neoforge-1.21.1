package com.v2t.puellamagi.foundation.operation;

import com.v2t.puellamagi.foundation.input.拖动输入;
import net.minecraft.network.chat.Component;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** 一个能力实例持有一份会话。按键、单步和组合共用试算、提交与释放过程。 */
public final class 运用会话<C, S> {
    private final 运用规则<C, S> 规则;
    private final Map<String, 运用规则.操作<C, S>> 操作表;
    private final S 初态;
    private S 当前;
    private long 版本;
    private Runnable 断供转交 = () -> {};

    public void 断供时(Runnable 转交) { 断供转交 = 转交; }

    private void 断供(C context) {
        if (已形成()) 断供转交.run();
        结束(context);
    }
    private long 上次拖动 = Long.MIN_VALUE;

    public 运用会话(运用规则<C, S> rules) {
        规则 = rules;
        操作表 = Map.copyOf(rules.操作表());
        初态 = 当前 = rules.初态();
    }

    /** 只通过本会话持有的规则读写其私有状态，不让存档层解释技能内部结构。 */
    @SuppressWarnings("unchecked")
    private 留存规则<C,S> 留存() {
        return 规则 instanceof 留存规则<?,?> 能力 ? (留存规则<C,S>)能力 : null;
    }

    public boolean 已形成() {
        var 保存 = 留存();
        return 使用中() && 保存 != null && 保存.已形成(当前);
    }

    public void 位置(java.util.function.Consumer<net.minecraft.world.phys.Vec3> 收集) {
        if (已形成()) 留存().位置(当前,收集);
    }

    public byte[] 保存() {
        if (!已形成()) throw new IllegalStateException("尚未形成造物");
        return com.v2t.puellamagi.foundation.data.存档字节.写(b -> 留存().写入(当前,b));
    }

    public boolean 恢复(C 主体, byte[] 存档) {
        var 保存 = 留存();
        if (保存 == null || 使用中()) return false;
        var 恢复 = com.v2t.puellamagi.foundation.data.存档字节.读(存档,b -> 保存.读取(主体,b));
        return 恢复.isPresent() && !初态.equals(恢复.get()) && 提交(主体,恢复.get()).isEmpty();
    }

    public S 状态() { return 当前; }
    public boolean 使用中() { return !初态.equals(当前); }
    public boolean 操纵中() { return 使用中() && 规则.操纵中(当前); }
    public Optional<Component> 停操(C context) {
        return 操纵中() ? 提交(context, 规则.停操(context, 当前)) : Optional.empty();
    }
    public Set<String> 操作名() { return 操作表.keySet(); }
    public boolean 可作起手(技巧 plan) {
        return 操作名().containsAll(plan.步骤()) && 规则.允许起手(plan);
    }

    public Optional<Component> 按键(C context, Optional<技巧> opening) {
        var plan = 使用中() ? 规则.默认操作(当前)
                : opening.filter(this::可作起手).orElseGet(() -> 规则.默认操作(初态));
        return 执行(context, plan);
    }

    public Optional<Component> 执行(C context, 技巧 plan) {
        var limit = 规则.限制(context);
        if (limit.isPresent()) return limit;
        S next = 当前;
        for (var name : plan.步骤()) {
            var action = 操作表.get(name);
            if (action == null) return Optional.of(Component.translatable("develop.unknown", name));
            var before=next;
            var result=action.判定(context,before,() -> 规则.操作失败(name,before));
            if(result.right().isPresent()) return result.right();
            next=result.left().orElseThrow();
        }
        return 提交(context, next);
    }

    public Optional<Component> 拖动(C context, int target, 拖动输入 speed, long tick) {
        if (!操纵中() || tick == 上次拖动 || !speed.有效())
            return Optional.empty();
        上次拖动 = tick;
        var limit = 规则.限制(context);
        return limit.isPresent() ? limit : 提交(context, 规则.拖动(context, 当前, target, speed));
    }

    public Optional<Component> 调整投入(C context, int target) {
        if (!使用中()) return Optional.empty();
        var limit = 规则.限制(context);
        return limit.isPresent() ? limit : 提交(context, 规则.调整投入(context, 当前, target));
    }

    private Optional<Component> 提交(C context, S next) {
        if (next.equals(当前)) return Optional.empty();
        if (next.equals(初态)) {
            结束(context);
            return Optional.empty();
        }

        long revision = 版本 + 1;
        var failure = 规则.结算(context, 当前, next, () -> {
            if (版本 == revision) 断供(context);
        });
        if (failure.isPresent()) return failure;
        当前 = next;
        版本 = revision;
        try {
            规则.生效(context, next);
        } catch (RuntimeException error) {
            结束(context);
            throw error;
        }
        return Optional.empty();
    }

    public void tick(C context) {
        if (!使用中()) return;
        long revision = 版本;
        try {
            if (规则.限制(context).isPresent() || !规则.维持(context,当前)) {
                断供(context);
                return;
            }
            var step = new 运用规则.本刻<S>(() -> revision == 版本 && 使用中(), next -> {
                if (revision == 版本 && 使用中() && 提交(context,next).isPresent()) 断供(context);
            });
            规则.调度(context,当前,step);
        } catch (RuntimeException ex) {
            结束(context);
            throw ex;
        }
    }

    public void 结束(C context) {
        if (!使用中()) return;
        S previous = 当前;
        当前 = 初态;
        版本++;
        规则.结束(context, previous);
    }
}
