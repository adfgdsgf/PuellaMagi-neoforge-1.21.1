package com.v2t.puellamagi.system.heartseed;

import com.mojang.serialization.Codec;
import com.v2t.puellamagi.core.registry.模组附件;
import net.minecraft.world.entity.player.Player;

/** 玩家持有的 RGB 色样。作品、画面和飞行均不单独保存配色。 */
public record 魔力底色(int 值) {
    public static final 魔力底色 默认=new 魔力底色(0x58dfff);
    public static final Codec<魔力底色> 编码=Codec.intRange(0,0xffffff).xmap(魔力底色::new,魔力底色::值);
    public 魔力底色 {
        if((值 & ~0xffffff)!=0) throw new IllegalArgumentException("魔力底色越界");
    }
    public static 魔力底色 读取(Player p) {
        return p==null?默认:p.getExistingData(模组附件.个人魔力色).orElse(默认);
    }

    /** 模型可以提供原配色。玩家指定底色后，模型、技能和持物动画取同一色样。 */
    public int 原配(int 模型色) {return equals(默认)?模型色:值;}

    /** 以原画的明暗与白芯给新色阶着色。极暗色仍留少许反光。 */
    public int 着色(int 原) {
        if(值==默认.值) return 原;
        int r=原>>16&255,g=原>>8&255,b=原&255;
        int 峰=Math.max(r,Math.max(g,b)),浅=Math.min(r,Math.min(g,b));
        int 白=Math.max(0,(浅*255-峰*88)/167);
        return 通道(16,峰,白)<<16 | 通道(8,峰,白)<<8 | 通道(0,峰,白);
    }
    private int 通道(int 移位,int 峰,int 白) {
        int 色=值>>移位&255;
        return 白+(峰-白)*Math.max(18,色)/255;
    }
}
