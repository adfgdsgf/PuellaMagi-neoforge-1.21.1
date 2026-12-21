package com.v2t.puellamagi.foundation.animation;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;

/** 有一只空手时优先使用空手，两侧同状态时使用惯用手。 */
public final class 操作手位 {
    private 操作手位() {}

    /** 服务端和客户端共用的手位近似。取体侧、手自然下垂的高度，精确骨骼仅供显示。 */
    public static Vec3 手掌(Player p,float partial) {
        return 手掌(p,partial,方向(优先空手(p)));
    }

    public static int 方向(HumanoidArm 手) {return 手==HumanoidArm.RIGHT?1:-1;}

    public static Vec3 手掌(Player p,float partial,int side) {
        float yaw = Mth.rotLerp(partial,p.yBodyRotO,p.yBodyRot);
        var right = Vec3.directionFromRotation(0,yaw+90);
        var base = partial==1 ? p.position() : p.getPosition(partial);
        return base.add(0,p.getEyeHeight()*.52,0).add(right.scale(side*p.getBbWidth()*.5));
    }

    public static HumanoidArm 优先空手(Player p) {
        return 优先空手(p.getMainArm(), p.getMainHandItem().isEmpty(), p.getOffhandItem().isEmpty());
    }

    public static HumanoidArm 优先空手(HumanoidArm main, boolean mainEmpty, boolean offEmpty) {
        return !mainEmpty && offEmpty ? main.getOpposite() : main;
    }
}
