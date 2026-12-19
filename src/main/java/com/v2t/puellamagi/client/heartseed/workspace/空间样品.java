package com.v2t.puellamagi.client.heartseed.workspace;

import com.v2t.puellamagi.client.animation.操作手位;
import com.v2t.puellamagi.system.heartseed.workspace.魔力试样;
import com.v2t.puellamagi.system.heartseed.workspace.试样场地;
import com.v2t.puellamagi.system.heartseed.workspace.空间笔迹;
import com.v2t.puellamagi.foundation.geometry.球形摆放;
import com.v2t.puellamagi.foundation.world.方块碰撞;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import java.util.EnumMap;
import static com.v2t.puellamagi.system.heartseed.workspace.魔力试样.*;
import static java.lang.Math.*;

/** 每名在场玩家一份插值。动画相位由世界时间给出，不向服务端回写视觉中间帧。 */
final class 空间样品 {
    private static final class 动态 {
        Vec3 位置;
        double 等待,分离,焦点,半径=1,点亮;
        动态(Vec3 位置) { this.位置=位置; }
    }
    private final EnumMap<部件, 动态> 布局 = new EnumMap<>(部件.class);
    private double 上次 = Double.NaN;
    private boolean 展开;
    final long 起始;
    空间样品(魔力试样 样) {
        起始=样.起始();
        for (var 件:各部) 布局.put(件,new 动态(样.中心()));
    }

    private void 更新(魔力试样 样, 部件 件,Vec3 目标,double 秒,boolean 悬停) {
        var 体=布局.get(件);
        boolean 取用=样.正抓(件);
        if (取用) 体.等待=0;
        if (展开!=样.已展开()) 体.等待=展开 ? 部件.星核.迟滞-件.迟滞 : 件.迟滞;
        double t=-expm1(-max(0,秒-体.等待)*(取用?25:10));
        体.等待=max(0,体.等待-秒);
        体.位置=体.位置.lerp(目标,t);
        体.分离+=((样.已展开()?1:0)-体.分离)*t;
        体.半径+=(样.读取(件).比例()-体.半径)*t;
        体.焦点+=((取用?1:样.手中()<0?0:-1)-体.焦点)*t;
        体.点亮+=((悬停?1:0)-体.点亮)*t;
    }

    void 画(空间画笔 笔,空间取景 视,魔力试样 样,Player 人,float 部分,double 刻,空间操纵 操纵,boolean 第一人称) {
        double 秒=Double.isNaN(上次) ? .05 : clamp((刻-上次)/20,0,.1);
        上次=刻;
        double 时=max(0,(刻-起始)/20);
        var 眼=人.getEyePosition(部分);
        var 向=人.getViewVector(部分);
        var 场地=new 球形摆放(new 方块碰撞(人));
        for(var 件:各部) {
            var 目标=样.正抓(件)?new 试样场地(场地,眼,向).手持(样):样.位置(件,眼,向);
            更新(样,件,目标,秒,操纵!=null && 件==操纵.指向);
            var 体=布局.get(件);
            double 展幅=1+体.分离*((double)件.展径/件.半径-1);
            double 尺度=体.半径*展幅*(1-.82*exp(-时*8));
            // 插值阶段的外缘也参与摆放，不能从两个安全的位置之间抄近路穿过地面。
            if (体.位置.distanceToSqr(目标)>1e-7) {
                double 径=试样场地.外缘(尺度*件.半径*单位);
                if (场地.占用(体.位置,径))
                    体.位置=场地.靠近(目标,体.位置,径).orElse(目标);
            }
            var 位=空间取景.姿态.朝内(视,样,体.位置,尺度,体.分离);
            var 中=视.投影(体.位置);
            double 分开=clamp((样.中心().distanceTo(体.位置)-.17)/.46,0,1);
            if (分开>0) 空间标记.环弧(笔,视,样,体.位置,时,件.色);
            if (样.正抓(件) || 样.手中()<0 && 样.引导中((long)刻) && 件==部件.星核) {
                var 手=掌心(视,人,眼,向,第一人称);
                空间标记.牵引(笔,视,手,体.位置,视.下(),时,件.色,true);
            }
            if (中.z()>件.半径*尺度+5) continue;
            double 比=位.透视()*尺度;
            if (件==部件.星核 || 分开>.1) {
                笔.衬光(new 空间取景.点(中.x(),中.y(),中.z()-件.半径*尺度),
                        比*件.半径*1.69,件==部件.星核?.54:.41*分开);
            }
            double 光=1+.18*体.点亮+.26*体.焦点;
            笔.切换(件,光*魔力试样.亮度(件,体.半径));
            new 样品光绘(笔,位,时).画(件,分开);
            笔.切换(null,1);
            if(体.点亮>.01) 笔.晕(中,比*件.半径*1.23,件.色,.17*体.点亮);
        }
        for (var 线:样.构图().笔迹()) 画笔迹(线,样,笔,视,时,false);
        if (操纵!=null) 操纵.预览().ifPresent(线->画笔迹(线,样,笔,视,时,true));
        展开=样.已展开();
    }

    private void 画笔迹(空间笔迹 线,魔力试样 样,空间画笔 笔,空间取景 视,double 时,boolean 预览) {
        var 点=线.形状(件->样.相对(布局.get(件).位置.subtract(样.中心())));
        空间描线.显示(笔,视,点.stream().map(v->样.中心().add(样.转向(v))).toList(),时,预览);
    }

    private static Vec3 掌心(空间取景 视, Player 人,Vec3 眼,Vec3 向,boolean 近景) {
        double s=操作手位.优先空手(人)==HumanoidArm.RIGHT ? 1 : -1;
        if (近景) return 视.眼().add(视.前().scale(.52)).add(视.右().scale(s*.21)).add(视.下().scale(.165));
        var 右=Vec3.directionFromRotation(0,人.getYRot()+90);
        return 眼.add(向.scale(.54)).add(右.scale(s*.272)).add(0,-.385,0);
    }
}
