package com.v2t.puellamagi.core.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.v2t.puellamagi.core.registry.ModCapabilities;
import com.v2t.puellamagi.system.heartseed.开华阶段;
import com.v2t.puellamagi.system.series.impl.心之种系列;
import com.v2t.puellamagi.system.transformation.变身管理器;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

final class 心之种阶段命令 {
    private 心之种阶段命令() {}

    static LiteralArgumentBuilder<CommandSourceStack> 子命令() {
        var root = Commands.literal("heartstage");
        for (var stage : 开华阶段.values()) {
            root.then(Commands.literal(stage.标识()).executes(ctx -> {
                var p = ctx.getSource().getPlayerOrException();
                var data = p.getData(ModCapabilities.变身能力);
                if (!data.是否已变身() || !心之种系列.ID.equals(data.获取所属系列())) {
                    ctx.getSource().sendFailure(Component.translatable("heart.stage_required"));
                    return 0;
                }
                data.设置当前阶段索引(stage.ordinal());
                变身管理器.同步变身数据(p);
                ctx.getSource().sendSuccess(stage::名称, true);
                return 1;
            }));
        }
        return root;
    }
}
