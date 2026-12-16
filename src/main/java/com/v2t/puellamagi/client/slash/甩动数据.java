// 文件路径: src/main/java/com/v2t/puellamagi/client/slash/甩动数据.java

package com.v2t.puellamagi.client.slash;

import net.minecraft.world.phys.Vec3;

/**
 * 甩动触发器检测到一次甩动后产生的数据
 *
 * 包含斩击发射方向、划线张开角度、起止视角等信息
 * 客户端计算后通过网络包发送给服务端
 */
public class 甩动数据 {

    /** 斩击发射方向（起止视角中点的正前方向量） */
    private final Vec3 发射方向;

    /** 切割角度（甩动方向的角度，弧度，0=水平，π/2=垂直） */
    private final float 切割角度;

    /**
     * 划线角度（度）：玩家这一甩从起点到终点视角转过的总角度
     * = sqrt(ΔYaw² + ΔPitch²)。它决定斩击楔形张开多大（半角 = 划线角度 / 2），
     * 是"所见即所得"的几何来源，与甩动快慢（速度）无关。
     */
    private final float 划线角度;

    /** 甩动起始视角 */
    private final float 起始Yaw;
    private final float 起始Pitch;

    /** 甩动结束视角 */
    private final float 结束Yaw;
    private final float 结束Pitch;

    public 甩动数据(Vec3 发射方向, float 切割角度, float 划线角度,
                  float 起始Yaw, float 起始Pitch,
                  float 结束Yaw, float 结束Pitch) {
        this.发射方向 = 发射方向;
        this.切割角度 = 切割角度;
        this.划线角度 = 划线角度;
        this.起始Yaw = 起始Yaw;
        this.起始Pitch = 起始Pitch;
        this.结束Yaw = 结束Yaw;
        this.结束Pitch = 结束Pitch;
    }

    public Vec3 获取发射方向() { return 发射方向; }
    public float 获取切割角度() { return 切割角度; }
    public float 获取划线角度() { return 划线角度; }
    public float 获取起始Yaw() { return 起始Yaw; }
    public float 获取起始Pitch() { return 起始Pitch; }
    public float 获取结束Yaw() { return 结束Yaw; }
    public float 获取结束Pitch() { return 结束Pitch; }
}
