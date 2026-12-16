// 文件路径: src/main/java/com/v2t/puellamagi/system/slash/斩击波实体.java

package com.v2t.puellamagi.system.ability.slash;

import com.v2t.puellamagi.PuellaMagi;
import com.v2t.puellamagi.core.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 斩击波实体（飞行的斩击检测载体）——单道薄片波 + 动态有效区间
 *
 * ★ 设计定位：这是"特效/检测载体"，不是生物 ★
 * 刻意继承 {@link Projectile}（投射物基类）而非 LivingEntity，原因：
 * - 投射物从根上就没有血量/护甲/生物类别，
 *   血量显示类、生物雷达类信息模组扫描的是 LivingEntity，扫不到本实体。
 * - 再叠加 isPickable/isAttackable/不存盘 等约束，确保它在玩家和其他mod眼里
 *   就是一道"飞过去的效果"，而非可交互的怪物。
 *
 * ★ 几何收敛：形状只问 {@link 斩击体积} ★
 * 本实体不再各自持有"横向单位/半厚/半高"等散落的几何字段，
 * 而是持有唯一的 {@link 斩击体积}。撞墙采样、目标横向投影、粗筛盒、
 * 切口角点、薄轴/前进轴方向，全部向体积查询。
 * 因此"改斩击形状"只改 {@link 斩击体积} 一处，本实体与下游零改动（零硬编码）。
 *
 * ★ 动态部分：波有效区间 ★
 * 这是一道有延展宽度的薄片剑气，自身携带 {@link 波有效区间}——记录"当前还剩哪几段延展有效"。
 * 飞行途中：
 * - 命中"切不断"的目标：把该目标占据的延展范围从有效区间里挖掉（那段失效）。
 * - 撞到实心方块（墙）：沿延展轴采样，把被墙挡住的那几段挖掉。
 * 此后这道波的一切派生行为——伤害、切口裁切、特效——全部只看有效区间：
 * 有效段内正常切/伤/显示，洞段什么都不发生。全自动，无任何分段特例（零硬编码）。
 * 当有效区间被挖空（全失效）时，整道波消失。
 *
 * 坐标系：
 * - 延展轴（=体积.获取延展轴，世界空间），有效区间的一维坐标即沿此方向、以波中心为原点。
 * - 平面点（波中心）为世界空间，随飞行平移；命中瞬间由 {@link 命中结算器} 换算到目标本地空间。
 */
public class 斩击波实体 extends Projectile {

    // ==================== 几何（唯一真相 = 斩击体积） ====================

    /** 斩击的立体形状（角度楔形）。几何唯一真相，飞行中不变。 */
    private 斩击体积 体积 = new 斩击体积(
            Vec3.ZERO, new Vec3(1, 0, 0), new Vec3(0, 0, 1), new Vec3(0, 1, 0),
            Math.toRadians(15), 0.5, 0.5);

    /** 切割平面上一点（=波中心，世界空间，随实体移动而平移）。这是几何里唯一会变的量。 */
    private Vec3 平面点世界 = Vec3.ZERO;

    // ==================== 动态状态 ====================

    /**
     * 当前有效的延展区间（唯一几何真相的动态部分）——工作在【角度比例空间】[-1,1]。
     * 满幅 1.0 表示整道楔形从左边缘(-1)到右边缘(+1)都有效；挖洞即在此比例空间里抠掉某段。
     * 用比例而非世界格：楔形半宽随距离变化，而比例与距离无关，挖洞/求交最干净。
     */
    private 波有效区间 有效区间 = new 波有效区间(1.0);

    /** 每 tick 飞行速度（格/tick）。 */
    private double 速度 = 2.0;

    /** 命中目标时结算的斩击伤害（服务端权威，由斩击管理器计算后传入）。 */
    private float 伤害 = 1.0f;

    /** 剩余可飞行 tick（射程 / 速度 推算，飞满即移除）。 */
    private int 剩余飞行tick = 32;

    /** 本波已命中过的实体ID集合，避免重复结算。 */
    private final Set<Integer> 已命中 = new HashSet<>();

    /** 撞墙延展采样步长（格）：沿延展轴每隔此距离采样一个点判断是否撞墙。 */
    private static final double 撞墙采样步长 = 0.5;

    /**
     * 命中检测采样步长（格）：每 tick 沿飞行方向按此步长分段检测再推进。
     * 波每 tick 飞行数格，若只在落脚点检测，两落点之间会留下检测死区
     * （目标恰好站在两采样点之间 → 整刀落空、毫无反馈）。分段检测消灭死区。
     */
    private static final double 检测采样步长 = 0.5;

    // ==================== 构造 ====================

    /**
     * 注册用构造（EntityType.Builder 需要 (EntityType, Level)）。
     */
    public 斩击波实体(EntityType<? extends 斩击波实体> type, Level level) {
        super(type, level);
        this.noPhysics = true;   // 不与方块发生物理碰撞（斩击波穿行，撞墙逻辑自管）
        this.noCulling = true;   // 即使碰撞箱小也不被剔除（保证检测稳定）
    }

    /**
     * 业务构造：由斩击管理器在服务端生成时调用。
     *
     * 几何由调用方构造好 {@link 斩击体积} 一次性传入，本实体只持有、不重算。
     *
     * @param level   世界
     * @param 拥有者   发起斩击的玩家（用于伤害归属与可见性白名单）
     * @param 起点     斩击波起始位置（世界空间，波中心）
     * @param 体积     斩击立体形状（唯一几何真相）
     * @param 速度     每tick飞行格数
     * @param 射程     最大飞行距离（格）
     * @param 伤害     命中目标时结算的斩击伤害
     */
    public 斩击波实体(Level level, LivingEntity 拥有者, Vec3 起点,
                      斩击体积 体积, double 速度, double 射程, float 伤害) {
        this(ModEntities.SLASH_WAVE.get(), level);
        this.setOwner(拥有者);
        this.setPos(起点.x, 起点.y, 起点.z);
        this.体积 = 体积;
        this.平面点世界 = 起点;
        // 有效区间工作在角度比例空间：满幅 [-1, 1]。
        this.有效区间 = new 波有效区间(1.0);
        this.速度 = 速度;
        this.伤害 = 伤害;
        this.剩余飞行tick = Math.max(1, (int) Math.ceil(射程 / Math.max(0.01, 速度)));
    }

    // ==================== Projectile 必需实现 ====================

    @Override
    protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
        // 斩击波不需要默认 SynchedEntityData：判定在服务端，
        // 视觉（后续）走专门的同步与可见性方案。
    }

    // ==================== 每 tick 飞行 + 检测 ====================

    @Override
    public void tick() {
        super.tick();

        // 客户端不做判定（服务端权威）。
        if (this.level().isClientSide) {
            推进位置(速度);
            return;
        }

        // 服务端：按 检测采样步长 分段"检测→推进"，保证飞行全程无检测死区
        // （先检测后推进的约定保留：起步那一帧贴脸的目标在第一步就被查到）。
        for (double 已推进 = 0.0; 已推进 < 速度; 已推进 += 检测采样步长) {
            检测并结算();
            推进位置(检测采样步长);
        }
        撞墙采样挖洞();

        // 有效区间被挖空 → 整道波消失。
        if (有效区间.是否全空()) {
            this.discard();
            return;
        }

        // 飞行寿命递减，飞满射程即移除。
        if (--剩余飞行tick <= 0) {
            this.discard();
        }
    }

    /**
     * 按前进轴推进实体位置；波中心随实体平移。
     *
     * @param 位移格 本次推进的格数（整tick用速度，分段检测用检测采样步长）
     */
    private void 推进位置(double 位移格) {
        Vec3 位移 = 体积.获取前进轴().scale(位移格);
        this.setPos(this.getX() + 位移.x, this.getY() + 位移.y, this.getZ() + 位移.z);
        this.平面点世界 = this.position();
    }

    /**
     * 用整波的粗筛盒找候选目标，对落在有效区域内、尚未命中过的 LivingEntity 调用结算器。
     *
     * 条件穿透（决策C·单波）：
     * - 结算器返回 true（切断成功）→ 该目标对应的延展段保持有效，波继续飞。
     * - 结算器返回 false（切不断）→ 把该目标占据的延展范围从有效区间挖掉（那段失效）。
     */
    private void 检测并结算() {
        if (!(this.level() instanceof ServerLevel 服务端世界)) return;

        Entity 拥有者 = this.getOwner();
        AABB 粗筛 = 体积.世界粗筛盒(this.position());

        List<LivingEntity> 候选 = 服务端世界.getEntitiesOfClass(
                LivingEntity.class, 粗筛,
                e -> e.isAlive() && e != 拥有者 && !已命中.contains(e.getId()));

        for (LivingEntity 目标 : 候选) {
            double[] 目标延展 = 目标延展范围(目标);
            // 目标延展范围与当前有效区间无交集 → 该目标落在洞里，不处理。
            if (有效区间.求交包络(目标延展[0], 目标延展[1]) == null) {
                continue;
            }

            已命中.add(目标.getId());
            try {
                boolean 切断成功 = 命中结算器.结算(this, 目标);
                if (!切断成功) {
                    // 切不断：挖掉该目标占据的延展段（这段被挡，失效）。
                    有效区间.挖洞(目标延展[0], 目标延展[1]);
                }
            } catch (Exception e) {
                PuellaMagi.LOGGER.warn("[斩击波] 命中结算异常: target={}",
                        目标.getName().getString(), e);
            }
        }
    }

    /**
     * 沿楔形延展方向采样判断撞墙，把被实心方块挡住的那几段从有效区间挖掉。
     *
     * 有效区间是【角度比例空间】[-1,1]，撞墙也在比例空间里挖洞：
     * 只在仍有效的比例段内采样（洞段已失效，无需再测）；
     * 每个比例 r 对应的世界点由 {@link 斩击体积#世界点于比例} 按当前距离的半宽算出；
     * 若该点所在方块实心阻挡，挖掉以 r 为中心、一个步长宽的比例小段。
     * 比例步长用"世界格步长 ÷ 当前半宽"换算，保证近处窄/远处宽时采样密度一致。
     */
    private void 撞墙采样挖洞() {
        Vec3 中心 = this.position();
        // 当前距离处的半宽（格）：把世界格步长换算成比例步长。
        double 半宽 = 体积.半宽于距离(体积.距顶点距离(中心));
        double 比例步长 = (半宽 > 1.0e-6) ? Math.min(0.5, 撞墙采样步长 / 半宽) : 0.5;
        // 复制一份有效段快照后再挖，避免遍历时修改。
        List<double[]> 段列表 = List.copyOf(有效区间.获取有效段());
        for (double[] 段 : 段列表) {
            for (double r = 段[0]; r <= 段[1]; r += 比例步长) {
                Vec3 采样点 = 体积.世界点于比例(中心, r);
                if (是否实心(采样点)) {
                    有效区间.挖洞(r - 比例步长 / 2.0, r + 比例步长 / 2.0);
                }
            }
        }
    }

    /**
     * 判断世界坐标点所在方块是否实心阻挡（墙）。
     */
    private boolean 是否实心(Vec3 点) {
        BlockPos pos = BlockPos.containing(点);
        BlockState 方块 = this.level().getBlockState(pos);
        if (方块.isAir()) return false;
        return !方块.getCollisionShape(this.level(), pos).isEmpty();
    }

    // ==================== 几何辅助 ====================

    /**
     * 把目标投影到楔形延展方向，得到它占据的【角度比例范围】[左, 右]（与距离无关）。
     *
     * 角度楔形下，目标的"占位"也要换算成比例：目标中心的比例 ± (身宽一半 ÷ 当前半宽)。
     * 这样近处小目标占的比例大、远处同样目标占的比例小，符合楔形随距离张开的几何。
     *
     * @param 目标 被命中目标
     * @return 长度2数组 [比例左, 比例右]
     */
    private double[] 目标延展范围(LivingEntity 目标) {
        Vec3 目标中心 = 目标.position().add(0, 目标.getBbHeight() / 2.0, 0);
        double 中心比例 = 体积.比例于点(目标中心);
        // 目标身宽一半，换算成"在目标所在距离处"的比例占位半径。
        double 距离 = 体积.距顶点距离(目标中心);
        double 半宽 = 体积.半宽于距离(距离);
        double 半径格 = Math.max(0.1, 目标.getBbWidth() / 2.0);
        double 比例半径 = (半宽 > 1.0e-6) ? 半径格 / 半宽 : 1.0;
        return new double[]{中心比例 - 比例半径, 中心比例 + 比例半径};
    }

    // ==================== 给结算器读取的几何快照 ====================

    /** 斩击立体形状（唯一几何真相）。结算器据此构造切口盒。 */
    public 斩击体积 获取体积() {
        return 体积;
    }

    /** 命中瞬间的波中心（=切割平面上一点，世界空间）。 */
    public Vec3 获取平面点世界() {
        return 平面点世界;
    }

    /** 命中瞬间的切割平面法线（=体积薄轴，世界空间，指向保留侧）。 */
    public Vec3 获取平面法线世界() {
        return 体积.获取薄轴();
    }

    /** 当前有效区间（唯一几何真相动态部分）。 */
    public 波有效区间 获取有效区间() {
        return 有效区间;
    }

    /** 命中目标时结算的斩击伤害。 */
    public float 获取伤害() {
        return 伤害;
    }

    /**
     * 求目标延展范围与当前有效区间的交集包络，供结算器构造"实际切到的延展范围"。
     *
     * @param 目标 被命中目标
     * @return 长度2数组 [有效切口延展左, 右]；若无交集返回 null
     */
    public double[] 求目标有效横向(LivingEntity 目标) {
        double[] 目标延展 = 目标延展范围(目标);
        return 有效区间.求交包络(目标延展[0], 目标延展[1]);
    }

    // ==================== 质量约束：确保它不像个"生物/可交互实体" ====================

    /** 不可被准星选中（玩家鼠标指不到它）。 */
    @Override
    public boolean isPickable() {
        return false;
    }

    /** 不可被攻击。 */
    @Override
    public boolean isAttackable() {
        return false;
    }

    /** 不与其他实体发生碰撞推挤（穿行而过）。 */
    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    /** 不受重力（直线飞行）。 */
    @Override
    public boolean isNoGravity() {
        return true;
    }

    /** 不存盘：斩击波是瞬时的，世界保存时不应被写入存档。 */
    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    /**
     * 不写出任何额外保存数据（配合 shouldBeSaved 双保险）。
     */
    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        // 故意为空：斩击波不持久化。
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        // 故意为空：斩击波不持久化。
    }

    /**
     * 生成同步包：投射物的标准做法，保证客户端能创建对应实体实例。
     * 视觉是否显示由后续可见性方案控制，这里只保证实体存在性同步不报错。
     */
}
