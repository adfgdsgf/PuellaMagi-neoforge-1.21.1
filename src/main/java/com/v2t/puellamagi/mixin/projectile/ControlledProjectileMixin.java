// 文件路径: src/main/java/com/v2t/puellamagi/mixin/projectile/ControlledProjectileMixin.java

package com.v2t.puellamagi.mixin.projectile;

import com.v2t.puellamagi.api.projectile.I受控投射物;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import java.util.UUID;

/**
 * 把「受控」这份状态注入到所有投射物身上。
 *
 * <h2>为什么注入到 {@link Projectile} 这个层级</h2>
 * 受控状态必须对<b>任何</b>投射物都存在：箭、火球、雪球、末影珍珠，
 * 以及其它 mod 只要继承了 {@code Projectile} 的自定义投射物。注入到基类，
 * 这些全都自动具备，不需要为每种投射物各写一份存储。
 *
 * <p>本 Mixin <b>只负责存字段</b>，不含任何行为：谁来接管、什么时候放、
 * 每 tick 要维持什么，全在 {@code 受控投射物服务} 里。这样"状态"与"策略"
 * 分开——将来改行为不必碰 Mixin，而 Mixin 是最容易改出运行期错误的地方。</p>
 *
 * <p>接管 tick 的动作在各具体子类的 Mixin 里（{@code ControlledAbstractArrowMixin} 等），
 * 原因是位移逻辑写在子类的 {@code tick()} 里而非基类：在基类 {@code tick()} 上
 * cancel 只能拦掉 {@code super.tick()} 那一小段，子类自己的位移照样会跑。</p>
 */
@Mixin(Projectile.class)
public abstract class ControlledProjectileMixin extends Entity implements I受控投射物 {

    public ControlledProjectileMixin(EntityType<?> type, Level level) {
        super(type, level);
    }

    // ==================== 受控事实 ====================

    @Unique
    private boolean puellamagi$受控 = false;

    @Unique
    private UUID puellamagi$控制者 = null;

    @Unique
    private String puellamagi$控制源 = null;

    // ==================== 捕获快照 ====================

    @Unique
    private Vec3 puellamagi$捕获速度 = null;

    @Unique
    private double puellamagi$捕获动力;

    @Unique
    private boolean puellamagi$原本无重力 = false;

    // ==================== 当前方向与锁定朝向 ====================

    @Unique
    private Vec3 puellamagi$当前方向 = null;

    @Unique
    private float puellamagi$锁定偏航 = 0.0F;

    @Unique
    private float puellamagi$锁定俯仰 = 0.0F;

    @Unique
    private boolean puellamagi$朝向已锁定 = false;

    // ==================== I受控投射物 实现 ====================

    @Override
    public boolean puellamagi$是否受控() {
        return puellamagi$受控;
    }

    @Override
    public void puellamagi$设置受控(boolean 受控) {
        puellamagi$受控 = 受控;
    }

    @Override
    public UUID puellamagi$获取控制者() {
        return puellamagi$控制者;
    }

    @Override
    public void puellamagi$设置控制者(UUID 控制者) {
        puellamagi$控制者 = 控制者;
    }

    @Override
    public String puellamagi$获取控制源() {
        return puellamagi$控制源;
    }

    @Override
    public void puellamagi$设置控制源(String 源) {
        puellamagi$控制源 = 源;
    }

    @Override
    public Vec3 puellamagi$获取捕获速度() {
        return puellamagi$捕获速度;
    }

    @Override
    public void puellamagi$设置捕获速度(Vec3 速度) {
        puellamagi$捕获速度 = 速度;
    }

    @Override
    public double puellamagi$获取捕获动力() {
        return puellamagi$捕获动力;
    }

    @Override
    public void puellamagi$设置捕获动力(double 动力) {
        puellamagi$捕获动力 = 动力;
    }

    @Override
    public boolean puellamagi$获取原本无重力() {
        return puellamagi$原本无重力;
    }

    @Override
    public void puellamagi$设置原本无重力(boolean 无重力) {
        puellamagi$原本无重力 = 无重力;
    }

    @Override
    public Vec3 puellamagi$获取当前方向() {
        return puellamagi$当前方向;
    }

    @Override
    public void puellamagi$设置当前方向(Vec3 方向) {
        puellamagi$当前方向 = 方向;
    }

    @Override
    public void puellamagi$锁定朝向(float 偏航, float 俯仰) {
        puellamagi$锁定偏航 = 偏航;
        puellamagi$锁定俯仰 = 俯仰;
        puellamagi$朝向已锁定 = true;
    }

    @Override
    public float puellamagi$获取锁定偏航() {
        return puellamagi$锁定偏航;
    }

    @Override
    public float puellamagi$获取锁定俯仰() {
        return puellamagi$锁定俯仰;
    }

    @Override
    public boolean puellamagi$朝向已锁定() {
        return puellamagi$朝向已锁定;
    }

    @Override
    public void puellamagi$清除受控状态() {
        puellamagi$受控 = false;
        puellamagi$控制者 = null;
        puellamagi$控制源 = null;
        puellamagi$捕获速度 = null;
        puellamagi$捕获动力 = 0;
        puellamagi$原本无重力 = false;
        puellamagi$当前方向 = null;
        puellamagi$朝向已锁定 = false;
    }
}
