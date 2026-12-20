package com.v2t.puellamagi.foundation.rope;

import com.v2t.puellamagi.foundation.physics.受拉材料;
import com.v2t.puellamagi.foundation.physics.弹性约束;
import com.v2t.puellamagi.foundation.physics.联动约束;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

/** 所有接触共用同一条线长约束。先求未限幅张力、判定材料断裂，再分配冲量。 */
public record 张力(double 弹性模量, double 限速, 受拉材料.截面 截面, double 卸载恢复, double 永久应变) {
    public 张力(double modulus, double limit, 受拉材料.截面 section) { this(modulus,limit,section,0,0); }

    public 张力 已延展(double strain) {
        return strain == 永久应变 ? this : new 张力(弹性模量,限速,截面,卸载恢复,strain);
    }

    /** 恢复只减小卸载时的内耗，不改变加载、断裂阈值，也不额外施加速度。 */
    public 张力 释放(double recovery) {
        return new 张力(弹性模量,限速,截面,Math.clamp(recovery,0,1),永久应变);
    }

    /** 实体号仅用于同一世界同刻配对。没有动态实体的端点不参与分担。 */
    public record 端(Vec3 位置, Vec3 速度, double 逆质量, int 实体号, int 随体段数) {
        public 端(Vec3 position, Vec3 velocity, double inverseMass,int id) { this(position,velocity,inverseMass,id,0); }
        public 端 随体(int count) { return count==随体段数 ? this : new 端(位置,速度,逆质量,实体号,count); }
        public 端(Vec3 position, Vec3 velocity, double inverseMass) { this(position,velocity,inverseMass,0); }
    }
    public record 侧压(受载路径.受力点 点, Vec3 速度, double 逆质量) {
        // 端点和全部弯折点各贡献一次长度梯度，不能在此再次扣除线的扫速。
        double 长度变化率() { return 速度.dot(点.方向()) * 点.伸长率(); }
        double 响应() { return 逆质量 * 点.伸长率(); }
    }
    public record 结果(Vec3 起点增速, Vec3 终点增速, List<线体接触> 接触, double 拉力, boolean 断裂) {
        /** 仅累加已发生的冲量，接触信息及张力始终属于最新的那段时间。 */
        结果 累积(结果 prior, double fraction, double tension, boolean broken) {
            if (prior == null && fraction == 1 && !broken) return this;
            var contacts = new java.util.ArrayList<线体接触>(接触.size());
            for (int i=0; i<接触.size(); i++) {
                var c = 接触.get(i);
                Vec3 before = prior == null ? Vec3.ZERO : prior.接触.get(i).增速();
                contacts.add(new 线体接触(c.点(),c.位置(),c.运动(),c.法向力(),before.add(c.增速().scale(fraction))));
            }
            return new 结果(起点增速.scale(fraction).add(prior == null ? Vec3.ZERO : prior.起点增速),
                    终点增速.scale(fraction).add(prior == null ? Vec3.ZERO : prior.终点增速),
                    List.copyOf(contacts), tension, broken);
        }

        public List<Vec3> 侧向增速() { return 接触.stream().map(线体接触::增速).toList(); }
    }

    public 结果 求解(端 a, 端 b, List<Vec3> pivots, double length) {
        return 求解(a, b, pivots, length, List.of(), 0);
    }

    public 结果 求解(端 a, 端 b, List<Vec3> pivots, double length, List<侧压> loads, double reelSpeed) {
        return 求解(a,b,pivots,length,loads,reelSpeed,绳摆.静止);
    }

    public 结果 求解(端 a, 端 b, List<Vec3> pivots, double length, List<侧压> loads, double reelSpeed, 绳摆 swing) {
        return 采样(a,b,pivots,length,loads,reelSpeed,swing).单独求解();
    }

    public 约束 采样(端 a, 端 b, List<Vec3> pivots, double length, List<侧压> loads, double reelSpeed, 绳摆 swing) {
        return 采样(a,b,pivots,length,loads,reelSpeed,swing,0);
    }

    /** 自动放线的余量独立于受压路径，避免把随行端误认作固定长度的支撑。 */
    public 约束 采样(端 a, 端 b, List<Vec3> pivots, double length, List<侧压> loads, double reelSpeed,
                  绳摆 swing, double reserve) {
        return new 约束(a,b,pivots,length,loads,reelSpeed,swing,reserve);
    }

    /** 材料判断使用未经限幅的拉力。整根线及各受力点共享同一份轴向冲量。 */
    record 载荷(double 径向, double 拉力, double 冲量, double 额度) {
        载荷 限制(double scale) {
            return scale >= 1 ? this : new 载荷(径向,拉力,冲量*scale,额度*scale);
        }
    }

    /** 保留接触时的几何与速度快照，断裂重算时不再次扫描世界或消费手势。 */
    public final class 约束 {
        private final 端 a, b;
        private final List<Vec3> pivots;
        private final List<侧压> loads;
        private final double 塑性, 自然长, 余量, reelSpeed, stretch, geometryRate, inverseMass, stiffness;
        private final Vec3 da, db;
        private final 绳摆 swing;
        private final 载荷 独立;

        private 约束(端 a, 端 b, List<Vec3> pivots, double length, List<侧压> loads, double reelSpeed, 绳摆 swing, double reserve) {
            余量 = reserve;
            this.a = a;
            this.b = b;
            this.pivots = pivots;
            this.loads = loads;
            this.reelSpeed = reelSpeed;
            this.swing = swing;
            自然长 = length;
            stiffness = 截面.刚度(弹性模量,length);
            var shape = 截面.曲线(弹性模量).拉伸(length,绕线路径.长度(a.位置,b.位置,pivots),永久应变);
            塑性 = shape.永久应变();
            stretch = shape.弹性伸长();
            int left=a.随体段数,right=pivots.size()-b.随体段数;
            da=点(left+1).subtract(点(left)).normalize();
            db=点(right).subtract(点(right+1)).normalize();
            double rate = -a.速度.dot(da) - b.速度.dot(db);
            double inverse = a.逆质量 + b.逆质量;
            for (var side : loads) {
                rate += side.长度变化率();
                inverse += side.响应() * side.点.伸长率();
            }
            geometryRate = rate;
            inverseMass = inverse;
            独立 = 计算载荷(1);
        }

        private Vec3 点(int index) {
            return index==0 ? a.位置 : index>pivots.size() ? b.位置 : pivots.get(index-1);
        }

        结果 单独求解() {
            var load = 载荷(1);
            if (截面.断裂(load.拉力)) return new 结果(Vec3.ZERO,Vec3.ZERO,List.of(),load.拉力,true);
            return 响应(load);
        }

        public double 永久应变() { return 塑性; }
        public double 伸长率() { return 自然长 > 0 ? 塑性 + Math.max(0,stretch) / 自然长 : 0; }
        public double 线速() { return Math.hypot(geometryRate + reelSpeed,swing.切向增速().length()); }
        double 刚度() { return stiffness; }

        double 极限() { return 截面.极限拉力(); }

        private Vec3 速度修正(端 point, Map<Integer,Vec3> delta) {
            return point.逆质量 > 0 && point.实体号 != 0 ? delta.getOrDefault(point.实体号,Vec3.ZERO) : Vec3.ZERO;
        }

        private 端 更新端(端 point, Map<Integer,Vec3> delta) {
            return new 端(point.位置,point.速度.add(速度修正(point,delta)),point.逆质量,point.实体号,point.随体段数);
        }

        约束 更新(Map<Integer,Vec3> delta) {
            if (delta.isEmpty()) return this;
            var next = loads.stream().map(c -> new 侧压(c.点,
                    c.速度.add(delta.getOrDefault(c.点.接触().实体(),Vec3.ZERO)),c.逆质量)).toList();
            return new 约束(更新端(a,delta),更新端(b,delta),pivots,自然长,next,reelSpeed,swing,余量);
        }

        void 记录(结果 result, BiConsumer<Integer,Vec3> sink) {
            if (a.实体号 != 0) sink.accept(a.实体号,result.起点增速);
            if (b.实体号 != 0) sink.accept(b.实体号,result.终点增速);
            for (var c : result.接触) sink.accept(c.点().接触().实体(),c.增速());
        }

        /** 方向统一取正张力对物体的拉向。侧压点的长度梯度与拉向相反。 */
        private void 遍历(分量 sink) {
            sink.接收(a.实体号,da,a.逆质量);
            sink.接收(b.实体号,db,b.逆质量);
            for (var side : loads) {
                var point = side.点;
                sink.接收(point.接触().实体(),point.方向().scale(-point.伸长率()),side.逆质量);
            }
        }

        @FunctionalInterface
        private interface 分量 { void 接收(int id, Vec3 axis, double inverseMass); }

        private boolean 绷紧() { return stretch >= 余量; }

        void 关联(BiConsumer<Integer,Vec3> sink) {
            if (绷紧() || 独立.径向 > 0) 方向(sink);
            if (b.实体号 != 0 && swing.切向增速().lengthSqr() > 0)
                sink.accept(b.实体号,swing.切向增速());
        }

        private void 方向(BiConsumer<Integer,Vec3> sink) {
            遍历((id,axis,mass) -> {
                if (id != 0 && mass > 0) sink.accept(id,axis);
            });
        }

        void 支撑(BiConsumer<Integer,Vec3> sink) {
            // 仍有伸长的支线必须先参与并联。卸载时单根的阻尼可能已盖过弹力，
            // 合成截面后的阻尼按总刚度开方，不能事先据单线净力将它剔除。
            if (stretch <= 0 && 独立.径向 <= 0) return;
            方向(sink);
        }

        载荷 载荷(double share) { return share == 1 ? 独立 : 计算载荷(share); }

        private 载荷 计算载荷(double share) {
            // 等效并联刚度 k/share。阻尼按总刚度的平方根计算，再把力与冲量额度分回各线。
            double rate = geometryRate + reelSpeed;
            double damping = Math.sqrt(stiffness/share) * (rate < 0 ? 1 - 卸载恢复 : 1);
            // 主动收线受卷收速度约束，自由卸载的上界来自储能。
            var spring = new 弹性约束(stiffness/share,damping,卸载恢复 > 0 ? Double.POSITIVE_INFINITY : 限速);
            double radial = Math.max(share * spring.拉力(stretch,rate),swing.径向修正());
            double impulse = 卸载恢复 > 0
                    ? spring.释能冲量(stretch,rate,radial/share,inverseMass)
                    : spring.冲量(radial/share,inverseMass);
            double limit = spring.冲量(限速,inverseMass);
            if (卸载恢复 <= 0) {
                limit = Math.min(limit,spring.冲量余量(a.逆质量,a.速度.dot(da)));
                limit = Math.min(limit,spring.冲量余量(b.逆质量,b.速度.dot(db)));
                if (!loads.isEmpty()) {
                    var contact = new 线体接触.采样(a,b,pivots,loads);
                    for (var side : loads)
                        limit = Math.min(limit,spring.冲量余量(side.响应(),-contact.法向速度(side)));
                }
                impulse = Math.min(impulse,limit);
            }
            return new 载荷(radial,总拉力(radial),share*impulse,share*limit);
        }

        private double 总拉力(double radial) {
            return Math.hypot(Math.max(radial,swing.向心负荷()),swing.切向力());
        }

        联动约束.约束 连接(联动约束 network, 载荷 base, double duration) {
            if (!绷紧() || inverseMass <= 0 || duration <= 0) return null;
            double capacity = Math.max(0,base.额度-base.冲量);
            var row = network.登记(stiffness,Math.max(0,-geometryRate-reelSpeed),capacity,duration);
            遍历(row::连接);
            return row;
        }

        载荷 联算(载荷 base, 联动约束.约束 row) {
            if (row == null) return base;
            double radial = base.径向 + row.拉力();
            return new 载荷(radial,总拉力(radial),base.冲量+row.冲量(),base.额度);
        }

        /** 只按拉向投影，迭代期间不再次扫描接触弧或消费手势。 */
        void 输入(载荷 state, BiConsumer<Integer,Vec3> sink) {
            if (state.冲量 > 0) 遍历((id,axis,inverse) -> {
                if (id != 0 && inverse > 0) sink.accept(id,axis.scale(state.冲量*inverse));
            });
            if (b.实体号 != 0 && swing.切向增速().lengthSqr() > 0) sink.accept(b.实体号,swing.切向增速());
        }

        Vec3 端点增速(int id, 载荷 state) {
            if (a.实体号 == id) return da.scale(state.冲量*a.逆质量);
            if (b.实体号 == id) return db.scale(state.冲量*b.逆质量);
            return Vec3.ZERO;
        }

        结果 响应(载荷 loadState) {
            double impulse = loadState.冲量;
            List<线体接触> contacts = List.of();
            if (!loads.isEmpty()) {
                var sample = new 线体接触.采样(a,b,pivots,loads);
                var results = new java.util.ArrayList<线体接触>(loads.size());
                double prefixRate = -a.速度.dot(da);
                for (var load : loads) {
                    var point = load.点();
                    var motion = sample.运动(load,prefixRate,geometryRate,reelSpeed);
                    double speed = impulse * load.响应();
                    results.add(new 线体接触(point,sample.位置(point),motion,
                            loadState.径向*point.伸长率(),point.方向().scale(-speed)));
                    prefixRate += load.长度变化率();
                }
                contacts = List.copyOf(results);
            }
            return new 结果(da.scale(impulse*a.逆质量),db.scale(impulse*b.逆质量).add(swing.切向增速()),
                    contacts,loadState.拉力,false);
        }
    }
}
