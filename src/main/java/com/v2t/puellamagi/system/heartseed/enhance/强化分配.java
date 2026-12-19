package com.v2t.puellamagi.system.heartseed.enhance;

import com.mojang.serialization.Codec;
import net.minecraft.network.chat.Component;

/** 一份投入分给所选区域。保留全身强化的标定，局部响应按分到的能量开方。 */
public record 强化分配(int 掩码) {
    public enum 部位 {
        双臂(1,"arms"), 躯干(2,"core"), 双腿(4,"legs");
        private final int 位;
        private final String 键;
        部位(int 位,String 键) { this.位=位;this.键=键; }
        public Component 名称() {return Component.translatable("enhance."+键);}
    }

    private static final int 全部=部位.双臂.位|部位.躯干.位|部位.双腿.位;
    public static final 强化分配 全身=new 强化分配(全部);
    public static final Codec<强化分配> 编码=Codec.intRange(1,全部).xmap(强化分配::new,强化分配::掩码);

    public 强化分配 {
        if(掩码==0 || (掩码 & ~全部)!=0) throw new IllegalArgumentException("无效的强化部位");
    }

    public boolean 包含(部位 区域) {return (掩码 & 区域.位)!=0;}

    /** 全身起手首次点击集中到一处，再点其他区域可合选。取消最后一处回到全身。 */
    public 强化分配 切换(部位 区域) {
        int 新=掩码==全部 ? 区域.位 : 掩码 ^ 区域.位;
        return 新==0?全身:new 强化分配(新);
    }

    public double 份额(部位 区域) {return 包含(区域) ? 1.0/Integer.bitCount(掩码) : 0;}
    public double 强度(部位 区域,double 投入) {
        return 投入*Math.sqrt(份额(区域)*Integer.bitCount(全部));
    }

    public Component 名称() {
        if(equals(全身)) return Component.translatable("enhance.body");
        var 文=Component.empty();
        for(var 区:部位.values()) if(包含(区)) {
            if(!文.getSiblings().isEmpty()) 文.append(" · ");
            文.append(区.名称());
        }
        return 文;
    }
}
