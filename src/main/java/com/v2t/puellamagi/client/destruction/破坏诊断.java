// 文件路径: src/main/java/com/v2t/puellamagi/client/destruction/破坏诊断.java

package com.v2t.puellamagi.client.destruction;

import com.v2t.puellamagi.api.destruction.破坏切面;
import com.v2t.puellamagi.api.destruction.残缺数据;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * 破坏诊断——把"这一刀和这具身体的几何关系"量出来（客户端，只读观察者）
 *
 * 为什么需要它（阶段4判定的前置）：
 * 肢体破坏的后果判定（斩首/断肢/重创）反复卡在"规则怎么定"上，而讨论里没有一个数字
 * 来自真实的一刀——全是纸上推演。本类不做任何判定，只把切割那一刻的【客观量】算出来，
 * 交给 {@link 破坏诊断渲染器} 画成线与数字。规则应当从真实数据里归纳，而不是先演绎再挨反例。
 *
 * 数据来源【全部是现成的】，本类不新增任何存储、不新增任何网络包（单一真相）：
 * - 切面几何 ← {@link 残缺客户端缓存}（服务端同步来的镜像）
 * - 身体参照 ← 实体自身（碰撞箱、眼高、导航类型）
 *
 * 刻意不输出的东西：任何"是否致死/是否断腿"的结论。那正是还不知道怎么算的东西，
 * 若在这里先给个结论，观测就被自己的假设污染了。
 */
public final class 破坏诊断 {
    private 破坏诊断() {}

    /** 诊断可视化开关（客户端本地状态，由客户端命令切换）。 */
    private static boolean 开启 = false;

    /** 分析半径（格）：只诊断附近实体，避免整屏刷线。 */
    private static final double 分析半径 = 32.0;

    /** 平面与中轴"几乎平行"的判定容差（有符号距离之差）。 */
    private static final double 平行容差 = 1.0e-4;

    public static boolean 是否开启() {
        return 开启;
    }

    /** 切换开关，返回切换后的状态。 */
    public static boolean 切换() {
        开启 = !开启;
        return 开启;
    }

    /**
     * 一具身体的参照系（全部取自实体自身的声明，与模型无关、与语言无关、免疫混淆）。
     *
     * @param 实体     被诊断的生物
     * @param 眼高     {@code getEyeHeight()}——它从哪里感知世界
     * @param 盒宽     碰撞箱宽
     * @param 盒高     碰撞箱高
     * @param 导航类型 寻路器的类名（地面/飞行/水陆/攀墙），Mod 作者必须选一个，故是可靠信号
     */
    public record 身体参照(LivingEntity 实体, double 眼高, double 盒宽, double 盒高, String 导航类型) {

        /** 中轴线段：脚底中心 → 眼睛点（本地空间；绕 Y 旋转不变，故与偏航无关）。 */
        public Vec3 轴顶() {
            return new Vec3(0.0, 眼高, 0.0);
        }
    }

    /**
     * 一条切面相对这具身体的几何事实。
     *
     * @param 切面           原始切面（存储空间几何）
     * @param 法线与竖轴夹角 度。0°=刀面水平（横切/腰斩型），90°=刀面竖直（纵劈型）
     * @param 轴交高度       平面与中轴的交点高度（格，自脚底起）；平面平行于中轴时为 null
     * @param 轴交比例       轴交高度 / 眼高。0=脚底，1=眼睛；可超出 [0,1]（切在眼睛之上）
     * @param 平面到轴距离   平面到中轴线段的最近距离（格）。穿轴时为 0
     * @param 是否含轴       中轴两端到平面的距离都≈0 —— 平面把整条中轴纵向剖开
     * @param 覆盖盒体积     切面覆盖盒体积（格³），与碰撞箱体积对比可看出这一刀扫了多大范围
     * @param 覆盖占碰撞箱   覆盖盒体积 / 碰撞箱体积
     */
    public record 切面事实(破坏切面 切面,
                          double 法线与竖轴夹角,
                          Double 轴交高度,
                          double 轴交比例,
                          double 平面到轴距离,
                          boolean 是否含轴,
                          double 覆盖盒体积,
                          double 覆盖占碰撞箱) {}

    /**
     * 收集附近所有"身上有破坏"的生物（供世界可视化逐个画线）。
     *
     * @return 有破坏数据的生物列表；诊断关闭或无目标时为空
     */
    public static List<LivingEntity> 收集诊断目标() {
        List<LivingEntity> 结果 = new ArrayList<>();
        Minecraft mc = Minecraft.getInstance();
        if (!开启 || mc.level == null || mc.player == null) {
            return 结果;
        }
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof LivingEntity 生物)) {
                continue;
            }
            if (e.distanceToSqr(mc.player) > 分析半径 * 分析半径) {
                continue;
            }
            残缺数据 数据 = 残缺客户端缓存.获取(e.getId());
            if (数据 != null && !数据.是否为空()) {
                结果.add(生物);
            }
        }
        return 结果;
    }

    /**
     * 收集附近全部生物（身体地图可视化用：未受伤的也要能看见自己的区域划分）。
     *
     * @return 附近生物列表；诊断关闭时为空
     */
    public static List<LivingEntity> 收集地图目标() {
        List<LivingEntity> 结果 = new ArrayList<>();
        Minecraft mc = Minecraft.getInstance();
        if (!开启 || mc.level == null || mc.player == null) {
            return 结果;
        }
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof LivingEntity 生物 && e != mc.player
                    && e.distanceToSqr(mc.player) <= 分析半径 * 分析半径) {
                结果.add(生物);
            }
        }
        return 结果;
    }

    /** 附近最近的诊断目标（HUD 只显示一个，避免刷屏）。 */
    public static LivingEntity 最近目标() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return null;
        }
        LivingEntity 最近 = null;
        double 最近距离 = Double.MAX_VALUE;
        for (LivingEntity 生物 : 收集地图目标()) {
            double d = 生物.distanceToSqr(mc.player);
            if (d < 最近距离) {
                最近距离 = d;
                最近 = 生物;
            }
        }
        return 最近;
    }

    /** 读出一具身体的参照系。 */
    public static 身体参照 读参照(LivingEntity 实体) {
        // 导航类型按【类名】读：Forge 1.17+ 不混淆类名，故这是生产环境也可靠的语义信号，
        // 且与部件命名语言无关（作者用日文/拼音命名骨骼也不影响它选了哪种寻路器）。
        String 导航 = (实体 instanceof Mob 生物 && 生物.getNavigation() != null)
                ? 生物.getNavigation().getClass().getSimpleName()
                : "无（非 Mob）";
        return new 身体参照(实体, 实体.getEyeHeight(), 实体.getBbWidth(), 实体.getBbHeight(), 导航);
    }

    /**
     * 把该实体身上每条切面相对身体的几何关系算出来。
     *
     * @param 参照 身体参照系
     * @return 逐切面事实（顺序与切面列表一致）
     */
    public static List<切面事实> 分析(身体参照 参照) {
        List<切面事实> 结果 = new ArrayList<>();
        残缺数据 数据 = 残缺客户端缓存.获取(参照.实体().getId());
        if (数据 == null) {
            return 结果;
        }
        double 碰撞箱体积 = 参照.盒宽() * 参照.盒宽() * 参照.盒高();

        for (破坏切面 切面 : 数据.获取所有切面()) {
            Vec3 n = 切面.本地平面法线();

            // 中轴两端到平面的有符号距离（中轴在本地空间竖直、过原点，故与偏航无关）。
            double d脚 = 切面.有符号距离(Vec3.ZERO);
            double d眼 = 切面.有符号距离(参照.轴顶());

            Double 轴交高度 = null;
            double 平面到轴距离;
            if (Math.abs(d脚 - d眼) < 平行容差) {
                // 平面平行于中轴：不相交，距离恒定。
                平面到轴距离 = Math.abs(d脚);
            } else if (d脚 * d眼 <= 0.0) {
                // 一端在保留侧、一端在丢弃侧 → 平面横穿中轴。
                轴交高度 = 参照.眼高() * (d脚 / (d脚 - d眼));
                平面到轴距离 = 0.0;
            } else {
                平面到轴距离 = Math.min(Math.abs(d脚), Math.abs(d眼));
            }

            boolean 含轴 = Math.abs(d脚) < 平行容差 * 100 && Math.abs(d眼) < 平行容差 * 100;
            double 夹角 = Math.toDegrees(Math.acos(Math.min(1.0, Math.abs(n.y))));

            AABB 覆盖 = 切面.本地覆盖();
            double 覆盖体积 = (覆盖.maxX - 覆盖.minX) * (覆盖.maxY - 覆盖.minY) * (覆盖.maxZ - 覆盖.minZ);

            结果.add(new 切面事实(
                    切面,
                    夹角,
                    轴交高度,
                    轴交高度 == null ? Double.NaN : 轴交高度 / Math.max(1.0e-6, 参照.眼高()),
                    平面到轴距离,
                    含轴,
                    覆盖体积,
                    碰撞箱体积 > 1.0e-9 ? 覆盖体积 / 碰撞箱体积 : Double.NaN));
        }
        return 结果;
    }
}
