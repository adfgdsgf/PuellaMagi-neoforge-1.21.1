package com.v2t.puellamagi.client.heartseed.workspace;

import com.v2t.puellamagi.foundation.animation.操作手位;
import com.v2t.puellamagi.foundation.client.surface.光幕;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** 操作样品和掌上投影共用同一个持握参照。 */
final class 投影手位 {
    private 投影手位() {}

    static double 侧(Player 人) {return 操作手位.优先空手(人)==HumanoidArm.RIGHT?1:-1;}

    /** 掌位只依赖持有者与相机，摆弄本身无需展台提供变换。 */
    record 手位(Vec3 掌心,Vec3 目标,Vec3 右,Vec3 下,Vec3 前) {
        光幕 承载面(double 尺度,double 展开) {
            return new 光幕(掌心.lerp(目标,展开),右,下,前,尺度*(.5+.5*展开));
        }
    }

    static 手位 摆弄(空间取景 视,Player 人,float 帧,boolean 近景) {
        var 前=近景?视.前():人.getViewVector(帧);
        var 右=近景?视.右():Vec3.directionFromRotation(0,人.getViewYRot(帧)+90);
        var 下=前.cross(右).normalize();
        var 手=掌心(视,人,人.getEyePosition(帧),前,近景);
        var 目标=手.add(前.scale(.12)).subtract(下.scale(近景?.21:.19));
        if(近景) 目标=目标.add(右.scale(侧(人)*.015));
        return new 手位(手,目标,右,下,前);
    }

    static Vec3 掌心(空间取景 视, Player 人,Vec3 眼,Vec3 向,boolean 近景) {
        double s=侧(人);
        if (近景) return 视.眼().add(视.前().scale(.52)).add(视.右().scale(s*.21)).add(视.下().scale(.165));
        var 右=Vec3.directionFromRotation(0,人.getYRot()+90);
        return 眼.add(向.scale(.54)).add(右.scale(s*.272)).add(0,-.385,0);
    }
}
