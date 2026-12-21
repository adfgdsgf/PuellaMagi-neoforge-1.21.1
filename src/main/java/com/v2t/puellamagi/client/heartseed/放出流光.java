package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.core.network.packets.s2c.放出流光包;
import com.v2t.puellamagi.system.heartseed.魔力底色;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Camera;
import net.minecraft.util.Mth;
import net.minecraft.Util;
import com.v2t.puellamagi.system.heartseed.放出阵列;
import com.v2t.puellamagi.foundation.energy.能量截面;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import java.util.WeakHashMap;
import static java.lang.Math.*;
import static com.v2t.puellamagi.client.heartseed.魔力光绘.*;

public final class 放出流光 {
    private 放出流光() {}
    /** 旁观者按收包时间衔接两个角度。客户端游戏刻回绕不会让插值退回上一帧。 */
    private record 帧(放出流光包 包,long 时刻,long 收到,float 起仰,float 起偏,放出显影 光) {
        float 进度(long 现在) {return Math.clamp((现在-收到)/50f,0f,1f);}
        float 俯仰(long 现在) {return Mth.lerp(进度(现在),起仰,包.俯仰());}
        float 偏航(long 现在) {return Mth.rotLerp(进度(现在),起偏,包.偏航());}
        放出阵列.朝向 方向(long 现在) {
            float 偏=偏航(现在);
            return 放出阵列.朝向.取(Vec3.directionFromRotation(俯仰(现在),偏),偏);
        }
    }
    private static final WeakHashMap<Player,帧> 在场=new WeakHashMap<>();

    public static void 更新(放出流光包 包) {
        var 世界=Minecraft.getInstance().level;
        if(世界==null || !(世界.getEntity(包.来源()) instanceof Player 人)) return;
        var 旧=在场.remove(人);
        if(包.蓄力()<=0 && 包.光路组().isEmpty()) return;
        long 现在=Util.getMillis();
        boolean 衔接=旧!=null && 旧.包.随瞄() && 包.随瞄() && !旧.包.光路组().isEmpty();
        var 光=放出显影.读取(new 能量截面(1,包.单位半径()));
        在场.put(人,new 帧(包,世界.getGameTime(),现在,衔接?旧.俯仰(现在):包.俯仰(),
                衔接?旧.偏航(现在):包.偏航(),光));
    }

    static boolean 可见(Player 人) {
        var 当前=在场.get(人);
        if(当前==null) return false;
        if(人.isAlive() && 人.level().getGameTime()-当前.时刻()<=12) return true;
        在场.remove(人);
        return false;
    }

    static void 绘制(魔力光绘 画,Player 人,Camera 镜头,float 帧间) {
        var 当前=在场.get(人);
        var 包=当前.包();
        画.调色(魔力底色.读取(人));
        var 眼=镜头.getPosition();
        boolean 第一视角=镜头.getEntity()==人 && !镜头.isDetached();
        var 起点=第一视角?眼:人.getEyePosition(帧间);
        var 视线=第一视角?放出阵列.朝向.取(new Vec3(镜头.getLookVector()),镜头.getYRot())
                :放出阵列.朝向.取(人.getViewVector(帧间),人.getViewYRot(帧间));
        var 右=视线.右();
        var 上=视线.上();
        var 手=手部挂点.取景(人,镜头,帧间).手掌(包.左手()?-1:1);
        var 光=当前.光();
        double 时=人.tickCount+帧间;
        if(包.蓄力()>0) {
            double t=包.蓄力();
            光.光核(画,手,(.045+.075*t)*sqrt(光.径比()),1);
            for(int i=0;i<12;i++) {
                double a=i*2.4+时*.13,r=(1-(时*.052+i/12.)%1)*.27;
                var p=手.add(右.scale(r*cos(a))).add(上.scale(r*sin(a)));
                画.晕(p,.018,1-r*3,银白,.8,9);
            }
            return;
        }
        // 本人每帧重建星位方向，锁向保留起手角度。服务端截短的长度绝不外推。
        var 基准=包.随瞄() && 人==Minecraft.getInstance().player?视线:当前.方向(Util.getMillis());
        double 最宽=0;
        for(var 路:包.光路组()) 最宽=max(最宽,路.半径());
        光.光核(画,手,.044+光.束根半径(最宽),.92);
        for(var 路:包.光路组()) {
            var 末=路.末端(起点,基准);
            var 法=末.subtract(手).cross(眼.subtract(手)).normalize();
            if(法.lengthSqr()<.5) 法=右;
            光.束(画,手,末,法,路.半径(),时);
        }
    }
}
