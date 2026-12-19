package com.v2t.puellamagi.client.transformation.model;

import com.v2t.puellamagi.system.heartseed.魔力底色;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mojang.blaze3d.systems.RenderSystem;
import com.v2t.puellamagi.foundation.client.render.投影工具;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import org.joml.Vector4f;
import java.util.Optional;
import java.util.WeakHashMap;
import com.v2t.puellamagi.client.transformation.effect.牵引光丝;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Vector3f;

/** 先把掌心和操作目标变换到同一坐标系，再按物品的使用方式选择轨迹。 */
public final class 悬物渲染 {
    private 悬物渲染() {}

    private record 物位(Vector4f 裁剪点, boolean 本人, int 时刻) {}
    private static final WeakHashMap<Player,物位> 主手 = new WeakHashMap<>();

    /** 此时局部原点恰好是托物线的终点，后续物品自身的旋转和缩放不参与。 */
    private static void 托线(Player p, 悬物动作.帧 frame, 悬物动作 style, PoseStack stack,
                           MultiBufferSource buffers, Vector3f palm) {
        if (frame.left() == (p.getMainArm() == HumanoidArm.LEFT)) {
            var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
            var clip = stack.last().pose().getColumn(3,new Vector4f());
            RenderSystem.getModelViewMatrix().transform(clip);
            RenderSystem.getProjectionMatrix().transform(clip);
            主手.put(p,new 物位(clip,camera.getEntity() == p && !camera.isDetached(),p.tickCount));
        }
        牵引光丝.draw(stack,buffers,frame.age()/20,魔力底色.读取(p).原配(style.color()),frame.gesture(),palm);
    }

    /** 第一人称物品在世界之后提交，只沿用它相对镜头的位置，转头时使用当前帧的镜头。 */
    public static Optional<Vec3> 托物点(Player p, Camera camera) {
        var anchor = 主手.get(p);
        boolean local = camera.getEntity() == p && !camera.isDetached();
        if (anchor == null || anchor.本人 != local || p.tickCount - anchor.时刻 > (local ? 1 : 0)
                || custom(p.getMainHandItem()) || !投影工具.矩阵是否有效()
                || (local && Minecraft.getInstance().options.hideGui)) return Optional.empty();
        return Optional.of(投影工具.还原(camera,anchor.裁剪点));
    }

    private static boolean custom(ItemStack item) {
        return item.isEmpty() || item.getItem() instanceof MapItem || item.getUseAnimation() == UseAnim.CUSTOM;
    }

    private static Vector3f palm(悬物动作.帧 frame, float period) {
        float side = frame.left() ? -1 : 1;
        float reach = frame.gesture();
        return new Vector3f(side * (.50f - .12f * reach),
                -.42f + .07f * reach + .005f * frame.sway(period), -.82f - .11f * reach);
    }

    private static Vector3f near(悬物动作.帧 frame) {
        float side = frame.left() ? -1 : 1;
        return new Vector3f(side * (.57f - .10f * frame.gesture()), -.12f + .04f * frame.gesture(),
                -1.02f - .15f * frame.gesture());
    }

    static void world(AbstractClientPlayer player, ItemStack item, 悬物动作 style, 悬物动作.帧 frame,
                      Vector3f origin, Vector3f hand, Vector3f mouth, PoseStack stack, MultiBufferSource buffers, int light) {
        float partial = Math.clamp(frame.age() - player.tickCount, 0f, 1f);
        float body = Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot);
        float unit = 1 / 角色骨架.UNIT;
        stack.pushPose();
        try {
            stack.translate(origin.x, origin.y, origin.z);
            stack.scale(-unit, unit, unit);
            hand.sub(origin).mul(角色骨架.UNIT).mul(-1, 1, 1);
            mouth.sub(origin).mul(角色骨架.UNIT).mul(-1, 1, 1);
            if (frame.target() != null) {
                Vec3 relative = frame.target().point().subtract(player.getPosition(partial)).yRot(body * Mth.DEG_TO_RAD);
                var hit = relative.toVector3f().mul(1, 1, -1).sub(origin.mul(角色骨架.UNIT)).mul(-1, 1, 1);
                strike(player, item, frame, style, hand, new Vector3f(style.rest()).mul(frame.left() ? -1 : 1, 1, 1),
                        hit, stack, buffers, light);
            } else {
                var target = style.target(frame).mul(-1, 1, 1);
                draw(player, item, style, frame, hand, target, mouth, 1, stack, buffers, light);
            }
        } finally {
            stack.popPose();
        }
    }

    /** 第一人称远距离操作只在世界阶段提交物品，采用世界投影、光照和深度。 */
    public static void distant(AbstractClientPlayer player, 悬物动作 style, RenderLevelStageEvent event) {
        var camera = event.getCamera();
        var stack = event.getPoseStack();
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        boolean drawn = false;
        for (var hand : InteractionHand.values()) {
            var item = player.getItemInHand(hand);
            if (custom(item)) continue;
            var frame = 悬物动作.sample(player, 悬物动作.isLeft(player, hand), camera.getPartialTickTime());
            if (frame.target() == null) continue;
            var target = frame.target().point();
            var hit = target.subtract(camera.getPosition()).toVector3f().rotate(camera.rotation().conjugate(new org.joml.Quaternionf()));
            int light = LevelRenderer.getLightColor(player.level(), BlockPos.containing(target.lerp(camera.getPosition(), .015)));
            stack.pushPose();
            try {
                stack.mulPose(camera.rotation());
                strike(player, item, frame, style, palm(frame, style.period()), near(frame), hit, stack, buffers, light);
                drawn = true;
            } finally {
                stack.popPose();
            }
        }
        if (drawn) buffers.endBatch();
    }

    private static 操作轨迹.类别 category(ItemStack item, 悬物动作.帧 frame) {
        if (item.is(ItemTags.SWORDS) || (frame.target() != null && frame.target().entity()))
            return 操作轨迹.类别.劈砍;
        if (item.has(DataComponents.TOOL) || frame.use() == UseAnim.BRUSH) return 操作轨迹.类别.凿击;
        return 操作轨迹.类别.触碰;
    }

    private static void strike(AbstractClientPlayer player, ItemStack item, 悬物动作.帧 frame, 悬物动作 style,
                               Vector3f hand, Vector3f idle, Vector3f hit, PoseStack stack, MultiBufferSource buffers, int light) {
        var kind = category(item, frame);
        float phase = frame.use() == UseAnim.BRUSH ? frame.elapsed() % 10 / 10 : frame.swing();
        var path = 操作轨迹.sample(kind, phase, frame.left() ? -1 : 1, frame.extension(), idle, hit);
        var center = path.center();
        // 正面第三人称相机有时位于目标与玩家之间，避免工具贴到近裁面上遮住整屏。
        var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        float visible = 1;
        if (camera.isDetached()) {
            float distance = (float) camera.getPosition().distanceTo(frame.target().point());
            float f = Math.clamp(distance / path.size() - .45f, 0f, 1f);
            visible = Mth.lerp(frame.extension(), 1, f * f * (3 - 2 * f));
            if (visible < .01f) return;
        }
        stack.translate(center.x, center.y, center.z);
        托线(player,frame,style,stack,buffers,hand.sub(center));
        if (path.contact() > 0) 牵引光丝.contact(stack, buffers, hit.sub(center), frame.age()/20, path.contact(), 魔力底色.读取(player).原配(style.color()));
        stack.mulPose(path.rotation());
        render(player, item, path.size() * visible, stack, buffers, light);
    }

    public static boolean first(AbstractClientPlayer player, 角色骨架 arms, 悬物动作 style, RenderHandEvent event) {
        var item = event.getItemStack();
        if (custom(item) || player.isScoping()) return false;
        boolean left = 悬物动作.isLeft(player, event.getHand());
        var frame = 悬物动作.sample(player, left, event.getPartialTick());
        var stack = event.getPoseStack();
        var buffers = event.getMultiBufferSource();
        int light = event.getPackedLight();
        float side = left ? -1 : 1;
        float reach = frame.gesture();
        var hand = palm(frame, style.period());
        stack.pushPose();
        try {
            stack.translate(hand.x, hand.y, hand.z);
            stack.mulPose(Axis.ZP.rotationDegrees(side * (26 + 12 * reach)));
            stack.mulPose(Axis.XP.rotationDegrees(-54 - 9 * reach));
            stack.scale(.84f, .84f, .84f);
            stack.translate(side * .375f, -.75f, 0);
            if (!arms.drawArm(left, stack, buffers, light)) return false;
        } finally {
            stack.popPose();
        }
        if (frame.target() == null) {
            stack.pushPose();
            try {
                draw(player, item, style, frame, hand, near(frame), new Vector3f(side * .16f, -.11f, -.52f),
                        .83f, stack, buffers, light);
            } finally {
                stack.popPose();
            }
        }
        return true;
    }

    private static void draw(AbstractClientPlayer player, ItemStack item, 悬物动作 style, 悬物动作.帧 frame,
                             Vector3f hand, Vector3f target, Vector3f mouth, float size,
                             PoseStack stack, MultiBufferSource buffers, int light) {
        float side = frame.left() ? -1 : 1;
        float drift = frame.sway(style.period()), strike = frame.strike(), action = frame.intensity();
        float tilt = 0;
        var bow = item.getUseAnimation() == UseAnim.BOW ? 张弓姿态.sample(frame) : null;
        var kind = category(item, frame);
        if (frame.use() == UseAnim.NONE && frame.swing() > 0 && kind != 操作轨迹.类别.触碰) {
            var hit = new Vector3f(target).add(-side * .23f, -.05f, -.50f);
            var path = 操作轨迹.sample(kind, frame.swing(), side, strike, target, hit);
            var center = path.center();
            stack.translate(center.x, center.y, center.z);
            stack.scale(size, size, size);
            托线(player,frame,style,stack,buffers,hand.sub(center).div(size));
            stack.mulPose(path.rotation());
            render(player, item, path.size(), stack, buffers, light);
            return;
        }
        switch (frame.use()) {
            case EAT, DRINK, TOOT_HORN -> {
                float pulse = Mth.sin(frame.elapsed() * 1.6f);
                target.lerp(mouth.add(0, .028f * pulse, -.10f), action);
                tilt = (38 + 7 * pulse) * action;
                size *= 1 - .18f * action;
            }
            case BLOCK -> target.x -= side * .26f * action;
            case BOW -> {
                if (bow == null) break;
                target.add(-side * (.10f * action + .08f * bow.tension()), .090f * action,
                        .12f * bow.tension() - .13f * bow.recoil());
            }
            case CROSSBOW, SPEAR -> {
                float charge = Math.min(1, frame.elapsed() / 20);
                target.add(-side * .15f * action, .025f * action, -.10f * action);
                tilt = -15 * charge * action;
            }
            case BRUSH -> strike = action * (.5f - .5f * Mth.cos(frame.elapsed() * .85f));
            default -> { }
        }
        target.add(-side * .14f * strike, .027f * drift * (1-action) - .13f * strike, -.22f * strike);
        stack.translate(target.x, target.y, target.z);
        stack.scale(size, size, size);
        托线(player,frame,style,stack,buffers,hand.sub(target).div(size));
        if (bow != null) {
            float length = bow.orient(stack, side, drift);
            render(player, item, length, stack, buffers, light);
            return;
        }
        stack.mulPose(Axis.YP.rotationDegrees(side * (-24 + 4 * drift)));
        stack.mulPose(Axis.XP.rotationDegrees(-8 - 40 * strike));
        stack.mulPose(Axis.ZP.rotationDegrees(side * (tilt + 3 * drift + 39 * strike)));
        render(player, item, .46f, stack, buffers, light);
    }

    private static void render(AbstractClientPlayer player, ItemStack item, float size,
                               PoseStack stack, MultiBufferSource buffers, int light) {
        stack.scale(size, size, size);
        Minecraft.getInstance().getEntityRenderDispatcher().getItemInHandRenderer()
                .renderItem(player, item, ItemDisplayContext.FIXED, false, stack, buffers, light);
    }
}
