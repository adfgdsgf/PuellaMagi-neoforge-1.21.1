// 文件路径: src/main/java/com/v2t/puellamagi/kekkai/api/entry/内罩盒形态.java

package com.v2t.puellamagi.kekkai.api.entry;

import com.v2t.puellamagi.foundation.data.资源工具;
import net.minecraft.resources.ResourceLocation;

/**
 * 「领域展开」——法向<b>朝内</b>的六面盒，罩在施法者自己身上。
 *
 * <h2>观察者在盒内，这正是它存在的理由</h2>
 * 施法者原地展开，四周（含头顶脚下）由近及远被异世界一片片替换掉。
 * 他<b>不需要移动</b>就看得见，因为面的法向朝着他。
 *
 * <p>这一款是为了修正一个具体的设计错误而加的：早先系统里只有
 * {@link 环绕盒形态}，于是「自己给自己开领域」时六面全背向，一片都画不出来。
 * 当时的表面症状是「窗口没渲染」，真正的原因是<b>形态只有一种</b>。
 * 详见 {@code I入口形态} 的类注释。</p>
 *
 * <h2>穿越方向随之反转，而这恰好是对的</h2>
 * 法向朝内意味着「从盒内向外走」才触发（{@code 传送面#求穿越} 只在
 * 法向侧→背侧时生效）。对领域展开来说这正合语义：
 * 你被罩住了，往任何方向走出去都是进入那个世界。
 *
 * <p>反过来说，外面的人<b>看不见也走不进</b>这种领域——他在面的背侧。
 * 这不是遗漏：「领域是施法者一个人的空间」本就该如此，
 * 想让外人也能进就该用环绕盒。两种诉求由两种形态分别表达，
 * 而不是在一种形态里加开关。</p>
 *
 * <h2>侵蚀在这里的观感</h2>
 * 与环绕盒共用同一张图样，但因为观察者在内部，看到的是
 * 「异世界从四面八方渗进来、缺口越来越大」，而不是「一个立方体被啃食」。
 * 同一份数据，两种截然不同的画面——这是形态分层带来的直接收益。
 */
public final class 内罩盒形态 extends 盒形态基类 {

    /** 单例（理由同 {@code 环绕盒形态}）。 */
    public static final 内罩盒形态 实例 = new 内罩盒形态();

    private static final ResourceLocation ID = 资源工具.本mod("enclosing_box");

    private 内罩盒形态() {
    }

    @Override
    protected boolean 是否朝内() {
        return true;
    }

    @Override
    public ResourceLocation 获取ID() {
        return ID;
    }

    @Override
    public String 获取说明() {
        return "内罩盒（领域展开）：原地罩在自己身上，四周被异世界渗透，"
                + "不必移动即可看见；朝任意方向走出去即入。外面的人看不见。";
    }
}
