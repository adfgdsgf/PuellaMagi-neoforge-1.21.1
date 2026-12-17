package com.v2t.puellamagi.system.replay.client;

import com.v2t.puellamagi.client.时间删除客户端处理器;
import com.v2t.puellamagi.mixin.access.MouseHandlerAccessor;
import com.v2t.puellamagi.system.replay.input.玩家输入帧;
import com.v2t.puellamagi.system.replay.frame.实体帧数据;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.annotation.Nullable;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 客户端复刻管理器
 *
 * 视角平滑：Catmull-Rom样条插值
 * 缓冲机制：网络包→缓冲区→ tick边界激活
 * 防瞬移：过渡保护机制
 * 键盘/鼠标事件：GLFW层录制+回放（自动兼容ESC/Screen/所有mod快捷键）
 */
@OnlyIn(Dist.CLIENT)
public class 客户端复刻管理器 {

        private static final Logger LOGGER = LoggerFactory.getLogger("PuellaMagi/ClientReplay");

        // ==================== 时间删除 ====================

        /** 时间删除中：回放继续但不控制本地玩家 */
        private static boolean 时间删除自由 = false;

        /**
         * 【实验开关】本体纯帧 lerp 驱动（§19 验证 LocalPlayer 能否被纯帧驱动）。
         *
         * true：回放期本体不走输入回放、不生成分身——改用"input清零 + lerpTo喂帧 + 不cancel让aiStep的lerp段平滑移动 + 边沿触发动作"，
         *       验证本体能否同时拿到 精准(纯帧不飘)+流畅(原生tick算动画)+第一人称完美。
         * false：现有分身路线（本体走输入回放、生成分身、相机按视角分流）。
         * 验证完根据效果定架构，再决定移除哪条。
         */
        public static boolean 本体纯帧实验 = true;

        public static boolean 是否本体纯帧实验() {
                return 本体纯帧实验;
        }

        /**
         * 进入时间删除自由状态
         * 回放继续（怪物帧驱动不停）但本地玩家不再被输入回放控制
         */
        public static void 进入时间删除() {
                时间删除自由 = true;
                // 本体在此刻从回放虚拟控制一次性交还给真实玩家（时删结束不再交还，避免二次误清）。
                交还本体控制();
                // 本体输入回放正式结束（清 p 帧）→ 时删期间/结束 输入回放活跃=false，
                // 故时删结束收空输入帧自然不进结尾保护分支（物理上走不到，无需特判）。
                结束输入回放();
                // 时删专属客户端处理（方块忽略列表初始化等，非"本体交还"通用动作）。
                时间删除客户端处理器.处理进入时删();
        }

        public static boolean 是否时间删除自由() {
                return 时间删除自由;
        }

        /**
         * 交还本体控制 —— 把本体从"回放虚拟控制"一次性交还给真实玩家。
         *
         * <p><b>唯一触发时机</b>：本体<b>脱离回放控制</b>那一刻，每条路<b>只调一次</b>：
         * <ul>
         *   <li>正常回放结束（无时删）：在 {@link #回放结束清理} 中调（此刻本体才脱离）。</li>
         *   <li>进入时删：在 {@link #进入时间删除} 中调（本体此刻脱离、立即自由）；
         *       <b>时删结束不再调</b>——早已交还，再调=对真实玩家做虚拟清理，破坏物理按键同步 / 误锁输入 /
         *       拉回位置，正是此前"位置被拉回 / 结尾保护误锁 / 清键脱节"三连 bug 的<b>同一病根</b>。</li>
         * </ul>
         * 把所有"虚拟控制 → 物理玩家"的交接动作<b>收归此一处</b>，不再散落各 cleanup 点逐个加守卫
         * （治本、非补丁：消灭"再冒一个清理点就再加一道守卫"的补丁循环）。</p>
         *
         * <p>四件事：①鼠标光标拉回真实位置（防视角暴转）②朝向旧值同步（防插值跳变）
         * ③重置方块破坏进度（防裂纹卡住）④清虚拟注入按键（本方法只在本体仍处虚拟控制态时被调，
         * 故此刻按键确是回放注入的虚拟残留、清之正确；交还后玩家物理按键不再被本方法触碰）。</p>
         */
        public static void 交还本体控制() {
                Minecraft mc = Minecraft.getInstance();

                // ① 鼠标光标拉回真实位置（回放期 xpos/ypos 被设录制值，不恢复则首次移动产生巨大 delta→视角暴转）
                if (mc.getWindow() != null) {
                        double[] realX = new double[1];
                        double[] realY = new double[1];
                        org.lwjgl.glfw.GLFW.glfwGetCursorPos(mc.getWindow().getWindow(), realX, realY);
                        MouseHandlerAccessor mouse = (MouseHandlerAccessor) mc.mouseHandler;
                        mouse.puellamagi$setXPos(realX[0]);
                        mouse.puellamagi$setYPos(realY[0]);
                }

                // ② 朝向旧值同步（防 yRotO/yRot 差异导致首帧插值跳变）
                LocalPlayer player = mc.player;
                if (player != null) {
                        player.yRotO = player.getYRot();
                        player.xRotO = player.getXRot();
                        player.yHeadRotO = player.getYHeadRot();
                }

                // ③ 重置方块破坏进度（时删/回放时可能正在破坏方块→裂纹卡住）
                if (mc.gameMode != null) {
                        mc.gameMode.stopDestroyBlock();
                }

                // ④ 清虚拟注入按键（仅清回放注入残留；交还后玩家物理按键由 GLFW 自管，本方法不再触碰）
                Map<String, net.minecraft.client.KeyMapping> allKeys =
                        com.v2t.puellamagi.mixin.access.KeyMappingAccessor.puellamagi$getAll();
                for (net.minecraft.client.KeyMapping key : allKeys.values()) {
                        key.setDown(com.v2t.puellamagi.client.input.物理按键同步器.物理是否按下(key));
                        ((com.v2t.puellamagi.mixin.access.KeyMappingAccessor) key).puellamagi$setClickCount(0);
                }
        }


        // ==================== 实体帧数据 ====================

        private static final Map<UUID, 实体帧数据> 当前帧表 = new HashMap<>();
        private static final Map<UUID, 实体帧数据> 上一帧表 = new HashMap<>();

        /**
         * 当前 tick 的高密度朝向样本（每玩家本 tick 内所有渲染帧的视角增量组）
         *
         * <p>与 {@link #当前帧表} 同生命周期：每 tick 由 {@link #接收鼠标样本} clear+重填。
         * 渲染帧驱动（M4）按 partialTick 在本组内做累积曲线插值，还原 tick 内真实转头曲线。</p>
         */
        private static final Map<UUID, List<float[]>> 当前帧鼠标样本表 = new HashMap<>();

        /**
         * 高密度朝向样本·缓冲槽（网络包到达即落入，tick 对齐后才切到 {@link #当前帧鼠标样本表} 生效）
         *
         * <p>【为什么要双槽】网络包到达时机与客户端 tick 边界不对齐（网络抖动：某 tick 没到、某 tick 到两个）。
         * 若到达即生效，渲染帧 getFrameTime() 的 [0,1] 时间轴会在中途换组 → 累积值在 tick 边界跳变 → 掉帧感。
         * 故仿照输入帧 p0/p1/p2 的节奏：包到达只写缓冲槽，{@link #tick同步} 在 tick 对齐处统一切换 →
         * 一个 tick 内 getFrameTime 始终对应同一组样本，边界不跳。</p>
         */
        private static final Map<UUID, List<float[]>> 缓冲鼠标样本表 = new HashMap<>();

        /**
         * 被锁定玩家UUID集合（由帧同步包每帧更新）
         *
         * 客户端用于区分"被控制实体"和"被锁定玩家"：
         * - 被控制实体（怪物等）：cancel tick + 帧数据完整驱动
         * - 被锁定玩家：不cancel tick（让MC自己处理动画），只做位置/朝向插值
         */
        private static final Set<UUID> 被锁定玩家集合 = new HashSet<>();

        // ==================== 输入帧（历史 +缓冲） ====================

        @Nullable
        private static 玩家输入帧 缓冲输入帧 = null;

        @Nullable
        private static 玩家输入帧 p0帧 = null;
        @Nullable
        private static 玩家输入帧 p1帧 = null;
        @Nullable
        private static 玩家输入帧 p2帧 = null;

        private static boolean 输入回放活跃 = false;

        // ==================== 过渡保护 ====================

        private static boolean 过渡保护 = false;

        // ==================== 结尾保护 ====================

        private static int 结尾保护剩余 = 0;
        private static final int 结尾保护时长 = 8;

        // ==================== 通用状态 ====================

        /**
         * 录制引用计数（替代原来的布尔值）
         *
         * 多人场景下，一个客户端可能同时被多个录制者录制（A录B，C也录B）
         * 每收到一个"开始录制"通知加1，每收到一个"停止录制"通知减1
         * 只有减到0才真正清除事件队列和设为非录制状态
         * 避免A先停止录制时把B正在进行的录制也中断
         */
        private static int 录制引用计数 = 0;
        private static boolean 活跃 = false;

        /**
         * 贴合世代号（单调递增）。仅在"玩家状态被回放系统瞬间重置"的两个时刻 +1：
         *   ①回放开始、第一帧数据到位 ②回放结束清理。
         * 供 {@link com.v2t.puellamagi.foundation.math.平滑追逐值} 判定"该贴合的瞬跳"——世代变=贴合一次，
         * 其余帧（含回放中途录制的剧变、平时游戏）一律平滑。详见该类注释。
         */
        private static int 贴合世代 = 0;

        // ==================== 键盘/鼠标事件队列（录制用） ====================

        /**
         * 恢复初始按键状态（收到服务端通知时立刻调用）
         *
         * 遍历键名列表 → 找到对应KeyMapping → setDown(true)
         * 立刻设置，不等重放输入事件
         * → 下一帧handleKeybinds检查时已经是正确状态
         * → 所有mod的按键都恢复
         */
        public static void 恢复初始按键(List<String> keyNames) {
                Minecraft mc = Minecraft.getInstance();
                Map<String, net.minecraft.client.KeyMapping> allKeys =
                        com.v2t.puellamagi.mixin.access.KeyMappingAccessor.puellamagi$getAll();

                for (String name : keyNames) {
                        net.minecraft.client.KeyMapping key = allKeys.get(name);
                        if (key == null) continue;

                        //跳过MC的攻击和使用键（由初始状态恢复单独管）
                        if (key == mc.options.keyAttack || key == mc.options.keyUse) continue;

                        key.setDown(true);
                }
        }

        /**
         * 录制期间累积的键盘事件
         * GLFW回调线程写入，tick结束时客户端事件读取并清空
         * 用CopyOnWriteArrayList避免并发问题
         */
        private static final List<玩家输入帧.键盘事件> 键盘事件队列 = new CopyOnWriteArrayList<>();
        private static final List<玩家输入帧.鼠标事件> 鼠标事件队列 = new CopyOnWriteArrayList<>();

        /**
         * 录制期间累积的视角样本（高密度朝向采样）
         *
         * <p>每个 {@code float[]={yaw角度增量, pitch角度增量}}，由 EpitaphReplayMouseMixin 在
         * turnPlayer（渲染帧级）施加完角度后采集一次 → 一 tick 内累积多个=该 tick 的真实转头曲线。
         * tick 末由 客户端事件.上报录制输入 取走清空、随上报包发往服务端。</p>
         * <p>turnPlayer 在主线程渲染调用，与 tick 收口同线程；仍用 CopyOnWriteArrayList 与键鼠队列风格统一、稳妥。</p>
         */
        private static final List<float[]> 视角样本队列 = new CopyOnWriteArrayList<>();

        /**
         * 延迟事件队列
         *
         * 回放注入键盘事件时，如果某个事件导致Screen状态变化（如E键打开背包），
         * 剩余事件不能在同一帧注入（Screen会消费掉），需要延迟到下一帧。
         *
         * 同理鼠标事件也需要延迟队列。
         */
        private static final List<玩家输入帧.键盘事件> 延迟键盘事件 = new ArrayList<>();
        private static final List<玩家输入帧.鼠标事件> 延迟鼠标事件 = new ArrayList<>();

        /**
         * 重放标记：回放注入的事件不要被Mixin拦截
         */
        private static boolean 正在重放事件 = false;

        private 客户端复刻管理器() {}

        // ==================== 键盘/鼠标事件录制 ====================


        /**
         * 录制键盘事件（由Mixin在GLFW回调时调用）
         */
        public static void 添加键盘事件(int keyCode, int scanCode, int action, int modifiers) {
                键盘事件队列.add(new 玩家输入帧.键盘事件(keyCode, scanCode, action, modifiers));
        }

        /**
         * 录制鼠标事件（由Mixin在GLFW回调时调用）
         */
        public static void 添加鼠标事件(int button, int action, int modifiers, double cursorX, double cursorY) {
                鼠标事件队列.add(new 玩家输入帧.鼠标事件(button, action, modifiers, cursorX, cursorY));
        }

        /**
         * 获取并清空键盘事件队列（发包时调用）
         */
        public static List<玩家输入帧.键盘事件> 获取并清空键盘事件() {
                List<玩家输入帧.键盘事件> result = new ArrayList<>(键盘事件队列);
                键盘事件队列.clear();
                return result;
        }

        /**
         * 获取并清空鼠标事件队列（发包时调用）
         */
        public static List<玩家输入帧.鼠标事件> 获取并清空鼠标事件() {
                List<玩家输入帧.鼠标事件> result = new ArrayList<>(鼠标事件队列);
                鼠标事件队列.clear();
                return result;
        }

        /**
         * 采集一个视角样本（由 EpitaphReplayMouseMixin 在 turnPlayer 施加完角度后调用）
         *
         * @param yaw角度增量   这一渲染帧 yRot 的实际变化量（已 wrapDegrees）
         * @param pitch角度增量 这一渲染帧 xRot 的实际变化量
         */
        public static void 采集视角样本(float yaw角度增量, float pitch角度增量) {
                视角样本队列.add(new float[]{yaw角度增量, pitch角度增量});
        }

        /**
         * 获取并清空本 tick 的视角样本组（发包时调用）
         *
         * @return 本 tick 内所有渲染帧的视角样本（可能为空 List，空 tick 也返回空表占位）
         */
        public static List<float[]> 获取并清空视角样本() {
                List<float[]> result = new ArrayList<>(视角样本队列);
                视角样本队列.clear();
                return result;
        }

        // ==================== 键盘/鼠标事件回放 ====================

        /**
         * 是否正在重放事件（Mixin用来判断是否放行）
         */
        public static boolean 是否正在重放事件() {
                return 正在重放事件;
        }

        // ==================== 初始鼠标状态（录制开始时进行中的操作） ====================



        /**
         * 重放指定帧的键盘和鼠标事件
         *
         * 直接调MC的处理方法→ 和真实按键一模一样
         * → KeyMapping更新、Screen收到按键、mod快捷键触发
         *
         * Screen状态变化保护机制：
         * 注入每个事件后检查Screen是否发生变化（如E键打开/关闭背包）
         * 如果变化了，剩余事件存入延迟队列，下一帧再注入
         * → 防止同一帧内Screen消费后续事件导致行为不一致
         *
         * @param frame 要重放的输入帧
         */
        private static void 重放帧事件(玩家输入帧 frame) {
                Minecraft mc = Minecraft.getInstance();
                if (mc.getWindow() == null) return;
                long window = mc.getWindow().getWindow();

                // 设置鼠标光标位置（容器操作精确还原）
                // 仅在没有鼠标事件时设帧级光标位置
                // 有鼠标事件时，每个事件自带精确的事件发生时刻的光标坐标
                // → 在注入鼠标事件列表()中逐个设置，比帧级光标更精确
                if (frame.获取鼠标事件列表().isEmpty()) {
                        MouseHandlerAccessor mouseAccessor = (MouseHandlerAccessor) mc.mouseHandler;
                        mouseAccessor.puellamagi$setXPos(frame.获取光标X());
                        mouseAccessor.puellamagi$setYPos(frame.获取光标Y());
                }

                正在重放事件 = true;
                try {
                        List<玩家输入帧.键盘事件> thisKeys = frame.获取键盘事件列表();
                        注入键盘事件列表(mc, window, thisKeys);

                        List<玩家输入帧.鼠标事件> thisMouse = frame.获取鼠标事件列表();
                        注入鼠标事件列表(mc, window, thisMouse);
                } finally {
                        正在重放事件 = false;
                }
        }

        /**
         * 注入键盘事件列表（带Screen变化检测）
         *
         * 每注入一个事件后，检查Screen是否变化
         * 变化则将剩余事件存入延迟队列，下一帧继续注入
         */
        private static void 注入键盘事件列表(Minecraft mc, long window, List<玩家输入帧.键盘事件> events) {
                if (events.isEmpty()) return;

                KeyboardHandler keyboard = mc.keyboardHandler;
                net.minecraft.client.gui.screens.Screen 注入前Screen = mc.screen;

                for (int i = 0; i < events.size(); i++) {
                        玩家输入帧.键盘事件 event = events.get(i);
                        keyboard.keyPress(window, event.keyCode(), event.scanCode(),
                                event.action(), event.modifiers());

                        // 检查Screen状态是否变化
                        if (mc.screen != 注入前Screen) {
                                // 【已删除·强关暂停Screen补丁】原先回放中一出现暂停Screen就 setScreen(null)
                                // 强行关掉，理由是"单人模式暂停会冻结tick导致回放死锁、玩家关不掉"。
                                // 真因是 ESC 被键盘闸门一刀切拦掉、玩家自己关不掉，系统只好替他动手（对症不对因）。
                                // 现 ESC 属【戏外】无条件放行（见 输入归属判定器）→ 玩家自己就能开关暂停，
                                // 该补丁的存在前提消失。暂停即真暂停、回放随之停住，概念正确（用户确认）。

                                // Screen变化了 → 剩余事件延迟到下一帧
                                if (i + 1 < events.size()) {
                                        延迟键盘事件.addAll(events.subList(i + 1, events.size()));
                                        LOGGER.debug("Screen变化: {} → {}, 延迟{}个键盘事件到下一帧",
                                                注入前Screen == null ? "null" : 注入前Screen.getClass().getSimpleName(),
                                                mc.screen == null ? "null" : mc.screen.getClass().getSimpleName(),
                                                events.size() - i - 1);
                                }
                                return;
                        }
                }
        }

        /**
         * 注入鼠标事件列表（带Screen变化检测）
         *
         * 同键盘事件，每注入一个后检查Screen状态
         */
        private static void 注入鼠标事件列表(Minecraft mc, long window, List<玩家输入帧.鼠标事件> events) {
                if (events.isEmpty()) return;

                com.v2t.puellamagi.mixin.access.MouseHandlerAccessor mouse =
                        (com.v2t.puellamagi.mixin.access.MouseHandlerAccessor) mc.mouseHandler;
                net.minecraft.client.gui.screens.Screen 注入前Screen = mc.screen;

                for (int i = 0; i < events.size(); i++) {
                        玩家输入帧.鼠标事件 event = events.get(i);

                        // C2S 闸门方案（§15）：左右键正常注入 → 触发客户端预测产生动画 → 发包，
                        // 改世界的后果由 EpitaphReplayC2SGateMixin 在发包出口拦掉，此处不再过滤注入。
                        mouse.puellamagi$setXPos(event.cursorX());
                        mouse.puellamagi$setYPos(event.cursorY());
                        mouse.puellamagi$invokeOnPress(window, event.button(), event.action(), event.modifiers());

                        // 检查Screen状态是否变化
                        if (mc.screen != 注入前Screen) {
                                if (i + 1 < events.size()) {
                                        延迟鼠标事件.addAll(events.subList(i + 1, events.size()));
                                        LOGGER.debug("Screen变化: {} → {}, 延迟{}个鼠标事件到下一帧",
                                                注入前Screen == null ? "null" : 注入前Screen.getClass().getSimpleName(),
                                                mc.screen == null ? "null" : mc.screen.getClass().getSimpleName(),
                                                events.size() - i - 1);
                                }
                                return;
                        }
                }
        }

        /**
         * 回放键盘和鼠标事件（当前帧p2）
         *
         * 在tick开始时调用（tick同步里）
         * 先处理上一帧因Screen变化而延迟的事件，再处理当前帧
         */
        private static void 重放输入事件() {
                if (!输入回放活跃 || p2帧 == null) return;

                // 先处理延迟的事件（上一帧因Screen变化而暂存的）
                处理延迟事件();

                重放帧事件(p2帧);
        }

        /**
         * 处理延迟事件队列
         *
         * 延迟队列中的事件在下一帧注入
         * 注入时同样检测Screen变化，如果再次变化则继续延迟
         */
        private static void 处理延迟事件() {
                Minecraft mc = Minecraft.getInstance();
                if (mc.getWindow() == null) return;
                long window = mc.getWindow().getWindow();

                if (延迟键盘事件.isEmpty() && 延迟鼠标事件.isEmpty()) return;

                正在重放事件 = true;
                try {
                        if (!延迟键盘事件.isEmpty()) {
                                List<玩家输入帧.键盘事件> pending = new ArrayList<>(延迟键盘事件);
                                延迟键盘事件.clear();
                                注入键盘事件列表(mc, window, pending);
                        }

                        if (!延迟鼠标事件.isEmpty()) {
                                List<玩家输入帧.鼠标事件> pending = new ArrayList<>(延迟鼠标事件);
                                延迟鼠标事件.clear();
                                注入鼠标事件列表(mc, window, pending);
                        }
                } finally {
                        正在重放事件 = false;
                }
        }

        // ==================== 接收网络数据 ====================

        public static void 接收帧(UUID 使用者UUID, List<实体帧数据> 帧列表, List<实体帧数据> 上一帧列表param) {
                if (帧列表.isEmpty()) {
                        回放结束清理();
                        return;
                }

                // 第一帧到达时启动过渡保护（从这里启动而非按键时）
                // 单人场景：按键→服务端回放→第一帧到达→过渡保护→输入帧到达→保护关闭（1-2tick）
                // 多人场景：按键→等待→回放开始→第一帧到达→过渡保护→输入帧到达→保护关闭
                // 避免多人等待期间过渡保护一直生效导致鼠标无法操控
                if (!活跃) {
                        过渡保护 = true;
                        // 回放开始、数据首次到位 = 一次瞬跳（如污浊度从当前真实值砸成录制起点）→ 世代+1，HUD 贴合不渐变。
                        贴合世代++;
                        LOGGER.debug("第一帧回放数据到达，启动过渡保护");
                }

                当前帧表.clear();
                上一帧表.clear();

                for (实体帧数据 frame : 帧列表) {
                        当前帧表.put(frame.获取UUID(), frame);
                }

                for (实体帧数据 frame : 上一帧列表param) {
                        上一帧表.put(frame.获取UUID(), frame);
                }

                活跃 = true;

                // §17 AI分身：本地玩家的命运帧已下发（本体属被锁定玩家，帧表含其UUID）→ 生成分身镜像本体重演。
                // 【本体纯帧实验】开关打开时不生成分身——本体自己用纯帧 lerp 驱动演（见 EpitaphReplayClientLevelMixin 本地玩家分支）。
                if (!本体纯帧实验) {
                        LocalPlayer 本体 = Minecraft.getInstance().player;
                        net.minecraft.client.multiplayer.ClientLevel level = Minecraft.getInstance().level;
                        if (本体 != null && level != null && 当前帧表.containsKey(本体.getUUID())) {
                                com.v2t.puellamagi.client.clone.分身驱动器.确保分身(本体, level);
                        }
                }
        }

        public static void 接收输入帧(Map<UUID, 玩家输入帧> 输入帧表) {
                if (输入帧表.isEmpty()) {
                        缓冲输入帧 = null;
                        if (输入回放活跃) {
                                // 结尾保护：输入回放结束防残留 clickCount 误触放方块（8 tick 强制 hitResult=MISS）。
                                // 时删玩家走不到这里——进时删时已 结束输入回放()→输入回放活跃=false，故无需特判时删。
                                结尾保护剩余 = 结尾保护时长;
                                结束输入回放();
                        }
                        return;
                }

                LocalPlayer local = Minecraft.getInstance().player;
                if (local == null) return;
                if (!输入帧表.containsKey(local.getUUID())) return;

                缓冲输入帧 = 输入帧表.get(local.getUUID());
            }

        /**
         * 接收本 tick 的高密度朝向样本（由帧同步包每帧调用）
         *
         * <p>每个 value 是该玩家本 tick 内所有渲染帧的视角增量组 {@code float[]={yaw增量, pitch增量}}。
         * 与帧表同步整体替换；M4 渲染帧驱动据此在 tick 内逐渲染帧累积逼近朝向终点。</p>
         */
        public static void 接收鼠标样本(Map<UUID, List<float[]>> 鼠标样本表) {
                // 只写缓冲槽，不直接生效；由 tick同步() 在 tick 对齐处切换到当前帧鼠标样本表（防掉帧，见缓冲鼠标样本表注释）。
                缓冲鼠标样本表.clear();
                if (鼠标样本表 != null) {
                        缓冲鼠标样本表.putAll(鼠标样本表);
                }
        }

        /**
         * 获取指定实体本 tick 的高密度朝向样本组（M4 渲染帧驱动用）
         *
         * @return 本 tick 渲染帧样本组；无样本（旧录像/空 tick）返回 null，调用方退化回 Catmull-Rom/线性
         */
        @Nullable
        public static List<float[]> 获取当前帧鼠标样本(UUID entityUUID) {
                return 当前帧鼠标样本表.get(entityUUID);
        }

        // ==================== 高密度朝向插值（M4 渲染帧驱动） ====================

        /**
         * 高密度朝向插值·YRot（渲染帧粒度）
         *
         * <p>用本 tick 的渲染帧样本曲线，在 [上一tick终点 → 本tick终点] 之间还原"真实转头曲线"。
         * 样本是录制时 turnPlayer 实际施加的角度增量（鼠标几百Hz真实采集），按 partialTick 累积逼近，
         * 替代原版 20fps 端点线性插值——后者在 tick 边界把一整段大转头压成瞬跳，即"甩"。</p>
         *
         * @param uuid        本地玩家本体
         * @param partialTick 渲染帧插值系数 [0,1]
         * @return 插值 yRot；无样本/缺帧（旧录像、空组）返回 NaN → 调用方退化回原线性插值（旧行为，安全）
         */
        /**
         * 高密度朝向插值·YRot（渲染帧粒度·形状比例版）
         *
         * <p><b>设计（第三次失败后的正解）</b>：端点<b>不再用 p1/p2</b>（输入帧时钟，与 yBob 走的 getYRot
         * 实体帧时钟错位一帧 → 更甩）。改用调用方传入的 <b>原版同一对</b> 端点 起点yRot(=yRotO)→终点yRot(=getYRot)，
         * 与原版 rotLerp、与 yBob 天生同一拍。样本<b>只决定"两端点之间中间怎么走"的形状比例</b>，不提供绝对角。</p>
         *
         * <p>算法：进度比 = 样本累积到pt / 本tick样本总和；hy = 起点 + wrapDegrees(终点−起点) × 进度比。
         * pt=1 时进度比=1 → hy=终点=getYRot（与 yBob 完美对齐）。样本总和≈0（无转头）时退化为标准 rotLerp(进度比=pt)。
         * <b>最差情形=原版 rotLerp，绝不会比原版更甩</b>；有转头时按真实加减速比例还原形状。</p>
         *
         * @param uuid        本地玩家本体（取样本组）
         * @param 起点yRot     本帧渲染插值起点（调用方传 entity.yRotO，与原版同源）
         * @param 终点yRot     本帧渲染插值终点（调用方传 entity.getYRot()，与原版同源）
         * @param partialTick 渲染帧插值系数 [0,1]
         * @return 插值 yRot；无样本（旧录像/空组）返回 NaN → 调用方退回原 rotLerp
         */
        public static float 获取高密度插值YRot(UUID uuid, float 起点yRot, float 终点yRot, float partialTick) {
                List<float[]> 样本组 = 当前帧鼠标样本表.get(uuid);
                if (样本组 == null || 样本组.isEmpty()) {
                        return Float.NaN;
                }

                int N = 样本组.size();
                float 总和 = 0f;
                for (float[] s : 样本组) 总和 += s[0];

                // 进度比：样本累积到 pt 的位置 / 总和。总和≈0 时退化为 pt（标准 rotLerp）。
                float 进度比;
                if (Math.abs(总和) < 1.0e-4f) {
                        进度比 = partialTick;
                } else {
                        float pos = partialTick * N;
                        int i = Mth.floor(pos);
                        if (i > N) i = N;
                        float f = pos - i;
                        float 累积 = 0f;
                        for (int k = 0; k < i && k < N; k++) 累积 += 样本组.get(k)[0];
                        if (i < N) 累积 += 样本组.get(i)[0] * f;
                        进度比 = 累积 / 总和;
                }

                // 端点差用 wrapDegrees 取最短弧 → 穿越 ±180 也得真实小跨度；起点+按比例推进。
                float hy = 起点yRot + Mth.wrapDegrees(终点yRot - 起点yRot) * 进度比;
                return hy;
        }

        /**
         * 高密度朝向插值·XRot（pitch，渲染帧粒度·形状比例版）
         *
         * <p>同 YRot：端点用调用方传入的原版同源 起点xRot→终点xRot；样本只定形状比例。pitch 不环绕，最终 clamp ±90。</p>
         */
        public static float 获取高密度插值XRot(UUID uuid, float 起点xRot, float 终点xRot, float partialTick) {
                List<float[]> 样本组 = 当前帧鼠标样本表.get(uuid);
                if (样本组 == null || 样本组.isEmpty()) {
                        return Float.NaN;
                }

                int N = 样本组.size();
                float 总和 = 0f;
                for (float[] s : 样本组) 总和 += s[1];

                float 进度比;
                if (Math.abs(总和) < 1.0e-4f) {
                        进度比 = partialTick;
                } else {
                        float pos = partialTick * N;
                        int i = Mth.floor(pos);
                        if (i > N) i = N;
                        float f = pos - i;
                        float 累积 = 0f;
                        for (int k = 0; k < i && k < N; k++) 累积 += 样本组.get(k)[1];
                        if (i < N) 累积 += 样本组.get(i)[1] * f;
                        进度比 = 累积 / 总和;
                }

                // pitch 不环绕，直接线性端点差按比例推进。
                float hx = 起点xRot + (终点xRot - 起点xRot) * 进度比;
                return Mth.clamp(hx, -90.0f, 90.0f);
        }

        /**
         * 接收被锁定玩家集合（由帧同步包每帧调用）
         *
         * 客户端用来区分：被控制实体（cancel tick）vs 被锁定玩家（只做位置插值）
         */
        public static void 接收被锁定玩家集合(Set<UUID> lockedPlayers) {
                被锁定玩家集合.clear();
                被锁定玩家集合.addAll(lockedPlayers);
        }

        /**
         * 查询实体是否是被锁定玩家（不应cancel tick）
         *
         * 被锁定玩家在其他客户端上不应该cancel tick，因为cancel tick会停止动画
         * 应该让MC自己tick处理动画，只用帧数据做位置/朝向插值
         */
        public static boolean 实体是否被锁定玩家(UUID entityUUID) {
                return 被锁定玩家集合.contains(entityUUID);
        }

        // ==================== Tick同步 ====================

        public static void tick同步() {
                if (结尾保护剩余 > 0) {
                        结尾保护剩余--;
                }

                if (缓冲输入帧 == null) return;

                // 时间删除中不接受新的输入帧
                if (时间删除自由) {
                        缓冲输入帧 = null;
                        return;
                }

                boolean 之前未激活 = !输入回放活跃;

                p0帧 = p1帧;
                p1帧 = p2帧;
                p2帧 = 缓冲输入帧;
                缓冲输入帧 = null;

                // 高密度朝向样本同节奏切换：tick 对齐处把缓冲槽切到生效槽（与 p0/p1/p2 推进同一时钟，防掉帧）。
                当前帧鼠标样本表.clear();
                当前帧鼠标样本表.putAll(缓冲鼠标样本表);

                if (p1帧 != null && 之前未激活) {
                        // 首次激活：p1是被跳过的第一帧，先补放它的事件
                        输入回放活跃 = true;
                        过渡保护 = false;
                        重放帧事件(p1帧);
                } else if (p1帧 != null) {
                        输入回放活跃 = true;
                        过渡保护 = false;
                }

                // 重放当前帧（p2）的键盘/鼠标事件
                重放输入事件();
        }

        // ==================== 过渡保护 ====================

        public static void 启动过渡保护() {
                过渡保护 = true;
        }

        // ==================== 状态查询 ====================

        public static boolean 是否需要接管() {
                // 时间删除中不接管
                if (时间删除自由) return false;
                return 过渡保护 || 输入回放活跃 || 结尾保护剩余 > 0;
        }

        public static boolean 是否过渡保护中() {
                return 过渡保护;
        }

        public static boolean 是否结尾保护中() {
                return 结尾保护剩余 > 0;
        }

        // ==================== 分身回放模式（§19 解放本体） ====================

        /**
         * 是否处于"分身回放模式"。
         *
         * 为 true 时：本体被解放——输入屏蔽、定身、相机锁分身（由各 Mixin 据此分支）。
         * 委托给 分身驱动器：分身存在且存活即为此模式。
         */
        public static boolean 是否分身回放模式() {
                return com.v2t.puellamagi.client.clone.分身驱动器.是否活跃();
        }

        // ==================== 实体帧查询 ====================

        public static boolean 实体是否被控制(UUID entityUUID) {
                return 活跃 && 当前帧表.containsKey(entityUUID);
        }

        /**
         * 聚合守卫：当前是否"本体纯帧实验开启 且 指定实体正被帧控制"。
         *
         * <p>墓志铭本体纯帧回放的三处客户端注入（aiStep 帧驱动、相机绕身朝向插值、相机视线角度插值）
         * 共用这一对判定。抽此方法消除三处重复，<b>语义等价于</b> {@code 是否本体纯帧实验() && 实体是否被控制(uuid)}。</p>
         *
         * @param entityUUID 待判定实体（通常是本地玩家本体）
         * @return true=应介入本体纯帧回放逻辑；false=放行原版/其他模式
         */
        public static boolean 本体是否纯帧回放中(UUID entityUUID) {
                return 是否本体纯帧实验() && 实体是否被控制(entityUUID);
        }

        /**
         * 本地玩家当前是否处于<b>任意</b>回放（纯帧回放 或 输入回放）。
         *
         * <p>聚合两条回放路线，供"显示值平滑追逐"类 HUD（污浊度/能量条等）作<b>贴合上下文</b>用：
         * 该信号进入/退出的那一帧，玩家状态被回放瞬间重置 → HUD 应立即贴合、不播追赶动画。
         * 见 {@link com.v2t.puellamagi.foundation.math.平滑追逐值}。</p>
         */
        public static boolean 本地玩家是否回放中() {
                if (本地玩家是否输入回放中()) return true;
                net.minecraft.client.player.LocalPlayer 本体 = net.minecraft.client.Minecraft.getInstance().player;
                return 本体 != null && 本体是否纯帧回放中(本体.getUUID());
        }

        @Nullable
        public static 实体帧数据 获取当前帧(UUID entityUUID) {
                return 当前帧表.get(entityUUID);
        }

        @Nullable
        public static 实体帧数据 获取上一帧(UUID entityUUID) {
                return 上一帧表.get(entityUUID);
        }

        // ==================== 输入回放查询 ====================

        public static boolean 本地玩家是否输入回放中() {
                //时间删除中不控制本地玩家
                if (时间删除自由) return false;
                return 输入回放活跃 && p1帧 != null && p2帧 != null;
            }

        @Nullable
        public static 玩家输入帧 获取本地玩家输入帧() {
                return p2帧;
        }

        @Nullable
        public static 玩家输入帧 获取上一帧本地玩家输入帧() {
                return p1帧;
        }

        // ==================== Catmull-Rom 视角插值 ====================

        public static float 获取视角插值YRot(float partialTick) {
                if (p1帧 == null || p2帧 == null) return Float.NaN;

                float v1 = p1帧.获取YRot();
                float v2 = p2帧.获取YRot();

                float d2 = Mth.wrapDegrees(v2 - v1);
                float d0 = (p0帧 != null) ? Mth.wrapDegrees(p0帧.获取YRot() - v1) : -d2;
                float d3 = 2.0f * d2 - d0;

                return v1 + catmullRom(d0, 0, d2, d3, partialTick);
        }

        public static float 获取视角插值XRot(float partialTick) {
                if (p1帧 == null || p2帧 == null) return Float.NaN;

                float v1 = p1帧.获取XRot();
                float v2 = p2帧.获取XRot();
                float v0 = (p0帧 != null) ? p0帧.获取XRot() : (2* v1 - v2);
                float v3 = 2* v2 - v1;

                return Mth.clamp(catmullRom(v0, v1, v2, v3, partialTick), -90.0f, 90.0f);
        }

        private static float catmullRom(float p0, float p1, float p2, float p3, float t) {
                float t2 = t * t;
                float t3 = t2 * t;
                return 0.5f * ((2* p1)
                        + (-p0 + p2) * t
                        + (2 * p0 - 5 * p1 + 4 * p2 - p3) * t2
                        + (-p0 + 3 * p1 - 3 * p2 + p3) * t3);
        }

        //==================== 射线结果缓存（录制用） ====================

        @Nullable
        private static net.minecraft.world.phys.HitResult 当前射线结果 = null;

        /**
         * 由EpitaphReplayHitResultMixin在handleKeybinds HEAD调用
         * 存的是pick()刚算完、MC即将使用的hitResult
         */
        public static void 设置当前射线结果(net.minecraft.world.phys.HitResult result) {
                当前射线结果 = result;
        }

        /**
         * 获取并清空（发包时调用）
         */
        @Nullable
        public static net.minecraft.world.phys.HitResult 获取并清空射线结果() {
                net.minecraft.world.phys.HitResult result = 当前射线结果;
                当前射线结果 = null;
                return result;
        }

        // ==================== 位置旧值同步 ====================

        public static void 同步位置旧值(LocalPlayer player) {
                player.xo = player.getX();
                player.yo = player.getY();
                player.zo = player.getZ();
                player.xOld = player.getX();
                player.yOld = player.getY();
                player.zOld = player.getZ();
                player.walkDistO = player.walkDist;
                player.oBob = player.bob;
                player.yBodyRotO = player.yBodyRot;
        }

        // ==================== 内部方法 ====================

        private static void 结束输入回放() {
                p0帧 = null;
                p1帧 = null;
                p2帧 = null;
                缓冲输入帧 = null;
                输入回放活跃 = false;
        }

        // ==================== 录制状态 ====================

        /**
         * 增加录制引用（收到"开始录制"通知时调用）
         *
         * 多人场景下可能同时被多个录制者录入
         * 每次收到开始通知加1，保证只有所有录制者都停止后才真正结束录制状态
         */
        public static void 增加录制引用() {
                录制引用计数++;
                LOGGER.debug("录制引用计数增加到: {}", 录制引用计数);
        }

        /**
         * 减少录制引用（收到"停止录制"通知时调用）
         *
         * 减到0时才真正清除事件队列
         * 避免A停止录制时中断B正在进行的录制
         */
        public static void 减少录制引用() {
                录制引用计数 = Math.max(0, 录制引用计数 - 1);
                LOGGER.debug("录制引用计数减少到: {}", 录制引用计数);

                if (录制引用计数 == 0) {
                        // 所有录制者都已停止 → 真正清除事件队列
                        // 队列中可能有最后一个tick END上报之后、停止录制通知到达之前进入的事件
                        // 这些事件需要被丢弃，因为服务端已经停止了录制采集
                        键盘事件队列.clear();
                        鼠标事件队列.clear();
                }
        }

        /**
         * 兼容旧接口：设置录制中状态
         * 内部转换为引用计数操作
         */
        public static void 设置录制中(boolean active) {
                if (active) {
                        增加录制引用();
                } else {
                        减少录制引用();
                }
        }

        public static boolean 是否录制中() {
                return 录制引用计数 > 0;
        }

        // ==================== 本地玩家录制者标记 ====================

        /**
         * 本地玩家是否是录制者（自己按了预知技能键开始的录制）
         *
         * 区别于"录制中"：
         * - 录制中 = 有人在录制且本地玩家在范围内（被录制）
         * - 本地玩家自己录制中 = 本地玩家自己使用预知技能在录制
         *
         * 用于过渡保护判断：只有自己在录制时，按技能键才启动过渡保护
         * 避免"被别人录进去"时按技能键错误触发过渡保护
         */
        private static boolean 本地玩家自己录制中 = false;

        /**
         * 标记本地玩家开始自己的录制
         * 在客户端发送技能按下请求包之前调用
         */
        public static void 标记本地玩家录制开始() {
                本地玩家自己录制中 = true;
        }

        /**
         * 查询本地玩家是否是录制者
         * 过渡保护判断时使用
         */
        public static boolean 本地玩家是否自己录制中() {
                return 本地玩家自己录制中;
        }

        // ==================== 生命周期 ====================

        /**
         * 回放结束清理
         * 帧播完或能力结束时调用
         * 无条件清除所有状态（包括时删标记）
         */
        public static void 回放结束清理() {
                // §17 AI分身：回放结束 → 清除分身（本体回放期解放的占位，第1批仅并存）
                com.v2t.puellamagi.client.clone.分身驱动器.清除();
                当前帧表.clear();
                上一帧表.clear();
                当前帧鼠标样本表.clear();
                缓冲鼠标样本表.clear();
                被锁定玩家集合.clear();
                p0帧 = null;
                p1帧 = null;
                p2帧 = null;
                缓冲输入帧 = null;
                当前射线结果 = null;
                输入回放活跃 = false;
                过渡保护 = false;
                结尾保护剩余 = 0;
                活跃 = false;
                正在重放事件 = false;
                延迟键盘事件.clear();
                延迟鼠标事件.clear();

                // 本体交还（含清虚拟按键/光标/朝向/方块破坏）：仅"正常回放结束"在此刻交还本体；
                // 时删玩家已在<b>进入时删</b>时交还过 → 此处<b>跳过</b>，绝不二次交还（否则对真实玩家做
                // 虚拟清理：清掉他正按着的物理键导致键盘脱节、等）。交还逻辑收归 交还本体控制() 一处。
                // （此处 时间删除自由 仍为 true，下方才置 false，故判断有效。）
                if (!时间删除自由) {
                        交还本体控制();
                }

                // 无条件清除时删标记和录制者标记
                // 回放结束 = 预知流程完全结束，下次使用应从干净状态开始
                时间删除自由 = false;
                本地玩家自己录制中 = false;

                // 回放结束、玩家状态从录制末值恢复成真实值 = 一次瞬跳 → 世代+1，HUD 贴合不渐变。
                贴合世代++;
        }

        /**
         * 当前贴合世代号。仅在回放开始数据到位、回放结束恢复时变化。
         * 供"平滑追逐值"类 HUD 判定瞬跳时刻（世代变=贴合一次）。
         */
        public static int 获取贴合世代() {
                return 贴合世代;
        }

        /**
         * 完全清理
         * 能力彻底结束时调用（回到待机）
         * 清除一切状态包括时删标记
         */
        public static void 清除全部() {
                // §17 AI分身：彻底退出 → 清除分身
                com.v2t.puellamagi.client.clone.分身驱动器.清除();
                当前帧表.clear();
                上一帧表.clear();
                当前帧鼠标样本表.clear();
                缓冲鼠标样本表.clear();
                被锁定玩家集合.clear();
                键盘事件队列.clear();
                鼠标事件队列.clear();
                视角样本队列.clear();
                p0帧 = null;
                p1帧 = null;
                p2帧 = null;
                缓冲输入帧 = null;
                当前射线结果 = null;
                输入回放活跃 = false;
                过渡保护 = false;
                结尾保护剩余 = 0;
                活跃 = false;
                录制引用计数 = 0;
                正在重放事件 = false;
                时间删除自由 = false;
                本地玩家自己录制中 = false;
                延迟键盘事件.clear();
                延迟鼠标事件.clear();

                Map<String, net.minecraft.client.KeyMapping> allKeys =
                        com.v2t.puellamagi.mixin.access.KeyMappingAccessor.puellamagi$getAll();
                for (net.minecraft.client.KeyMapping key : allKeys.values()) {
                        key.setDown(com.v2t.puellamagi.client.input.物理按键同步器.物理是否按下(key));
                        ((com.v2t.puellamagi.mixin.access.KeyMappingAccessor) key).puellamagi$setClickCount(0);
                }
        }
}
