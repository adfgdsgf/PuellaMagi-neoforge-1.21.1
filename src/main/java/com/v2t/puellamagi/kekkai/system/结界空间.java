// 文件路径: src/main/java/com/v2t/puellamagi/kekkai/system/结界空间.java

package com.v2t.puellamagi.kekkai.system;

import com.v2t.puellamagi.kekkai.api.结界朝向;
import com.v2t.puellamagi.kekkai.api.结界模板;
import com.v2t.puellamagi.kekkai.config.结界配置;
import com.v2t.puellamagi.kekkai.content.结界模板注册表;
import com.v2t.puellamagi.kekkai.结界常量;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * 一块<b>地方</b>：结界维度里的某一格，以及那一格永久成立的全部事实。
 *
 * <h2>它与 {@code 结界实例} 的分界（本次重构的核心）</h2>
 * 这两个概念曾经是<b>同一个类</b>，而那是一个只在一半情况下暴露的错误：
 *
 * <table border="1">
 *   <caption>空间与展开是两件事</caption>
 *   <tr><th></th><th>本类（空间）</th><th>{@code 结界实例}（一次展开）</th></tr>
 *   <tr><td>是什么</td><td>一个<b>地方</b></td><td>一次<b>事件</b></td></tr>
 *   <tr><td>存续</td><td>格号一经分配即永久</td><td>展开 → 收束，几十秒</td></tr>
 *   <tr><td>持有</td><td>格号、维度、款式、朝向、盒尺寸、上次退出状态</td>
 *       <td>ID、拥有者、宿主中心、阶段、成员表</td></tr>
 *   <tr><td>数量关系</td><td colspan="2">一个空间可先后被<b>多次</b>展开显现</td></tr>
 * </table>
 *
 * <p>为什么这个错误能藏那么久：对{@linkplain com.v2t.puellamagi.kekkai.api.结界重置策略#每次重置
 * 战斗款}来说，每次展开都要一个全新格号，于是空间与事件<b>一对一</b>，
 * 把两者合成一个类毫无破绽。分歧只出现在{@linkplain
 * com.v2t.puellamagi.kekkai.api.结界重置策略#保留状态 驻留款}上——口袋空间是一个
 * 持久存在的地方，而"开门进去"是一次事件，一个地方对应多次事件。</p>
 *
 * <h2>合并进来的两张旧表</h2>
 * 本类的字段不是新造的，而是把原先散在三处的同一份事实收拢：
 * <ul>
 *   <li>旧 {@code 结界格册}：{@code 格号 → 模板 + 朝向}，供区块生成器在工作线程上查</li>
 *   <li>旧 {@code 结界世界数据.驻留册}：{@code (拥有者,款式) → 格号 + 退出状态}</li>
 *   <li>旧 {@code 结界实例} 上的 {@code 格号 / 模板ID / 朝向 / 半边长 / 竖直循环}——<b>副本</b></li>
 * </ul>
 *
 * <p>三份描述同一块地方，而其中两处是被迫拆出去的（一处为线程，一处为寿命），
 * 第三处是纯粹的重复。收成一处之后，"这一格是什么"只有一个答主。</p>
 *
 * <h2>半边长为什么必须在这里，而不在展开事件上</h2>
 * 这是旧结构的一个<b>可实测缺陷</b>：半边长决定鬼打墙的循环周期
 * （见 {@code 面组装器#组装循环面}），而它原先由每次展开各自接收。
 * 于是驻留款第一次用 40 展开、在 35 格处搭了东西，第二次若用 24 展开，
 * 循环面就收到了 24 格处——地形还在，但<b>永远走不到</b>。
 *
 * <p>盒尺寸是"这块地方有多大"，属于地方；宿主中心是"这次开在哪"，属于事件。
 * 分清之后那种失配无法被表达。</p>
 *
 * <h2>可变的只有退出状态</h2>
 * 其余全部 final。格号、维度、款式、朝向、尺寸一经确定即是<b>已生成地形的既成事实</b>：
 * 改它们不会让地形跟着变，只会让描述与地形不符，而那种不符表现为
 * "同一片地里出现两种风格的接缝"或"人落在实心方块里"，且无法自愈。
 *
 * <p>要换款式或尺寸只能换一块地方（对战斗款而言那本来就是每次都做的事）。</p>
 */
public final class 结界空间 {

    // ==================== 身份（永久事实） ====================

    /**
     * 这块地方在结界维度里的格号。
     *
     * <p>同时是本对象在空间表里的键。单调递增、绝不回收
     * （理由见 {@code 结界区域分配器} 的类注释）。</p>
     */
    private final long 格号;

    /**
     * 这块地方开在哪个结界维度。
     *
     * <p>与格号一起才能定位一块空间：格号只是维度内的编号，
     * 两个不同结界维度里的 0 号格是两块互不相干的地方。</p>
     */
    private final ResourceKey<Level> 结界维度;

    /** 这块地方按哪个款式生成（内容、入口形态、可挖性都从模板取）。 */
    private final ResourceLocation 模板ID;

    /** 内容的正面朝哪（已规整为水平方向）。 */
    private final Direction 朝向;

    // ==================== 几何（永久事实） ====================

    /**
     * 盒的<b>半边长</b>：既是外侧窗口盒的尺寸，也是内侧鬼打墙的半周期。
     *
     * <p>属于空间而非展开事件——理由见类注释「半边长为什么必须在这里」。</p>
     */
    private final double 半边长;

    /** 上下两面是否也参与循环（同属几何，故同属空间）。 */
    private final boolean 竖直循环;

    // ==================== 上次离开时的状态（唯一可变部分） ====================

    /**
     * 上次离开这里时人站在哪（本维度坐标）；从未来过则为 {@code null}。
     *
     * <p>用 {@code null} 而不是坐标哨兵：结界维度里 {@code (0,0,0)} 是
     * <b>合法且常见</b>的位置（0 号格中心附近），拿它表示"没记录"
     * 会让第一格的主人永远被当成新人。</p>
     *
     * <p>只有驻留款会写这个字段（见 {@link #记录退出}）。</p>
     */
    @Nullable
    private Vec3 退出位置;

    /** 上次离开时的水平视角；{@link #退出位置} 为 null 时无意义。 */
    private float 退出朝向;

    // ==================== 构造 ====================

    private 结界空间(long 格号,
                     ResourceKey<Level> 结界维度,
                     ResourceLocation 模板ID,
                     Direction 朝向,
                     double 半边长,
                     boolean 竖直循环,
                     @Nullable Vec3 退出位置,
                     float 退出朝向) {
        this.格号 = 格号;
        this.结界维度 = 结界维度;
        this.模板ID = 模板ID;
        this.朝向 = 朝向;
        this.半边长 = 半边长;
        this.竖直循环 = 竖直循环;
        this.退出位置 = 退出位置;
        this.退出朝向 = 退出朝向;
    }

    /**
     * 开辟一块新地方。
     *
     * <p>几何参数在<b>此处</b>定稿：半边长过一遍
     * {@link 结界配置#夹紧半边长}，朝向规整为水平。于是空间一旦建成，
     * 它的几何就是自洽的，下游（面组装、区块预推、落点）不必再校验。</p>
     *
     * <p>只由 {@code 结界世界数据} 调用——格号来自那里的单调计数器，
     * 而"谁能开辟新空间"必须只有一处，否则会出现两块地方共用一个格号。</p>
     *
     * @param 请求半边长 传非正数表示"用款式的默认值"
     * @param 请求竖直循环 {@code null} 表示"用款式的默认值"
     */
    static 结界空间 开辟(long 格号,
                        结界模板 模板,
                        @Nullable Direction 朝向,
                        double 请求半边长,
                        @Nullable Boolean 请求竖直循环) {
        double 半边长 = 结界配置.夹紧半边长(
                请求半边长 > 0.0D ? 请求半边长 : 模板.默认半边长());
        return new 结界空间(
                格号,
                模板.求结界维度(),
                模板.ID(),
                规整朝向(朝向),
                半边长,
                请求竖直循环 != null ? 请求竖直循环 : 模板.默认竖直循环(),
                null,
                0.0F);
    }

    /**
     * 把任意朝向规整成水平方向。
     *
     * <p>在<b>入口</b>处做一次，于是本类的朝向字段恒为水平，下游（区块生成、
     * 旋转换算）都不必再判。竖直朝向在旋转语义里无意义（见 {@code 结界朝向#求旋转}）。</p>
     */
    private static Direction 规整朝向(@Nullable Direction 朝向) {
        if (朝向 == null || 朝向.getAxis().isVertical()) {
            return 结界朝向.标准正面;
        }
        return 朝向;
    }

    // ==================== 查询 ====================

    public long 获取格号() {
        return 格号;
    }

    public ResourceKey<Level> 获取结界维度() {
        return 结界维度;
    }

    public ResourceLocation 获取模板ID() {
        return 模板ID;
    }

    /**
     * 这块地方的款式。
     *
     * <p>现查注册表而不是存模板引用：模板对象在模组重载后可能换成新的
     * （数值改了）。存引用会让老空间继续用旧数值，那是一种
     * 「改了配置却只对新空间生效」的隐形不一致。查表带兜底，故恒非 null。</p>
     */
    public 结界模板 获取模板() {
        return 结界模板注册表.获取或默认(模板ID);
    }

    public Direction 获取朝向() {
        return 朝向;
    }

    public double 获取半边长() {
        return 半边长;
    }

    public boolean 是否竖直循环() {
        return 竖直循环;
    }

    /**
     * 这块地方的中心坐标。
     *
     * <p>由格号现算而不是存字段：算法（格间距、每行格数、基准 Y）住在
     * {@code 结界区域分配器} 里，存副本就意味着"同一个格号在两处算出不同坐标"
     * 成为可能，而那种错位表现为"人被送进空白空间"。</p>
     */
    public Vec3 求中心() {
        return 结界区域分配器.求格中心(格号);
    }

    /** 是否驻留款（转发给款式的重置策略，本类不重复判断）。 */
    public boolean 是否驻留() {
        return 获取模板().是否驻留();
    }

    /** 上次离开时的位置；从未来过时返回 {@code null}。 */
    @Nullable
    public Vec3 获取退出位置() {
        return 退出位置;
    }

    public float 获取退出朝向() {
        return 退出朝向;
    }

    // ==================== 变更 ====================

    /**
     * 记下这次离开时人站在哪、朝哪，供下次进来时复位。
     *
     * <p>只对驻留款有意义，但本方法<b>不自行判断</b>款式——调用方
     * （{@code 结界管理器#记录驻留退出}）已经按重置策略过滤过，
     * 在这里再判一次就是同一条规则的第二个副本。</p>
     */
    public void 记录退出(Vec3 位置, float 朝向) {
        this.退出位置 = 位置;
        this.退出朝向 = 朝向;
    }

    /**
     * 忘掉退出记录——{@code reset} 弃用这块地方时用。
     *
     * <p>弃用的实质是把这块地方从空间表里摘掉，本方法用于"摘掉之前先清干净"
     * 的场景（例如将来支持"原地重置"而不换格）。</p>
     */
    public void 清除退出记录() {
        this.退出位置 = null;
        this.退出朝向 = 0.0F;
    }

    // ==================== 持久化 ====================

    /**
     * 写入 NBT。
     *
     * <p>键名全部来自 {@code 结界常量}：改键名等于弃档，故必须只有一处可改。</p>
     */
    public CompoundTag 写入NBT() {
        CompoundTag tag = new CompoundTag();
        tag.putLong(结界常量.NBT_格号, 格号);
        tag.putString(结界常量.NBT_结界维度, 结界维度.location().toString());
        tag.putString(结界常量.NBT_模板, 模板ID.toString());
        tag.putString(结界常量.NBT_朝向, 朝向.getSerializedName());
        tag.putDouble(结界常量.NBT_半边长, 半边长);
        tag.putBoolean(结界常量.NBT_竖直循环, 竖直循环);

        // 存在标志而不是坐标哨兵（理由见 退出位置 字段注释）
        tag.putBoolean(结界常量.NBT_有退出位置, 退出位置 != null);
        if (退出位置 != null) {
            tag.putDouble(结界常量.NBT_退出X, 退出位置.x);
            tag.putDouble(结界常量.NBT_退出Y, 退出位置.y);
            tag.putDouble(结界常量.NBT_退出Z, 退出位置.z);
            tag.putFloat(结界常量.NBT_退出朝向, 退出朝向);
        }
        return tag;
    }

    /**
     * 从 NBT 还原。
     *
     * <p>缺少维度或款式时返回 {@code null}，调用方跳过该条——一块地方
     * 若不知道自己在哪个维度、长什么样，它描述不了任何东西，
     * 留着只会让区块生成器按兜底款式在那片已有地形上补出接缝。</p>
     *
     * <p>半边长仍过一遍夹紧：存档里的值可能来自"当时格间距更大"的配置，
     * 直接采信会让相邻两块地方的空间重叠。</p>
     */
    @Nullable
    public static 结界空间 从NBT读取(CompoundTag tag) {
        ResourceLocation 维度ID = ResourceLocation.tryParse(
                tag.getString(结界常量.NBT_结界维度));
        if (维度ID == null) {
            return null;
        }
        ResourceLocation 模板ID = ResourceLocation.tryParse(
                tag.getString(结界常量.NBT_模板));
        if (模板ID == null) {
            return null;
        }

        Vec3 退出 = null;
        float 退出朝向 = 0.0F;
        if (tag.getBoolean(结界常量.NBT_有退出位置)) {
            退出 = new Vec3(
                    tag.getDouble(结界常量.NBT_退出X),
                    tag.getDouble(结界常量.NBT_退出Y),
                    tag.getDouble(结界常量.NBT_退出Z));
            退出朝向 = tag.getFloat(结界常量.NBT_退出朝向);
        }

        return new 结界空间(
                tag.getLong(结界常量.NBT_格号),
                ResourceKey.create(Registries.DIMENSION, 维度ID),
                模板ID,
                规整朝向(Direction.byName(tag.getString(结界常量.NBT_朝向))),
                结界配置.夹紧半边长(tag.getDouble(结界常量.NBT_半边长)),
                tag.getBoolean(结界常量.NBT_竖直循环),
                退出,
                退出朝向);
    }

    @Override
    public String toString() {
        return "结界空间{格号=" + 格号
                + ", 维度=" + 结界维度.location()
                + ", 模板=" + 模板ID
                + ", 朝向=" + 朝向
                + ", 半边长=" + 半边长
                + ", 竖直循环=" + 竖直循环
                + ", 有退出记录=" + (退出位置 != null) + "}";
    }
}
