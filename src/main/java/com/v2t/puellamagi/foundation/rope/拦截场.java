package com.v2t.puellamagi.foundation.rope;

import com.v2t.puellamagi.foundation.geometry.路径扫掠;
import com.v2t.puellamagi.foundation.geometry.位移扫掠;
import com.v2t.puellamagi.foundation.physics.弹性碰撞;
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
    private record 接触<K>(K key, 承力线 line, 路径扫掠.命中 hit, 承力线.承载 support) {}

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

    public 结果 扫过(Vec3 from, Vec3 to, double radius, double damage, double scale,
                   BiConsumer<K, 路径扫掠.命中> onBreak) {
        if (!(damage > 0 && scale > 0)) return new 结果(damage,to);
        var hits = 沿途(from,to,radius);
        for (int i = 0; i < hits.size();) {
            int j = 同处终点(hits,i);
            damage = 分担(hits.subList(i,j),damage,scale,onBreak);
            if (damage <= 0) return new 结果(0,hits.get(i).hit.位置());
            i = j;
        }
        return new 结果(damage,to);
    }

    public record 飞行结果(Vec3 位置, Vec3 速度, boolean 穿透) {}

    /** 飞行物每次碰撞都可能改变方向，不能沿旧射线预先击断后方的线。 */
    public Optional<飞行结果> 碰撞(Vec3 from, Vec3 until, Vec3 velocity, double radius, double mass,
                                 double modulus, 弹性碰撞 collision, BiConsumer<K, 路径扫掠.命中> onBreak) {
        var hits = 沿途(from,until,radius);
        for (int i = 0; i < hits.size();) {
            int j = 同处终点(hits,i);
            var group = hits.subList(i,j);
            var normal = Vec3.ZERO;
            double capacity = 0;
            for (var contact : group) {
                var direction = contact.hit.压入方向();
                normal = normal.add(direction.scale(contact.support.面积()*Math.max(0,velocity.dot(direction))));
                capacity += contact.line.剩余功(contact.support,modulus);
            }
            i = j;
            if (normal.lengthSqr() < 1e-8) continue;
            normal = normal.normalize();
            var motion = 接触运动.计算(velocity,Vec3.ZERO,normal);
            double energy = motion.撞停能量(mass,0);
            var response = collision.结算(motion,normal,mass,energy,capacity);
            if (response.穿透()) for (var c : group) 击断(c,onBreak);
            return Optional.of(new 飞行结果(group.getFirst().hit.位置(),response.速度(),response.穿透()));
        }
        return Optional.empty();
    }

    private void 击断(接触<K> c, BiConsumer<K, 路径扫掠.命中> onBreak) {
        if (有效.remove(c.key,c.line)) onBreak.accept(c.key,c.hit);
    }

    /** 同时接触的截面共同受压。依次移除已达极限的线，把未吸收部分分摊给其余截面。 */
    private double 分担(List<接触<K>> group, double damage, double scale,
                      BiConsumer<K, 路径扫掠.命中> onBreak) {
        group.sort(Comparator.comparingDouble(c -> c.support.临界压强()));
        double area = group.stream().mapToDouble(c -> c.support.面积()).sum();
        for (var c : group) {
            if (damage < c.support.临界压强() * area * scale) return 0;
            damage = Math.max(0, damage - c.support.余力() * scale);
            area -= c.support.面积();
            击断(c,onBreak);
        }
        return damage;
    }
}
