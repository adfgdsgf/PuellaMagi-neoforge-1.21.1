package com.v2t.puellamagi.core.command;

import com.v2t.puellamagi.system.heartseed.cost.魔力观测;
import com.v2t.puellamagi.system.heartseed.cost.魔力观测.指标;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.foundation.energy.能量掌控;
import com.v2t.puellamagi.foundation.energy.能量预算;
import com.v2t.puellamagi.system.heartseed.cost.魔力掌控;
import com.v2t.puellamagi.system.heartseed.weave.丝线开发;
import com.v2t.puellamagi.system.heartseed.weave.丝线技能;
import com.v2t.puellamagi.system.heartseed.基础技能;
import com.v2t.puellamagi.system.resource.资源管理器;
import com.v2t.puellamagi.system.resource.impl.出力占用;
import com.v2t.puellamagi.system.resource.impl.魔力值;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.Locale;

/** 仅在管理员调试树中注册。对比只试算，试用只改本次在线状态，明确保存才写入成长数据。 */
final class 掌控调试命令 {
    private 掌控调试命令() {}

    static LiteralArgumentBuilder<CommandSourceStack> 子命令() {
        var root = Commands.literal("heartcontrol")
                .executes(ctx -> 显示(ctx.getSource().getPlayerOrException()))
                .then(Commands.literal("observe").then(Commands.argument("seconds", IntegerArgumentType.integer(1, 3600))
                        .executes(ctx -> 观测(ctx.getSource().getPlayerOrException(),
                                IntegerArgumentType.getInteger(ctx, "seconds")))))
                .then(Commands.literal("reset").executes(ctx -> {
                    var p = ctx.getSource().getPlayerOrException();
                    魔力掌控.还原(p);
                    return 显示(p);
                }))
                .then(Commands.literal("save").executes(ctx -> {
                    var p = ctx.getSource().getPlayerOrException();
                    if (!p.hasData(模组附件.掌控试用)) {
                        ctx.getSource().sendFailure(Component.literal("当前没有试用中的掌控设置"));
                        return 0;
                    }
                    魔力掌控.保存(p,魔力掌控.读取(p));
                    return 显示(p);
                }))
                .then(Commands.literal("compare").then(Commands.argument("percent",百分比()).executes(ctx -> {
                    var p = ctx.getSource().getPlayerOrException();
                    var current = 魔力掌控.读取(p);
                    对比(p,"当前",current);
                    对比(p,"对比",current.调整通用(IntegerArgumentType.getInteger(ctx,"percent")));
                    return 1;
                })))
                .then(Commands.argument("percent",百分比()).executes(ctx -> {
                    var p = ctx.getSource().getPlayerOrException();
                    魔力掌控.试用(p,魔力掌控.读取(p).调整通用(IntegerArgumentType.getInteger(ctx,"percent")));
                    return 显示(p);
                }));
        root.then(专项(魔力掌控.织命));
        for (var skill : 基础技能.values()) root.then(专项(skill.获取ID().getPath()));
        return root;
    }

    private static int 观测(ServerPlayer player, int seconds) {
        boolean started = 魔力观测.开始(player, new 魔力观测(), seconds * net.minecraft.SharedConstants.TICKS_PER_SECOND, sample -> {
            var output = sample.读取(指标.占用);
            var tension = sample.读取(指标.张力);
            player.sendSystemMessage(Component.literal(String.format(Locale.ROOT,
                    "观测 %d 刻 · 耗魔 %.2f · 回流 %.2f · 出力均值 %.2f / 峰值 %.2f · 占用 %d 刻",
                    output.刻数(), sample.支付().合计(), sample.回流().合计(), output.平均(), output.峰值(), output.有效刻())));
            player.sendSystemMessage(Component.literal(String.format(Locale.ROOT,
                    "张力均值 %.3f / 峰值 %.3f · 累计变化 %.3f · 承载 %d 刻 / 最长连续 %d 刻",
                    tension.平均(), tension.峰值(), tension.变化量(), tension.有效刻(), tension.连续最长())));
            player.sendSystemMessage(Component.literal(String.format(Locale.ROOT,
                    "承伤 %.2f · 迎击能量 %.2f · 断裂 %.0f · 魔力弹有效命中 %.0f",
                    sample.读取(指标.承伤).合计(), sample.读取(指标.迎击能量).合计(),
                    sample.读取(指标.断裂).合计(), sample.读取(指标.魔力弹命中).合计())));
        });
        player.sendSystemMessage(Component.literal(started ? "开始观测 · " + seconds + " 秒" : "当前已有观测在进行"));
        return started ? 1 : 0;
    }

    private static IntegerArgumentType 百分比() {
        return IntegerArgumentType.integer(能量掌控.最低,能量掌控.无损);
    }

    private static LiteralArgumentBuilder<CommandSourceStack> 专项(String key) {
        return Commands.literal(key).then(Commands.argument("percent",百分比()).executes(ctx -> {
            var p = ctx.getSource().getPlayerOrException();
            魔力掌控.试用(p,魔力掌控.读取(p).调整专项(key,IntegerArgumentType.getInteger(ctx,"percent")));
            return 显示(p);
        }));
    }

    private static int 显示(ServerPlayer p) {
        var profile = 魔力掌控.读取(p);
        var text = new StringBuilder(p.hasData(模组附件.掌控试用) ? "试用中" : "存档值");
        profile.专项().forEach((key,value) -> text.append(" · ").append(key).append(" ").append(value).append("%"));
        p.sendSystemMessage(Component.literal(text.toString()));
        对比(p,"当前",profile);
        return 1;
    }

    private static void 对比(ServerPlayer p,String label,能量掌控 profile) {
        var efficiency = profile.效率(魔力掌控.织命);
        int level = 丝线技能.INSTANCE.获取投入档位(p);
        var sample = 丝线开发.读取(p).当前参数().预览(level,efficiency,魔力掌控.修习(p));
        var capacity = new 能量预算(资源管理器.获取有效上限(p,魔力值.ID),资源管理器.获取有效上限(p,出力占用.ID));
        var net = efficiency.可用(capacity);
        var line = String.format(Locale.ROOT,
                "%s · 通用 %d%% · 织命综合 %.2f%% · 满额可用魔力 %.2f / 出力 %.2f%n单段丝线 · 投入 %d · 占用 %d · 每秒 %.4f（含损耗 %.4f）",
                资源管理器.是否豁免资源消耗(p,魔力值.ID) ? label+"（免耗中，显示正常费用）" : label,profile.通用(),100.0*efficiency.有效份()/efficiency.总份(),net.总量(),net.出力(),
                level,sample.占用(),sample.消耗(),sample.损耗().总量());
        var message = Component.literal(line);
        for (var skill : 基础技能.values()) {
            var quote = skill.试算(profile,魔力掌控.修习(p),Math.max(1,skill.获取投入档位(p)));
            message.append("\n").append(skill.获取名称()).append(String.format(Locale.ROOT,
                    " · 占用 %d · %s %.3f",quote.占用(),skill.支持开关状态() ? "每秒" : "每次",quote.消耗()));
        }
        p.sendSystemMessage(message);
    }
}
