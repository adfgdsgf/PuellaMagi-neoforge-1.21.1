package com.v2t.puellamagi.client.transformation.preview;

import com.v2t.puellamagi.foundation.geometry.预览视角;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 按碰撞盒中心定位。旋转渲染栈，不向世界实体写入临时姿势。 */
public final class 对象预览 {
    private 对象预览() {}

    public static void 绘制(GuiGraphics g, Entity 对象, 预览视角 视角, float x, float y, float 单位) {
        float 高=对象.getBbHeight()*单位;
        if (对象 instanceof AbstractClientPlayer 玩家) {
            模型预览.人偶(g,玩家,视角,x,y,高,1);
            return;
        }
        var 栈=g.pose();
        栈.pushPose();
        try {
            栈.translate(x,y,140);
            栈.mulPose(视角.旋转());
            if (对象 instanceof LivingEntity 生物) {
                栈.translate(0,高*.5,-50);
                var 正面=new Quaternionf().rotateZ((float)Math.PI).rotateY((float)Math.toRadians(生物.yBodyRot-180));
                InventoryScreen.renderEntityInInventory(g,0,0,单位,new Vector3f(),正面,null,生物);
            } else if (对象 instanceof ItemEntity 掉落) {
                float 比例=高/16;
                栈.scale(比例,比例,比例);
                栈.translate(0,0,-150);
                g.renderItem(掉落.getItem(),-8,-8);
                g.flush();
            }
        } finally {
            栈.popPose();
        }
    }
}
