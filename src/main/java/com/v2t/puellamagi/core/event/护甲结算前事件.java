package com.v2t.puellamagi.core.event;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;

/** 受伤冷却已结算、护甲尚未结算。保留原有部分护盾、适应与易损的先后顺序。 */
public final class 护甲结算前事件 extends LivingEvent implements ICancellableEvent {
    private final DamageSource source;
    private float amount;
    private 本次防护 防护;

    public 本次防护 防护() { return 防护; }
    public void 防护(本次防护 值) { 防护 = 值; }

    public 护甲结算前事件(LivingEntity target, DamageSource source, float amount) {
        super(target);
        this.source = source;
        this.amount = amount;
    }

    public DamageSource getSource() { return source; }
    public float getAmount() { return amount; }
    public void setAmount(float amount) { this.amount = amount; }
}
