package com.v2t.puellamagi.foundation.energy;

import com.v2t.puellamagi.foundation.geometry.球体扫掠;
import net.minecraft.world.phys.Vec3;
import java.util.Optional;

/** 沿本次位移按顺序传播。介质只结算最近的接触，不缓存旧截面下的后续命中。 */
public final class 脉冲传播 {
    private 脉冲传播() {}

    @FunctionalInterface
    public interface 介质<T> {
        /** 穿透时必须移除已消耗的阻挡，否则不能在同一位置继续传播。 */
        Optional<接触<T>> 首次(球体扫掠 路径, 能量截面 截面);
    }

    public record 接触<T>(Vec3 球心, double 保留比例, T 对象, Vec3 外法向) {
        public 接触(Vec3 球心,double 保留比例,T 对象) {this(球心,保留比例,对象,null);}
        public 接触 {
            if (!(保留比例 >= 0 && 保留比例 < 1))
                throw new IllegalArgumentException("没有损耗和阻挡的介质应跳过");
        }
    }

    /** 截面为到达终点前的实际剩余。完全拦截时用它结算本次冲击。 */
    public record 结果<T>(能量截面 截面, Optional<接触<T>> 终止) {}

    public static <T> 结果<T> 推进(Vec3 起点, Vec3 终点, 能量截面 当前, 介质<T> 环境) {
        return 推进(起点,终点,当前,环境,能量截面::半径);
    }

    /** 持续供给可以保持光路的宽度，传播损耗仍逐段从余量扣除。 */
    public static <T> 结果<T> 推进(Vec3 起点,Vec3 终点,能量截面 当前,介质<T> 环境,
                                  java.util.function.ToDoubleFunction<能量截面> 半径) {
        while (true) {
            var 路径 = new 球体扫掠(起点, 终点, 半径.applyAsDouble(当前));
            var 命中 = 环境.首次(路径, 当前);
            if (命中.isEmpty() || 命中.get().保留比例() == 0) return new 结果<>(当前, 命中);
            当前 = 当前.保留(命中.get().保留比例());
            起点 = 命中.get().球心();
        }
    }
}
