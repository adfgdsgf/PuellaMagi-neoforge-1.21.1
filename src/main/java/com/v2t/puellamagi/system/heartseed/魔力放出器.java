package com.v2t.puellamagi.system.heartseed;

import com.v2t.puellamagi.system.magic.魔力场;
import com.v2t.puellamagi.system.development.玩家方案库;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.core.network.packets.s2c.魔力弹事件包;
import com.v2t.puellamagi.foundation.network.网络工具;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.HumanoidArm;
import com.v2t.puellamagi.foundation.animation.操作手位;
import com.v2t.puellamagi.foundation.world.交互工具;
import com.v2t.puellamagi.system.magic.魔力接触;
import net.minecraft.world.phys.Vec3;
import java.util.List;
import java.util.ArrayList;
import com.v2t.puellamagi.api.I技能;
import com.v2t.puellamagi.system.skill.技能管理器;
import com.v2t.puellamagi.core.network.packets.s2c.放出流光包;
import static com.v2t.puellamagi.system.heartseed.基础技能.魔力放出;

/** 放出决定如何凝聚与支付，离手后的运动交给世界魔力场。 */
public final class 魔力放出器 {
    private 魔力放出器() {}

    // 同一服务端线程分配。即使队列销毁重建，也不复用仍在客户端散逸的编号。
    private static int 序号;
    public static final 玩家方案库<放出阵列> 方案库=new 玩家方案库<>(基础技能.魔力放出.获取ID(),
            放出阵列.单发,放出阵列.编码,()->模组附件.放出作品记录.get());

    public static boolean 正在凝聚(ServerPlayer 玩家) {
        var 世界 = 玩家.serverLevel();
        return 魔力场.存在(世界, 体 -> 体 instanceof 魔力弹 弹 && 弹.正在凝聚(玩家, 世界.getGameTime()));
    }

    public static void 放出(ServerPlayer 玩家, double 投入) {
        var 图=方案库.当前(玩家);
        发弹(玩家, 布置(玩家,操作手位.优先空手(玩家),投入,图.节奏(),图.分支(玩家.getLookAngle(),玩家.getYRot())),图.节奏().弹射());
    }

    /** 眼睛选取瞄点。弹和束从同一只手出发，手前的障碍物照常参与实际扫掠。 */
    private static List<魔力弹道> 布置(ServerPlayer 玩家,HumanoidArm 侧,double 投入,放出节奏 节奏,List<魔力弹道.分支> 各支) {
        var 眼=玩家.getEyePosition();
        var 手=操作手位.手掌(玩家,1,操作手位.方向(侧));
        double 射程=心之种配置.射程.get()*节奏.射程()/100.;
        var 出射=new ArrayList<魔力弹道.分支>(各支.size());
        for(var 支:各支) {
            var 远端=眼.add(支.方向().scale(射程));
            var 目标=交互工具.截取弹道(玩家,眼,远端,物->魔力接触.可作用(玩家,物)).getLocation();
            出射.add(支.对准(手,目标));
        }
        return 魔力弹道.布置(手,射程,心之种配置.弹速.get()*节奏.速度()/100.,
                投入,侧==HumanoidArm.LEFT,放出分布.分裂(出射,节奏,玩家.getRandom()::nextDouble));
    }

    private static void 发弹(ServerPlayer 玩家,List<魔力弹道> 轨迹组,int 弹射) {
        var 世界=玩家.serverLevel();
        var 命中=new 放出命中(玩家,心之种配置.威力.get(),轨迹组.size());
        var 底色=魔力底色.读取(玩家);
        for (var 轨迹 : 轨迹组) {
            int 编号 = ++序号;
            魔力场.加入(new 魔力弹(编号, 玩家, 轨迹, 命中, 弹射));
            网络工具.发送给追踪者和自己(玩家, 魔力弹事件包.起始(编号, 轨迹,底色,玩家.getId()));
        }
        世界.playSound(null, 玩家.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, .55f, 1.65f);
    }

    static I技能.施放过程 开始(ServerPlayer 玩家,int 档位) {
        var 图=方案库.当前(玩家);
        var 节奏=图.节奏();
        // 单次按下仍交给技能的瞬发结算。
        if(节奏.即发单次()) return null;
        return new 引导(玩家,图,档位);
    }

    private static final class 引导 implements I技能.施放过程,放出进程.输出 {
        private final ServerPlayer 玩家;
        private final 放出阵列 图;
        private final net.minecraft.resources.ResourceLocation 编号;
        private final int 档位;
        private final HumanoidArm 侧;
        private final List<魔力弹道.分支> 初向;
        private final float 初仰,初偏;
        private final 放出进程 进程;
        private final 放出命中 命中;
        private final net.minecraft.server.level.ServerLevel 世界;
        private double 实收;
        private boolean 有光;

        引导(ServerPlayer 玩家,放出阵列 图,int 档位) {
            this.玩家=玩家;
            侧=操作手位.优先空手(玩家);
            this.图=图;
            编号=方案库.读取(玩家).当前();
            this.档位=档位;
            世界=玩家.serverLevel();
            初仰=玩家.getXRot();
            初偏=玩家.getYRot();
            初向=瞄准();
            进程=new 放出进程(图.节奏(),this,世界.getGameTime());
            命中=new 放出命中(玩家,心之种配置.威力.get());
        }

        private List<魔力弹道.分支> 瞄准() {return 图.分支(玩家.getLookAngle(),玩家.getYRot());}

        @Override public boolean 推进(boolean 松开) {
            return 玩家.serverLevel()==世界 && 编号.equals(方案库.读取(玩家).当前())
                    && 图.equals(方案库.当前(玩家)) && 进程.推进(世界.getGameTime(),松开);
        }

        @Override public 放出供给 流量() {return 放出供给.每刻(玩家);}
        @Override public double 供能(放出供给 需求) {
            if(!(需求.份量()>0)) return 0;
            var 方案=魔力放出.放出供能(玩家,档位,需求,量->实收=量);
            return 技能管理器.结算瞬发(玩家,魔力放出,方案)?实收:0;
        }

        private void 同步(float 进度,double 单位半径,List<放出流光包.光路> 光路) {
            有光=进度>0 || !光路.isEmpty();
            boolean 随瞄=图.节奏().随瞄();
            网络工具.发送给追踪者和自己(玩家,new 放出流光包(玩家.getId(),进度,(float)单位半径,侧==HumanoidArm.LEFT,随瞄,
                    随瞄?玩家.getXRot():初仰,随瞄?玩家.getYRot():初偏,光路));
        }
        @Override public void 蓄力(double 进度) {同步((float)进度,魔力弹道.截面(1).单位半径(),List.of());}
        @Override public void 结束() {if(有光) 同步(0,0,List.of());}

        @Override public void 放出(double 份量) {
            var 排列=布置(玩家,侧,份量,图.节奏(),图.节奏().随瞄()?瞄准():初向);
            if(!图.节奏().持续()) {
                结束();
                发弹(玩家,排列,图.节奏().弹射());
                return;
            }
            // 同一光束随供能更新接触点。与弹体共用截面、拦截及同刻命中合并。
            var 光路=new ArrayList<放出流光包.光路>(排列.size());
            float 偏=图.节奏().随瞄()?玩家.getYRot():初偏;
            var 视线=放出阵列.朝向.取(图.节奏().随瞄()?玩家.getLookAngle():Vec3.directionFromRotation(初仰,偏),偏);
            var 眼=玩家.getEyePosition();
            for(var 路:排列) {
                var 末=路.位置(路.射程());
                // 宽度取决于各星位所占份额，不随每刻的付费粒度或首刻蓄积量跳变。
                double 径=魔力弹道.截面(路.初始().份量()/份量).半径();
                var 结果=命中.光束(路.行程().起点(),末,路.初始().展至(径),心之种配置.光束透过率.get());
                var 接触=结果.终止().orElse(null);
                var 落点=接触==null?末:接触.球心();
                if(落点.distanceToSqr(路.行程().起点())>1e-12)
                    光路.add(放出流光包.光路.记录(眼,视线,落点,(float)径));
            }
            同步(0,排列.getFirst().初始().单位半径(),光路);
        }
    }
}
