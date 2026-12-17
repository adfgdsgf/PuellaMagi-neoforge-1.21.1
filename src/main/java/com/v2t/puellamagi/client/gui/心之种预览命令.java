package com.v2t.puellamagi.client.gui;

import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.v2t.puellamagi.system.heartseed.开华阶段;
import com.v2t.puellamagi.system.heartseed.心之种读数;
import com.v2t.puellamagi.常量;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;

/** 本地试装，永不写入附件或向服务端请求修改契约。 */
@EventBusSubscriber(modid = 常量.MOD_ID, value = Dist.CLIENT)
public final class 心之种预览命令 {
    private 心之种预览命令() {}

    @SubscribeEvent
    public static void 退出(ClientPlayerNetworkEvent.LoggingOut event) {
        心之种HUD.INSTANCE.设置预览(null);
    }

    @SubscribeEvent
    public static void 注册(RegisterClientCommandsEvent event) {
        if (FMLEnvironment.production) return;
        var root = Commands.literal("heartseedhud")
                .then(Commands.literal("off").executes(ctx -> {
                    心之种HUD.INSTANCE.设置预览(null);
                    return 1;
                }));
        for (var stage : 开华阶段.values()) {
            root.then(Commands.literal(stage.标识())
                    .then(Commands.argument("mana", FloatArgumentType.floatArg(0, 100))
                    .then(Commands.argument("occupied", FloatArgumentType.floatArg(0, 100))
                            .executes(ctx -> 显示(ctx, stage, 100))
                            .then(Commands.argument("integrity", FloatArgumentType.floatArg(0, 100))
                                    .executes(ctx -> 显示(ctx, stage, FloatArgumentType.getFloat(ctx, "integrity")))))));
        }
        event.getDispatcher().register(root);
    }

    private static int 显示(CommandContext<CommandSourceStack> ctx, 开华阶段 stage, float integrity) {
        心之种HUD.INSTANCE.设置预览(new 心之种读数(stage,
                new 心之种读数.刻度(FloatArgumentType.getFloat(ctx, "mana"), 100),
                new 心之种读数.刻度(FloatArgumentType.getFloat(ctx, "occupied"), 100),
                new 心之种读数.刻度(integrity, 100)));
        ctx.getSource().sendSuccess(() -> Component.translatable("gui.puellamagi.heart.preview_hint"), false);
        return 1;
    }
}
