// 文件路径: src/main/java/com/v2t/puellamagi/kekkai/api/entry/环绕盒形态.java

package com.v2t.puellamagi.kekkai.api.entry;

import com.v2t.puellamagi.foundation.data.资源工具;
import net.minecraft.resources.ResourceLocation;

/**
 * 「外面的人看见一块空间正被异世界侵蚀」——法向<b>朝外</b>的六面盒。
 *
 * <h2>观察者在盒外</h2>
 * 这是本系统最初唯一的形态。它表达的是「旁观者视角的领域」：
 * 结界开在别处（或别人身上），你从外面看去那块空间犬牙交错地露出另一个世界，
 * 走进任意一片开着的窗，人就在里面了。
 *
 * <h2>它<b>不适合</b>什么</h2>
 * 不适合「自己给自己开」。施法者站在中心时，六张面全部背向他，
 * 一片都画不出来——这不是缺陷，而是「朝外」这个语义的必然结果：
 * 从盒子内部本来就看不见一个朝外的面。
 *
 * <p>那种用法要的是 {@link 内罩盒形态}。两者共用同一套几何，
 * 只有法向相反（见 {@link 盒形态基类}）。</p>
 *
 * <h2>为什么保留它</h2>
 * 「敌人在远处展开领域，你在外面看着它成形」是这一形态唯一能表达的画面，
 * 而那正是最有压迫感的一种演出。它也是回归基线：
 * 改形态这件事若把原有观感弄坏了，对照这一款就能立刻发现。
 */
public final class 环绕盒形态 extends 盒形态基类 {

    /** 单例。形态是无状态纯函数（见 {@code I入口形态} 的实现约定），没有理由存在第二个实例。 */
    public static final 环绕盒形态 实例 = new 环绕盒形态();

    private static final ResourceLocation ID = 资源工具.本mod("surround_box");

    private 环绕盒形态() {
    }

    @Override
    protected boolean 是否朝内() {
        return false;
    }

    @Override
    public ResourceLocation 获取ID() {
        return ID;
    }

    @Override
    public String 获取说明() {
        return "环绕盒：站在盒外，看见那块空间被异世界斑块状侵蚀，走进任一片开口即入。"
                + "站在盒内看不见（面朝外）。";
    }
}
