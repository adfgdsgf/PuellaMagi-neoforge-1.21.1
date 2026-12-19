package com.v2t.puellamagi.core.event;

import com.v2t.puellamagi.常量;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.DoubleUnaryOperator;

/** 每次 hurt 各自持有防护，连锁反伤也不会覆盖上一击。只在服务端结算，离开 actuallyHurt 即移除。 */
@EventBusSubscriber(modid = 常量.MOD_ID)
public final class 本次防护 {
    private static final Map<DamageContainer, 本次防护> 处理中 = new WeakHashMap<>();
    private final DoubleUnaryOperator 护甲, 韧性;
    private final float 抵御;
    private final Runnable 生效;
    private boolean 挡下;
    private float 磨损;

    public 本次防护(DoubleUnaryOperator 护甲, DoubleUnaryOperator 韧性, double 抵御, Runnable 生效) {
        this.护甲 = 护甲;
        this.韧性 = 韧性;
        this.生效 = 生效;
        this.抵御 = (float)抵御;
    }

    public void 开始(DamageContainer 本次) { 处理中.put(本次, this); }
    public static 本次防护 查询(DamageContainer 本次) { return 处理中.get(本次); }
    public static 本次防护 结束(DamageContainer 本次) { return 处理中.remove(本次); }
    public float 护甲(float 原值) { return 原值 + (float)护甲.applyAsDouble(原值); }
    public float 韧性(float 原值) { return 原值 + (float)韧性.applyAsDouble(原值); }
    public void 暂存磨损(float 量) { 磨损 = 量; }
    public float 磨损() { return 磨损; }
    public boolean 完全挡下() { return 挡下; }

    /** 其他模组仍可在 Pre 中调整伤害。只按它们结算后的结果决定能否终止本次攻击。 */
    public void 确认(float 剩余) {
        挡下 &= 剩余 <= 0;
        if (挡下 || 剩余 > 0) 生效.run();
    }

    /** 先于结构损伤和本相的致命判定，后于原版护甲、抗性、附魔。 */
    @SubscribeEvent
    public static void 抵消(LivingDamageEvent.Pre 事件) {
        var 防护 = 查询(事件.getContainer());
        if (防护 == null) return;
        float 剩余 = Math.max(0, 事件.getNewDamage() - 防护.抵御);
        防护.挡下 = 剩余 == 0;
        事件.setNewDamage(剩余);
    }
}
