package com.v2t.puellamagi.core.registry;

import com.v2t.puellamagi.常量;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.core.registries.Registries;
import java.util.function.Supplier;

public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, 常量.MOD_ID);
    public static final Supplier<SoundEvent> 法轮旋转 = SOUNDS.register(
            "adaptation.wheel_turn",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(常量.MOD_ID, "adaptation.wheel_turn"))
    );
    private ModSounds() {}
    public static void register(IEventBus eventBus) { SOUNDS.register(eventBus); }
}
