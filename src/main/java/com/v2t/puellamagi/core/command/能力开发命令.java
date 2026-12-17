package com.v2t.puellamagi.core.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.v2t.puellamagi.foundation.operation.技巧;
import com.v2t.puellamagi.system.development.运用入口;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.Set;

final class 能力开发命令 {
    private 能力开发命令() {}

    static void register(LiteralArgumentBuilder<CommandSourceStack> root) {
        root.then(Commands.literal("develop")
                .executes(ctx -> 显示(ctx.getSource().getPlayerOrException(), false))
                .then(操作命令("run", false))
                .then(操作命令("bind", true))
                .then(Commands.literal("reset").executes(ctx -> 显示(ctx.getSource().getPlayerOrException(), true))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> 操作命令(String name, boolean bind) {
        return Commands.literal(name).then(Commands.argument("steps", StringArgumentType.greedyString())
                .suggests((ctx, builder) -> {
                    var player = ctx.getSource().getPlayerOrException();
                    var names = 运用入口.当前(player).map(s -> 运用入口.会话(player, s).操作名()).orElse(Set.of());
                    int offset = builder.getStart() + builder.getRemaining().lastIndexOf(' ') + 1;
                    return SharedSuggestionProvider.suggest(names, builder.createOffset(offset));
                }).executes(ctx -> 执行(ctx, bind)));
    }

    private static int 显示(ServerPlayer p, boolean reset) {
        var skill = 运用入口.当前(p).orElse(null);
        if (skill == null) return 提示(p, "unavailable");
        var settings = 运用入口.设置(p, skill);
        if (reset) settings.还原();
        var actions = String.join(" · ", 运用入口.会话(p, skill).操作名().stream().sorted().toList());
        var opening = settings.读取().map(技巧::编码).map(Component::literal)
                .orElseGet(() -> Component.translatable("develop.default"));
        p.sendSystemMessage(Component.translatable("develop.info", actions, opening));
        return 1;
    }

    private static int 执行(CommandContext<CommandSourceStack> ctx, boolean bind)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var p = ctx.getSource().getPlayerOrException();
        var skill = 运用入口.当前(p).orElse(null);
        if (skill == null) return 提示(p, "unavailable");
        var plan = 技巧.解析(StringArgumentType.getString(ctx, "steps"));
        if (plan.isEmpty()) return 提示(p, "bad_plan");
        if (!bind) return 运用入口.执行(p, plan.get()) ? 1 : 0;
        if (!运用入口.会话(p, skill).可作起手(plan.get())) return 提示(p, "bad_plan");
        运用入口.设置(p, skill).保存(plan.get());
        return 显示(p, false);
    }

    private static int 提示(ServerPlayer p, String key) {
        p.sendSystemMessage(Component.translatable("develop." + key));
        return 0;
    }
}
