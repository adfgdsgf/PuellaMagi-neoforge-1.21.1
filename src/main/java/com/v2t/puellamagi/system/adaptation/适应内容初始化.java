package com.v2t.puellamagi.system.adaptation;

import com.v2t.puellamagi.PuellaMagi;
import com.v2t.puellamagi.api.adaptation.I适应内容;
import com.v2t.puellamagi.system.adaptation.content.darkness.黑暗适应内容;
import com.v2t.puellamagi.system.adaptation.content.survival.生存适应内容;
import com.v2t.puellamagi.system.adaptation.content.explosion.爆炸适应内容;
import com.v2t.puellamagi.system.adaptation.content.fire.火焰适应内容;

/** 内置适应内容的统一注册入口。 */
public final class 适应内容初始化 {
    private 适应内容初始化() {}

    public static void 注册内置() {
        注册(new 生存适应内容());
        注册(new 火焰适应内容());
        注册(new 爆炸适应内容());
        注册(new 黑暗适应内容());
    }

    private static void 注册(I适应内容 内容) {
        if (适应内容注册表.是否已注册(内容.获取现象ID())) return;
        适应内容注册表.注册(内容);
        PuellaMagi.LOGGER.info("适应内容注册完成: {}", 内容.获取现象ID());
    }
}
