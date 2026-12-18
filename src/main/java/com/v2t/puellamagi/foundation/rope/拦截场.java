package com.v2t.puellamagi.foundation.rope;

import com.v2t.puellamagi.foundation.geometry.路径扫掠;
import com.v2t.puellamagi.foundation.geometry.位移扫掠;
import com.v2t.puellamagi.foundation.physics.弹性碰撞;
import com.v2t.puellamagi.foundation.physics.并联承载;
import com.v2t.puellamagi.foundation.physics.接触运动;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import java.util.Optional;
import java.util.function.BiConsumer;

/** 仅由存在线体的世界持有。按飞行次序结算，穿断时将余量交给下一根。 */
public final class 拦截场<K> {
    /** 已分摊到单个承载者的载荷。冲击是法向动能，承伤是抵消的伤害，两者不能相加。 */
    public enum 载荷 { 承伤, 冲击 }
    @FunctionalInterface public interface 反馈<K> {
        void 接收(K key, 载荷 kind, double amount);
    }

    private final 反馈<K> feedback;
    public 拦截场() { this((key, kind, amount) -> {}); }
    public 拦截场(反馈<K> feedback) { this.feedback = feedback; }

    private final 位移扫掠 扫掠 = new 位移扫掠();
    public 位移扫掠 扫掠() { return 扫掠; }

    private final Map<K, 承力线> 有效 = new LinkedHashMap<>();
    public void 设置(K key, 承力线 line) { 有效.put(key, line); }
    public void 移除(K key) { 有效.remove(key); }
    public void 移除若(java.util.function.Predicate<K> predicate) { 有效.keySet().removeIf(predicate); }
    public boolean 可能接触(net.minecraft.world.phys.AABB bounds) {
        for (var line : 有效.values()) if (line.可能接触(bounds)) return true;
        return false;
    }
    public boolean 空() { return 有效.isEmpty(); }
    public record 结果(double 剩余, Vec3 终点) {}
    private record 接触<K>(K key, 承力线 line, 路径扫掠.命中 hit, 承力线.承载 support) {
        double 刚度权重() { return support.面积() * line.材料().弹性模量(); }
        double 余功() { return line.剩余功(support); }
        double 刚度() {
            double count = support.面积() / line.材料().截面().面积();
            return support.有效跨度() > 0 ? 刚度权重() * count / support.有效跨度() : 刚度权重();
        }
    }

    private List<接触<K>> 沿途(Vec3 from, Vec3 to, double radius) {
        var hits = new ArrayList<接触<K>>();
        有效.forEach((key, line) -> line.相交(from,to,radius).ifPresent(hit ->
                hits.add(new 接触<>(key,line,hit,line.截取(hit.截面中心(),radius)))));
        hits.sort(Comparator.comparingDouble(c -> c.hit.时刻()));
        return hits;
    }

    private int 同处终点(List<接触<K>> hits, int i) {
        int j = i + 1;
        var at = hits.get(i).hit.截面中心();
        while (j < hits.size() && at.distanceToSqr(hits.get(j).hit.截面中心()) < 1e-12) j++;
        return j;
    }

    private 结果 承伤(List<接触<K>> 同层, double 来量, double 换算, BiConsumer<K, 路径扫掠.命中> 击断时) {
        var 分担 = 并联承载.分配(同层, 来量, 接触::刚度权重,
                c -> c.support.余力() * 换算, c -> 击断(c, 击断时, 载荷.承伤, c.support.余力() * 换算));
        double 权重 = 分担.留存().stream().mapToDouble(接触::刚度权重).sum();
        for (var c : 分担.留存()) {
            double 份额 = 分担.余量() * c.刚度权重() / 权重;
            c.line.承力(c.support, 份额 / 换算);
            feedback.接收(c.key, 载荷.承伤, 份额);
        }
        return new 结果(分担.留存().isEmpty() ? 分担.余量() : 0, 同层.getFirst().hit.位置());
    }

    /** 穿透后若会改变截面，只结算首层。能穿过说明这一层已全部移出场，下一次查询不会重复扣减。 */
    public Optional<结果> 首层(Vec3 起点, Vec3 终点, double 半径, double 来量, double 换算,
                             BiConsumer<K, 路径扫掠.命中> 击断时) {
        if (!(来量 > 0 && 换算 > 0)) return Optional.empty();
        var 命中 = 沿途(起点, 终点, 半径);
        // 已达极限的线可能一触即断而不消耗来量，此时无须重查原路径。
        for (int i = 0; i < 命中.size();) {
            int j = 同处终点(命中, i);
            var 结果 = 承伤(命中.subList(i, j), 来量, 换算, 击断时);
            if (结果.剩余() < 来量) return Optional.of(结果);
            i = j;
        }
        return Optional.empty();
    }

    /** 截面不变的攻击只需查询一次。 */
    public 结果 扫过(Vec3 from, Vec3 to, double radius, double damage, double scale,
                   BiConsumer<K, 路径扫掠.命中> onBreak) {
        if (!(damage > 0 && scale > 0)) return new 结果(damage,to);
        var hits = 沿途(from,to,radius);
        for (int i = 0; i < hits.size();) {
            int j = 同处终点(hits,i);
            var result = 承伤(hits.subList(i, j), damage, scale, onBreak);
            if (result.剩余() <= 0) return result;
            damage = result.剩余();
            i = j;
        }
        return new 结果(damage,to);
    }

    public record 飞行结果(Vec3 位置, Vec3 速度, boolean 穿透) {}

    /** 飞行物每次碰撞都可能改变方向，不能沿旧射线预先击断后方的线。 */
    public Optional<飞行结果> 碰撞(Vec3 from, Vec3 until, Vec3 velocity, double radius, double mass,
                                 BiConsumer<K, 路径扫掠.命中> onBreak) {
        var hits = 沿途(from,until,radius);
        for (int i = 0; i < hits.size();) {
            int j = 同处终点(hits,i);
            var group = hits.subList(i,j);
            var normal = Vec3.ZERO;
            for (var contact : group) {
                var direction = contact.hit.压入方向();
                normal = normal.add(direction.scale(contact.刚度()*Math.max(0,velocity.dot(direction))));
            }
            i = j;
            if (normal.lengthSqr() < 1e-8) continue;
            normal = normal.normalize();
            var motion = 接触运动.计算(velocity,Vec3.ZERO,normal);
            double energy = motion.撞停能量(mass,0);
            var result = 并联承载.分配(group,energy,接触::刚度,接触::余功,c -> 击断(c,onBreak,载荷.冲击,c.余功()));
            var blend = new 弹性碰撞.合成();
            double capacity = 0;
            double weight = result.留存().stream().mapToDouble(接触::刚度).sum();
            for (var c : result.留存()) {
                capacity += c.余功();
                double share = result.余量()*c.刚度()/weight;
                double available = c.line.受冲(c.support,share);
                feedback.接收(c.key,载荷.冲击,share);
                blend.加入(c.line.材料().碰撞(),c.刚度(),available);
            }
            var response = blend.结果().结算(motion,normal,mass,result.余量(),capacity);
            return Optional.of(new 飞行结果(group.getFirst().hit.位置(),response.速度(),response.穿透()));
        }
        return Optional.empty();
    }

    private void 击断(接触<K> c, BiConsumer<K, 路径扫掠.命中> onBreak, 载荷 kind, double amount) {
        if (!有效.remove(c.key,c.line)) return;
        feedback.接收(c.key,kind,amount);
        onBreak.accept(c.key,c.hit);
    }
}
