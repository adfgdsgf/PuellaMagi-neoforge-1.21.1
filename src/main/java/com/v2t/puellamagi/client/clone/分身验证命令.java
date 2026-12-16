package com.v2t.puellamagi.client.clone;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.v2t.puellamagi.常量;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

/**
 * 分身验证命令（第0步·命根验证的触发入口）。
 *
 * <p>注册纯客户端命令，不经服务端：</p>
 * <ul>
 *   <li>{@code /pmclone spawn} —— 在面前生成一个与本地玩家外形一致的分身</li>
 *   <li>{@code /pmclone clear} —— 清除分身</li>
 * </ul>
 *
 * <p>之所以走 {@link RegisterClientCommandsEvent}（FORGE 总线、客户端侧），
 * 是为了让本验证完全独立于现有服务端命令体系（{@code 命令注册器}），
 * 验证通过或废弃时整个 {@code client.clone} 包可整体增删，不污染主体。</p>
 */
@EventBusSubscriber(modid = 常量.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class 分身验证命令 {

    private 分身验证命令() {
    }

    @SubscribeEvent
    public static void 注册客户端命令(RegisterClientCommandsEvent event) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("pmclone");

        root.then(Commands.literal("spawn").executes(ctx -> {
            String 结果 = 分身渲染验证.生成分身();
            ctx.getSource().sendSuccess(() -> Component.literal(结果), false);
            return 1;
        }));

        root.then(Commands.literal("clear").executes(ctx -> {
            String 结果 = 分身渲染验证.清除分身();
            ctx.getSource().sendSuccess(() -> Component.literal(结果), false);
            return 1;
        }));

        event.getDispatcher().register(root);
    }
}
