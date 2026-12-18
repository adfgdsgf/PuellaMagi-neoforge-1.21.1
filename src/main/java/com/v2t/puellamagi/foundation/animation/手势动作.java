package com.v2t.puellamagi.foundation.animation;

import com.v2t.puellamagi.foundation.input.划动;
import com.v2t.puellamagi.foundation.input.指向移动;

/** 鼠标角位移驱动一条动作轨道。渲染器只消费快照，重绘不推进时间。 */
public final class 手势动作 {
    public record 帧(float 横移, float 上抬, float 抬手, float 聚焦, float 光强, float 游标横, float 游标纵) {
        public static final 帧 静止 = new 帧(0,0,0,0,0,0,0);
    }

    private double dx, dy, heat, x, y, weight, focus;

    public void 采样(指向移动 sample) {
        if (!sample.有位移()) return;
        dx += sample.横移();
        dy += sample.纵移();
        heat = Math.max(heat, Math.min(1, sample.角速度() / 200));
    }

    /** 换笔清除动量，手从上一姿态连续过渡。 */
    public void 收笔() { dx = dy = heat = 0; }

    public void 清除() {
        收笔();
        x = y = weight = focus = 0;
    }

    private static double 趋近(double from, double to, double rate, double dt) {
        return from + (to - from) * -Math.expm1(-rate * dt);
    }

    public 帧 推进(double seconds, boolean active, boolean precision, 划动 path) {
        double dt = Math.clamp(seconds, 0, .1);
        if (!active) 收笔();
        if (!active && weight < .002 && focus < .002) {
            清除();
            return 帧.静止;
        }
        weight = 趋近(weight, active ? 1 : 0, active ? 19 : 16, dt);
        focus = 趋近(focus, active && precision ? 1 : 0, 18, dt);
        // 笔迹决定持续姿态，最近的位移让转折及时起势。松开后保留末端方向，随权重收回。
        double radius = Math.hypot(dx, dy);
        if (active) {
            double u = dx, v = -dy;
            if (path != null) {
                u += path.横移() * .55;
                v -= path.纵移() * .55;
            }
            double reach = Math.hypot(9, Math.hypot(u, v));
            x = 趋近(x, u / reach, 32, dt);
            y = 趋近(y, v / reach, 32, dt);
        }
        double scale = .16 / Math.hypot(18, radius);
        var frame = new 帧((float)x, (float)y, (float)weight, (float)focus,
                (float)heat, (float)(dx * scale), (float)(dy * scale));
        double decay = Math.exp(-10 * dt);
        dx *= decay;
        dy *= decay;
        heat *= Math.exp(-6 * dt);
        return frame;
    }
}
