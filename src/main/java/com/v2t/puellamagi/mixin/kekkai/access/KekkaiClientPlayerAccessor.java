package com.v2t.puellamagi.mixin.kekkai.access;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * 开口写 {@code AbstractClientPlayer#clientLevel}。
 *
 * <h2>为什么 {@code Entity#level} 换了还不够</h2>
 * 客户端玩家身上其实有<b>两个</b>世界引用：
 * {@code Entity#level}（所有实体都有）与 {@code AbstractClientPlayer#clientLevel}
 * （客户端玩家特有，且是 {@code final}）。后者被用于皮肤/披风查询、
 * 视野修正、以及若干"我在哪个世界"的判断。
 *
 * <p>只换前者的话，玩家实体在逻辑上属于结界世界，
 * 却仍拿着宿主世界去做那些查询。症状零散且不致命
 * （披风不动、视野系数不对、偶发的世界不一致断言），
 * 恰恰因为不致命才难被注意到，会以"总觉得哪里怪"的形式长期留存。</p>
 *
 * <h2>为什么用 {@code @Mutable}</h2>
 * 该字段是 {@code final}。{@code @Mutable} 是 Mixin 提供的、
 * 用于给 final 字段生成 setter 的正式手段——比反射稳妥：
 * 它在编译期就能因字段改名而失败，而反射只会在运行时静默返回错误结果。
 */
@Mixin(AbstractClientPlayer.class)
public interface KekkaiClientPlayerAccessor {

    @Mutable
    @Accessor("clientLevel")
    void puellamagi$setClientLevel(ClientLevel 世界);
}
