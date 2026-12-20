package com.v2t.puellamagi.foundation.operation;

import com.v2t.puellamagi.foundation.input.拖动输入;
import net.minecraft.network.chat.Component;
import com.mojang.datafixers.util.Either;
import java.util.function.Supplier;

import java.util.Map;
import java.util.Optional;

/** C 为调用上下文，S 是能力自己定义的不可变状态。操作只能读取上下文并推导新状态。 */
public interface 运用规则<C, S> {
    @FunctionalInterface
    interface 操作<C, S> {
        Optional<S> 试算(C context, S before);

        default Either<S,Component> 判定(C context,S before,Supplier<Component> failure) {
            return 试算(context,before).<Either<S,Component>>map(Either::left)
                    .orElseGet(() -> Either.right(failure.get()));
        }
    }

    /** 需要区分失败原因的操作，直接返回本次判定结果，不重复查询世界或保留上次错误。 */
    @FunctionalInterface
    interface 带反馈操作<C,S> extends 操作<C,S> {
        Either<S,Component> 执行(C context,S before);
        @Override default Optional<S> 试算(C context,S before) { return 执行(context,before).left(); }
        @Override default Either<S,Component> 判定(C context,S before,Supplier<Component> failure) {
            return 执行(context,before);
        }
    }

    S 初态();
    /** 造物仍在维持时，技能可放弃输入而保留会话。 */
    default boolean 操纵中(S state) { return true; }
    default S 停操(C context, S state) { return 初态(); }
    Map<String, 操作<C, S>> 操作表();
    技巧 默认操作(S state);

    /** 技能所选坐标系下的单刻速度，向量长度为归一化输入强度。无输入时无需维持或撤销命令。 */
    default S 拖动(C context, S state, int target, 拖动输入 speed) { return state; }

    /** 从同一份运行状态推导投入调整，交给会话统一提交。 */
    default S 调整投入(C context, S state, int target) { return state; }

    /** 保存时只检查组合本身，目标位置等动态条件由实际使用时判定。 */
    default boolean 允许起手(技巧 plan) { return true; }

    /** 解锁限制同时用于主动输入与持续维持。 */
    default Optional<Component> 限制(C context) { return Optional.empty(); }

    /** 整组操作通过后只结算一次。拒绝时保留原状态与原资源，强制撤销回调用于外部收回资源。 */
    default Optional<Component> 结算(C context, S before, S after, Runnable revoke) {
        return Optional.empty();
    }

    default void 生效(C context, S state) {}
    /** 维持失败允许交存。主动撤销和物理破坏仍然提交初态。 */
    default boolean 维持(C context, S state) { return true; }

    /** 世界变化可以触发状态转换。原状态表示继续，初态表示结束，其余转换与输入共用结算。 */
    default S 推进(C context, S state) { return state; }

    /** 需要共享世界快照的规则可在同刻稍后提交。会话换代后旧任务失效。 */
    record 本刻<S>(java.util.function.BooleanSupplier 有效, java.util.function.Consumer<S> 提交) {}
    default void 调度(C context, S state, 本刻<S> step) { step.提交().accept(推进(context,state)); }
    default Component 操作失败(String action, S state) { return Component.translatable("develop.invalid", action); }
    default void 结束(C context, S previous) {}
}
