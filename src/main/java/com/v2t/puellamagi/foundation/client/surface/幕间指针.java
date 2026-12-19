package com.v2t.puellamagi.foundation.client.surface;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.MouseHandler;
import org.lwjgl.glfw.GLFW;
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
    private boolean 桌面,恢复原始输入;
    private boolean 定点;
    private double 横移,纵移;
    public double 横() {return x;}
    public double 纵() {return y;}
    /** 定点操作只消耗相对位移。显示与投射始终使用按下时的位置，松开无须移动系统光标。 */
    public void 定住() { 定点=true; 横移=纵移=0; }
    public void 放开() { 定点=false; 横移=纵移=0; }
    public double 横移() { return 横移; }
    public double 纵移() { return 纵移; }
    public void 复位() { 放开(); x=y=.5; }
    public void 移到(double x,double y) {
        if(!Double.isFinite(x) || !Double.isFinite(y)) return;
        if(定点) {
            横移=x-this.x;
            纵移=y-this.y;
            return;
        }
        this.x=Math.clamp(x,.008,.992);
        this.y=Math.clamp(y,.01,.99);
    }

    /** 保持游戏内鼠标捕获，临时走桌面指针的加速路径，不改玩家保存的原始输入选项。 */
    public void 桌面模式(boolean 启用) {
        if(桌面==启用) return;
        桌面=启用;
        if(!InputConstants.isRawMouseInputSupported()) return;
        var 窗=Minecraft.getInstance().getWindow();
        if(启用) 恢复原始输入=GLFW.glfwGetInputMode(窗.getWindow(),GLFW.GLFW_RAW_MOUSE_MOTION)==GLFW.GLFW_TRUE;
        if(恢复原始输入) 窗.updateRawMouseInput(!启用);
    }

    /** 原版容器取本帧窗口位移，换到 GUI 坐标后再除以画幅，GUI 缩放恰好抵消。 */
    public void 移动(MouseHandler 鼠标) {
        var 窗=Minecraft.getInstance().getWindow();
        移动(鼠标.getXVelocity(),鼠标.getYVelocity(),窗.getScreenWidth(),窗.getScreenHeight());
    }

    void 移动(double dx,double dy,int 宽,int 高) {
        if(宽<=0 || 高<=0 || !Double.isFinite(dx) || !Double.isFinite(dy)) return;
        移到(x+横移+dx/宽,y+纵移+dy/高);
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
