package com.v2t.puellamagi.core.command;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.v2t.puellamagi.kekkai.api.I入口形态;
import com.v2t.puellamagi.kekkai.api.结界模板;
import com.v2t.puellamagi.kekkai.api.结界朝向;
import com.v2t.puellamagi.kekkai.config.结界配置;
import com.v2t.puellamagi.kekkai.content.入口形态注册表;
import com.v2t.puellamagi.kekkai.content.结界模板注册表;
import com.v2t.puellamagi.kekkai.system.结界实例;
import com.v2t.puellamagi.kekkai.system.结界空间册;
import com.v2t.puellamagi.kekkai.system.结界空间回收器;
import com.v2t.puellamagi.kekkai.system.结界世界数据;
import com.v2t.puellamagi.kekkai.system.结界管理器;
import com.v2t.puellamagi.kekkai.system.面组装器;
import com.v2t.puellamagi.常量;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * 结界系统的调试命令：{@code /puellamagi kekkai ...}
 *
 * <h2>为什么结界需要专门的调试命令</h2>
 * 本系统的绝大部分行为<b>看不见也摸不着</b>：传送面是不可见的矩形，
 * 侵蚀分片是"少造了几张面"，客户端多世界并存更是完全无形。
 * 一旦出问题，肉眼只能看到"进不去"或"画面不对"，无从判断是哪一层坏了。
 *
 * <p>故这里提供的不是玩法入口，而是<b>把内部状态摊开看</b>的手段：
 * 展开/收束用来隔离"是不是根本没建起来"，{@code list} 用来核对几何与阶段，
 * {@code faces} 用来核对"此刻究竟有多少张面存在"——那个数字直接对应
 * 侵蚀进度，是判断服客图样是否一致的最快依据。</p>
 *
 * <h2>为什么挂在 kekkai 子节点下而不是塞进 debug</h2>
 * {@code debug} 那棵树是零散的一次性实验入口。结界这几条是长期要用的、
 * 且彼此构成一套完整的观测手段（建起来 → 看状态 → 进出 → 拆掉），
 * 混进去会让两边都更难找。
 *
 * <p>本类<b>只调用 {@code 结界管理器} 的公开方法</b>，不碰世界数据的内部结构：
 * 命令是最容易被随手加逻辑的地方，一旦这里出现了管理器没有的操作，
 * 就等于同一件事有了两套实现，而命令那套永远缺少广播与握手。</p>
 */
public class 结界命令 {

    /**
     * 需要的权限等级。
     *
     * <p>取 2（与 {@code 调试命令} 一致）：展开结界会把玩家搬进另一个维度，
     * 且会占用一个永久格号，不该让普通玩家执行。</p>
     */
    private static final int OP_LEVEL = 2;

    /**
     * 款式名补全，<b>按类别排序</b>：战斗用在前，生存用在后，组内按名字。
     *
     * <h3>为什么排序而不是加一个「类别」参数</h3>
     * 曾考虑做成 {@code expand 战斗 <款式>} 这样的两层命令。那是错的：
     * 类别<b>不是独立信息</b>，它由款式的 {@code 结界重置策略} 唯一决定
     * （见 {@code 结界模板注册表#按类别排序}）。让人手打一遍就意味着
     * 「命令里的类别」与「款式自身的类别」可能矛盾——{@code expand 战斗 口袋空间}
     * 该怎么办？要么静默忽略手打的那个（它就成了纯装饰），要么报错
     * （那多打一个词只是为了让自己被拒绝）。两条都不好。
     *
     * <p>真正想要的是「看得见的分组」，而那属于<b>展示</b>层。排序解决它，
     * 且类别仍然只有模板一个来源，新增款式自动归位。</p>
     *
     * <p>补全<b>去掉命名空间前缀</b>只留路径：绝大多数款式都是本模组的，
     * 让人每次打一遍 {@code puellamagi:} 只是噪音。
     * {@link #解析模板} 那边会把不带前缀的名字补回本模组命名空间。</p>
     */
    private static final SuggestionProvider<CommandSourceStack> 模板补全 =
            (ctx, 构建器) -> SharedSuggestionProvider.suggest(
                    结界模板注册表.按类别排序().stream()
                            .map(模板 -> 模板.ID())
                            .map(id -> 常量.MOD_ID.equals(id.getNamespace())
                                    ? id.getPath()
                                    : id.toString())
                            .toList(),
                    构建器);

    public static void register(LiteralArgumentBuilder<CommandSourceStack> root) {
        root.then(Commands.literal("kekkai")
                .requires(source -> source.hasPermission(OP_LEVEL))

                // ---- 展开 ----
                // 参数做成层层深入而不是一次性要求全填：调试时绝大多数情况
                // 只想"在这儿开一个"，默认值来自模板与配置。
                //
                // 款式排在最前面（而不是追加在最后），因为它是<b>最常要换</b>的那个：
                // 尺寸与竖直循环通常用默认值，而"这次开哪种结界"才是要验证的东西。
                .then(Commands.literal("expand")
                        .executes(ctx -> 展开(ctx.getSource(), null, -1.0D, null))
                        .then(Commands.argument("template", StringArgumentType.string())
                                .suggests(模板补全)
                                .executes(ctx -> 展开(ctx.getSource(),
                                        解析模板(ctx.getSource(),
                                                StringArgumentType.getString(ctx, "template")),
                                        -1.0D, null))
                                .then(Commands.argument("halfExtent", DoubleArgumentType.doubleArg(1.0D))
                                        .executes(ctx -> 展开(ctx.getSource(),
                                                解析模板(ctx.getSource(),
                                                        StringArgumentType.getString(ctx, "template")),
                                                DoubleArgumentType.getDouble(ctx, "halfExtent"),
                                                null))
                                        .then(Commands.argument("loopVertical", BoolArgumentType.bool())
                                                .executes(ctx -> 展开(ctx.getSource(),
                                                        解析模板(ctx.getSource(),
                                                                StringArgumentType.getString(ctx, "template")),
                                                        DoubleArgumentType.getDouble(ctx, "halfExtent"),
                                                        BoolArgumentType.getBool(ctx, "loopVertical")))
                                        )
                                )
                        )
                )

                // ---- 款式清单 ----
                // 单独一条而不是让人去翻代码：模板是注册出来的，
                // 有哪些取决于运行时实际注册了什么（可能来自附属模组）。
                .then(Commands.literal("templates")
                        .executes(ctx -> 列出模板(ctx.getSource()))
                )

                // ---- 重置驻留格（生存用结界的修复手段） ----
                // 与 dispose 完全不同：dispose 拆掉当前这个结界实例，
                // 而 reset 弃用「你这一款结界的那一格」，让下次进入长出全新地形。
                // 只有驻留款式需要它（战斗款每次本来就是新的，见 结界重置策略）。
                .then(Commands.literal("reset")
                        .then(Commands.argument("template", StringArgumentType.string())
                                .suggests(模板补全)
                                .executes(ctx -> 重置驻留(ctx.getSource(),
                                        解析模板(ctx.getSource(),
                                                StringArgumentType.getString(ctx, "template"))))
                        )
                )

                // ---- 收束 ----
                .then(Commands.literal("collapse")
                        .executes(ctx -> 收束自己所在(ctx.getSource()))
                        .then(Commands.literal("all")
                                .executes(ctx -> 收束全部(ctx.getSource()))
                        )
                )

                // ---- 抹除 ----
                // 与 collapse 的区别是<b>不走收束动画</b>：collapse 只是"开始收束"，
                // 结界还要在收束阶段停留若干 tick 才被回收，期间它仍在 list 里、
                // 仍占着成员名单。调试时想要的往往是"现在就让它彻底不存在"，
                // 而反复等动画会让人误以为 collapse 没生效。
                .then(Commands.literal("dispose")
                        .executes(ctx -> 抹除自己所在(ctx.getSource()))
                        .then(Commands.literal("all")
                                .executes(ctx -> 抹除全部(ctx.getSource()))
                        )
                )

                // ---- 进出 ----
                // 提供手动进出，是为了把"传送握手"与"面求交"两件事分开验证：
                // enter 成功而走进去不成功 → 问题在面；两者都不成功 → 问题在握手。
                .then(Commands.literal("enter")
                        .executes(ctx -> 卷入最近(ctx.getSource()))
                )
                .then(Commands.literal("leave")
                        .executes(ctx -> 送出(ctx.getSource()))
                )

                // ---- 观测 ----
                .then(Commands.literal("list")
                        .executes(ctx -> 列出(ctx.getSource()))
                )
                .then(Commands.literal("faces")
                        .executes(ctx -> 统计面数(ctx.getSource()))
                )

                // ---- 存档占用 ----
                // 只报数不删：真正的删除在关服时自动做（见 结界空间回收器）。
                // 这条命令存在的意义是让「存档为什么变大」可被回答——
                // 没有它的话，磁盘占用是个完全不可观测的量。
                .then(Commands.literal("garbage")
                        .executes(ctx -> 统计垃圾(ctx.getSource()))
                )
        );
    }

    /**
     * 报出有多少块地方已无人可达，以及关服时会不会真的清掉。
     *
     * <h3>为什么这条命令<b>不</b>提供「立刻清理」</h3>
     * 运行中那些 region 文件正被原版的 IOWorker 持有，删了要么失败，
     * 要么被尚未落盘的写入重新造出半个文件。真正的删除只能在服务器
     * 完全停止之后做，故本命令只能报告，不能执行。
     *
     * <p>同时报出「能否按文件回收」：若有人把 {@code cellSpacing} 调成了
     * 非 512 的倍数，回收会整体跳过（理由见 {@code 结界空间回收器} 类注释）。
     * 那种情况下数字再大也不会被清掉，必须让人知道原因。</p>
     */
    private static int 统计垃圾(CommandSourceStack 源) {
        MinecraftServer server = 源.getServer();
        int 可回收 = 结界空间回收器.统计可回收(server);
        int 总数 = 结界空间册.获取空间数();
        boolean 能回收 = 结界空间回收器.可按文件回收();

        源.sendSuccess(() -> Component.literal(
                "结界维度空间占用："
                        + "\n  已开辟 " + 总数 + " 块地方"
                        + "\n  其中 " + 可回收 + " 块已无人可达（无主且未被展开）"
                        + "\n  " + (能回收
                        ? "关服时会自动删除它们的区块文件"
                        : "⚠ 格间距未与 region 边界（512）对齐，回收已停用；"
                        + "把 cellSpacing 调回 512 的倍数即可恢复")), false);
        return 可回收;
    }

    // ==================== 展开 / 收束 ====================

    /**
     * 在执行者位置展开一个结界。
     *
     * <h3>为什么<b>不</b>按视角旋转内容</h3>
     * 「窗口是一扇朝向固定的门」：进去之后站在哪、面朝哪，由内容作者声明
     * （{@code I结界内容#求入场点局部} 与 {@code 求入场朝向}），
     * 与进入之前人在哪、看向哪<b>完全解耦</b>。
     *
     * <p>那么内容再按视角转一次就是错的：入场锚点是绝对局部坐标，不随朝向动，
     * 而地形若转了 90°，塔就从"背后 10 格"跑到"侧面 10 格"去了。
     * 这两套机制只能留一套，留下的是入场锚点——它精确，
     * 而视角吸附最多有 45° 残差，永远做不到"一定在背后"。</p>
     *
     * <p>故这里恒传 {@code null} 朝向（即标准正面，不旋转）。
     * {@code 结界朝向} 那套换算仍留在代码里，供将来"同一份内容摆四个方位"
     * 这类需求使用，但它<b>不</b>参与入场方位的决定。</p>
     *
     * @param 模板ID     {@code null} 用默认模板
     * @param 请求半边长 传负数表示"用模板的默认值"
     * @param 请求竖直循环 {@code null} 表示"用模板的默认值"
     */
    private static int 展开(CommandSourceStack 源,
                            @Nullable ResourceLocation 模板ID,
                            double 请求半边长,
                            @Nullable Boolean 请求竖直循环) {
        ServerPlayer 玩家 = 源.getPlayer();
        if (玩家 == null) {
            源.sendFailure(Component.literal("此命令需要由玩家执行（要用你的位置与朝向）"));
            return 0;
        }

        // 未指定的几何参数从模板取，而不是从配置取：模板才是"这种结界该多大"
        // 的权威（配置只是模板的默认值来源）。取不到模板时注册表会兜底。
        结界模板 模板 = 结界模板注册表.获取或默认(模板ID);
        double 半边长 = 结界配置.夹紧半边长(
                请求半边长 > 0.0D ? 请求半边长 : 模板.默认半边长());
        boolean 竖直循环 = 请求竖直循环 != null ? 请求竖直循环 : 模板.默认竖直循环();

        结界实例 实例 = 结界管理器.展开(
                玩家.serverLevel(), 玩家.position(), 玩家.getUUID(),
                半边长, 竖直循环, 模板.ID(), null);
        if (实例 == null) {
            源.sendFailure(Component.literal(
                    "展开失败：结界维度不可用（检查 data/puellamagi/dimension/kekkai.json 是否加载）"));
            return 0;
        }

        源.sendSuccess(() -> Component.literal(
                "已展开结界 " + 短ID(实例)
                        + "，款式 " + 模板.ID()
                        + "，格号 " + 实例.获取格号()
                        + "，半边长 " + 半边长
                        + "，竖直循环 " + 竖直循环
                        + (模板.允许破坏方块() ? "，可挖" : "，不可挖")
                        + (模板.是否驻留() ? "，驻留（保留状态）" : "，每次重置")
                        + "（走进去即可进入）"), true);
        // 判据单独一行：它决定这个结界什么时候自己消失，而那是调试时最容易
        // 忘记、又最容易被误认为"结界坏了"的一件事（"我明明没动它，它怎么没了"）。
        源.sendSuccess(() -> Component.literal(
                "  收束判据：" + 实例.获取收束判据().描述()), false);
        return 1;
    }

    /**
     * 款式名 → 模板 ID。
     *
     * <p>不认识的名字<b>不报错</b>，只提示并回落到默认模板：命令是调试入口，
     * 打错一个名字就整条失败会让人以为是别的地方坏了。而回落之后
     * 输出里会明确写着实际用的是哪个款式（见 {@link #展开} 的成功消息）。</p>
     */
    @Nullable
    private static ResourceLocation 解析模板(CommandSourceStack 源, String 名) {
        ResourceLocation id = ResourceLocation.tryParse(
                名.contains(":") ? 名 : 常量.MOD_ID + ":" + 名);
        if (id == null || !结界模板注册表.含有(id)) {
            源.sendSystemMessage(Component.literal(
                    "未知款式 " + 名 + "，改用默认款式（/puellamagi kekkai templates 可列出全部）"));
            return null;
        }
        return id;
    }

    /**
     * 列出全部已注册款式，<b>按类别分两段</b>。
     *
     * <h3>为什么分段显示，而不是给命令加一个「类别」参数</h3>
     * 类别不是独立信息——它由款式的 {@code 结界重置策略} 完全决定。
     * 若让人在命令里手打一遍（{@code expand 战斗 <款式>}），就出现了
     * <b>第二个真相</b>：{@code expand 战斗 口袋空间} 该怎么办？
     * 要么静默忽略打进去的类别（那它是纯装饰），要么报错（那多打一个词
     * 只是为了让自己被拒绝）。两条都不好。
     *
     * <p>真正想要的是「一眼看出哪个是哪类」，那属于<b>展示层</b>。
     * 故命令仍是一层（{@code expand <款式>}），只在这里与补全里按类别归组，
     * 而类别永远只有模板一个来源，新增款式自动归位。</p>
     *
     * <p>每款附带入口形态的 {@code 获取说明()}：光看
     * {@code puellamagi:enclosing_box} 无法判断它跟 {@code surround_box}
     * 差在哪，而这两者的差别恰是「站着不动就能看见」与「必须跑出去才能看见」——
     * 曾经因为这一点被误判为渲染失效。</p>
     */
    private static int 列出模板(CommandSourceStack 源) {
        List<结界模板> 全部 = 结界模板注册表.按类别排序();
        源.sendSuccess(() -> Component.literal("共 " + 全部.size() + " 种款式："), false);

        // 已排序，故只需在类别变化时插一行标题——不必分两次遍历
        boolean 已出战斗段 = false;
        boolean 已出生存段 = false;
        for (结界模板 模板 : 全部) {
            if (模板.是否驻留()) {
                if (!已出生存段) {
                    源.sendSuccess(() -> Component.literal("【生存款：保留状态，可用 reset 重置】"), false);
                    已出生存段 = true;
                }
            } else if (!已出战斗段) {
                源.sendSuccess(() -> Component.literal("【战斗款：每次展开都是干净的一格】"), false);
                已出战斗段 = true;
            }
            源.sendSuccess(() -> Component.literal(打印一款(模板)), false);
        }
        return 全部.size();
    }

    /**
     * 一款的详情文本。
     *
     * <p>抽出来是因为 {@link #列出模板} 的循环体里已经有分段逻辑，
     * 两件事混在一处会让「加一个字段」和「改分段规则」互相干扰。</p>
     */
    private static String 打印一款(结界模板 模板) {
        I入口形态 形态 = 入口形态注册表.获取或默认(模板.入口形态ID());
        return "  " + 模板.ID()
                + "  内容=" + 模板.内容ID()
                + "  半边长=" + 模板.默认半边长()
                + (模板.允许破坏方块() ? "  可挖" : "  不可挖")
                + "\n      入口=" + 形态.获取ID() + "：" + 形态.获取说明();
    }

    /**
     * 重置某款驻留结界——「地形被弄坏了」的修复手段。
     *
     * <p>只对驻留款式有意义，故非驻留时明确报失败而不是假装成功
     * （理由见 {@code 结界管理器#重置驻留}）。</p>
     *
     * <p>作用于<b>执行者自己</b>的那一格：驻留册按「拥有者 + 款式」索引，
     * 而管理员替别人重置属于危险操作，不该混在调试命令里顺手做。</p>
     */
    private static int 重置驻留(CommandSourceStack 源, @Nullable ResourceLocation 模板ID) {
        ServerPlayer 玩家 = 源.getPlayer();
        if (玩家 == null) {
            源.sendFailure(Component.literal("此命令需要由玩家执行（要用你的身份查驻留册）"));
            return 0;
        }
        结界模板 模板 = 结界模板注册表.获取或默认(模板ID);
        if (!模板.是否驻留()) {
            源.sendFailure(Component.literal(
                    "款式 " + 模板.ID() + " 是每次重置的（战斗用），无需也无法重置"));
            return 0;
        }
        if (!结界管理器.重置驻留(源.getServer(), 玩家.getUUID(), 模板.ID())) {
            源.sendFailure(Component.literal(
                    "你没有 " + 模板.ID() + " 的驻留记录（从未进过，本来就是干净的）"));
            return 0;
        }
        源.sendSuccess(() -> Component.literal(
                "已弃用你的 " + 模板.ID()
                        + " 驻留格，下次进入会是全新的地形"
                        + "（旧格里搭的东西不再可达）"), true);
        return 1;
    }

    /**
     * 收束"我此刻所在的那个"结界。
     *
     * <p>不接受 ID 参数：UUID 手打不现实，而调试时想拆的几乎总是脚下这个。
     * 要批量拆用 {@code collapse all}。</p>
     */
    private static int 收束自己所在(CommandSourceStack 源) {
        ServerPlayer 玩家 = 源.getPlayer();
        if (玩家 == null) {
            源.sendFailure(Component.literal("此命令需要由玩家执行"));
            return 0;
        }
        MinecraftServer server = 源.getServer();

        结界实例 所属 = 结界管理器.查询所属(server, 玩家);
        if (所属 == null) {
            // 不在里面时退而拆"脚下那个"：站在外面对着自己刚开的结界执行
            // collapse 是最自然的操作，若这里直接失败会让人以为命令坏了。
            所属 = 结界管理器.查询可进入结界(server, 玩家.serverLevel(), 玩家.position());
        }
        if (所属 == null) {
            源.sendFailure(Component.literal("你既不在结界内，脚下也没有可收束的结界"));
            return 0;
        }

        String 标识 = 短ID(所属);
        if (!结界管理器.收束(server, 所属.获取ID())) {
            源.sendFailure(Component.literal("收束失败：结界 " + 标识 + " 已不存在"));
            return 0;
        }
        源.sendSuccess(() -> Component.literal("已收束结界 " + 标识), true);
        return 1;
    }

    private static int 收束全部(CommandSourceStack 源) {
        MinecraftServer server = 源.getServer();

        // 先整表快照再逐个收束：收束会从世界数据里摘除条目，
        // 直接在原集合上边遍历边删会抛 ConcurrentModificationException。
        List<结界实例> 全部 = new ArrayList<>(结界世界数据.获取(server).获取全部结界());
        int 计数 = 0;
        for (结界实例 实例 : 全部) {
            if (结界管理器.收束(server, 实例.获取ID())) {
                计数++;
            }
        }

        int 最终计数 = 计数;
        源.sendSuccess(() -> Component.literal("已收束 " + 最终计数 + " 个结界"), true);
        return 计数;
    }

    // ==================== 抹除 ====================

    private static int 抹除自己所在(CommandSourceStack 源) {
        ServerPlayer 玩家 = 源.getPlayer();
        if (玩家 == null) {
            源.sendFailure(Component.literal("此命令需要由玩家执行"));
            return 0;
        }
        MinecraftServer server = 源.getServer();

        // 与 收束自己所在 同一套定位逻辑：先看"我在谁里面"，再退到"我脚下有谁"。
        结界实例 所属 = 结界管理器.查询所属(server, 玩家);
        if (所属 == null) {
            所属 = 结界管理器.查询可进入结界(server, 玩家.serverLevel(), 玩家.position());
        }
        if (所属 == null) {
            源.sendFailure(Component.literal("你既不在结界内，脚下也没有可抹除的结界"));
            return 0;
        }

        String 标识 = 短ID(所属);
        if (!结界管理器.抹除(server, 所属.获取ID())) {
            源.sendFailure(Component.literal("抹除失败：结界 " + 标识 + " 已不存在"));
            return 0;
        }
        源.sendSuccess(() -> Component.literal("已抹除结界 " + 标识), true);
        return 1;
    }

    private static int 抹除全部(CommandSourceStack 源) {
        MinecraftServer server = 源.getServer();
        int 计数 = 结界管理器.抹除全部(server);
        源.sendSuccess(() -> Component.literal("已抹除 " + 计数 + " 个结界"), true);
        return 计数;
    }

    // ==================== 进出 ====================

    private static int 卷入最近(CommandSourceStack 源) {
        ServerPlayer 玩家 = 源.getPlayer();
        if (玩家 == null) {
            源.sendFailure(Component.literal("此命令需要由玩家执行"));
            return 0;
        }
        MinecraftServer server = 源.getServer();

        结界实例 目标 = 结界管理器.查询可进入结界(server, 玩家.serverLevel(), 玩家.position());
        if (目标 == null) {
            源.sendFailure(Component.literal("脚下没有结界"));
            return 0;
        }
        // 强制进入：命令是<b>显式指定</b>，不是"走进窗口面"。
        // 受展开中那 40 tick 限制会让"开完领域自己就进不去了"，
        // 而这恰恰是调试时最常做的一件事（理由见 结界管理器#卷入 的四参重载）。
        //
        // 落点走<b>入场锚点</b>而不是纯平移映射：命令进入与走进窗口进入
        // 必须落在同一个地方，否则用命令测出来的方位关系不能代表实际玩法。
        // 早先这里用 宿主到结界(当前位置)，于是站在结界北缘执行 enter
        // 就落在格子北缘，塔的相对方位每次都不同——那正是需要修掉的现象。
        if (!结界管理器.卷入(目标, 玩家, true)) {
            源.sendFailure(Component.literal("卷入失败：你可能已在别的结界内"));
            return 0;
        }
        源.sendSuccess(() -> Component.literal("已卷入结界 " + 短ID(目标)), true);
        return 1;
    }

    private static int 送出(CommandSourceStack 源) {
        ServerPlayer 玩家 = 源.getPlayer();
        if (玩家 == null) {
            源.sendFailure(Component.literal("此命令需要由玩家执行"));
            return 0;
        }
        if (!结界管理器.送出(玩家)) {
            源.sendFailure(Component.literal("你不在任何结界内"));
            return 0;
        }
        源.sendSuccess(() -> Component.literal("已送出结界"), true);
        return 1;
    }

    // ==================== 观测 ====================

    private static int 列出(CommandSourceStack 源) {
        MinecraftServer server = 源.getServer();
        var 全部 = 结界世界数据.获取(server).获取全部结界();
        if (全部.isEmpty()) {
            源.sendSuccess(() -> Component.literal("当前没有结界"), false);
            return 0;
        }

        // 一次取时刻，全部条目共用：逐个现取会让同一份输出里的"已存续"
        // 相差几 tick，而对照两次输出正是这条命令的用途。
        long 此刻 = server.overworld().getGameTime();
        源.sendSuccess(() -> Component.literal("共 " + 全部.size() + " 个结界："), false);
        for (结界实例 实例 : 全部) {
            源.sendSuccess(() -> Component.literal(
                    "  " + 短ID(实例)
                            + " 阶段=" + 实例.获取阶段()
                            + " 半边长=" + 实例.获取半边长()
                            + " 竖直循环=" + 实例.是否竖直循环()
                            + " 宿主=" + 实例.获取宿主维度().location()
                            + 格式化坐标(实例.获取宿主中心())
                            + " 结界侧=" + 格式化坐标(实例.获取结界中心())), false);
            // 存续与判据：一个卡在闭合推不动的结界，症状是"已存续一直涨、
            // 判据却始终不满足"。把两者摆在一起，这种情况一眼可见。
            源.sendSuccess(() -> Component.literal(
                    "      已存续=" + 实例.求已存续(此刻) + "t"
                            + " 判据=" + 实例.获取收束判据().描述()), false);
        }
        return 全部.size();
    }

    /**
     * 报出此刻真实存在的面数——判断侵蚀是否按预期推进的最直接依据。
     *
     * <h3>为什么这个数字比截图有用</h3>
     * 窗口面切片之后，"侵蚀到什么程度"就等于"六张大面里有几片被造了出来"。
     * 这个数会随展开进度从 0 涨到满，若它一直是 0 或一直是满，
     * 就说明进度曲线（{@code 结界阶段#求窗口开度}）或阶段推进坏了，
     * 而不必去猜是渲染问题。
     *
     * <p>同时报出循环面数：那组面恒为 4 或 6（取决于竖直循环），
     * 是个不该变的常量——变了就说明组装参数被谁改过。</p>
     */
    private static int 统计面数(CommandSourceStack 源) {
        ServerPlayer 玩家 = 源.getPlayer();
        if (玩家 == null) {
            源.sendFailure(Component.literal("此命令需要由玩家执行"));
            return 0;
        }
        MinecraftServer server = 源.getServer();

        结界实例 目标 = 结界管理器.查询所属(server, 玩家);
        if (目标 == null) {
            目标 = 结界管理器.查询可进入结界(server, 玩家.serverLevel(), 玩家.position());
        }
        if (目标 == null) {
            源.sendFailure(Component.literal("你既不在结界内，脚下也没有结界"));
            return 0;
        }

        long 此刻 = server.overworld().getGameTime();
        面组装器.侵蚀设置 侵蚀 = 结界管理器.求侵蚀设置(目标, 此刻, 0.0F);
        int 窗口面数 = 结界管理器.求窗口面(目标, 此刻).size();
        int 循环面数 = 结界管理器.求循环面(目标).size();

        结界实例 报告目标 = 目标;
        源.sendSuccess(() -> Component.literal(
                "结界 " + 短ID(报告目标) + " 面统计："
                        + "\n  窗口面（宿主→结界，切片）= " + 窗口面数
                        + "\n  循环面（结界内鬼打墙，整张）= " + 循环面数
                        + "\n  侵蚀进度 = " + String.format("%.3f", 侵蚀.进度())
                        + "  片边长 = " + 侵蚀.片边长()
                        + "  特征格数 = " + 侵蚀.特征格数()), false);
        return 窗口面数;
    }

    // ==================== 格式化 ====================

    /**
     * UUID 只取前 8 位。
     *
     * <p>完整 UUID 会把聊天栏撑满且无法辨认，而调试时只需要能区分"是不是同一个"。
     * 8 位十六进制在同时存在个位数结界的场景下不可能撞。</p>
     */
    private static String 短ID(结界实例 实例) {
        return 实例.获取ID().toString().substring(0, 8);
    }

    private static String 格式化坐标(Vec3 点) {
        return String.format("(%.1f, %.1f, %.1f)", 点.x, 点.y, 点.z);
    }
}
