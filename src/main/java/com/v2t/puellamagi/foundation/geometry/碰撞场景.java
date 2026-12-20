package com.v2t.puellamagi.foundation.geometry;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;
import java.util.function.Consumer;

/** 点、线段和扫面的空间查询。适配层提供世界碰撞，局部几何可独立叠加。 */
public interface 碰撞场景 {
    Optional<AABB> 首个(Vec3 a, Vec3 b);
    boolean 空闲(Vec3 point);
    default boolean 可查询(AABB 范围) {return true;}
    default double 滑度(Vec3 surface) { return .6; }
    boolean 遮挡(三角面 sweep);
    void 收集(AABB area, Consumer<AABB> sink);

    碰撞场景 空 = new 碰撞场景() {
        @Override public Optional<AABB> 首个(Vec3 a, Vec3 b) { return Optional.empty(); }
        @Override public void 收集(AABB area, Consumer<AABB> sink) {}
        @Override public boolean 空闲(Vec3 point) { return true; }
        @Override public boolean 遮挡(三角面 sweep) { return false; }
    };

    /** 将局部碰撞箱并入已有场景，取这一段最先到达的表面。 */
    default 碰撞场景 包含(AABB bounds) {
        var scene = this;
        return new 碰撞场景() {
            @Override public boolean 可查询(AABB 范围) {return scene.可查询(范围);}
            @Override public double 滑度(Vec3 surface) { return scene.滑度(surface); }
            @Override public void 收集(AABB area, Consumer<AABB> sink) {
                scene.收集(area,sink);
                if (bounds.intersects(area)) sink.accept(bounds);
            }
            @Override public boolean 遮挡(三角面 sweep) { return sweep.相交(bounds) || scene.遮挡(sweep); }
            @Override public boolean 空闲(Vec3 p) { return !bounds.contains(p) && scene.空闲(p); }
            @Override public Optional<AABB> 首个(Vec3 from,Vec3 to) {
                var hit = bounds.clip(from,to).orElse(null);
                if (hit == null) return scene.首个(from,to);
                return scene.首个(from,hit).or(() -> Optional.of(bounds));
            }
        };
    }
}
