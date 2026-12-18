package com.v2t.puellamagi.client.animation;

import com.v2t.puellamagi.api.destruction.身体机能;
import com.v2t.puellamagi.client.destruction.残缺客户端缓存;
import com.v2t.puellamagi.client.destruction.残肢碎块缓存;
import com.v2t.puellamagi.system.destruction.身体死亡;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 旧眼沿原有刚体运动。存活时先闭眼，只有新身体恢复视力后才看见新位置。 */
public final class 视线交接 {
    private static final long 注视=350, 闭合=450, 睁开=300;
    private static 视线交接 当前;
    private final LocalPlayer player;
    private final Vec3 eye,direction;
    private final Quaternionf look;
    private final long start=Util.getMillis();
    private final int cut;
    private 残肢碎块缓存.挂点 anchor;
    private 镜位 last;

    private 视线交接(LocalPlayer p,int cut) {
        player=p;
        this.cut=cut;
        eye=new Vec3(0,p.getEyeHeight(p.getPose()==Pose.DYING ? Pose.STANDING : p.getPose()),0);
        direction=p.getLookAngle();
        look=new Quaternionf().rotationYXZ(Mth.PI-p.getYRot()*Mth.DEG_TO_RAD,-p.getXRot()*Mth.DEG_TO_RAD,0);
        last=new 镜位(p.position().add(eye),p.getYRot(),p.getXRot(),0);
    }

    static void 死亡(LocalPlayer p) { 当前=new 视线交接(p,-1); }
    public static void 失去视野(int id,int cut) {
        var p=Minecraft.getInstance().player;
        if (p!=null && p.getId()==id && !切割死亡镜头.生效() && 身体机能.读取(p).视力()<=0)
            当前=new 视线交接(p,cut);
    }
    public static void 清除() { 当前=null; }

    private boolean 有效() {
        return Minecraft.getInstance().player==player && (cut<0 ? 切割死亡镜头.生效() :
                Util.getMillis()-start<注视+闭合+睁开);
    }

    private static double 平滑(double value) {
        double x=Math.clamp(value,0,1);
        return x*x*(3-2*x);
    }

    public static double 视力(double restored) {
        if (当前==null || 当前.cut<0 || !当前.有效()) return restored;
        double t=Util.getMillis()-当前.start-注视;
        return t<闭合 ? 1-平滑(t/闭合) : restored*平滑((t-闭合)/睁开);
    }

    public record 镜位(Vec3 位置,float 偏航,float 俯仰,float 横滚) {}

    public static 镜位 取景(float partial) {
        if (当前==null) return null;
        if (!当前.有效()) { 清除(); return null; }
        if (Minecraft.getInstance().getCameraEntity()!=当前.player) return null;
        return 当前.观察(partial);
    }

    private 镜位 观察(float partial) {
        long elapsed=Util.getMillis()-start;
        if (cut>=0 && elapsed>=注视+闭合) return null;
        if (cut<0 && elapsed>=身体死亡.观察时长.toMillis()) return last;
        if (anchor==null) {
            int id=player.getId();
            var data=残缺客户端缓存.获取(id);
            if (data==null || data.是否为空()) return last;
            int index=cut>=0 ? cut : data.获取所有切面().getLast().cutId();
            anchor=残肢碎块缓存.表面(id,index,eye,direction);
        }
        if (anchor==null || anchor.载体().isRemoved()) return last;
        var rotation=anchor.载体().插值朝向(partial);
        var angles=rotation.mul(look).getEulerAnglesYXZ(new Vector3f());
        last=new 镜位(anchor.位置(partial),180-angles.y*Mth.RAD_TO_DEG,-angles.x*Mth.RAD_TO_DEG,-angles.z*Mth.RAD_TO_DEG);
        return last;
    }
}
