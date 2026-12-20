package com.v2t.puellamagi.client.heartseed.flow;

import com.v2t.puellamagi.foundation.geometry.相对布置;
import com.v2t.puellamagi.foundation.operation.选择名单;
import com.v2t.puellamagi.system.heartseed.flow.魔力构思;
import com.v2t.puellamagi.system.heartseed.flow.魔力造型;
import com.v2t.puellamagi.system.heartseed.flow.魔力作用;
import com.v2t.puellamagi.system.heartseed.flow.魔力构思.对象;
import com.v2t.puellamagi.system.heartseed.flow.魔力构思.来源;
import java.util.Optional;
import java.util.Set;

/** 草稿只影响星盘。「无对象」与指定对象互斥，切换对象不改动输入来源。 */
public final class 构思草稿 {
    private 选择名单<对象> 目标;
    private 选择名单<来源> 控制;
    private boolean 独立;
    private Optional<相对布置> 布置;
    private 魔力造型 造型;
    private 魔力作用 作用;

    public 构思草稿(魔力构思 方案) {
        目标=方案.目标().orElseGet(()->new 选择名单<对象>(false,Set.of()));
        控制=方案.控制();
        独立=方案.目标().isEmpty();
        布置=方案.布置();
        造型=方案.造型();
        作用=方案.作用();
    }

    public enum 类别 { 对象栏, 控制栏 }

    public enum 选项 {
        自身(对象.自身,19), 非自身("others",20,对象.非自身),
        生物(对象.生物,7), 物品(对象.物品,21), 无对象("free",13,Set.of()),
        视线(来源.视线,0), 移动(来源.移动,2), 手势(来源.手势,5), 准星(来源.准星,4),
        调距(来源.调距,1), 停驻(来源.停驻,8);

        public final String 键;
        public final int 图标;
        public final 类别 栏;
        private final Set<对象> 目标组;
        private final 来源 输入;

        选项(对象 目标,int 图标) {
            this(目标.getSerializedName(),图标,Set.of(目标));
        }

        选项(String 键,int 图标,Set<对象> 组) {
            this.键=键;
            this.图标=图标;
            栏=类别.对象栏;
            目标组=组;
            输入=null;
        }

        选项(来源 输入,int 图标) {
            键=输入.getSerializedName();
            this.图标=图标;
            栏=类别.控制栏;
            目标组=Set.of();
            this.输入=输入;
        }
    }

    public 魔力作用 作用() {return 作用;}
    public void 切换(魔力作用.种类 项) {
        作用=作用.调整(项,!作用.有(项));
    }

    public void 切换(选项 项) {
        if(项.栏==类别.控制栏) 控制=控制.切换(Set.of(项.输入));
        else if(项==选项.无对象) 独立=true;
        else {
            if(独立) 目标=new 选择名单<对象>(目标.排除(),Set.of());
            独立=false;
            目标=目标.切换(项.目标组);
        }
    }

    public boolean 排除(类别 栏) {return 栏==类别.对象栏?目标.排除():控制.排除();}

    public void 模式(类别 栏,boolean 排除) {
        if(栏==类别.控制栏) 控制=控制.改模式(排除);
        else 目标=目标.改模式(排除);
    }

    public enum 状态 { 未选, 部分, 已选, 排除 }

    public 状态 标记(选项 项) {
        if(项==选项.无对象) return 独立?状态.已选:状态.未选;
        if(项.栏==类别.对象栏) {
            if(独立 || java.util.Collections.disjoint(目标.标记(),项.目标组)) return 状态.未选;
            if(!目标.标记().containsAll(项.目标组)) return 状态.部分;
        } else if(!控制.标记().contains(项.输入)) return 状态.未选;
        return 排除(项.栏)?状态.排除:状态.已选;
    }

    public void 应用布置(Optional<相对布置> 新布置, boolean 使用视线) {
        应用布置(新布置,使用视线,新布置.isEmpty()?魔力造型.初始:造型);
    }

    public void 应用布置(Optional<相对布置> 新布置,boolean 使用视线,魔力造型 新造型) {
        布置=新布置;
        造型=新造型;
        if (控制.允许(来源.视线)!=使用视线) 切换(选项.视线);
    }

    public 魔力构思 作品() {
        return new 魔力构思(独立?Optional.empty():Optional.of(目标),控制,布置,造型,作用);
    }
}
