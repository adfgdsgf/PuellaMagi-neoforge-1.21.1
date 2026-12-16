package com.v2t.puellamagi.mixin.epitaph.client;

import com.v2t.puellamagi.client.input.输入闸门;
import net.minecraft.client.KeyboardHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * GLFW 键盘事件入口拦截 — 只拦截+转发，判断全在 {@link 输入闸门}
 *
 * <p>录制与回放的全部决策（含戏内/戏外归属、是否录入、技能授权）由闸门统一给出，
 * 本类不得再做任何判断，也不得维护任何按键白名单。</p>
 */
@Mixin(KeyboardHandler.class)
public class EpitaphKeyboardRecordMixin {

    @Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
    private void epitaph$interceptKeyPress(long window, int key, int scanCode, int action, int modifiers, CallbackInfo ci) {
        if (!输入闸门.键盘是否放行(key, scanCode, action, modifiers)) {
            ci.cancel();
        }
    }
}
