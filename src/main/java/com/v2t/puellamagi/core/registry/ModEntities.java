// 文件路径: src/main/java/com/v2t/puellamagi/core/registry/ModEntities.java

package com.v2t.puellamagi.core.registry;

import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.foundation.world.游离方块;
import com.v2t.puellamagi.system.ability.slash.斩击波实体;
import com.v2t.puellamagi.system.ability.calamity.entity.导向坠物实体;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.core.registries.Registries;
import java.util.function.Supplier;

/**
 * 实体类型注册表
 *
 * 职责：统一注册本模组的所有自定义 EntityType。
 * 与 {@link ModItems} 采用同一套 DeferredRegister 模式。
 *
 * 当前内容：
 * - 斩击波：飞行的斩击检测实体（{@link 斩击波实体}）。
 *   它是"特效/检测载体"，不是生物，刻意继承 Projectile 以避免被
 *   血量显示、生物雷达等信息类模组误判为可显示血量的目标。
 */
public class ModEntities {

    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.ENTITY_TYPE, 常量.MOD_ID);

    // ==================== 斩切系统 ====================

    /**
     * 斩击波实体。
     *
     * 关键参数说明：
     * - MobCategory.MISC：归类为"杂项"，不计入生物数量上限、不参与刷怪逻辑。
     * - sized：碰撞箱尺寸（这里给一个很小的占位值，真正的命中范围由斩击体积决定，
     *   不依赖实体自身碰撞箱）。
     * - clientTrackingRange：客户端追踪范围（区块为单位），保证远处玩家也能收到飞行波。
     * - updateInterval(1)：每 tick 同步一次位置，飞行物移动快，必须高频同步避免视觉撕裂。
     * - noSummon / fireImmune 等不在此设置，由实体类自身行为控制。
     */
    public static final Supplier<EntityType<斩击波实体>> SLASH_WAVE =
            ENTITIES.register("slash_wave",
                    () -> EntityType.Builder.<斩击波实体>of(斩击波实体::new, MobCategory.MISC)
                            .sized(0.25f, 0.25f)
                            .clientTrackingRange(8)
                            .updateInterval(1)
                            .build("slash_wave"));

    public static final Supplier<EntityType<游离方块>> LOOSE_BLOCK = ENTITIES.register("loose_block",
            () -> EntityType.Builder.<游离方块>of(游离方块::new, MobCategory.MISC)
                    .sized(.98f,.98f).clientTrackingRange(10).updateInterval(1).build("loose_block"));

    // ==================== 灾厄系统 ====================

    /**
     * 导向坠物实体（灾厄"天降坠物"用）。
     *
     * 继承 FallingBlockEntity 的自定义下落方块，附带"目标导向"能力。
     * - MobCategory.MISC：杂项，不计入刷怪/生物上限。
     * - sized：沿用原版下落方块碰撞箱尺寸 0.98×0.98。
     * - clientTrackingRange(10)：导向坠物移动快，给足追踪范围。
     * - updateInterval(1)：每 tick 同步位置，避免高速下落视觉撕裂。
     */
    public static final Supplier<EntityType<导向坠物实体>> GUIDED_FALLING_BLOCK =
            ENTITIES.register("guided_falling_block",
                    () -> EntityType.Builder.<导向坠物实体>of(导向坠物实体::new, MobCategory.MISC)
                            .sized(0.98f, 0.98f)
                            .clientTrackingRange(10)
                            .updateInterval(1)
                            .build("guided_falling_block"));

    // ==================== 肢体破坏系统 ====================

    /**
     * 残肢实体（被切落的身体部件）。
     * - MobCategory.MISC：杂项，不计入刷怪/生物上限。
     * - sized 0.5×0.5：客户端追踪占位，服务端按切出的碎块尺寸与实时朝向更新。
     * - clientTrackingRange(8)：残肢会滚远，给足追踪范围。
     * - updateInterval(1)：每 tick 同步（下落/滚动需要流畅视觉）。
     */
    public static final Supplier<EntityType<com.v2t.puellamagi.system.destruction.残肢实体>> 残肢 =
            ENTITIES.register("severed_limb",
                    () -> EntityType.Builder.<com.v2t.puellamagi.system.destruction.残肢实体>of(
                                    com.v2t.puellamagi.system.destruction.残肢实体::new, MobCategory.MISC)
                            .sized(0.5f, 0.5f)
                            .clientTrackingRange(8)
                            .updateInterval(1)
                            .build("severed_limb"));

    // ==================== 注册方法 ====================

    public static void register(IEventBus eventBus) {
        ENTITIES.register(eventBus);
    }
}
