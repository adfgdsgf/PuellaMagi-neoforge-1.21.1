package com.v2t.puellamagi.foundation.energy;

import com.v2t.puellamagi.foundation.geometry.相对扫掠;
import com.v2t.puellamagi.foundation.geometry.球组;
import com.v2t.puellamagi.foundation.physics.双体冲量;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.List;

/** 份量给出相对惯性。交换冲量后，沿原来方向还保留多少动量，就有多少结构继续传播。 */
public final class 脉冲干涉 {
    private 脉冲干涉() {}

    public record 响应(Vec3 速度, double 保留比例) {
        public boolean 消散() { return 保留比例 == 0; }
    }
    public record 结果(响应 甲, 响应 乙) {}

    private static 响应 余波(Vec3 原速, Vec3 新速) {
        // 另一侧传来的动量可以改变方向，不能复制其魔力量。
        if (原速.lengthSqr() == 0) return new 响应(新速, 1);
        double 比例 = Math.clamp(原速.dot(新速) / 原速.lengthSqr(), 0, 1);
        // 传播份额耗尽不等于碰撞后的速度为零，受维持的结构仍需接收完整冲量。
        return new 响应(新速, 比例 < 1e-12 ? 0 : 比例);
    }

    public static 结果 交汇(Vec3 甲速, 能量截面 甲, Vec3 乙速, 能量截面 乙, Vec3 甲指向乙) {
        var 交换 = 双体冲量.非弹性(甲速, 甲.份量(), 乙速, 乙.份量(), 甲指向乙);
        return new 结果(余波(甲速, 交换.甲速度()), 余波(乙速, 交换.乙速度()));
    }

    public interface 载体 {
        Vec3 位置();
        Vec3 速度();
        能量截面 截面();
        default 球组 轮廓() {return null;}
        double 余时();
        /** 遇到改变方向的外部表面时，只预测到下一次转向，随后重新计算相遇。 */
        default double 直行时限(double 时长) {return 时长;}
        void 前进(double 时长);
        void 响应(响应 变化);
    }

    /** 以最早的相遇切分本步。前进先处理沿途阻挡，接触时重新检查剩余截面和相对速度。 */
    public static void 推进(List<? extends 载体> 在场, double 时长) {
        if (在场.isEmpty()) return;
        if (在场.size() == 1) {
            var 单个 = 在场.getFirst();
            单个.前进(Math.min(时长, 单个.余时()));
            return;
        }
        var 行段 = new ArrayList<相对扫掠.行段<载体>>(在场.size());
        while (时长 > 0) {
            行段.clear();
            double 预测=时长;
            for (var 弹 : 在场) {
                if (弹.余时() <= 0) continue;
                double 窗口=Math.min(预测,弹.余时());
                double 直行=弹.直行时限(窗口);
                if(直行>0 && 直行<窗口) 预测=直行;
            }
            for (var 弹 : 在场) {
                if (弹.余时() <= 0) continue;
                行段.add(new 相对扫掠.行段<>(弹, 弹.位置(), 弹.速度(), 弹.截面().半径(), Math.min(预测, 弹.余时()),弹.轮廓()));
            }
            var 相遇 = 相对扫掠.最早(行段);
            double 步长 = 相遇.isEmpty() ? 预测 : 相遇.getFirst().时刻();
            if (步长 > 0) {
                for (var 段 : 行段) 段.来源().前进(Math.min(步长, 段.时长()));
                时长 -= 步长;
            }
            for (var 对 : 相遇) {
                var 甲 = 对.甲();
                var 乙 = 对.乙();
                if (甲.余时() <= 0 || 乙.余时() <= 0) continue;
                var 差 = 乙.位置().subtract(甲.位置()).add(对.局部差());
                if (差.length() > 对.接触距离() + 1e-8
                        || 差.dot(甲.速度().subtract(乙.速度())) <= 0) continue;
                var 结果 = 交汇(甲.速度(), 甲.截面(), 乙.速度(), 乙.截面(), 差);
                甲.响应(结果.甲());
                乙.响应(结果.乙());
            }
        }
    }
}
