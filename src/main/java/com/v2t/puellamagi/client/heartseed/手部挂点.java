package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.client.transformation.model.角色骨架;
import com.v2t.puellamagi.foundation.client.render.投影工具;
import com.v2t.puellamagi.foundation.animation.操作手位;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import com.mojang.blaze3d.systems.RenderSystem;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.WeakHashMap;

/** 角色手掌与腕口共用姿态采样。缓存只随玩家和渲染时刻失效，不依赖任何技能开关。 */
public final class 手部挂点 {
    private 手部挂点() {}

    private record 掌位(Vec3 点, int 时刻) {}
    private static final WeakHashMap<Player, 掌位[]> 挂点 = new WeakHashMap<>();

    static Vec3 骨骼偏移(Player p,Vector3f 点,float 偏航) {
        return new Vec3(点.x,点.y+(p.isCrouching()?2:0),-点.z)
                .scale(角色骨架.UNIT).yRot(-偏航*Mth.DEG_TO_RAD);
    }

    public static void 取姿(Player p,角色骨架 模型,java.util.Map<String,Matrix4f> 姿态,float 偏航) {
        var 左=模型.关节位置(姿态,"LeftHandLocator");
        var 右=模型.关节位置(姿态,"RightHandLocator");
        if(左!=null) 记录手掌(p,true,骨骼偏移(p,左,偏航));
        if(右!=null) 记录手掌(p,false,骨骼偏移(p,右,偏航));
    }

    static void 记录手掌(Player p,boolean left,Vec3 relative) {
        if(relative.lengthSqr()<=p.getBbHeight()*p.getBbHeight()*4)
            挂点.computeIfAbsent(p, ignored -> new 掌位[2])[left ? 0 : 1] = new 掌位(relative, p.tickCount);
    }

    private static final WeakHashMap<Player, 前臂[]> 近景 = new WeakHashMap<>();

    /** 手在世界之后绘制。只保存手相对相机的变换，下一帧由当前镜头还原，不继承上一帧的转头。 */
    static double 记录前臂(Player p, boolean left, Matrix4f transform, 掌部接触 wrist) {
        var hand = new Matrix4f(RenderSystem.getProjectionMatrix())
                .mul(RenderSystem.getModelViewMatrix()).mul(transform);
        var pair = 近景.computeIfAbsent(p, ignored -> new 前臂[2]);
        int index = left ? 0 : 1;
        var last = pair[index];
        pair[index] = new 前臂(hand,wrist,p.tickCount);
        return last == null ? Double.NaN : last.出口;
    }

    static void 松线(Player p) {
        var pair=近景.get(p);
        if(pair!=null) for(var 臂:pair) if(臂!=null) 臂.出口=Double.NaN;
    }

    private static final class 前臂 {
        final Matrix4f 投影;
        final 掌部接触 手腕;
        final int 时刻;
        double 出口 = Double.NaN;

        前臂(Matrix4f projection, 掌部接触 wrist, int tick) {
            投影 = projection;
            手腕 = wrist;
            时刻 = tick;
        }

        /** 手模最后绘制。取掌面向准星一侧的轮廓，避免发光点藏在掌心内部。 */
        Vec3 掌面(Camera camera) {
            var 中=投影.getColumn(3,new org.joml.Vector4f());
            if(!中.isFinite() || 中.w<=0) return null;
            // 到屏幕中心距离平方的梯度，换到手掌的 XZ 局部面上。
            double 横=中.x/中.w,纵=中.y/中.w,深=横*横+纵*纵;
            double x=深*投影.m03()-横*投影.m00()-纵*投影.m01();
            double z=深*投影.m23()-横*投影.m20()-纵*投影.m21();
            var 方向=new Vec3(x,0,z);
            var 接触=手腕.截面(手腕.引出角(方向),0,0);
            var 裁剪=投影.transform(new org.joml.Vector4f(接触.toVector3f(),1));
            if(!裁剪.isFinite() || 裁剪.w<=0) return null;
            return 投影工具.还原(camera,裁剪);
        }

        Vec3 出线(视角 frame, Matrix4f projection, Vec3 toward) {
            // 手与世界的 FOV 可以不同。先逆投影到相机空间，再在手臂局部坐标解出接触面。
            var hand = new Matrix4f(projection).invert().mul(投影);
            var delta = toward.subtract(frame.origin);
            var local = new Matrix4f(hand).invert().transformProject(new Vector3f(
                    (float)delta.dot(frame.right), (float)delta.dot(frame.up), (float)-delta.dot(frame.forward)));
            double angle = 手腕.引出角(new Vec3(local));
            var contact = 手腕.截面(angle, 手腕.腕位(), 0);
            var point = hand.transformProject(contact.toVector3f());
            if (!point.isFinite() || point.z >= 0) return null;
            出口 = angle;
            return frame.origin.add(frame.right.scale(point.x)).add(frame.up.scale(point.y))
                    .subtract(frame.forward.scale(point.z));
        }
    }

    static 视角 取景(Player p, Camera camera, float partial) {
        boolean local = camera.getEntity() == p && !camera.isDetached();
        float yaw = Mth.rotLerp(partial, p.yBodyRotO, p.yBodyRot);
        var right = local ? new Vec3(camera.getLeftVector()).scale(-1) : Vec3.directionFromRotation(0, yaw + 90);
        var up = local ? new Vec3(camera.getUpVector()) : new Vec3(0, 1, 0);
        var forward = local ? new Vec3(camera.getLookVector()) : Vec3.directionFromRotation(0, yaw);
        var origin = local ? camera.getPosition() : p.getEyePosition(partial);
        return new 视角(p, camera, partial, origin, right, up, forward, local);
    }

    record 视角(Player p, Camera camera, float partial, Vec3 origin, Vec3 right, Vec3 up, Vec3 forward, boolean local) {
        Vec3 出线点(int side, Matrix4f projection, Vec3 toward) {
            if (local && !Minecraft.getInstance().options.hideGui) {
                var pair = 近景.get(p);
                var arm = pair == null ? null : pair[side < 0 ? 0 : 1];
                if (arm != null && p.tickCount - arm.时刻 <= 1) {
                    var contact = arm.出线(this, projection, toward);
                    if (contact != null) return contact;
                }
            }
            return 手掌(side);
        }

        Vec3 手掌(int side) {return 手掌(side,Vec3.ZERO);}

        Vec3 手掌(int side,Vec3 后备动作) {
            if(local && !Minecraft.getInstance().options.hideGui && 投影工具.矩阵是否有效()) {
                var 双臂=近景.get(p);
                var 臂=双臂==null?null:双臂[side<0?0:1];
                if(臂!=null && p.tickCount-臂.时刻<=1) {
                    var 位=臂.掌面(camera);
                    if(位!=null && 位.subtract(origin).dot(forward)>.05 && 位.distanceToSqr(origin)<4) return 位;
                }
            }
            var pair = 挂点.get(p);
            var palm = pair == null ? null : pair[side < 0 ? 0 : 1];
            if (!local && palm != null && palm.时刻 == p.tickCount) return p.getPosition(partial).add(palm.点);
            if(!local) return 操作手位.手掌(p,partial,side).add(后备动作);
            return origin.add(right.scale(side*.26)).add(up.scale(-.23)).add(forward.scale(.44));
        }
    }
}
