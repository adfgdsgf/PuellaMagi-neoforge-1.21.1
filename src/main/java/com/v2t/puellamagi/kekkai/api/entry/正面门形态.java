// 文件路径: src/main/java/com/v2t/puellamagi/kekkai/api/entry/正面门形态.java

package com.v2t.puellamagi.kekkai.api.entry;

import com.v2t.puellamagi.kekkai.api.I入口形态;
import com.v2t.puellamagi.kekkai.api.入口参数;
import com.v2t.puellamagi.kekkai.api.传送面;
import com.v2t.puellamagi.kekkai.config.结界配置;
import com.v2t.puellamagi.foundation.data.资源工具;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

import java.util.Collections;
import java.util.List;

/**
 * 「面前立着一道门」——一张矩形，法向<b>朝着你</b>，走过去就进去了。
 *
 * <h2>它解决的问题</h2>
 * 盒类形态有一个绕不开的别扭之处：结界开在施法者身上，而盒子的面离他有半边长
 * （默认 24 格）那么远。于是「看得见」与「走得到」都要先跑一段路。
 *
 * <p>门把这两件事都拉到眼前：立在面前几格，抬头就在视野正中央，往前走两步就穿过去。
 * 这是最直白的一种入口，也是「传送门」这个概念在玩家心里的默认形象。</p>
 *
 * <h2>为什么法向朝着施法者，而不是朝着门后</h2>
 * {@code 传送面#求穿越} 只在<b>法向侧 → 背侧</b>的位移上触发（单向约定）。
 * 玩家站在门的这一侧、要往门里走，那么"这一侧"就必须是法向侧。
 *
 * <p>这同时也让它<b>自动可见</b>：渲染器画的是"摄像机位于法向一侧"的面
 * （见 {@code 传送面渲染器#求可见片}）。法向朝着施法者，于是他一睁眼就看得见——
 * 不需要任何额外的"要不要画背面"的判断。可见性与可穿越性同源于法向这一个量。</p>
 *
 * <h2>为什么不切片</h2>
 * 侵蚀的意义是"异世界一片片渗进来"，那是描述一个<b>大范围</b>被替换的过程。
 * 一道两格宽的门被啃得残缺没有观感收益，反而有害：切片会让门上出现空洞，
 * 而空洞处是穿不过去的，表现为"门就在眼前却走不进去，要左右挪一挪才行"。
 *
 * <p>故本形态忽略 {@link 入口参数#侵蚀()}。这正是把"切不切片"下放给形态的理由——
 * 它不是全局策略，而是每种入口自己的事。</p>
 *
 * <h2>朝向只有四档，而门是贴着方向摆的</h2>
 * 朝向来自 {@code 结界朝向#由视角}，已吸附到四个基本方向。故门永远轴对齐，
 * 最多与视线差 45°。这个偏差对"门在我正前方"的观感无碍（见 {@code 结界朝向} 的说明），
 * 而换来的是门的两轴天然互相垂直——那是 {@code 传送面#求穿越} 的前置条件。
 */
public final class 正面门形态 implements I入口形态 {

    /** 单例：形态无状态（{@code I入口形态} 要求纯函数），没有理由存在第二个实例。 */
    public static final 正面门形态 实例 = new 正面门形态();

    private static final ResourceLocation ID = 资源工具.本mod("front_door");

    private 正面门形态() {
    }

    @Override
    public ResourceLocation 获取ID() {
        return ID;
    }

    @Override
    public String 获取说明() {
        return "面前立着一道门，抬头就能看见，走进去即入场";
    }

    /**
     * 摆一张门。
     *
     * <p>返回单元素列表而不是"一个可空的面"：调用方（管理器判穿越、渲染器画面）
     * 统一按列表处理，多一条 null 分支就多一处可能漏判的地方。
     * 阶段不允许时返回空列表，与"侵蚀还没开到这里"是同一种表达。</p>
     */
    @Override
    public List<传送面> 组装面(入口参数 参数) {
        boolean 可穿越 = 参数.可穿越();
        boolean 可透视 = 参数.可透视();
        if (!可穿越 && !可透视) {
            // 既进不去也看不见，等于没有门。提前返回省掉几次向量运算，
            // 更要紧的是让"闭合后门就不存在"这件事在代码上显式可见。
            return Collections.emptyList();
        }

        Direction 朝向 = 参数.朝向();
        double 宽 = 结界配置.获取门宽();
        double 高 = 结界配置.获取门高();
        double 距离 = 结界配置.获取门距();

        // 朝向的水平单位向量。用 getStepX/Z 而不是自己按枚举写 switch：
        // 那是原版对"这个方向指向哪"的唯一定义，自己写一遍迟早与它差一个符号，
        // 而症状是门开在身后。
        Vec3 前 = new Vec3(朝向.getStepX(), 0.0D, 朝向.getStepZ());

        // 门面的横轴 = 前方向绕 Y 转 90°。取 (-z, 0, x)：
        // 这样 横轴 × 竖轴(+Y) = 前，即法向指向"门的这一侧"，也就是施法者所在的一侧。
        //
        // 为什么必须是这个方向而不是反过来：法向决定单向性（见类注释）。
        // 若取成 (z, 0, -x)，法向就指向门后，于是玩家从这一侧走过去
        // 属于"背侧→法向侧"，不触发穿越——门看得见、走不进，
        // 且这种错误在几何上完全对称，肉眼查不出来。
        Vec3 横轴 = new Vec3(-前.z, 0.0D, 前.x).scale(宽);
        Vec3 竖轴 = new Vec3(0.0D, 高, 0.0D);

        // 门的立足点：施法点朝前若干格。
        //
        // 宿主中心是<b>脚底</b>（见 入口参数 的字段说明），故这里不加任何 Y 偏移，
        // 门就正好从地面长起来。若把它当成眼睛高度，门会浮在半空，
        // 下沿离地一米五——那时人走过去会从门下钻过而不触发。
        Vec3 门底中点 = 参数.宿主中心().add(前.scale(距离));

        // 原点取"左下角"：矩形由 原点 + 横轴 + 竖轴 张成（见 传送面 的约定），
        // 故要让门以视线为中心，原点须往横轴反方向退半个宽度。
        Vec3 原点 = 门底中点.subtract(横轴.scale(0.5D));

        return List.of(new 传送面(
                参数.宿主维度(), 原点, 横轴, 竖轴,
                参数.结界维度(), 参数.求偏移(), 可穿越, 可透视));
    }
}
