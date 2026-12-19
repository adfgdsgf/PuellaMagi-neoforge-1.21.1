package com.v2t.puellamagi.foundation.client.surface;

import com.v2t.puellamagi.foundation.input.指向移动;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/** 采用画面归一化坐标。用实际渲染矩阵反投影，兼容走动摇晃、视野变化和第三人称。 */
public final class 幕间指针 {
    private double x=.5,y=.5;
    public double 横() {return x;}
    public double 纵() {return y;}
    public void 复位() { x=y=.5; }
    public void 移到(double x,double y) {
        this.x=Math.clamp(x,.008,.992);
        this.y=Math.clamp(y,.01,.99);
    }
    public void 移动(指向移动 输入) {
        var 窗=Minecraft.getInstance().getWindow();
        移到(x+输入.横移()*窗.getHeight()/窗.getWidth()/73,y+输入.纵移()/73);
    }
    public 光幕.光标射线 投射(RenderLevelStageEvent 事件, Player 玩家,double 最远) {
        var 逆=new Matrix4f(事件.getProjectionMatrix()).mul(事件.getModelViewMatrix()).mul(事件.getPoseStack().last().pose()).invert();
        var v=逆.transform(new Vector4f((float)(x*2-1),(float)(1-y*2),0,1));
        var 眼=事件.getCamera().getPosition();
        var 向=new Vec3(v.x/v.w,v.y/v.w,v.z/v.w).normalize();
        var 界=玩家.level().clip(new ClipContext(眼,眼.add(向.scale(最远)),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,玩家));
        double 限=界.getType()==HitResult.Type.MISS?最远:眼.distanceTo(界.getLocation());
        return new 光幕.光标射线(眼,向,限);
    }
}
