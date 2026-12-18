// 文件路径: src/main/java/com/v2t/puellamagi/system/destruction/残肢实体.java

package com.v2t.puellamagi.system.destruction;

import com.v2t.puellamagi.api.destruction.破坏切面;
import com.v2t.puellamagi.core.registry.模组实体;
import com.v2t.puellamagi.foundation.physics.分离运动;
import com.v2t.puellamagi.foundation.physics.弹性碰撞;
import com.v2t.puellamagi.foundation.physics.盒体运动;
import com.v2t.puellamagi.foundation.physics.质量属性;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import com.v2t.puellamagi.foundation.world.世界刚体;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.IEntityWithComplexSpawn;
import org.joml.Quaternionf;

/**
 * 残肢实体——被切落的身体部件（通用肢体破坏系统，阶段3）
 *
 * 设计（见 plans/肢体布娃娃系统-设计.md §4）：
 * - 掉落件由客户端按"模型树连通 + 几何邻接"推导、经 C2S 请求在服务端【物化】成真实实体：
 *   服务端校验（目标存在、cutId 在案、该件未物化）后生成，此后它就是世界状态（可广播、可交互）。
 * - 身份数据（来源生物类型、来源实体ID、cutId、部件名单）由 Forge 出生数据一次性下发，
 *   实体字段即唯一真相——不再有"同步数据 vs 实体字段"两条路。
 *   客户端据 (来源实体ID, cutId, 部件名单) 反查 残肢碎块缓存 得到"刀真正切下来的那块"几何。
 * - 物理：服务端对世界碰撞形状求解刚体运动，客户端只插值。
 * - 生命周期：限时消失；不随存档保存——它的视觉几何活在客户端碎块缓存里，
 *   重载后无法还原，保存下来只会得到"看不见的残肢"（历史上就出现过）。
 *   将来若要做可持久化的尸体，几何来源要另行设计，不是把这具碎片存盘。
 */
public class 残肢实体 extends Entity implements IEntityWithComplexSpawn, 世界刚体.载体 {

    private boolean 尸体;
    private Vec3 尺寸;
    public boolean 是尸体() { return 尸体; }

    private static final EntityDataAccessor<Quaternionf> 朝向 =
            SynchedEntityData.defineId(残肢实体.class, EntityDataSerializers.QUATERNION);
    private static final 弹性碰撞 材质 = new 弹性碰撞(.4);
    private static final double 分离速度 = .35;

    private EntityType<?> 来源类型 = EntityType.PIG;
    private int 来源实体ID = -1;
    private int cutId = -1;
    private final List<String> 部件名s = new ArrayList<>();

    // ==================== 构造 ====================

    /** 注册用构造（EntityType.Builder 需要 (EntityType, Level)）。 */
    public 残肢实体(EntityType<? extends 残肢实体> type, Level level) {
        super(type, level);
    }

    /** 只有服务端推进物理，客户端对相邻的中心位置和朝向一起插值。 */
    private 世界刚体 rigid;
    @Override public 世界刚体 刚体() { return rigid; }
    private 质量属性 clientMass = 质量属性.标准方块;

    @Override public 质量属性 质量参数() { return rigid!=null ? rigid.运动().物性() : clientMass; }
    private Vec3 target;
    private Quaternionf previous = new Quaternionf(), current = new Quaternionf();

    public 残肢实体(LivingEntity source, 破坏切面 cut, List<String> names, AABB box, 分离运动 motion, 质量属性 mass, boolean corpse, Vec3 origin) {
        this(模组实体.残肢.get(), source.level());
        来源类型 = source.getType();
        来源实体ID = source.getId();
        cutId = cut.cutId();
        部件名s.addAll(names);
        尸体=corpse;
        尺寸=box.getMaxPosition().subtract(box.getMinPosition());
        var body = new 盒体运动(尺寸,motion.角速度(),mass);
        rigid = new 世界刚体(this,body,材质);
        setPos(box.getCenter());
        if (corpse) {
            // 原版击退已经计入当前速度。只把撞击造成的速度变化在平移与翻转之间分配一次。
            Vec3 velocity=source.getDeltaMovement();
            if (source.getLastDamageSource() instanceof 结构损伤) {
                var delta=velocity.subtract(motion.平移());
                velocity=body.施加(motion.平移(),new Vec3(0,尺寸.y*.5,0),delta);
            }
            setDeltaMovement(velocity);
            return;
        }
        Vec3 normal = cut.存储向量转世界(cut.本地平面法线()).normalize();
        Vec3 plane = cut.存储向量转世界(cut.本地平面点());
        setDeltaMovement(motion.分离(body,box.move(origin.reverse()),plane,normal,分离速度));
    }

    @Override public boolean canBeCollidedWith() { return 尸体 && !isRemoved(); }
    @Override public boolean isPushable() { return 尸体 && !isRemoved(); }
    @Override public boolean isPickable() { return 尸体 && !isRemoved(); }

    @Override protected double getDefaultGravity() { return .04; }

    @Override protected AABB makeBoundingBox() {
        if (rigid!=null) return rigid.运动().包围盒(position());
        if (尺寸==null) return super.makeBoundingBox();
        Vec3 half=盒体运动.旋转半径(尺寸.scale(.5),entityData.get(朝向));
        return new AABB(position().subtract(half),position().add(half));
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(朝向, new Quaternionf());
    }

    @Override public void lerpTo(double x, double y, double z, float yaw, float pitch, int steps) {
        if (level().isClientSide && steps>0) target = new Vec3(x,y,z);
        else super.lerpTo(x,y,z,yaw,pitch,steps);
    }

    @Override public double lerpTargetX() { return target==null ? getX() : target.x; }
    @Override public double lerpTargetY() { return target==null ? getY() : target.y; }
    @Override public double lerpTargetZ() { return target==null ? getZ() : target.z; }

    public Quaternionf 插值朝向(float alpha) {
        return new Quaternionf(previous).slerp(current,alpha);
    }

    @Override public void tick() {
        super.tick();
        if (level().isClientSide) {
            previous = current;
            current = entityData.get(朝向);
            if (target==null && !previous.equals(current)) setBoundingBox(makeBoundingBox());
            if (target != null) {
                setPos(target);
                target = null;
            }
            return;
        }
        if (rigid == null || 掉落件管理.到期(this)) {
            discard();
            return;
        }
        rigid.推进();
        entityData.set(朝向,rigid.运动().朝向());
    }

    // ==================== 数据访问 ====================

    /** 来源生物类型（渲染取模型与贴图）。 */
    public EntityType<?> 获取来源类型() {
        return 来源类型;
    }

    /** 被切生物的网络ID（客户端反查碎块几何的键之一）。 */
    public int 获取来源实体ID() {
        return 来源实体ID;
    }

    /** 这次破坏的标识（客户端反查碎块几何的键之一）。 */
    public int 获取cutId() {
        return cutId;
    }

    /** 本掉落件的部件名单（只读）。 */
    public List<String> 获取部件名s() {
        return Collections.unmodifiableList(部件名s);
    }

    // ==================== 持久化 ====================

    /**
     * 不入存档：残肢的视觉几何来自客户端碎块缓存（切割时产出），
     * 重载后无从还原，存盘只会留下看不见的空壳实体。
     */
    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        // 不入存档（见 shouldBeSaved）。
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        // 不入存档（见 shouldBeSaved）。
    }

    // ==================== 网络（出生数据 = 身份唯一真相） ====================


    @Override
    public void writeSpawnData(RegistryFriendlyByteBuf buf) {
        buf.writeUtf(BuiltInRegistries.ENTITY_TYPE.getKey(来源类型).toString());
        buf.writeBoolean(尸体);
        buf.writeVec3(尺寸);
        buf.writeDouble(质量参数().体积());
        buf.writeDouble(质量参数().相对密度());
        buf.writeVarInt(来源实体ID);
        buf.writeVarInt(cutId);
        buf.writeVarInt(部件名s.size());
        for (String 名 : 部件名s) {
            buf.writeUtf(名);
        }
    }

    @Override
    public void readSpawnData(RegistryFriendlyByteBuf buf) {
        EntityType<?> 类型 = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse(buf.readUtf()));
        if (类型 != null) {
            来源类型 = 类型;
        }
        尸体=buf.readBoolean();
        尺寸=buf.readVec3();
        setBoundingBox(makeBoundingBox());
        clientMass = new 质量属性(buf.readDouble(),buf.readDouble());
        来源实体ID = buf.readVarInt();
        cutId = buf.readVarInt();
        部件名s.clear();
        int 数量 = buf.readVarInt();
        for (int i = 0; i < 数量; i++) {
            部件名s.add(buf.readUtf());
        }
        com.v2t.puellamagi.client.destruction.残肢碎块缓存.接收(this);
    }
}
