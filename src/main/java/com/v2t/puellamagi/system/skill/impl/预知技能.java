package com.v2t.puellamagi.system.skill.impl;

import com.v2t.puellamagi.system.ability.玩家能力;
import com.v2t.puellamagi.PuellaMagi;
import com.v2t.puellamagi.api.I技能;
import com.v2t.puellamagi.system.replay.recording.录制管理器;
import com.v2t.puellamagi.system.ability.time.epitaph.复刻引擎;
import com.v2t.puellamagi.system.ability.time.epitaph.时删触发器;
import com.v2t.puellamagi.system.ability.time.epitaph.预知流程;
import com.v2t.puellamagi.system.ability.time.epitaph.预知状态管理;
import com.v2t.puellamagi.system.ability.time.epitaph.预知状态管理.阶段;
import com.v2t.puellamagi.system.ability.time.timestop.时停管理器;
import com.v2t.puellamagi.system.soulgem.污浊度管理器;
import com.v2t.puellamagi.foundation.data.本地化工具;
import com.v2t.puellamagi.foundation.data.资源工具;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * 预知/时间删除技能
 *
 * 参考：JOJO绯红之王/墓志铭
 * 按键类型：切换（内部管理4阶段状态机）
 *
 * 按键行为：
 * - Phase 0（待机）：按下→ 开始录制（Phase 1）
 * - Phase 1（录制）：按下 → 结束录制，回溯+复刻（Phase 2）
 * - Phase 1（录制）：修饰键+按下 → 取消录制，回到待机
 * - Phase 2（复刻）：按下 → 删除自己时间（Phase 3）
 * - Phase 3（删除）：按下 → 结束能力（Phase 0）
 *
 * 与时停互斥：时停中不能预知，预知中不能时停
 */
public class 预知技能 implements I技能 {

    private static final ResourceLocation ID = 资源工具.本mod("epitaph");
    private static final ResourceLocation 图标路径 = 资源工具.技能图标("epitaph");

    //==================== 配置 ====================

    /** 最大录制秒数 */
    private static final int 最大录制秒数 = 20;

    /** 最大录制帧数 */
    private static final int 最大录制帧数 = 最大录制秒数 * 20;

    /** 激活时污浊度消耗 */
    private static final float 激活消耗 = 0f;

    /** 录制期间每秒污浊度消耗 */
    private static final float 持续消耗_每秒 = 1f;

    /** 冷却时间（tick） */
    private static final int 冷却 = 0;

    // ==================== 基础信息 ====================

    @Override
    public ResourceLocation 获取ID() { return ID; }

    @Override
    public Component 获取名称() { return 本地化工具.技能名("epitaph"); }

    @Override
    public Component 获取描述() { return 本地化工具.提示("skill.epitaph.desc"); }

    @Override
    public ResourceLocation 获取图标() { return 图标路径; }

    @Override
    public 按键类型 获取按键类型() { return 按键类型.切换; }

    /**
     * 不入剧本：本技能是<b>对回放机制本身</b>的操作（开始录制 / 结束录制并回溯），
     * 而非角色在世界里的行为。把它录进剧本会自我指涉——回放播到那一帧时替玩家
     * 再按一次，等于「录像里写着此处该开始录像」。详见 {@code 技能剧本归属}。
     */
    @Override
    public boolean 是否入剧本() { return false; }

    // 录制/回放控制的第二次按下会推进流程，不能当作普通开关。
    @Override public boolean 支持面板开关() { return false; }

    @Override public boolean 支持修饰键() { return true; }
    @Override public boolean 支持面板修饰() { return false; }

    @Override
    public int 获取冷却时间() { return 冷却; }

    // ==================== 污浊度消耗 ====================

    @Override
    public 消耗时机 获取消耗时机() { return 消耗时机.持续_每秒; }

    @Override
    public float 获取激活消耗() { return 激活消耗; }

    @Override
    public float 获取持续消耗() { return 持续消耗_每秒; }

    @Override
    public java.util.Optional<ResourceLocation> 获取施法资源(Player player) {
        return java.util.Optional.of(com.v2t.puellamagi.system.resource.impl.污浊度资源.ID);
    }

    private boolean 污浊度足够(Player player) {
        if (com.v2t.puellamagi.system.resource.资源管理器.是否豁免资源消耗(player, com.v2t.puellamagi.system.resource.impl.污浊度资源.ID)) return true;
        float current = com.v2t.puellamagi.system.resource.资源管理器
                .获取百分比(player, com.v2t.puellamagi.system.resource.impl.污浊度资源.ID);
        return current < 0.95f;
    }

    // ==================== 条件判断 ====================

    @Override
    public boolean 可以使用(Player player) {
        if (玩家能力.应该跳过限制(player)) return true;

        // 与时停互斥
        if (时停管理器.是否时停者(player)) return false;

        return 污浊度足够(player);
    }

    // ==================== 切换类判断 ====================

    @Override
    public boolean 是否开启(Player player) {
        return 预知状态管理.是否活跃(player.getUUID());
    }

    // ==================== 核心按键逻辑 ====================

    @Override
    public void 执行(Player player, Level level) {
        // 切换类不使用此方法，由开启时/关闭时处理
    }

    /**
     * 技能键按下 — 根据当前阶段分流
     */
    @Override
    public void 开启时(Player player, Level level) {
        if (!(player instanceof ServerPlayer sp)) return;
        阶段 current = 预知状态管理.获取阶段(sp.getUUID());

        switch (current) {
            case 待机 -> 处理_开始录制(sp);
            case 录制中 -> 处理_结束录制并复刻(sp);
            // Phase 2/3 由时间删除技能处理
            default -> {}
        }
    }

    /**
     * 关闭时— 预知技能不使用标准开/关模式
     *4阶段状态机统一由开启时处理
     *切换类第二次按下会调用此方法，转发到状态机
     */
    @Override
    public boolean 需要持续支付(Player player) {
        return 预知状态管理.获取阶段(player.getUUID()) == 阶段.录制中;
    }

    @Override
    public boolean 请求关闭(Player player, Level level, com.v2t.puellamagi.api.技能关闭原因 原因) {
        if (!允许关闭(原因)) return false;
        if (原因 == com.v2t.puellamagi.api.技能关闭原因.玩家主动) 关闭时(player, level);
        else if (player instanceof ServerPlayer sp) 强制终止(sp);
        return true;
    }

    @Override
    public void 关闭时(Player player, Level level) {
        开启时(player, level);
    }

    /**
     * 修饰键+技能键 — 取消录制
     */
    @Override
    public void 修饰键按下时(Player player, Level level) {
        if (!(player instanceof ServerPlayer sp)) return;

        阶段 current = 预知状态管理.获取阶段(sp.getUUID());

        if (current == 阶段.录制中) {
            处理_取消录制(sp);
        }// 其他阶段修饰键无效
    }

    // ==================== 阶段处理 ====================

    /**
     * Phase 0 → Phase 1：开始录制
     */
    private void 处理_开始录制(ServerPlayer player) {
        // 互斥检查：时停中不能预知
        if (时停管理器.是否时停者(player)) {
            player.displayClientMessage(本地化工具.消息("epitaph_fail_timestop"), true);
            return;
        }

        long gameTime = player.level().getGameTime();

        // 状态机转换
        if (!预知状态管理.开始录制(player.getUUID(), gameTime)) {
            return;
        }

        // 开始录制
        if (!录制管理器.开始录制(player,最大录制帧数)) {
            预知状态管理.取消(player.getUUID());
            return;
        }

        PuellaMagi.LOGGER.info("玩家 {} 开始预知录制", player.getName().getString());
    }

    /**
     * Phase 1 → Phase 1.5：结束录制，进入等待回放
     *
     * <p>流程本体已上移到 {@link 预知流程#结束录制并进入等待回放}——因为它有<b>第二个入口</b>
     * （录制中按时删键，见 {@code 时删触发器}），留在本类的私有方法里会被复制成两份。
     * 本方法退化为转发。</p>
     *
     * <p>不在此直接开始复刻：录制组可能还有人在录或处于续接窗口，统一由
     * {@code 录制组管理器.tick()} 判定何时关闭并触发回放（单人退化为下一 tick 即关闭）。</p>
     */
    private void 处理_结束录制并复刻(ServerPlayer player) {
        预知流程.结束录制并进入等待回放(player);
    }

    /**
     * Phase 3 → Phase 0：结束能力
     */
    private void 处理_结束能力(ServerPlayer player) {
        // 通过玩家组映射找到录制组ID
        java.util.UUID groupID = null;
        复刻引擎.复刻会话 session = 复刻引擎.查找玩家所在会话(player.getUUID());
        if (session != null) {
            groupID = session.组ID;
        }

        if (groupID != null) {
            复刻引擎.结束复刻(groupID);
            // 清理所有该录制组内录制者的预知状态
            if (session != null) {
                for (java.util.UUID 录制者 : session.录制者集合) {
                    预知状态管理.结束(录制者);
                }
            }
        } else {
            // 兜底：直接清理自己的状态
            预知状态管理.结束(player.getUUID());
        }

        PuellaMagi.LOGGER.info("玩家 {} 结束预知能力", player.getName().getString());
    }

    /**
     * 取消录制（修饰键+技能键）
     */
    private void 处理_取消录制(ServerPlayer player) {
        录制管理器.取消录制(player.getUUID());
        预知状态管理.取消(player.getUUID());
        // 取消录制 = 整个预知流程作废，连带清掉"复刻开始即进时删"的登记，
        // 否则下一次录制会莫名一开始就进时删（登记跨会话残留）。
        时删触发器.清理(player.getUUID());

        PuellaMagi.LOGGER.info("玩家 {} 取消预知录制", player.getName().getString());
    }

    // ==================== Tick ====================

    /**
     * 开启期间每tick调用
     * 处理录制帧采集和复刻推进
     */
    @Override
    public void 开启tick(Player player, Level level) {
        if (!(player instanceof ServerPlayer sp)) return;

        阶段 current = 预知状态管理.获取阶段(sp.getUUID());

        switch (current) {
            case 录制中 -> tick_录制(sp);
            case 等待回放 -> {}
            // 等待回放阶段不做任何事，等录制组管理器触发回放
            case 复刻中, 时间删除 -> tick_复刻(sp);
            default -> {}
        }
    }

    /**
     * 录制阶段tick
     *
     * 注意：帧采集由预知录制事件END阶段统一驱动，不在这里调用
     * 这里只检查录制是否已满，满了则自动结束录制进入复刻
     */
    private void tick_录制(ServerPlayer player) {
        录制管理器.录制会话 session = 录制管理器.获取会话(player.getUUID());
        if (session != null && session.帧数据.已满()) {
            // 录制已满，自动进入复刻
            PuellaMagi.LOGGER.info("玩家 {} 录制已满，自动进入复刻",
                    player.getName().getString());
            处理_结束录制并复刻(player);
        }
    }

    /**
     * 复刻阶段tick
     *
     * 注意：帧驱动已由预知录制事件按录制组ID统一驱动
     * 预知技能的tick不再负责推进帧，也不负责检测自然结束
     * 自然结束由预知录制事件中复刻引擎.tick()返回false时处理
     */
    private void tick_复刻(ServerPlayer player) {
        // 空操作：帧驱动和结束检测由预知录制事件统一处理
    }

    // ==================== 清理 ====================

    /**
     * 异常终止（死亡/下线/切维度）
     */
    public static void 强制终止(ServerPlayer player) {
        UUID_CLEANUP(player.getUUID());
    }

    private static void UUID_CLEANUP(java.util.UUID uuid) {
        录制管理器.取消录制(uuid);
        // 异常终止同样要清登记（下线/死亡/切维度），避免残留到下一次预知
        时删触发器.清理(uuid);

        // 通过玩家组映射找到录制组ID来结束复刻
        复刻引擎.复刻会话 session = 复刻引擎.查找玩家所在会话(uuid);
        if (session != null) {
            复刻引擎.结束复刻(session.组ID);
            // 清理所有该录制组内录制者的预知状态
            for (java.util.UUID 录制者 : session.录制者集合) {
                预知状态管理.取消(录制者);
            }
        } else {
            预知状态管理.取消(uuid);
        }
    }

    /**
     * 玩家下线清理
     */
    public static void 玩家下线(java.util.UUID uuid) {
        UUID_CLEANUP(uuid);
    }
}
