package com.v2t.puellamagi.mixin.epitaph.client;

import com.v2t.puellamagi.client.input.输入闸门;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * GLFW 鼠标点击事件入口拦截 — 只拦截+转发，判断全在 {@link 输入闸门}
 *
 * <p>与键盘入口共用同一条闸门流程，保证"戏外不录也不拦"这一概念只有一处实现。</p>
 */
@Mixin(MouseHandler.class)
public class EpitaphMouseRecordMixin {

    @Inject(method = "onPress", at = @At("HEAD"), cancellable = true)
    private void epitaph$interceptMousePress(long window, int button, int action,
                                             int modifiers, CallbackInfo ci) {
        if (!输入闸门.鼠标是否放行(button, action, modifiers)) {
            ci.cancel();
        }
    }
}
