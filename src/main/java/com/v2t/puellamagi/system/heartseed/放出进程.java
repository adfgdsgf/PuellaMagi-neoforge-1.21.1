package com.v2t.puellamagi.system.heartseed;

import static com.v2t.puellamagi.system.heartseed.放出节奏.*;

/** 只在游戏时刻推进，不按网络包数量计时。预览和服务端都可驱动同一个过程。 */
public final class 放出进程 {
    public interface 输出 {
        /** 返回本次真正收到的份量，零表示断供。 */
        double 供能(放出供给 需求);
        放出供给 流量();
        void 放出(double 份量);
        void 蓄力(double 进度);
    }
    private final 放出节奏 规则;
    private final 输出 作用;
    private long 下次,开始,上次蓄积;
    private enum 阶段 { 起手前, 聚集, 等待, 放出, 结束 }
    private 阶段 当前=阶段.起手前;
    private boolean 按住=true;
    private int 余发;
    private double 已存,进度;
    private long 下次显示;

    public 放出进程(放出节奏 规则,输出 作用,long 起始) {
        this.规则=规则;
        this.作用=作用;
        开始=下次=起始;
    }

    public boolean 推进(long 时刻,boolean 松开) {
        if(当前==阶段.结束) return false;
        if(松开) 按住=false;
        if(!按住 && 规则.持续()) return 结束();
        if(当前==阶段.起手前) {
            if(!按住) return 结束();
            if(时刻<下次) return true;
            开始=时刻;
            当前=阶段.聚集;
            if(规则.要蓄力()) {
                var 起手量=作用.流量().起手(规则);
                已存=作用.供能(起手量);
                if(!(已存>0)) return 结束();
                上次蓄积=开始+起手量.刻数()-1;
            }
        }
        if(当前==阶段.聚集) {
            if(规则.要蓄力()) {
                long 已过=时刻-开始;
                if(!按住 && 已过<规则.蓄力刻数() && 规则.触发()==起手.蓄满) return 结束();
                // 起手段已经支付，之后逐刻累加。同刻重复输入不会重复支付。
                if(时刻>上次蓄积 && 已过<=规则.蓄力刻数()) {
                    double 收到=作用.供能(作用.流量());
                    if(!(收到>0)) return 结束();
                    已存+=收到;
                    上次蓄积=时刻;
                }
                if(按住 && (已过<规则.蓄力刻数() || 规则.触发()==起手.松开)) {
                    if(时刻>=下次 && 已过<=规则.蓄力刻数()) {
                        进度=Math.min(1,(已过+1.)/规则.蓄力刻数());
                        作用.蓄力(进度);
                        下次=时刻+单位;
                        下次显示=时刻+10;
                    } else 维持光效(时刻);
                    return true;
                }
            }
            // 一轮只等待一次。触发后松开仍会打完已确定的一轮，不追加蓄力或重复计费。
            当前=阶段.等待;
            下次=时刻+规则.延迟();
        }
        if(时刻<下次) {
            if(当前==阶段.等待) 维持光效(时刻);
            return true;
        }
        当前=阶段.放出;
        if(规则.持续()) {
            // 已积蓄的能量用于首次接触，之后只结算本刻供给。
            double 量=已存>0?已存:作用.供能(作用.流量());
            if(!(量>0)) return 结束();
            已存=0;
            作用.放出(量);
            下次=时刻+1;
            return true;
        }
        if(余发==0) 余发=规则.次数();
        double 量=规则.要蓄力()?已存/余发:作用.供能(放出供给.普通弹(规则));
        if(!(量>0)) return 结束();
        if(规则.要蓄力()) 已存-=量;
        作用.放出(量);
        下次=时刻+规则.间隔();
        if(--余发==0) {
            if(!规则.循环() || !按住) return 结束();
            当前=阶段.起手前;
        }
        return true;
    }

    private void 维持光效(long 时刻) {
        if(时刻<下次显示) return;
        作用.蓄力(规则.要蓄力()?进度:.2);
        下次显示=时刻+10;
    }

    private boolean 结束() {当前=阶段.结束;return false;}
}
