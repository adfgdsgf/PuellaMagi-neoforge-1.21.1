// 文件路径: src/main/java/com/v2t/puellamagi/system/skill/技能管理器.java

package com.v2t.puellamagi.system.skill;

import com.v2t.puellamagi.api.实时开关;
import com.v2t.puellamagi.foundation.energy.预付额度;
import com.v2t.puellamagi.system.resource.资源管理器;
import com.v2t.puellamagi.system.ability.玩家能力;
import com.v2t.puellamagi.system.contract.契约管理器;
import com.v2t.puellamagi.魔法少女模组;
import com.v2t.puellamagi.foundation.input.划动;
import com.v2t.puellamagi.api.input.划动技能;
import com.v2t.puellamagi.api.I技能;
import com.v2t.puellamagi.api.restriction.限制类型;
import com.v2t.puellamagi.core.network.packets.s2c.技能开启状态同步包;
import com.v2t.puellamagi.system.ability.time.epitaph.预知状态管理;
import com.v2t.puellamagi.system.restriction.行动限制管理器;
import com.v2t.puellamagi.foundation.network.网络工具;
import com.v2t.puellamagi.foundation.data.本地化工具;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * 技能管理器
 * 技能释放的统一入口
 *
 * 设计（行为驱动）：
 * - 不使用switch(按键类型)分发
 * - 通过调用技能的行为声明方法（需要按键追踪()、支持开关状态()等）决定行为
 * - 技能自己知道自己的行为，管理器只是统一调度
 *
 * 流程：
 * 1. 按键按下() → 统一前置检查 → 根据行为方法分流
 * 2. 按键松开() → 查找追踪状态 → 通知技能
 * 3. tickAll() → 更新按键状态 + 持续消耗 + 驱动开启tick
 */
public final class 技能管理器 {
    private 技能管理器() {}

    /** 菜单候选与服务端授权复用同一份派生技能定义，不信任客户端传来的ID。 */
    public static java.util.List<ResourceLocation> 获取可用技能(Player 玩家) {
        var 共用 = 契约管理器.获取所属系列(玩家).stream().flatMap(系列 -> 系列.系列技能(玩家).stream());
        var 个人 = 契约管理器.固有能力ID(玩家).flatMap(com.v2t.puellamagi.system.ability.能力注册表::创建实例)
                .stream().flatMap(能力 -> 能力.获取派生技能ID().stream());
        return java.util.stream.Stream.concat(共用,个人).filter(技能注册表::是否开放).distinct().toList();
    }

    private static boolean 支付(ServerPlayer 玩家, I技能 技能, float 数量) {
        return 支付(玩家, 技能, 数量, null);
    }

    private static boolean 支付(ServerPlayer 玩家, I技能 技能, float 数量, java.util.function.BooleanSupplier 附加支付) {
        if (!Float.isFinite(数量) || 数量 < 0) return false;
        if (数量 == 0) return 附加支付 == null || 附加支付.getAsBoolean();
        var 资源 = 技能.获取施法资源(玩家);
        if (资源.isEmpty()) {
            魔法少女模组.LOGGER.warn("技能支付失败：skill={} 未声明资源，cost={}", 技能.获取ID(), 数量);
            return false;
        }
        boolean 已支付 = 附加支付 == null
                ? 资源管理器.尝试消耗(玩家, 资源.get(), 数量)
                : 资源管理器.尝试消耗(玩家, 资源.get(), 数量, 附加支付);
        if (!已支付) {
            魔法少女模组.LOGGER.warn("技能支付失败：player={}, skill={}, resource={}, exists={}, current={}, limit={}, cost={}",
                    玩家.getGameProfile().getName(), 技能.获取ID(), 资源.get(),
                    资源管理器.是否拥有资源(玩家, 资源.get()),
                    资源管理器.获取当前值(玩家, 资源.get()),
                    资源管理器.获取有效上限(玩家, 资源.get()), 数量);
            return false;
        }
        资源管理器.同步(玩家);
        return true;
    }

    /** 主动与被动共用同一笔支付。触发条件和冷却由各自的入口决定。 */
    public static boolean 结算瞬发(ServerPlayer 玩家, I技能 技能, I技能.瞬发方案 方案) {
        if (!支付(玩家, 技能, 方案.消耗(), 方案.附加支付())) return false;
        方案.生效().run();
        return true;
    }

    private static float 蓄力费用(Player player, I技能 技能, int 已蓄力tick) {
        return switch (技能.获取消耗时机()) {
            case 无, 持续_每秒, 持续_每tick -> 0;
            case 按蓄力比例 -> 技能.计算蓄力消耗(已蓄力tick);
            default -> 技能.获取激活消耗(player);
        };
    }

    private static final Map<UUID, Map<Integer, ResourceLocation>> 槽位按键归属 = new HashMap<>();

    public static java.util.Optional<ResourceLocation> 槽位技能(Player player, int slot) {
        return 玩家能力.获取技能能力(player).map(cap -> cap.获取当前预设())
                .filter(preset -> slot >= 0 && slot < preset.获取槽位数量())
                .map(preset -> preset.获取槽位(slot)).filter(data -> !data.是否为空())
                .map(data -> data.获取技能ID());
    }

    public static void 槽位按下(ServerPlayer 玩家, int 槽位, boolean 修饰键) {
        槽位技能(玩家,槽位).ifPresent(id -> {
            if (槽位按键归属.computeIfAbsent(玩家.getUUID(), key -> new HashMap<>())
                    .putIfAbsent(槽位,id) == null) 按键按下(玩家,id,修饰键);
        });
    }

    public static void 槽位松开(ServerPlayer 玩家, int 槽位) {
        槽位松开(玩家, 槽位, false);
    }

    public static void 槽位松开(ServerPlayer 玩家, int 槽位, boolean 中断) {
        var 归属 = 槽位按键归属.get(玩家.getUUID());
        if (归属 == null) return;
        ResourceLocation 技能 = 归属.remove(槽位);
        if (归属.isEmpty()) 槽位按键归属.remove(玩家.getUUID());
        // 同一技能绑定多个槽位时，最后一个按键松开才结束引导。
        if (技能 != null && !归属.containsValue(技能)) 按键松开(玩家, 技能, 中断);
    }

    private record 连击状态(int 已完成段数, long 结束时刻) {}
    private static final Map<UUID, Map<ResourceLocation, 连击状态>> 连击状态表 = new HashMap<>();

    /** 划动属于一次按住。松手、切换维度或打断时一起销毁。 */
    private static final class 按住状态 {
        int 持续刻数;
        I技能.施放过程 过程;
        ResourceLocation 入口;

        boolean 推进(boolean 松开) {
            if (过程.推进(松开)) return true;
            过程.结束();
            return false;
        }
        long 最后划动 = Long.MIN_VALUE;
    }
    private static final Map<UUID, Map<ResourceLocation, 按住状态>> 按键状态表 = new HashMap<>();

    // 玩家语音播放时间：UUID -> 技能ID -> 上次播放时间戳
    private static final Map<UUID, Map<ResourceLocation, Long>> 语音时间表 = new HashMap<>();

    // 同一玩家、同一技能共享预付额度和计时，调整投入不重启周期。
    private static final class 持续账单 {
        int 经过刻数;
        预付额度 预付 = 预付额度.空;
    }

    private static final Map<UUID, Map<ResourceLocation, 持续账单>> 持续消耗计时表 = new HashMap<>();

    /**
     * 上次已同步给客户端的"开启中技能集合"：UUID -> 技能ID集合
     *
     * 脏检查用：与本 tick 收集结果一致则不发包，使同步成为"状态变化事件"而非每 tick 轮询流量。
     */
    private static final Map<UUID, Set<ResourceLocation>> 上次开启集合表 = new HashMap<>();

    // ==================== 按键按下（统一入口） ====================

    /**
     * 按键按下 - 所有技能的统一入口
     * 通过技能的行为声明方法决定处理方式
     */
    public static void 按键按下(Player player, ResourceLocation skillId, boolean 修饰键) {
        if (player instanceof ServerPlayer server) 处理输入(server, skillId, 修饰键, null, 0);
    }

    public static void 面板输入(ServerPlayer player, ResourceLocation id, 面板操作 action, int target) {
        if (action == 面板操作.松开) {
            var 技能 = 技能条目.基础(player,id).flatMap(技能注册表::获取实例).orElse(null);
            if (技能 instanceof 实时开关 && action.允许(技能,技能.是否开启(player),target)) 按键松开(player,id);
            return;
        }
        处理输入(player, id, action == 面板操作.修饰, java.util.Objects.requireNonNull(action), target);
    }

    private static void 处理输入(ServerPlayer player, ResourceLocation entryId, boolean 修饰键,
                                  @org.jetbrains.annotations.Nullable 面板操作 action, int target) {
        if (!player.isAlive() || player.isSpectator()) return;
        // ===== 行动限制检查 =====
        if (行动限制管理器.是否被限制(player, 限制类型.释放技能)) {
            魔法少女模组.LOGGER.debug("玩家 {} 被限制释放技能", player.getName().getString());
            return;
        }

        // 基础检查：是否已变身
        if (!玩家能力.是否已变身(player)) {
            player.displayClientMessage(本地化工具.消息("skill_fail_not_transformed"), true);
            return;
        }

        var skillId = 技能条目.基础(player,entryId).orElse(null);
        if (skillId == null) return;
        Optional<I技能> optSkill = 技能注册表.创建实例(skillId);
        if (optSkill.isEmpty()) {
            魔法少女模组.LOGGER.warn("技能不存在: {}", skillId);
            return;
        }

        I技能 skill = optSkill.get();

        // 不响应按键的技能直接返回（如被动技能）
        if (!skill.响应按键按下()) {
            魔法少女模组.LOGGER.debug("技能不响应按键: {}", skillId);
            return;
        }

        // ===== 预知回放重演守卫 =====
        // 预知复刻对使用者本人是"纯输入回放"：录制期间按的键会被重新注入再触发一次。
        // "切换/改持久世界状态"的技能（如灾厄标记）声明 回放重演时跳过执行()==true，
        // 此时直接跳过——录制时已真实改过世界、状态保留至今，重演会把状态再翻转一次导致错乱。
        // 这里只【读】预知的复刻状态，不改预知系统任何内部逻辑。
        if (skill.回放重演时跳过执行()
                && 预知状态管理.是否复刻中(player.getUUID())) {
            魔法少女模组.LOGGER.debug("回放重演中跳过技能执行: {}", skillId);
            return;
        }

        // 修饰键也是技能输入，不能绕过归属校验；已开启技能仍允许结束。
        boolean active = skill.支持开关状态() && skill.是否开启(player);
        boolean current = 技能条目.当前(player,skill,entryId);
        if (action != null && !action.允许(skill, active && current, target)) return;
        boolean modified = 修饰键 && skill.支持修饰键();
        boolean selecting = action == 面板操作.选择投入;
        if ((!active || !current || modified || selecting) && !获取可用技能(player).contains(skillId)) return;

        if (action == 面板操作.选用变体 && skill instanceof com.v2t.puellamagi.api.可定制技能 variants) {
            if (variants.可选用(player,entryId)) {
                variants.选用(player,entryId);
                if (active && skill instanceof 实时开关) 按键松开(player,entryId);
            }
            return;
        }

        // 变体切换沿用现有会话，不再次开关、扣费或收回在场的线。
        if (!current && !modified && (action == null || action == 面板操作.开启)
                && skill instanceof com.v2t.puellamagi.api.可定制技能 variants) {
            if (!variants.可选用(player,entryId)) return;
            variants.选用(player,entryId);
            if (active) return;
            // 一次施放绑定起手时的作品。换槽后立即交还输入，新槽不吞掉第一次按下。
            var 进行中 = 按键状态表.get(player.getUUID());
            var 旧 = 进行中 == null ? null : 进行中.get(skillId);
            if (旧 != null && 旧.过程 != null && !entryId.equals(旧.入口)) {
                进行中.remove(skillId);
                旧.过程.结束();
            }
        }

        if (action == 面板操作.选择方案 && skill instanceof com.v2t.puellamagi.api.可选方案 plans) {
            if (获取可用技能(player).contains(skillId) && skill.可以使用(player) && plans.可用方案(player).contains(target))
                plans.切换方案(player,target);
            return;
        }
        if (selecting) {
            skill.设置投入档位(player, target);
            return;
        }
        if (modified) {
            skill.修饰键按下时(player, player.level());
            return;
        }

        // 结束已开启技能不需要再次满足释放条件或支付资源。
        if (active) {
            if (action == null && (!skill.槽位可关闭() || skill instanceof 实时开关 实时 && 实时.运行中重按(player))) return;
            处理开关状态按下(player, skill, player.level());
            return;
        }

        // 同一按键按住期间的重复网络包不得重置计时或重复扣费。
        var 已按 = 按键状态表.getOrDefault(player.getUUID(), Map.of()).get(skillId);
        if (已按 != null && (已按.过程 != null || skill.需要按键追踪())) return;

        if (skill.正在施放(player)) return;

        // 检查冷却（创造模式跳过）
        if (!玩家能力.应该跳过限制(player) && 玩家能力.技能是否冷却中(player, skillId)) {
            return;
        }

        // 检查可用性
        if (!skill.可以使用(player)) {
            player.displayClientMessage(skill.获取不可用提示(player), true);
            return;
        }

        Level level = player.level();

        // ===== 支持开关状态的技能：检查是否需要关闭 =====
        if (skill.支持开关状态()) {
            if (处理开关状态按下(player, skill, level)) {
                return;
            }
        }

        // ===== 支持充能的技能：检查充能层数 =====
        if (skill.支持充能()) {
            处理充能按下(player, skill, level);
            return;
        }

        if (skill.支持连击()) {
            处理连击按下(player, skill);
            return;
        }

        // 零时长蓄力也走统一支付；具体技能只声明时长，不自行绕过费用。
        if (skill.支持蓄力() && skill.蓄满自动释放() && skill.获取实际蓄力时间(player) <= 0) {
            float 费用 = skill.支持开关状态() ? skill.起手消耗(player)
                    : 蓄力费用(player, skill, Math.max(0, skill.获取最大蓄力时间()));
            if (!支付(player, skill, 费用)) return;
            if (skill.支持开关状态()) {
                skill.蓄力完成激活时(player, level);
                if (skill.是否开启(player)) {
                    skill.进入保护期(player);
                    按键状态表.computeIfAbsent(player.getUUID(), key -> new HashMap<>()).put(skillId, new 按住状态());
                    开始持续消耗(player, skill);
                }
            } else {
                skill.执行(player, level);
                应用冷却(player, skill);
            }
            return;
        }

        // ===== 需要按键追踪的技能：进入追踪模式 =====
        if (skill.需要按键追踪()) {
            if (!skill.支持蓄力() && !支付(player, skill, skill.起手消耗(player))) return;
            开始按键追踪(player, skill);
            if (skill.支持蓄力()) {
                尝试播放蓄力语音(player, skill);
            }
            // 引导类技能按下时开始持续消耗
            if (!skill.支持蓄力()) {
                开始持续消耗(player, skill);
            }
            return;
        }

        var 过程 = skill.创建施放过程(player);
        if (过程 != null) {
            var 追踪 = new 按住状态();
            追踪.过程 = 过程;
            追踪.入口 = entryId;
            if (追踪.推进(false))
                按键状态表.computeIfAbsent(player.getUUID(), k -> new HashMap<>()).put(skillId, 追踪);
            return;
        }

        // ===== 默认行为：直接执行（瞬发类及其他） =====
        if (!结算瞬发(player, skill, skill.准备瞬发(player))) return;
        应用冷却(player, skill);
        魔法少女模组.LOGGER.debug("玩家 {} 释放技能: {}",
                player.getName().getString(), skillId);
    }

    // ==================== 按键松开 ====================

    /**
     * 按键松开
     * 只处理正在追踪的技能
     */
    public static void 按键松开(Player player, ResourceLocation skillId) {
        按键松开(player, skillId, false);
    }

    private static void 按键松开(Player player, ResourceLocation skillId, boolean 中断) {
        if (!(player instanceof ServerPlayer serverPlayer)) return;

        var 开关 = 技能条目.基础(player,skillId).flatMap(技能注册表::获取实例).orElse(null);
        if (开关 instanceof 实时开关 实时 && 开关.是否开启(player)
                && 技能条目.当前(player,开关,skillId)) {
            // 基础槽和具名槽可能引用同一张图。最后一只手松开才结束，旧图的松开不影响新图。
            var 余键 = 槽位按键归属.get(player.getUUID());
            if (余键 == null || 余键.values().stream().noneMatch(id -> 技能条目.匹配(player,开关,id)))
                实时.运行中松开(serverPlayer);
            return;
        }

        var playerStates = 按键状态表.get(player.getUUID());
        if (playerStates == null) return;

        // 输入按槽位条目归还。作品被删掉或换了方案，也不能误放另一轮。
        for (var 项 : java.util.List.copyOf(playerStates.entrySet())) {
            var 状态 = 项.getValue();
            if (状态.过程 == null || !skillId.equals(状态.入口)) continue;
            if (中断 || !允许继续(serverPlayer)) 状态.过程.结束();
            else if (状态.推进(true)) return;
            playerStates.remove(项.getKey(), 状态);
            return;
        }
        var 占用 = playerStates.get(skillId);
        if (占用 != null && 占用.过程 != null) return;
        var held = playerStates.remove(skillId);
        if (held == null) return;
        int holdTime = held.持续刻数;

        Optional<I技能> optSkill = 技能注册表.创建实例(skillId);
        if (optSkill.isEmpty()) return;

        I技能 skill = optSkill.get();
        Level level = player.level();

        // 通知技能松开
        skill.松开时(player, level, holdTime);

        // 蓄力类技能的松开逻辑
        if (skill.支持蓄力()) {
            处理蓄力松开(serverPlayer, skill, level, holdTime);
        }

        // 引导类技能的松开逻辑（不支持蓄力但需要按键追踪）
        if (!skill.支持蓄力() && skill.需要按键追踪()) {
            skill.引导打断时(player, level);
            停止持续消耗(player, skill);
            应用冷却(serverPlayer, skill);
        }

        魔法少女模组.LOGGER.debug("玩家 {} 松开技能: {}，按住: {}tick",
                player.getName().getString(), skillId, holdTime);
    }

    public static void 划动输入(ServerPlayer p, ResourceLocation id, 划动 stroke) {
        var held = 按键状态表.getOrDefault(p.getUUID(), Map.of()).get(id);
        long now = p.level().getGameTime();
        if (held == null || held.最后划动 == now || !stroke.有效()
                || !p.isAlive() || p.isSpectator() || !玩家能力.是否已变身(p)
                || 行动限制管理器.是否被限制(p, 限制类型.释放技能)) return;
        if (技能注册表.获取实例(id).orElse(null) instanceof 划动技能 skill
                && stroke.幅度() >= skill.最小划幅() && skill.可以使用(p) && 获取可用技能(p).contains(id)) {
            held.最后划动 = now;
            skill.划动时(p, stroke);
        }
    }

    // ==================== 按键状态追踪 ====================

    /**
     * 开始追踪按键状态
     */
    private static void 开始按键追踪(Player player, I技能 skill) {
        按键状态表.computeIfAbsent(player.getUUID(), k -> new HashMap<>())
                .put(skill.获取ID(), new 按住状态());
        skill.按下时(player, player.level());
        魔法少女模组.LOGGER.debug("玩家 {} 开始蓄力/引导: {}",
                player.getName().getString(), skill.获取ID());
    }

    /**
     * 每tick更新按键状态
     */
    public static void tickAll(ServerPlayer player) {
        更新连击状态(player);
        // 支付先于本帧效果，断供不得再执行一次。
        处理持续消耗tick(player);
        更新按键状态(player);

        // 驱动需要tick的技能
        com.v2t.puellamagi.system.development.运用入口.维持后台(player);
        驱动开启技能tick(player);

        // 把"开启中技能集合"同步给本人客户端（变化才发）
        同步开启状态(player);
    }

    /**
     * 更新按键状态
     */
    private static boolean 允许继续(ServerPlayer p) {
        return p.isAlive() && !p.isSpectator() && 玩家能力.是否已变身(p)
                && !行动限制管理器.是否被限制(p, 限制类型.释放技能);
    }

    private static void 更新按键状态(ServerPlayer player) {
        var playerStates = 按键状态表.get(player.getUUID());
        if (playerStates == null || playerStates.isEmpty()) return;

        if (!允许继续(player)) {
            for (var entry : playerStates.entrySet()) {
                if (entry.getValue().过程 != null) {
                    entry.getValue().过程.结束();
                    continue;
                }
                ResourceLocation skillId = entry.getKey();
                Optional<I技能> optSkill = 技能注册表.创建实例(skillId);
                optSkill.ifPresent(skill -> {
                    if (skill.支持蓄力()) skill.蓄力取消时(player, player.level());
                    else skill.引导打断时(player, player.level());
                    停止持续消耗(player, skill);
                });
                魔法少女模组.LOGGER.debug("玩家 {} 被限制，取消蓄力: {}",
                        player.getName().getString(), skillId);
            }
            playerStates.clear();
            return;
        }

        Level level = player.level();

        var iterator = playerStates.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            ResourceLocation skillId = entry.getKey();
            if (entry.getValue().过程 != null) {
                if (!entry.getValue().推进(false)) iterator.remove();
                continue;
            }
            int holdTime = ++entry.getValue().持续刻数;

            Optional<I技能> optSkill = 技能注册表.创建实例(skillId);
            if (optSkill.isEmpty()) continue;

            I技能 skill = optSkill.get();
            skill.按住tick(player, level, holdTime);

            // 蓄力类技能的蓄满检查
            if (skill.支持蓄力()) {
                处理蓄满检查(player, skill, level, holdTime, iterator);
            }
        }
    }

    // ==================== 行为处理方法 ====================

    /**
     * 处理支持开关状态的技能按下
     * @return true表示已处理（不需要后续逻辑），false表示继续
     */
    private static boolean 处理开关状态按下(ServerPlayer player, I技能 skill, Level level) {
        // 蓄力切换类：已激活且不在保护期时关闭
        if (skill.支持蓄力()) {
            if (skill.是否开启(player) && !skill.是否保护期中(player)) {
                if (!skill.请求关闭(player, level, com.v2t.puellamagi.api.技能关闭原因.玩家主动)) return true;
                停止持续消耗(player, skill);
                应用冷却(player, skill);
                魔法少女模组.LOGGER.debug("玩家 {} 关闭蓄力切换技能: {}",
                        player.getName().getString(), skill.获取ID());
                return true;
            }
            // 保护期内：忽略
            if (skill.是否保护期中(player)) {
                return true;
            }
            // 未激活：继续（走按键追踪流程）
            return false;
        }

        // 纯切换类：已开启则关闭，否则开启
        if (skill.是否开启(player)) {
            if (!skill.请求关闭(player, level, com.v2t.puellamagi.api.技能关闭原因.玩家主动)) return true;
            if (!skill.是否开启(player) || !skill.需要持续支付(player)) 停止持续消耗(player, skill);
            if (!skill.是否开启(player)) 应用冷却(player, skill);
        } else {
            var 方案 = skill.准备开启(player);
            if (!结算瞬发(player, skill, 方案)) return true;
            if (skill.是否开启(player) && skill.需要持续支付(player))
                开始持续消耗(player, skill, 方案.消耗());
        }
        魔法少女模组.LOGGER.debug("玩家 {} 切换技能: {}",
                player.getName().getString(), skill.获取ID());
        return true;
    }

    /**
     * 处理充能类技能按下
     */
    private static void 处理充能按下(ServerPlayer player, I技能 skill, Level level) {
        if (skill.获取当前充能层数(player) > 0) {
            float 费用 = skill.起手消耗(player);
            if (!Float.isFinite(费用) || 费用 < 0) return;
            var 资源 = skill.获取施法资源(player);
            if (费用 > 0 && 资源.isEmpty()) return;
            if (!资源管理器.尝试消耗(
                    player, 资源.orElse(null), 费用, () -> skill.消耗充能(player))) return;
            if (费用 > 0) 资源管理器.同步(player);
            skill.执行(player, level);
            魔法少女模组.LOGGER.debug("玩家 {} 释放充能技能: {}",
                    player.getName().getString(), skill.获取ID());
        } else {
            player.displayClientMessage(本地化工具.消息("skill_fail_no_charge"), true);
        }
    }

    /**
     * 处理蓄力类技能松开
     */
    private static void 处理蓄力松开(ServerPlayer player, I技能 skill, Level level, int holdTime) {
        // 蓄力切换类：保护期内松开退出保护期
        if (skill.支持开关状态()) {
            if (skill.是否保护期中(player)) {
                skill.退出保护期(player);
                return;
            }
            if (holdTime < skill.获取最小蓄力时间()) {
                skill.蓄力取消时(player, level);
                return;
            }
            return;
        }

        // 纯蓄力类：检查是否蓄够
        if (holdTime >= skill.获取最小蓄力时间()) {
            if (!支付(player, skill, 蓄力费用(player, skill, holdTime))) {
                skill.蓄力取消时(player, level);
                return;
            }
            skill.执行(player, level);
            应用冷却(player, skill);
        } else {
            skill.蓄力取消时(player, level);
        }
    }

    /**
     * 处理蓄满自动释放检查
     */
    private static void 处理蓄满检查(
            ServerPlayer player, I技能 skill, Level level, int holdTime,
            java.util.Iterator<Map.Entry<ResourceLocation, 按住状态>> iterator) {

        int 实际蓄力时间 = skill.获取实际蓄力时间(player);
        boolean 已蓄满 = 实际蓄力时间 <= 0 || holdTime >= 实际蓄力时间;

        if (!已蓄满 || !skill.蓄满自动释放()) return;

        // 蓄力切换类：蓄满后激活
        if (skill.支持开关状态()) {
            if (!skill.是否开启(player) && !skill.是否保护期中(player)) {
                if (!支付(player, skill, skill.起手消耗(player))) {
                    skill.蓄力取消时(player, level);
                    iterator.remove();
                    return;
                }
                skill.蓄力完成激活时(player, level);
                if (!skill.是否开启(player)) {
                    iterator.remove();
                    skill.蓄力取消时(player, level);
                    return;
                }
                skill.进入保护期(player);
                开始持续消耗(player, skill);
                魔法少女模组.LOGGER.debug("玩家 {} 蓄力切换技能蓄满激活: {}",
                        player.getName().getString(), skill.获取ID());
            }
        } else {
            // 纯蓄力类：蓄满自动释放
            if (!支付(player, skill, 蓄力费用(player, skill, holdTime))) {
                iterator.remove();
                skill.蓄力取消时(player, level);
                return;
            }
            skill.执行(player, level);
            应用冷却(player, skill);
            iterator.remove();
            魔法少女模组.LOGGER.debug("玩家 {} 蓄力技能蓄满释放: {}",
                    player.getName().getString(), skill.获取ID());
        }
    }

    private static void 处理连击按下(ServerPlayer 玩家, I技能 技能) {
        int 总段数 = 技能.获取连击段数();
        int 窗口 = 技能.获取连击窗口时间();
        if (总段数 <= 0 || 窗口 <= 0) return;
        var 表 = 连击状态表.computeIfAbsent(玩家.getUUID(), key -> new HashMap<>());
        ResourceLocation ID = 技能.获取ID();
        连击状态 旧 = 表.get(ID);
        long 时刻 = 玩家.level().getGameTime();
        if (旧 != null && 时刻 >= 旧.结束时刻()) {
            表.remove(ID);
            应用冷却(玩家, 技能);
            return;
        }
        int 段数 = 旧 == null ? 1 : 旧.已完成段数() + 1;
        float 费用 = 技能.获取消耗时机() == I技能.消耗时机.每段连击 || 段数 == 1
                ? 技能.起手消耗(玩家) : 0;
        if (!支付(玩家, 技能, 费用)) return;
        技能.执行连击(玩家, 玩家.level(), 段数);
        if (段数 >= 总段数) {
            表.remove(ID);
            应用冷却(玩家, 技能);
        } else {
            表.put(ID, new 连击状态(段数, 时刻 + 窗口));
        }
        if (表.isEmpty()) 连击状态表.remove(玩家.getUUID());
    }

    private static void 更新连击状态(ServerPlayer 玩家) {
        var 表 = 连击状态表.get(玩家.getUUID());
        if (表 == null) return;
        long 时刻 = 玩家.level().getGameTime();
        var iterator = 表.entrySet().iterator();
        while (iterator.hasNext()) {
            var 项 = iterator.next();
            if (时刻 < 项.getValue().结束时刻()) continue;
            ResourceLocation ID = 项.getKey();
            iterator.remove();
            技能注册表.获取实例(ID).ifPresent(s -> 应用冷却(玩家, s));
        }
        if (表.isEmpty()) 连击状态表.remove(玩家.getUUID());
    }

    // ==================== 施法资源支付 ====================

    /**
     * 开始持续消耗追踪
     */
    private static void 开始持续消耗(Player player, I技能 skill) {
        开始持续消耗(player, skill, 0);
    }

    private static void 开始持续消耗(Player player, I技能 skill, float 已付) {
        I技能.消耗时机 timing = skill.获取消耗时机();
        if (timing != I技能.消耗时机.持续_每秒 && timing != I技能.消耗时机.持续_每tick) {
            return;
        }
        var 账单 = new 持续账单();
        账单.预付 = new 预付额度(已付);
        持续消耗计时表.computeIfAbsent(player.getUUID(), k -> new HashMap<>()).put(skill.获取ID(), 账单);
    }

    /** 在原周期内补差。附加支付失败时，资源管理器回滚扣款，原额度与时钟不变。 */
    public static boolean 调整持续消耗(ServerPlayer 玩家, I技能 技能, float 新费用,
                                     java.util.function.BooleanSupplier 附加支付) {
        var 账单 = 持续消耗计时表.getOrDefault(玩家.getUUID(), Map.of()).get(技能.获取ID());
        if (账单 == null || !Float.isFinite(新费用) || 新费用 < 0) return false;
        float 差额 = 账单.预付.差额(新费用);
        if (!支付(玩家, 技能, 差额, 附加支付)) return false;
        账单.预付 = 账单.预付.补足(新费用);
        return true;
    }

    /**
     * 停止持续消耗追踪
     */
    private static void 停止持续消耗(Player player, I技能 skill) {
        var timers = 持续消耗计时表.get(player.getUUID());
        if (timers != null) {
            timers.remove(skill.获取ID());
        }
    }

    /**
     * 处理持续消耗tick
     */
    private static void 处理持续消耗tick(ServerPlayer player) {
        // 从真实开启状态恢复计费，不依赖当前预设或上次按键留下的计时器。
        for (ResourceLocation id : 收集开启技能(player)) {
            技能注册表.获取实例(id).ifPresent(skill -> {
                var timing = skill.获取消耗时机();
                if (skill.需要持续支付(player) && (timing == I技能.消耗时机.持续_每秒
                        || timing == I技能.消耗时机.持续_每tick)) {
                    持续消耗计时表.computeIfAbsent(player.getUUID(), key -> new HashMap<>()).computeIfAbsent(id, 忽略 -> new 持续账单());
                }
            });
        }
        var timers = 持续消耗计时表.get(player.getUUID());
        if (timers == null || timers.isEmpty()) return;


        var iterator = timers.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            ResourceLocation skillId = entry.getKey();
            var 账单 = entry.getValue();
            int tickCount = ++账单.经过刻数;

            Optional<I技能> optSkill = 技能注册表.获取实例(skillId);
            if (optSkill.isEmpty()) {
                iterator.remove();
                continue;
            }

            I技能 skill = optSkill.get();

            // 检查技能是否仍在激活状态
            if (skill.支持开关状态() && !skill.是否开启(player)) {
                iterator.remove();
                continue;
            }

            if (skill.支持开关状态() && !skill.需要持续支付(player)) {
                iterator.remove();
                continue;
            }

            I技能.消耗时机 timing = skill.获取消耗时机();
            boolean 到期 = timing == I技能.消耗时机.持续_每tick
                    || (timing == I技能.消耗时机.持续_每秒 && tickCount % net.minecraft.SharedConstants.TICKS_PER_SECOND == 0);
            if (!到期) continue;
            float amount = skill.获取持续消耗(player);
            if (支付(player, skill, amount)) {
                if (账单.预付.已付() != amount) 账单.预付 = new 预付额度(amount);
            } else {
                if (skill.支持开关状态()
                        && !skill.请求关闭(player, player.level(), com.v2t.puellamagi.api.技能关闭原因.资源不足)) {
                    continue; // 明确豁免时保留计费，不伪造已经关闭的冷却状态。
                }
                iterator.remove();
                var 按住 = 按键状态表.get(player.getUUID());
                if (按住 != null) 按住.remove(skillId);
                if (!skill.支持开关状态()) {
                    if (skill.支持蓄力()) skill.蓄力取消时(player, player.level());
                    else skill.引导打断时(player, player.level());
                }
                应用冷却(player, skill);
            }
        }
    }

    /**
     * 同步"开启中技能集合"给该玩家客户端
     *
     * <p><b>为什么必须同步</b>：{@code I技能.是否开启()} 的各实现读的都是服务端权威状态
     * （时停管理器 / 预知状态管理 / 技能自有静态表）。客户端那份副本恒为空，客机上查询恒得 false
     * → 技能栏金色边框不亮、已开启的切换类技能还会误显示蓄力条。主机看着正常只是因为
     * 客户端与服务端同处一个 JVM、恰好读到了服务端静态表，属巧合而非设计。</p>
     *
     * <p><b>通用通道</b>：只按 {@code 支持开关状态()} 这一行为特征收集，管理器不认识任何具体技能。
     * 日后新增技能只要声明支持开关状态，自动进入本通道，此处无需改动。</p>
     *
     * <p><b>脏检查</b>：与上次发送的集合一致则不发包。状态变化才产生流量。</p>
     */
    private static void 同步开启状态(ServerPlayer player) {
        Set<ResourceLocation> 本次开启 = 收集开启技能(player);
        本次开启.removeIf(技能注册表::仅留存);
        UUID uuid = player.getUUID();
        Set<ResourceLocation> 上次开启 = 上次开启集合表.get(uuid);

        // 内容相同 → 无变化，不发包
        if (上次开启 != null && 上次开启.equals(本次开启)) {
            return;
        }

        上次开启集合表.put(uuid, 本次开启);
        网络工具.发送给玩家(player, new 技能开启状态同步包(uuid, 本次开启));
    }

    /**
     * 收集该玩家当前所有处于开启状态的技能ID
     *
     * <p>遍历注册技能的实际开启状态，不把当前预设当成效果生命周期。
     * 用 {@code 技能注册表.获取实例} 取缓存单例，避免每 tick 新建对象。</p>
     *
     * @return 开启中的技能ID集合（可能为空集）
     */
    public static Set<ResourceLocation> 获取开启技能(ServerPlayer player) {
        return Set.copyOf(收集开启技能(player));
    }

    private static Set<ResourceLocation> 收集开启技能(ServerPlayer player) {
        Set<ResourceLocation> 结果 = new HashSet<>();
        for (ResourceLocation id : 技能注册表.获取所有技能ID()) {
            技能注册表.获取实例(id).ifPresent(skill -> {
                if (skill.支持开关状态() && skill.是否开启(player)) 结果.add(id);
            });
        }
        return 结果;
    }

    /**
     * 驱动所有需要tick的已开启技能
     * 通过 需要开启tick() 行为方法判断，不使用类型判断
     */
    private static void 驱动开启技能tick(ServerPlayer player) {
        for (ResourceLocation id : 收集开启技能(player)) {
            技能注册表.获取实例(id).ifPresent(skill -> {
                if (skill.需要开启tick()) skill.开启tick(player, player.level());
            });
        }
    }

    // ==================== 状态查询 ====================

    /**
     * 检查玩家是否有正在进行的持续消耗
     */
    public static boolean 是否有持续消耗中(Player player, ResourceLocation 资源ID) {
        if (player == null || 资源ID == null) return false;
        if (资源管理器.是否豁免资源消耗(player, 资源ID)) return false;
        var timers = 持续消耗计时表.get(player.getUUID());
        if (timers == null) return false;
        for (ResourceLocation 技能ID : timers.keySet()) {
            var 技能 = 技能注册表.获取实例(技能ID);
            if (技能.isEmpty()) continue;
            I技能 s = 技能.get();
            float 数量 = s.获取持续消耗(player);
            var 时机 = s.获取消耗时机();
            if ((时机 == I技能.消耗时机.持续_每秒 || 时机 == I技能.消耗时机.持续_每tick)
                    && Float.isFinite(数量) && 数量 > 0
                    && (!s.支持开关状态() || (s.是否开启(player) && s.需要持续支付(player)))
                    && s.获取施法资源(player).filter(资源ID::equals).isPresent()) return true;
        }
        return false;
    }

    // ==================== 冷却对外入口 ====================

    /**
     * 让某个技能<b>立即进入冷却</b>——供"技能不是被按键结束的"那些情形使用。
     *
     * <h3>为什么需要这个入口</h3>
     * 通用流程里冷却总是紧跟在按键处理之后（用完 → 进 CD）。但有些技能会被
     * <b>外部事件</b>终止：护盾被打爆、引导被打断、开启中的技能因资源耗尽被强制关闭。
     * 这些情形下技能系统压根不会被调用，冷却却照样该生效。
     *
     * <p>没有这个入口，相关系统只能自己去写冷却表——那等于让冷却出现<b>第二个写入者</b>，
     * 两边迟早互相覆盖；各自再维护一份计数器还会让同一段冷却被递减两遍（实际时长减半）。
     * 本项目在护盾上就先后踩过这两个坑。故冷却表始终是技能系统的私有实现，
     * 外部只经由本方法表达"这个技能该进冷却了"这个<b>意图</b>，时长仍由技能自己
     * 按 {@link I技能#求本次冷却} 定价。</p>
     *
     * @param player  使用者
     * @param skillId 要进入冷却的技能
     */
    public static void 施加冷却(ServerPlayer player, ResourceLocation skillId) {
        if (player == null || skillId == null) return;
        技能注册表.创建实例(skillId).ifPresent(skill -> 应用冷却(player, skill));
    }

    // ==================== 辅助方法 ====================

    /**
     * 应用冷却（创造模式跳过）。
     *
     * <p>时长向技能要 {@link I技能#求本次冷却}，而不是读它的标称值：CD 允许按次不同
     * （护盾按关闭时的剩余盾量定价等），这是冷却系统提供的通用能力。默认实现就返回
     * 标称值，故常量 CD 的技能行为不变。</p>
     *
     * <p>本方法是冷却的<b>唯一写入点</b>。任何系统想让某个技能进冷却都应经由技能系统，
     * 而不是自己去改冷却表——两个写入者必然互相覆盖，且各自维护计数器还会导致
     * 同一段冷却被递减两遍（实际时长减半）。</p>
     */
    private static void 应用冷却(ServerPlayer player, I技能 skill) {
        if (玩家能力.应该跳过限制(player)) return;

        int cooldown = skill.求本次冷却(player);
        if (cooldown > 0) {
            玩家能力.获取技能能力(player).ifPresent(cap -> {
                cap.设置冷却(skill.获取ID(), cooldown);
            });
            com.v2t.puellamagi.core.event.核心事件.同步技能能力(player);
        }
    }

    private static void 尝试播放蓄力语音(ServerPlayer player, I技能 skill) {
        ResourceLocation[] 语音列表 = skill.获取蓄力语音列表();
        if (语音列表 == null || 语音列表.length == 0) return;

        UUID uuid = player.getUUID();
        ResourceLocation skillId = skill.获取ID();
        long 当前时间 = System.currentTimeMillis();

        Map<ResourceLocation, Long> skillTimes = 语音时间表.computeIfAbsent(uuid, k -> new HashMap<>());
        long 上次播放 = skillTimes.getOrDefault(skillId, 0L);

        if (当前时间 - 上次播放 < skill.获取语音保护冷却()) return;

        skillTimes.put(skillId, 当前时间);
        ResourceLocation 语音 = 语音列表[player.getRandom().nextInt(语音列表.length)];
        // TODO: 播放语音
        魔法少女模组.LOGGER.debug("播放蓄力语音: {}", 语音);
    }

    // ==================== 清理 ====================

    /**
     * 玩家下线时清理状态
     */
    public static void 玩家下线(Player player) {
        清理输入追踪(player);
    }

    /** 先取消按住的技能，防止迟到的松开包结算蓄力，再按技能自己的关闭策略终止开关效果。 */
    public static void 解除变身(ServerPlayer player) {
        清理输入追踪(player);
        com.v2t.puellamagi.system.development.运用入口.交存(player);
        for (var id:收集开启技能(player)) {
            技能注册表.获取实例(id).ifPresent(skill->
                    skill.请求关闭(player,player.level(),com.v2t.puellamagi.api.技能关闭原因.解除变身));
        }
        同步开启状态(player);
    }

    /** 清理输入与计费缓存，不把换维度误当成关闭所有技能。 */
    public static void 清理输入追踪(Player player) {
        UUID uuid = player.getUUID();
        var 按住 = 按键状态表.remove(uuid);
        if (按住 != null) {
            for (ResourceLocation id : java.util.List.copyOf(按住.keySet())) {
                if (按住.get(id).过程 != null) {
                    按住.get(id).过程.结束();
                    continue;
                }
                技能注册表.获取实例(id).ifPresent(skill -> {
                    if (skill.支持蓄力()) {
                        if (skill.是否开启(player)) skill.退出保护期(player);
                        else skill.蓄力取消时(player, player.level());
                    } else skill.引导打断时(player, player.level());
                });
            }
        }
        连击状态表.remove(uuid);
        槽位按键归属.remove(uuid);
        按键状态表.remove(uuid);
        语音时间表.remove(uuid);
        持续消耗计时表.remove(uuid);
        上次开启集合表.remove(uuid);
    }
}
