package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.core.network.packets.s2c.线体断裂包;
import com.v2t.puellamagi.core.registry.ModCapabilities;
import com.v2t.puellamagi.foundation.geometry.路径扫掠;
import com.v2t.puellamagi.foundation.network.网络工具;
import com.v2t.puellamagi.foundation.rope.承力线;
import com.v2t.puellamagi.foundation.rope.拦截场;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** 一条已展开的线在世界中的登记。任何布线方式只提供路径、线材和既有的拉力。 */
public final class 实线 {
    private ServerPlayer 主人;
    private ServerLevel 世界;
    private 承力线 线;
    private int 股数;
    private boolean 断裂;

    boolean 已断() { return 断裂; }
    List<Vec3> 路径() { return 线 == null ? List.of() : 线.路径(); }

    void 布设(ServerPlayer owner, List<Vec3> path, 线材 material, double tension) {
        if (断裂) return;
        if (世界 != owner.serverLevel()) 释放();
        世界 = owner.serverLevel();
        主人 = owner;
        股数 = material.股数();
        线 = new 承力线(path, material.截面(), 心之种配置.丝线半径.get(), tension);
        世界.getData(ModCapabilities.在场丝线).设置(this, 线);
    }

    private void 击断(路径扫掠.命中 hit) {
        断裂 = true;
        网络工具.发送给追踪者和自己(主人, new 线体断裂包(主人.getId(), 线.路径(), hit.里程(), 股数));
    }

    void 释放() {
        if (世界 != null) {
            世界.getExistingData(ModCapabilities.在场丝线).ifPresent(field -> {
                field.移除(this);
                清空检查(世界,field);
            });
        }
        主人 = null;
        世界 = null;
        线 = null;
    }

    private static void 清空检查(ServerLevel world, 拦截场<实线> field) {
        if (field.空()) world.removeData(ModCapabilities.在场丝线);
    }

    public static void 离场(ServerLevel world, ServerPlayer owner) {
        world.getExistingData(ModCapabilities.在场丝线).ifPresent(field -> {
            field.移除若(line -> line.主人 == owner);
            清空检查(world,field);
        });
    }

    public static java.util.Optional<拦截场.飞行结果> 碰撞(ServerLevel world, Vec3 start, Vec3 until,
                                                       Vec3 v, double radius, double mass) {
        var field = world.getData(ModCapabilities.在场丝线);
        var result = field.碰撞(start,until,v,radius,mass,心之种配置.线弹性模量.get(),
                new com.v2t.puellamagi.foundation.physics.弹性碰撞(心之种配置.轻载恢复系数.get()),实线::击断);
        清空检查(world,field);
        return result;
    }

    public static 拦截场.结果 扫过(ServerLevel world, Vec3 start, Vec3 end, double radius, double damage) {
        var field = world.getExistingData(ModCapabilities.在场丝线).orElse(null);
        if (field == null || damage <= 0) return new 拦截场.结果(damage,end);
        var result = field.扫过(start,end,radius,damage,心之种配置.承伤换算.get(),实线::击断);
        清空检查(world,field);
        return result;
    }
}
