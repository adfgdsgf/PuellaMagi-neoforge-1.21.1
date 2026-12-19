package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.core.network.packets.s2c.受力显现包;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.foundation.physics.支撑负荷;
import com.v2t.puellamagi.foundation.world.实体动力;
import com.v2t.puellamagi.system.heartseed.enhance.强化状态;
import com.v2t.puellamagi.常量;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import java.util.WeakHashMap;
import static java.lang.Math.*;

/** 以游戏刻采样，帧率不改变余光的寿命。状态只在有强化或自身飞行动力时存在。 */
@EventBusSubscriber(modid=常量.MOD_ID,value=Dist.CLIENT)
public final class 强化反馈 {
    private static final WeakHashMap<Player,强化反馈> 采样=new WeakHashMap<>();
    private Vec3 上次,速度=Vec3.ZERO;
    private boolean 接地;
    private int 上刻;
    private double 旧支撑,支撑,旧施力,施力,命中,受击;
    private double 受击时刻;
    private final 强化过渡 显影=new 强化过渡();
    private Vec3 偏移=Vec3.ZERO;

    private static final String[] 关节名={"LeftHandLocator","RightHandLocator","LeftArm","RightArm","LeftFoot","RightFoot"};
    private final Vec3[] 关节=new Vec3[关节名.length];
    private int 姿态刻;

    public static void 取姿(Player p,com.v2t.puellamagi.client.transformation.model.角色骨架 模型,
                          java.util.Map<String,org.joml.Matrix4f> 姿态,float 偏航) {
        var 迹=读取(p);
        if(迹==null) return;
        迹.姿态刻=p.tickCount;
        double 比=com.v2t.puellamagi.client.transformation.model.角色骨架.UNIT;
        for(int i=0;i<关节名.length;i++) {
            var 点=模型.关节位置(姿态,关节名[i]);
            迹.关节[i]=点==null?null:new Vec3(点.x,点.y+(p.isCrouching()?2:0),-点.z)
                    .scale(比).yRot((float)-toRadians(偏航));
        }
    }
    Vec3 关节(int 序,int 侧,Vec3 底,Vec3 后备) {
        Vec3 点=关节[序*2+(侧>0?1:0)];
        return 点==null || abs(姿态刻-上刻)>1 ? 后备 : 底.add(点);
    }

    private 强化反馈() {}
    static 强化反馈 读取(Player p) {return 采样.get(p);}
    static boolean 飞行(Player p) {
        // 旁观者收不到对方的原版飞行键状态，只读服务端的持续供能。
        return p.hasData(模组附件.飞行动力) && (p==Minecraft.getInstance().player?p.getAbilities().flying:!p.onGround());
    }
    public static void 接收(受力显现包 包) {
        var 世界=Minecraft.getInstance().level;
        if(世界==null || !(世界.getEntity(包.实体()) instanceof Player p) || !p.hasData(模组附件.强化显现)) return;
        var 迹=采样.computeIfAbsent(p,k->new 强化反馈());
        double 强=包.强弱()/(包.强弱()+2);
        if(包.主动()) 迹.命中=max(迹.命中,强);
        else {
            迹.受击=强;
            迹.偏移=包.相对位置();
            迹.受击时刻=p.tickCount;
        }
    }

    @SubscribeEvent public static void 更新(ClientTickEvent.Post e) {
        var mc=Minecraft.getInstance();
        if(mc.level==null) {采样.clear();return;}
        if(mc.isPaused()) return;
        for(var 人:mc.level.players()) {
            if(!人.isAlive() || 人.isSpectator()) {采样.remove(人);continue;}
            if(!人.hasData(模组附件.强化显现) && !飞行(人)) {
                var 迹=读取(人);
                if(迹==null) continue;
                迹.显影.转至(强化状态.关闭,人.tickCount);
                if(迹.显影.熄灭(人.tickCount)) {采样.remove(人);continue;}
            }
            if(mc.player!=null && 人.distanceToSqr(mc.player)>48*48) continue;
            采样.computeIfAbsent(人,k->new 强化反馈()).记录(人);
        }
    }

    private void 记录(Player p) {
        var 状态=p.getExistingData(模组附件.强化显现).orElse(强化状态.关闭);
        显影.转至(状态,p.tickCount);
        var 步=上次==null?Vec3.ZERO:p.position().subtract(上次);
        boolean 连续=上次!=null && p.tickCount==上刻+1 && 步.lengthSqr()<p.getBbHeight()*p.getBbHeight() && !p.isPassenger();
        double 力=0;
        if(连续 && !飞行(p) && (接地 || p.onGround())) {
            var 块=p.getBlockPosBelowThatAffectsMyMovement();
            double 保留=p.level().getBlockState(块).getFriction(p.level(),块,p)*.91;
            力=支撑负荷.测量(速度,步,实体动力.质量(p),保留,接地,p.onGround()).冲量();
        }
        上次=p.position();
        接地=p.onGround();
        速度=连续?步:Vec3.ZERO;
        上刻=p.tickCount;
        旧支撑=支撑;
        支撑=max(支撑*.73,力/(力+p.getGravity()+1.e-5));
        旧施力=施力;
        施力=max(施力*.68,命中);
        命中=0;
        受击*=.81;
    }
    强化过渡 显影(){return 显影;}
    Vec3 速度(){return 速度;}
    Vec3 落点(){return 偏移;}
    Vec3 来向(){return 偏移.normalize();}
    double 支撑(float 帧){return 旧支撑+(支撑-旧支撑)*帧;}
    double 施力(float 帧){return 旧施力+(施力-旧施力)*帧;}
    double 受击(){return 受击;}
    double 余波(float 帧){return 1-exp(-max(0,上刻+帧-受击时刻)/5);}
    double 汇入(float 帧){return 显影.余辉(上刻+帧);}
}
