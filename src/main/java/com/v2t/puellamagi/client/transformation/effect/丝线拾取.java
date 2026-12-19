package com.v2t.puellamagi.client.transformation.effect;

import com.v2t.puellamagi.system.heartseed.魔力底色;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.v2t.puellamagi.client.heartseed.丝线挂点;
import com.v2t.puellamagi.foundation.client.render.牵引丝线;
import com.v2t.puellamagi.client.transformation.外观目录;
import com.v2t.puellamagi.client.transformation.model.角色骨架;
import com.v2t.puellamagi.core.registry.模组附件;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ItemPickupParticle;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** 用原版粒子生命周期播放收丝，只保留已拾取部分的外观快照。 */
public final class 丝线拾取 extends ItemPickupParticle {
    private final AbstractClientPlayer player;
    private final ItemStack item;
    private final 拾取轨迹 path;
    private final 丝线挂点 tether;
    private final RenderBuffers buffers;
    private final float spin, height;
    private final int color, seed, side;

    public static ItemPickupParticle create(EntityRenderDispatcher dispatcher, RenderBuffers buffers,
            ClientLevel level, ItemEntity drop, AbstractClientPlayer player, int amount) {
        if (amount <= 0 || drop.getItem().isEmpty() || !player.hasData(模组附件.变身能力)) return null;
        var cap = player.getData(模组附件.变身能力);
        if (!cap.是否已变身()) return null;
        var actor = 外观目录.获取(cap.获取模型());
        if (actor == null || actor.gait == null || actor.gait.suspension() == null) return null;
        return new 丝线拾取(dispatcher, buffers, level, drop, player, amount, actor);
    }

    private 丝线拾取(EntityRenderDispatcher dispatcher, RenderBuffers buffers, ClientLevel level,
                 ItemEntity drop, AbstractClientPlayer player, int amount, 角色骨架 actor) {
        super(dispatcher, buffers, level, drop, player);
        this.player = player;
        this.buffers = buffers;
        item = drop.getItem().copyWithCount(Math.min(amount, drop.getItem().getCount()));
        spin = drop.getSpin(0);
        seed = drop.getId();
        color = 魔力底色.读取(player).原配(actor.gait.suspension().color());
        height = actor.stageHeight * 角色骨架.UNIT;
        Vec3 start = drop.position().add(0, drop.getBbHeight() * .5, 0);
        side = start.subtract(player.position()).yRot(player.yBodyRot * Mth.DEG_TO_RAD).x < 0 ? -1 : 1;
        path = 拾取轨迹.from(start, player.position().add(0, height * .5, 0));
        tether = 丝线挂点.接续(player, seed).orElse(null);
        lifetime = tether == null ? path.ticks() : path.收尾刻数();
    }

    @Override public void tick() {
        if (++age >= lifetime || player.isRemoved() || player.level() != level) remove();
    }

    private Vec3 receiver(Camera camera, float partial) {
        if (tether != null) return tether.位置(camera, partial);
        if (camera.getEntity() == player && !camera.isDetached()) {
            int main = player.getMainArm() == HumanoidArm.LEFT ? 1 : -1;
            int visible = player.getOffhandItem().isEmpty() ? main : side;
            return camera.getPosition().add(new Vec3(camera.getLookVector()).scale(.68))
                    .add(new Vec3(camera.getLeftVector()).scale(visible * .34))
                    .add(new Vec3(camera.getUpVector()).scale(-.32));
        }
        float yaw = Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot);
        var palm = new Vec3(side * .145, .46, .06).scale(height).yRot(-yaw * Mth.DEG_TO_RAD);
        return player.getPosition(partial).add(palm);
    }

    @Override public void render(VertexConsumer ignored, Camera camera, float partial) {
        float time = age + partial;
        var palm = receiver(camera, partial);
        var frame = tether == null ? path.sample(time, palm) : path.收尾(time, palm);
        float seconds = (player.tickCount + partial) / 20;
        if (frame.scale() <= 0) return;
        var stack = new PoseStack();
        var out = buffers.bufferSource();
        var tip = frame.tip().subtract(camera.getPosition());
        stack.translate(tip.x, tip.y, tip.z);
        var delta = palm.subtract(frame.tip()).toVector3f();
        牵引丝线.draw(stack, out, delta, seconds, frame.tension(), color);
        var shift = frame.item().subtract(frame.tip());
        stack.translate(shift.x, shift.y, shift.z);
        // 限制入手时的视角大小，避免物品和绕线贴近相机后遮住准星。
        float scale = frame.scale() * (float) Math.min(1, frame.item().distanceTo(camera.getPosition()) / 1.5);
        stack.scale(scale, scale, scale);
        stack.mulPose(Axis.YP.rotation(spin + time / 20 + frame.tension() * Mth.PI));
        牵引丝线.wind(stack, out, frame.wound(), frame.tension(), color, seconds);
        int light = LevelRenderer.getLightColor(level, BlockPos.containing(frame.item()));
        Minecraft.getInstance().getItemRenderer().renderStatic(item, ItemDisplayContext.GROUND,
                light, OverlayTexture.NO_OVERLAY, stack, out, level, seed);
        out.endBatch();
    }
}
