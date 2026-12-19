package com.v2t.puellamagi.api.destruction;

import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.foundation.geometry.接触面;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 用玩家的站立尺寸取样。眼、臂和腿各自依赖从近端到末端实际保留的长度。 */
public record 身体机能(double 视力,double 左手,double 右手,double 下肢) {
    private static final 身体机能 健全=new 身体机能(1,1,1,1);
    public boolean 完好() { return equals(健全); }
    public double 手部(HumanoidArm side) { return side==HumanoidArm.LEFT ? 左手 : 右手; }

    public static 身体机能 读取(Player p) {
        if (p==null) return 健全;
        var data=p.level().isClientSide() ? com.v2t.puellamagi.client.destruction.残缺客户端缓存.获取(p.getId())
                : p.hasData(模组附件.残缺能力) ? p.getData(模组附件.残缺能力).获取残缺数据() : null;
        if (data==null || data.是否为空()) return 健全;
        var dimensions=p.getDimensions(Pose.STANDING);
        return 计算(data,dimensions.width(),dimensions.height(),dimensions.eyeHeight());
    }

    public static 身体机能 计算(残缺数据 data,double width,double height,double eye) {
        var body=new 人体分区(width,height,eye);
        double waist=body.腰高(), shoulder=body.肩高(), arm=body.臂距(), leg=body.腿距();
        var box=new AABB(-arm,0,-arm,arm,height,arm);
        double left=1,right=1,leftLeg=1,rightLeg=1,sight=1;
        boolean old=data.正在重构();
        for (var wound:data.获取所有切面()) {
            if (old && !data.重构分界(wound.cutId())) continue;
            old=false;
            var cut=data.重构分界(wound.cutId()) ? data.新生切面(wound) : wound;
            double depth=接触面.投影半径(box,cut.本地平面法线())-cut.有符号距离(box.getCenter());
            double restored=cut==wound ? Math.max(0,depth)*data.恢复比例(cut.cutId()) : 0;
            var region=new 保留区(cut,restored);
            sight=Math.min(sight,region.完整度(0,eye,height));
            left=Math.min(left,region.完整度(arm,waist,shoulder/2));
            right=Math.min(right,region.完整度(-arm,waist,shoulder/2));
            leftLeg=Math.min(leftLeg,region.完整度(leg,waist,0));
            rightLeg=Math.min(rightLeg,region.完整度(-leg,waist,0));
        }
        return new 身体机能(sight,left,right,(leftLeg+rightLeg)/2);
    }

    private record 保留区(破坏切面 cut,double restored) {
        double 完整度(double x,double start,double end) {
            var a=new Vec3(x,start,0);
            var b=new Vec3(x,end,0);
            if (!cut.本地覆盖().inflate(1e-6).intersects(new AABB(a,b).inflate(1e-6))) return 1;
            double root=cut.有符号距离(a)+restored;
            double tip=cut.有符号距离(b)+restored;
            if (root<=0) return 0;
            if (tip>=0) return 1;
            return Math.clamp(root/(root-tip),0,1);
        }
    }
}
