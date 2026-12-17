package com.v2t.puellamagi.api.access;

import net.minecraft.world.phys.Vec3;

import java.util.function.BiConsumer;

/** 仅在受力期间订阅原版位移裁剪的前后值。关闭旧订阅不能干扰新订阅。 */
public interface I受力移动 {
    Runnable puellamagi$监听移动(BiConsumer<Vec3, Vec3> listener);
}
