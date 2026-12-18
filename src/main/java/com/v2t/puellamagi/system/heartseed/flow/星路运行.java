package com.v2t.puellamagi.system.heartseed.flow;

import net.minecraft.world.phys.Vec3;

import java.util.List;

/** 每次施放独享时钟和记忆。循环跨游戏刻发出脉冲，不能在一刻内递归执行。 */
public final class 星路运行 {
    private static final class 状态 {
        boolean 通, 可续, 上次, 可再开;
        Vec3 值=Vec3.ZERO;
        long 起始, 截止;
    }

    private final List<星路.支路> 路;
    private final 状态[] 记录;
    private boolean 按住=true, 切换=true, 初刻=true, 仍在运行=true;

    星路运行(List<星路.支路> 路) {
        this.路=List.copyOf(路);
        记录=new 状态[路.size()];
        for (int i=0;i<记录.length;i++) 记录[i]=new 状态();
    }

    public void 按下() {
        if (按住) return;
        按住=true;
        切换=!切换;
    }
    public void 松开() { 按住=false; }
    public boolean 仍在运行() { return 仍在运行; }

    public 星路.合力 推演(星纹.景象 景) {
        Vec3 星=Vec3.ZERO, 身=Vec3.ZERO, 物=Vec3.ZERO;
        仍在运行=false;
        for (int i=0;i<记录.length;i++) {
            var 点=路.get(i);
            var 态=记录[i];
            boolean 通=点.方向().length==0, 续=通;
            boolean 可再开=false;
            Vec3 合=Vec3.ZERO;
            for (int 来 : 点.方向()) {
                var 源=记录[来];
                通 |= 源.通;
                续 |= 源.可续;
                可再开 |= 源.可再开;
                if (源.通) 合=合.add(源.值);
            }
            for (int 来 : 点.条件()) {
                通 &= 记录[来].通;
                续 &= 记录[来].可续;
                可再开 |= 记录[来].可再开;
            }
            态.通=通;
            态.可续=续;
            态.可再开=可再开;
            switch (点.纹()) {
                case 按住 -> {
                    态.通 &= 按住 || 初刻;
                    态.可续 &= 按住;
                }
                case 切换 -> {
                    态.通 &= 切换;
                    态.可续 &= 切换;
                }
                case 潜身, 触壁 -> {
                    态.通 &= 点.纹()==星纹.潜身 ? 景.潜行() : 景.触壁();
                    态.可再开=续;
                }
                case 循环 -> {
                    态.可再开=续;
                    if (!态.上次) 态.起始=景.时刻();
                    态.通 &= (景.时刻()-态.起始)%刻数(点.数()) < 点.脉宽();
                }
                case 持续 -> {
                    if (通 && !态.上次) 态.截止=景.时刻()+刻数(点.数());
                    态.通=景.时刻()<态.截止;
                    态.可续=景.时刻()+1<态.截止 || 续 && 可再开;
                    if (!通) 合=态.值;
                }
                default -> {}
            }
            // 未接按键的独立支路沿用点按开关，不能因为另一支接了按住就再也关不掉。
            if (点.纹().类==星纹.类别.施力 && !点.自带按键()) {
                态.通 &= 切换;
                态.可续 &= 切换;
            }
            态.上次=通;
            态.值=态.通 ? 点.纹().求值(景,合,点.数()) : Vec3.ZERO;
            if (点.纹().类==星纹.类别.施力) {
                仍在运行 |= 态.可续;
                switch (点.纹()) {
                    case 移星 -> 星=星.add(态.值);
                    case 推身 -> 身=身.add(态.值);
                    case 拂物 -> 物=物.add(态.值);
                    default -> throw new IllegalStateException();
                }
            }
        }
        初刻=false;
        return new 星路.合力(星,身,物);
    }

    private static long 刻数(double 秒) { return Math.max(1,Math.round(秒*20)); }
}
