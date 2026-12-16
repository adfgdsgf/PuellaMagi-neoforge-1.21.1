package com.v2t.puellamagi.client.adaptation;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemStack;

/** 模型由 Forge 资源重载管线烘焙；每帧仅查询缓存、变换和提交顶点。 */
public final class 玩家法轮渲染层 extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    /** 玩家头部顶端相对头部枢轴的模型单位，以及法轮与头顶的间距。 */
    private static final float 头顶模型单位 = 8.0F;
    private static final float 模型单位每格 = 16.0F;
    private static final float 头顶间距 = 0.25F;
    private static final float 缩放 = 0.28F;

    public 玩家法轮渲染层(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack 姿态, MultiBufferSource 缓冲, int 光照,
                       AbstractClientPlayer 玩家, float 摆动, float 摆动幅度,
                       float 帧间比例, float 年龄, float 头部偏航, float 头部俯仰) {
        if (!客户端法轮缓存.是否显示(玩家.getUUID())) {
            return;
        }
        Minecraft 客户端 = Minecraft.getInstance();
        BakedModel 模型 = 客户端.getModelManager().getModel(法轮客户端事件.法轮模型);
        if (模型 == 客户端.getModelManager().getMissingModel()) {
            return;
        }

        姿态.pushPose();
        try {
            var 头部 = getParentModel().head;
            姿态.translate(头部.x / 模型单位每格,
                    (头部.y - 头顶模型单位) / 模型单位每格 - 头顶间距,
                    头部.z / 模型单位每格);
            // 活体模型的 Y 轴向下，OBJ 的 Y 轴向上。
            姿态.scale(-1.0F, -1.0F, 1.0F);
            姿态.mulPose(Axis.YP.rotationDegrees(客户端法轮缓存.获取显示角度(玩家.getUUID(), 帧间比例)));
            姿态.scale(缩放, 缩放, 缩放);
            客户端.getItemRenderer().renderModelLists(模型, ItemStack.EMPTY, 光照,
                    OverlayTexture.NO_OVERLAY, 姿态, 缓冲.getBuffer(Sheets.cutoutBlockSheet()));
        } finally {
            姿态.popPose();
        }
    }
}
