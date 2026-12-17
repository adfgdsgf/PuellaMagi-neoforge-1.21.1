// 文件路径: src/main/java/com/v2t/puellamagi/core/event/client/客户端事件.java

package com.v2t.puellamagi.core.event.client;

import com.v2t.puellamagi.PuellaMagi;
import com.v2t.puellamagi.client.gui.hud.队友头像HUD;
import com.v2t.puellamagi.system.replay.client.客户端复刻管理器;
import com.v2t.puellamagi.client.客户端队伍缓存;
import com.v2t.puellamagi.client.gui.HUD编辑界面;
import com.v2t.puellamagi.client.gui.污浊度HUD;
import com.v2t.puellamagi.client.gui.心之种HUD;
import com.v2t.puellamagi.client.soulgem.灵魂宝石外观;
import com.v2t.puellamagi.client.gui.hud.可编辑HUD注册表;
import com.v2t.puellamagi.client.gui.搜身界面;
import com.v2t.puellamagi.client.slash.甩动触发器;
import com.v2t.puellamagi.client.slash.斩击波渲染器;
import com.v2t.puellamagi.client.slash.斩击拖影渲染器;
import com.v2t.puellamagi.core.registry.ModEntities;
import com.v2t.puellamagi.core.registry.ModMenuTypes;
import com.v2t.puellamagi.system.replay.input.玩家输入帧;
import com.v2t.puellamagi.system.skill.impl.斩击解技能;
import com.v2t.puellamagi.util.资源工具;
import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.client.客户端状态管理;
import com.v2t.puellamagi.client.蓄力状态管理;
import com.v2t.puellamagi.client.gui.技能栏HUD;
import com.v2t.puellamagi.client.gui.技能管理界面;
import com.v2t.puellamagi.client.keybind.按键绑定;
import com.v2t.puellamagi.core.network.packets.c2s.变身请求包;
import com.v2t.puellamagi.core.network.packets.c2s.技能按下请求包;
import com.v2t.puellamagi.core.network.packets.c2s.技能松开请求包;
import com.v2t.puellamagi.core.network.packets.c2s.预设切换请求包;
import com.v2t.puellamagi.util.能力工具;
import com.v2t.puellamagi.util.网络工具;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.FallingBlockRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

import java.util.List;

/**
 * 客户端事件处理
 * 处理按键输入、客户端初始化、HUD注册等
 */
public class 客户端事件 {

    // ==================== 按键状态追踪 ====================

    private static final boolean[] 技能键按住状态 = new boolean[6];

    /** 斩击解技能的ResourceLocation（缓存，避免每次创建） */
    private static final ResourceLocation 斩击解ID = 资源工具.本mod(斩击解技能.注册名);

    /**
     * MOD总线事件（客户端）
     */
    @EventBusSubscriber(modid = 常量.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static class ModBus {

        @SubscribeEvent
        public static void 注册按键(RegisterKeyMappingsEvent event) {
            for (var key : 按键绑定.获取所有按键()) {
                event.register(key);
            }
            PuellaMagi.LOGGER.info("Puella Magi 按键绑定注册完成");
        }

        @SubscribeEvent
        public static void 注册HUD(RegisterGuiLayersEvent event) {
            // 技能栏HUD
            event.registerAbove(
                    VanillaGuiLayers.HOTBAR,
                    资源工具.本mod("skill_bar"),
                    技能栏HUD.INSTANCE
            );

            // 污浊度HUD
            event.registerBelow(
                    VanillaGuiLayers.TAB_LIST,
                    资源工具.本mod("corruption_bar"),
                    污浊度HUD.INSTANCE
            );

            event.registerBelow(VanillaGuiLayers.TAB_LIST, 资源工具.本mod(心之种HUD.INSTANCE.获取HUD标识()), 心之种HUD.INSTANCE);

            // 队友头像HUD
            event.registerAbove(
                    VanillaGuiLayers.HOTBAR,
                    资源工具.本mod("teammate_avatar"),
                    队友头像HUD.INSTANCE
            );

            // 灾厄标记HUD（仅使用者可见，显示被标记目标头顶的强度环/易损）
            event.registerAbove(
                    VanillaGuiLayers.HOTBAR,
                    资源工具.本mod("calamity_mark"),
                    com.v2t.puellamagi.client.gui.hud.灾厄标记HUD.INSTANCE
            );

            // 肢体破坏诊断HUD（默认关闭；按诊断开关键或 /puellamagi debug destruction 切换）
            event.registerAbove(
                    VanillaGuiLayers.HOTBAR,
                    资源工具.本mod("destruction_debug"),
                    com.v2t.puellamagi.client.destruction.破坏诊断HUD.INSTANCE
            );

            PuellaMagi.LOGGER.info("Puella Magi HUD注册完成");
        }

        /**
         * 注册结界窗口合成着色器。
         *
         * <p>必须走这个事件而不是自己 new：在这里注册的着色器由原版管理生命周期，
         * 会随资源重载（F3+T、切资源包）一起重新编译。自己 new 则要么每帧编译一次，
         * 要么在资源包切换后留下失效的 GL 程序对象
         * （理由见 {@code 结界窗口着色器} 的类注释）。</p>
         */
        @SubscribeEvent
        public static void 注册着色器(RegisterShadersEvent event) {
            com.v2t.puellamagi.kekkai.client.结界窗口着色器.注册(event);
        }

        @SubscribeEvent
        public static void 注册实体渲染器(EntityRenderersEvent.RegisterRenderers event) {
            // 斩击波使用空渲染器：满足"必须有渲染器"的引擎约束，但默认不绘制任何内容
            // （斩击波默认不可见，可见性白名单在后续步骤实现）。
            event.registerEntityRenderer(ModEntities.SLASH_WAVE.get(), 斩击波渲染器::new);
            event.registerEntityRenderer(ModEntities.残肢.get(),
                    com.v2t.puellamagi.client.destruction.残肢实体渲染器::new);

            // 导向坠物直接复用原版下落方块渲染器：
            // 它本质就是一个会移动的下落方块，外观与原版铁砧/沙子等完全一致，
            // 无需自定义渲染逻辑，导向行为只发生在服务端的 tick 里。
            event.registerEntityRenderer(ModEntities.GUIDED_FALLING_BLOCK.get(), FallingBlockRenderer::new);

            PuellaMagi.LOGGER.info("Puella Magi 实体渲染器注册完成");
        }


        @SubscribeEvent
        public static void 注册菜单界面(RegisterMenuScreensEvent event) {
            event.register(ModMenuTypes.搜身菜单类型.get(), 搜身界面::new);
        }

        @SubscribeEvent
        public static void 客户端初始化(FMLClientSetupEvent event) {
            event.enqueueWork(() -> {
                // 初始化客户端状态管理
                客户端状态管理.初始化();

                灵魂宝石外观.注册模型属性();

                // 注册可编辑HUD
                注册可编辑HUD();

                PuellaMagi.LOGGER.info("Puella Magi 客户端初始化完成");
            });
        }

        /**
         * 注册所有可编辑的HUD到注册表
         */
        private static void 注册可编辑HUD() {
            // 技能栏HUD
            可编辑HUD注册表.注册(技能栏HUD.INSTANCE);

            // 污浊度HUD
            可编辑HUD注册表.注册(污浊度HUD.INSTANCE);
            可编辑HUD注册表.注册(心之种HUD.INSTANCE);

            PuellaMagi.LOGGER.info("可编辑HUD注册完成，共 {} 个",
                    可编辑HUD注册表.获取所有().size());
        }
    }

    /**
     * Forge总线事件（客户端）
     */
    @EventBusSubscriber(modid = 常量.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
    public static class ForgeBus {


        @SubscribeEvent
        public static void 客户端Tick开始(ClientTickEvent.Pre event) {
            // tick 开始时激活缓冲帧。
            客户端复刻管理器.tick同步();
        }

        @SubscribeEvent
        public static void 客户端Tick结束(ClientTickEvent.Post event) {
            // 结界：推进池内那些"不是当前世界"的世界。
            //
            // 原版 Minecraft#tick 只 tick mc.level 一个世界（它的世界观里玩家
            // 只可能在一个维度）。不补这一下，池里其余世界完全静止：时间不走、
            // 方块实体不动、实体不插值——透过窗口看到的另一个世界会像一张静止照片。
            //
            // 放在玩家判空之前：池的推进与玩家在不在无关，且此调用内部已自行判空。
            com.v2t.puellamagi.kekkai.client.客户端世界池.推进池内世界();

            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null) return;

            Player player = mc.player;

            // 客户端仅预测显示冷却；单机暂停时服务端不推进，客户端也不得先行扣完。
            if (!mc.isPaused()) {
                能力工具.获取技能能力(player).ifPresent(cap -> cap.tick());
            }

            // 录制中→ 无论Screen状态如何，每tick都必须上报输入
            if (客户端复刻管理器.是否录制中()) {
                上报录制输入(mc);
            }

            // 破坏诊断开关（调试工具，放在 GUI 判定之前——开关随时可用）
            while (按键绑定.破坏诊断键.consumeClick()) {
                boolean 开 = com.v2t.puellamagi.client.destruction.破坏诊断.切换();
                player.displayClientMessage(net.minecraft.network.chat.Component.literal(
                        "[破坏诊断] " + (开 ? "开启" : "关闭")), true);
            }

            while (按键绑定.适应界面键.consumeClick()) {
                if (mc.screen instanceof com.v2t.puellamagi.client.gui.适应界面 适应界面) 适应界面.onClose();
                else if (mc.screen == null) mc.setScreen(new com.v2t.puellamagi.client.gui.适应界面());
            }

            // K键：打开或关闭主面板
            while (按键绑定.技能栏编辑键.consumeClick()) {
                处理技能管理界面按键(mc, player);
            }

            // 甩动触发器现在在渲染帧中运行（客户端渲染事件），此处不再调用

            // 如果在GUI界面中，释放所有按住的按键
            if (mc.screen != null) {
                释放所有技能键(player);
                return;
            }

            // 以下按键只在游戏中（无GUI）时处理

            // 变身键
            while (按键绑定.变身键.consumeClick()) {
                处理变身按键(player);
            }

            // 技能键
            处理技能键状态(player);

            // 预设切换
            while (按键绑定.下一预设键.consumeClick()) {
                网络工具.发送到服务端(new 预设切换请求包(true));
            }
            while (按键绑定.上一预设键.consumeClick()) {
                网络工具.发送到服务端(new 预设切换请求包(false));
            }

            // R键：显示或隐藏技能释放栏
            while (按键绑定.技能栏折叠键.consumeClick()) {
                切换技能栏折叠(player);
            }
        }

        /**
         * 录制中上报输入数据
         */
        private static void 上报录制输入(Minecraft mc) {
            net.minecraft.client.player.LocalPlayer localPlayer = mc.player;
            if (localPlayer == null) return;
            net.minecraft.client.player.Input input = localPlayer.input;

            List<玩家输入帧.键盘事件> keyboardEvents = 客户端复刻管理器.获取并清空键盘事件();
            List<玩家输入帧.鼠标事件> mouseEvents = 客户端复刻管理器.获取并清空鼠标事件();
            // 高密度朝向采样：取走本 tick 内所有渲染帧累积的视角样本组，随上报包发往服务端（M2 数据通路）
            List<float[]> 视角样本 = 客户端复刻管理器.获取并清空视角样本();

            double cursorX = mc.mouseHandler.xpos();
            double cursorY = mc.mouseHandler.ypos();

            int hitType = 0;
            net.minecraft.core.BlockPos hitBlockPos = null;
            net.minecraft.core.Direction hitDirection = null;
            double hitX = 0, hitY = 0, hitZ = 0;
            boolean hitInside = false;
            int hitEntityId = -1;

            net.minecraft.world.phys.HitResult hitResult = 客户端复刻管理器.获取并清空射线结果();
            if (hitResult != null) {
                if (hitResult instanceof net.minecraft.world.phys.BlockHitResult blockHit
                        && hitResult.getType() != net.minecraft.world.phys.HitResult.Type.MISS) {
                    hitType = 1;
                    hitBlockPos = blockHit.getBlockPos();
                    hitDirection = blockHit.getDirection();
                    hitX = blockHit.getLocation().x;
                    hitY = blockHit.getLocation().y;
                    hitZ = blockHit.getLocation().z;
                    hitInside = blockHit.isInside();
                } else if (hitResult instanceof net.minecraft.world.phys.EntityHitResult entityHit) {
                    hitType = 2;
                    hitEntityId = entityHit.getEntity().getId();
                    hitX = entityHit.getLocation().x;
                    hitY = entityHit.getLocation().y;
                    hitZ = entityHit.getLocation().z;
                }
            }

            网络工具.发送到服务端(new com.v2t.puellamagi.core.network.packets.c2s.录制输入上报包(
                    input.forwardImpulse,
                    input.leftImpulse,
                    input.jumping,
                    input.shiftKeyDown,
                    localPlayer.isSprinting(),
                    localPlayer.getYRot(),
                    localPlayer.getXRot(),
                    localPlayer.getInventory().selected,
                    keyboardEvents,
                    mouseEvents,
                    cursorX, cursorY,
                    hitType, hitBlockPos, hitDirection,
                    hitX, hitY, hitZ, hitInside, hitEntityId,
                    视角样本
            ));
        }

        /**
         * 客户端断开连接时清除所有运行时缓存
         */
        @SubscribeEvent
        public static void 客户端断开连接(ClientPlayerNetworkEvent.LoggingOut event) {
            com.v2t.puellamagi.client.adaptation.客户端适应界面缓存.清除();
            客户端队伍缓存.清除全部();
            // 队友位置平滑状态：与队伍缓存同期清，防换服后远处队友带着上一局旧坐标出现
            com.v2t.puellamagi.client.team.队友位置解算.清除全部();
            // 力场护盾：清掉所有人的护盾显示状态，防换服后残留上一局的盾
            com.v2t.puellamagi.client.barrier.客户端护盾缓存.清除全部();
            // 接触涟漪同理：它是纯客户端的一次性动画，换服后没有任何依附对象
            com.v2t.puellamagi.client.barrier.客户端波纹缓存.清除全部();
            客户端复刻管理器.清除全部();
            // 结界：清客户端结界表与常驻世界池。
            //
            // 世界池尤其不能漏：它持有为结界维度新建的 ClientLevel 与 LevelRenderer，
            // 而那两样都绑着这一次连接的 ClientPacketListener。不清就换服的话，
            // 上个存档的地形会被画进新世界，且渲染器泄漏显存。
            com.v2t.puellamagi.kekkai.client.客户端结界缓存.清除全部();
            com.v2t.puellamagi.kekkai.client.客户端世界池.清除全部();
            // 客户端穿越判定的"上一帧眼位"：它是一条跨帧的线段起点。
            // 换服后若还留着上一局的坐标，下一帧就会拿一条横跨两个世界的
            // 巨大线段去和入口面求交，可能凭空判出一次穿越。
            com.v2t.puellamagi.kekkai.client.客户端穿越管理器.清除();
            // 窗口离屏画布：一张全屏 RGBA + 深度是数 MB，而下一局未必再进结界。
            // 与世界池同处释放，两者的生命周期本来就同起同落。
            com.v2t.puellamagi.kekkai.client.结界窗口缓冲.释放();
            // 时删虚影：清缓存 + 移除全部命运身载体（防换服后残留半透明假人）
            com.v2t.puellamagi.client.phantom.客户端命运虚影缓存.清除全部();
            com.v2t.puellamagi.client.phantom.命运身驱动器.清除全部();

            // 死亡抑制结论：清掉"谁不该显示死亡"的表，防换服后残留上一局的人不倒地
            com.v2t.puellamagi.system.death.死亡抑制管理器.清理客户端状态();

            // 预测握手：清掉待补确认的序号（防跨世界带着一个陈旧序号去结算别人的预测）
            com.v2t.puellamagi.client.prediction.预测握手修复器.清除();
            甩动触发器.清除全部();
            斩击拖影渲染器.清除全部();
            com.v2t.puellamagi.client.选中目标追踪器.清除();
            com.v2t.puellamagi.client.客户端灾厄标记缓存.清除();
            com.v2t.puellamagi.client.客户端技能开启缓存.清除全部();
            // 通用肢体破坏系统：客户端缓存随断连清理（防止换服后上一局状态残留）。
            com.v2t.puellamagi.client.destruction.残缺网格缓存.清除全部();
            com.v2t.puellamagi.client.destruction.残肢碎块缓存.清除全部();
            com.v2t.puellamagi.client.destruction.身体地图.清除全部();
            com.v2t.puellamagi.client.destruction.几何捕获器.清除全部();
            com.v2t.puellamagi.client.destruction.残缺渲染上下文.清除全部();
            com.v2t.puellamagi.client.destruction.模型部件映射器.清除全部();
            PuellaMagi.LOGGER.debug("客户端断开连接，已清除全部缓存");
        }

        private static void 处理技能管理界面按键(Minecraft mc, Player player) {
            if (mc.screen instanceof 技能管理界面 || mc.screen instanceof HUD编辑界面) {
                mc.setScreen(null);
                return;
            }

            if (mc.screen == null) {
                mc.setScreen(new 技能管理界面());
            }
        }

        /**
         * 处理技能键状态
         * 按住/松开逻辑：
         * - 按下时发送按下请求，如果是斩击解则激活甩动触发器
         * - 松开时发送松开请求，如果是斩击解则关闭甩动触发器
         */
        private static void 处理技能键状态(Player player) {
            if (!能力工具.是否已变身(player)) {
                释放所有技能键(player);
                return;
            }

            for (int i = 0; i < 按键绑定.技能键.length; i++) {
                boolean 当前按住 = 按键绑定.技能键[i].isDown();
                boolean 之前按住 = 技能键按住状态[i];

                if (当前按住 && !之前按住) {
                    boolean 修饰键 = 按键绑定.技能修饰键.isDown()
                            && 蓄力状态管理.获取槽位技能信息(player, i).filter(s -> s.支持修饰键()).isPresent();
                    if (!修饰键 && 检查技能是否冷却中(player, i)) continue;

                    技能键按住状态[i] = true;
                    网络工具.发送到服务端(new 技能按下请求包(i, 修饰键));
                    if (修饰键) continue;
                    蓄力状态管理.尝试开始蓄力(player, i);

                    // 按住式甩动激活：按下技能键时开启
                    检查并设置甩动触发器(player, i, true);

                    PuellaMagi.LOGGER.debug("技能键{} 按下（修饰键: {}）", i, 修饰键);
                } else if (!当前按住 && 之前按住) {
                    技能键按住状态[i] = false;
                    网络工具.发送到服务端(new 技能松开请求包(i));
                    蓄力状态管理.结束槽位蓄力(i);

                    // 按住式甩动关闭：松开技能键时关闭
                    检查并设置甩动触发器(player, i, false);

                    PuellaMagi.LOGGER.debug("技能键 {} 松开", i);
                }
            }
        }

        /**
         * 检查指定槽位的技能是否为斩击解，如果是则设置甩动触发器的激活状态
         *
         * @param player 玩家
         * @param slotIndex 槽位索引
         * @param 激活 true=按下时激活, false=松开时关闭
         */
        private static void 检查并设置甩动触发器(Player player, int slotIndex, boolean 激活) {
            能力工具.获取技能能力(player).ifPresent(cap -> {
                var preset = cap.获取当前预设();
                if (slotIndex >= preset.获取槽位数量()) return;

                var slotData = preset.获取槽位(slotIndex);
                if (slotData == null || slotData.是否为空()) return;

                ResourceLocation skillId = slotData.获取技能ID();
                if (斩击解ID.equals(skillId)) {
                    甩动触发器.设置激活(激活);
                    PuellaMagi.LOGGER.debug("客户端甩动触发器: {}", 激活 ? "激活" : "关闭");
                }
            });
        }

        private static boolean 检查技能是否冷却中(Player player, int slotIndex) {
            var capOpt = 能力工具.获取技能能力(player);
            if (capOpt.isEmpty()) return false;

            var cap = capOpt.get();
            var preset = cap.获取当前预设();
            if (slotIndex >= preset.获取槽位数量()) return false;

            var slotData = preset.获取槽位(slotIndex);
            if (slotData == null || slotData.是否为空()) return false;

            net.minecraft.resources.ResourceLocation skillId = slotData.获取技能ID();
            return cap.是否冷却中(skillId);
        }

        private static void 释放所有技能键(Player player) {
            for (int i = 0; i < 技能键按住状态.length; i++) {
                if (技能键按住状态[i]) {
                    技能键按住状态[i] = false;
                    网络工具.发送到服务端(new 技能松开请求包(i));
                    PuellaMagi.LOGGER.debug("技能键 {} 强制松开", i);
                }
            }
            蓄力状态管理.清除所有状态();
        }

        private static void 处理变身按键(Player player) {
            // 契约由服务端校验，客户端镜像尚未同步时不能吞掉按键。
            网络工具.发送到服务端(能力工具.是否已变身(player) ? new 变身请求包() : new 变身请求包(true,
                    com.v2t.puellamagi.client.transformation.外观目录.当前(player)));
        }

        private static void 切换技能栏折叠(Player player) {
            if (!能力工具.是否已变身(player)) {
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                        "message.puellamagi.skill_bar_requires_transform",
                        按键绑定.变身键.getTranslatedKeyMessage()), true);
                return;
            }
            boolean current = 客户端状态管理.技能栏是否折叠();
            客户端状态管理.设置技能栏折叠(!current);
            PuellaMagi.LOGGER.debug("技能栏折叠状态: {}", !current);
        }
    }
}
