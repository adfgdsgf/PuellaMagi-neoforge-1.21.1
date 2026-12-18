package com.v2t.puellamagi.client.animation;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.v2t.puellamagi.foundation.animation.手势动作;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.MapItem;
import org.joml.Vector3f;

/** 手势的视图适配。第一人称绕掌心运动，第三人称在肩关节叠加同一方向。 */
public final class 手臂动画 {
    private 手臂动画() {}

    private static boolean 可用(LivingEntity actor) {
        return 手势动画.操作侧() != null && actor != null && actor == Minecraft.getInstance().player
                && !actor.isUsingItem() && !actor.isSleeping() && !(actor.getMainHandItem().getItem() instanceof MapItem);
    }

    public static PoseStack 近景(InteractionHand hand, PoseStack source) {
        var p = Minecraft.getInstance().player;
        if (!可用(p) || (hand == InteractionHand.MAIN_HAND) != (手势动画.操作侧() == p.getMainArm())) return source;
        var frame = 手势动画.当前帧();
        float side = 手势动画.操作侧() == HumanoidArm.RIGHT ? 1 : -1;
        float x = frame.横移(), y = frame.上抬(), w = frame.抬手();
        // 原版物品和自定义手臂共用入口，各自操作副本，避免另一只手继承偏移。
        var stack = new PoseStack();
        stack.last().pose().set(source.last().pose());
        stack.last().normal().set(source.last().normal());
        float pivot = .4f * side;
        stack.translate(pivot + (.24f * x - .18f * side) * w, -.36f + (.105f + .235f * y + .05f * x * side) * w, -.65f);
        stack.mulPose(Axis.ZP.rotationDegrees((13 * side - 18 * x) * w));
        stack.mulPose(Axis.YP.rotationDegrees((9 * side - 12 * x) * w));
        stack.mulPose(Axis.XP.rotationDegrees((7 + 11 * y) * w));
        stack.translate(-pivot, .36f, .65f);
        return stack;
    }

    public record 肩姿(boolean 左, float 抬起, float 偏转, float 外展, float 权重) {
        public void 混合(Vector3f rotation, boolean left) {
            if (left == 左) rotation.lerp(new Vector3f(抬起, 偏转, 外展), 权重);
        }
    }

    public static 肩姿 姿态(LivingEntity actor, float yaw, float pitch) {
        if (!可用(actor)) return null;
        boolean left = 手势动画.操作侧() == HumanoidArm.LEFT;
        float side = left ? -1 : 1;
        手势动作.帧 frame = 手势动画.当前帧();
        return new 肩姿(left, 76 - pitch * .75f + 29 * frame.上抬(),
                yaw * .8f + 42 * frame.横移() - side * 15, -side * 6, frame.抬手());
    }

    public static void 原版(LivingEntity actor, PlayerModel<?> model, float yaw, float pitch) {
        var pose = 姿态(actor, yaw, pitch);
        if (pose == null) return;
        var arm = pose.左 ? model.leftArm : model.rightArm;
        arm.xRot = Mth.lerp(pose.权重, arm.xRot, -pose.抬起 * Mth.DEG_TO_RAD);
        arm.yRot = Mth.lerp(pose.权重, arm.yRot, pose.偏转 * Mth.DEG_TO_RAD);
        arm.zRot = Mth.lerp(pose.权重, arm.zRot, -pose.外展 * Mth.DEG_TO_RAD);
        (pose.左 ? model.leftSleeve : model.rightSleeve).copyFrom(arm);
    }
}
