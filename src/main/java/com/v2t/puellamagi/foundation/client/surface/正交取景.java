package com.v2t.puellamagi.foundation.client.surface;

import com.v2t.puellamagi.foundation.geometry.预览视角;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/** 以画面中心为零点。屏幕向下为正，深度向观察者为正。 */
public final class 正交取景 {
    private final 预览视角 视角;
    private final double 单位;
    private final Quaterniond 旋转;

    public 正交取景(预览视角 视角, double 单位) {
        if (!(单位>0 && Double.isFinite(单位))) throw new IllegalArgumentException("无效取景比例");
        this.视角=视角;
        this.单位=单位;
        // 与模型渲染用同一旋转。反复推拉深度时保持双精度，避免每一步重新量化屏幕横纵坐标。
        旋转=new Quaterniond(视角.旋转()).normalize();
    }

    public 预览视角 视角() { return 视角; }
    public double 单位() { return 单位; }

    public Vec3 投影(Vec3 局部) {
        var 点=旋转.transform(new Vector3d(局部.x,-局部.y,局部.z));
        return new Vec3(点.x,点.y,点.z).scale(单位);
    }

    public Vec3 还原(Vec3 屏) {
        var 点=旋转.transformInverse(new Vector3d(屏.x,屏.y,屏.z).div(单位));
        return new Vec3(点.x,-点.y,点.z);
    }
}
