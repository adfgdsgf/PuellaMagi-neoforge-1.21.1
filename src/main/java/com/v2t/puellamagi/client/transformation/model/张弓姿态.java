package com.v2t.puellamagi.client.transformation.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.util.Mth;

/** 弓身、弦和箭由游戏根据实际使用进度选取模型，这里只处理瞄准姿态、张力与松弦回弹。 */
record 张弓姿态(float raise, float tension, float recoil) {
    static 张弓姿态 sample(悬物动作.帧 frame) {
        float draw = Math.min(1, frame.elapsed() / 20);
        float tension = draw * (2 + draw) / 3;
        float release = frame.releasing() ? 1 - frame.intensity() : 0;
        float recoil = Mth.sin(release * Mth.TWO_PI) * (1 - release) * tension;
        return new 张弓姿态(frame.intensity(), tension * (1 - release), recoil);
    }

    float orient(PoseStack stack, float side, float drift) {
        float focus = .62f * raise + .38f * tension;
        stack.mulPose(Axis.XP.rotationDegrees(-6 + 6 * raise - 7 * recoil));
        stack.mulPose(Axis.YP.rotationDegrees(-side * (14 + 43 * focus)));
        stack.mulPose(Axis.ZP.rotationDegrees(side * (12 + 32 * raise + 5 * recoil + 2 * drift * (1 - focus))));
        if (side > 0) stack.mulPose(Axis.YP.rotationDegrees(180));
        stack.scale(1, 1, 1 + .16f * tension);
        return .46f + .23f * raise;
    }
}
