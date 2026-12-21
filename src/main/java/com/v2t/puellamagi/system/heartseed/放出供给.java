package com.v2t.puellamagi.system.heartseed;

import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.system.resource.出力管理器;
import net.minecraft.SharedConstants;
import net.minecraft.world.entity.player.Player;

/** 一份是同档的即发弹。先换算这一段时间所需的出力，再由共用的资源系统计入效率和可用额度。 */
public record 放出供给(double 份量,int 刻数) {
    public static final 放出供给 即发=new 放出供给(1,放出节奏.单位);
    /** 只用默认流量标定一档满蓄。服主调整实际流量时，送达份量和范围仍会一起改变。 */
    static final double 基准满蓄增量=每刻(心之种配置.默认放出流量,1).份量()*放出节奏.最大蓄积*放出节奏.单位;

    public static 放出供给 每刻(double 每秒份量,double 出力比) {
        return new 放出供给(每秒份量*出力比/SharedConstants.TICKS_PER_SECOND,1);
    }

    public static 放出供给 每刻(Player 玩家) {
        return 每刻(心之种配置.放出流量.get(),出力管理器.相对出力(玩家));
    }

    /** 即发会占用整个起手段，把同段内的蓄积合为一次报价，避免满出力起手挡住自己的下一刻。 */
    public 放出供给 起手(放出节奏 规则) {
        if(!规则.要蓄力()) return 规则.持续()?this:即发;
        return new 放出供给(即发.份量+份量*(即发.刻数-1),即发.刻数);
    }

    double 所需出力(double 标准出力) {return 标准出力*份量*即发.刻数/刻数;}
}
