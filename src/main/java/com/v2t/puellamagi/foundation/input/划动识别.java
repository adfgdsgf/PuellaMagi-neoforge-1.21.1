package com.v2t.puellamagi.foundation.input;

import net.minecraft.util.Mth;

import java.util.Optional;

/** 识别一笔。用真实停顿时长分笔，低帧率下单帧完成的甩动也可成立。 */
public final class 划动识别 {
    private final float 最小幅度;
    private final double 静止速度, 停顿秒;
    private 划动 当前, 转折;
    private double 停顿;

    public 划动识别(float minAngle, double idleSpeed, double pause) {
        最小幅度 = minAngle;
        静止速度 = idleSpeed;
        停顿秒 = pause;
    }

    public Optional<划动> 当前笔迹() { return Optional.ofNullable(当前); }

    /** 从准星起笔，在独立的角坐标中移动。转向比例、相机抖动都不影响笔迹。 */
    public Optional<划动> 移动(float yaw, float pitch, 指向移动 delta) {
        if (!delta.有效()) return Optional.empty();
        if (delta.角速度() <= 静止速度) return 采样(yaw,pitch,delta);
        float x = 当前 == null ? yaw : 当前.结束偏航();
        float y = 当前 == null ? pitch : 当前.结束俯仰();
        float next = Math.clamp(y + (float)delta.纵移(),-90f,90f);
        return 采样(x+(float)delta.横移(), next, new 指向移动(delta.横移(),next-y,delta.秒()));
    }

    public Optional<划动> 采样(float yaw, float pitch, 指向移动 delta) {
        if (!delta.有效()) return Optional.empty();
        if (delta.角速度() <= 静止速度) {
            if (当前 != null && (停顿 += delta.秒()) >= 停顿秒) return 结束();
            return Optional.empty();
        }
        停顿 = 0;
        float x = 当前 == null ? Mth.wrapDegrees(yaw - (float) delta.横移()) : 当前.起始偏航();
        float y = 当前 == null ? pitch - (float) delta.纵移() : 当前.起始俯仰();
        // 反向行程达到最小划幅才确认回刀，短促抖动仍属上一笔。
        if (当前!=null && 当前.幅度()>=最小幅度 && 转折==null
                && 当前.横移()*delta.横移()+当前.纵移()*delta.纵移()<0) 转折=当前;
        if (转折!=null) {
            var back=new 划动(转折.结束偏航(),转折.结束俯仰(),Mth.wrapDegrees(yaw),pitch);
            double dot=转折.横移()*back.横移()+转折.纵移()*back.纵移();
            if (dot>=0) 转折=null;
            else if (back.幅度()>=最小幅度) {
                var previous=转折;
                转折=null;
                if (-dot>previous.幅度()*back.幅度()*Math.sqrt(.5)) {
                    当前=back;
                    return Optional.of(previous);
                }
            }
        }
        当前 = new 划动(x, y, Mth.wrapDegrees(yaw), pitch);
        return Optional.empty();
    }

    public Optional<划动> 结束() {
        var result = 当前;
        当前 = 转折 = null;
        停顿 = 0;
        return Optional.ofNullable(result).filter(s -> s.有效() && s.幅度() >= 最小幅度);
    }
}
