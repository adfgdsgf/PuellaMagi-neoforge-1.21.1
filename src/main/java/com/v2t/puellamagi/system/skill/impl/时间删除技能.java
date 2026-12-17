package com.v2t.puellamagi.system.skill.impl;

import com.v2t.puellamagi.PuellaMagi;
import com.v2t.puellamagi.api.I技能;
import com.v2t.puellamagi.system.ability.time.epitaph.时删触发器;
import com.v2t.puellamagi.system.ability.time.epitaph.复刻引擎;
import com.v2t.puellamagi.system.ability.time.epitaph.预知状态管理;
import com.v2t.puellamagi.system.ability.time.epitaph.预知状态管理.阶段;
import com.v2t.puellamagi.foundation.data.本地化工具;
import com.v2t.puellamagi.foundation.data.资源工具;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * 时间删除技能
 *
 * <p>常态可用（按了没效果就是了）。本类<b>不做阶段判断</b>：
 * "什么阶段该怎么进时删"归 {@link 时删触发器}（唯一入口），本类只负责把按键转发过去。
 * 这样"录制中按键 = 当场进时删"、未来"受致命伤自动进时删"共用同一套分流，不会各写一份。</p>
 *
 * <p>按下：请求进入时删（脱离命运锁定，自由行动但不可干涉）。
 * 再按：跳到复刻结尾，结束整个录制组的回放。</p>
 *
 * <p>多人场景：任何时删中的玩家按第二段 → 全局跳到结尾。</p>
 */
public class 时间删除技能 implements I技能 {

    private static final ResourceLocation ID = 资源工具.本mod("time_erasure");
    private static final ResourceLocation 图标路径 = 资源工具.技能图标("time_erasure");

    // ==================== 基础信息 ====================

    @Override
    public ResourceLocation 获取ID() { return ID; }

    @Override
    public Component 获取名称() { return 本地化工具.技能名("time_erasure"); }

    @Override
    public Component 获取描述() { return 本地化工具.提示("skill.time_erasure.desc"); }

    @Override
    public ResourceLocation 获取图标() { return 图标路径; }

    @Override
    public 按键类型 获取按键类型() { return 按键类型.切换; }

    @Override
    public int 获取冷却时间() { return 0; }

    /**
     * 不入剧本：本技能作用于<b>回放机制本身</b>（从命运里跳出来），而非作用于世界。
     *
     * <p>若入剧本，录制期按下这一下会被录进录像，回放到那一帧再被注入一次 →
     * 玩家没按也自动进时删（自我指涉：控制回放的操作成了回放的内容）。</p>
     */
    @Override
    public boolean 是否入剧本() { return false; }

    // 录制/回放控制的第二次按下会推进流程，不能当作普通开关。
    @Override public boolean 支持面板开关() { return false; }

    // ==================== 污浊度 ====================

    @Override
    public 消耗时机 获取消耗时机() { return 消耗时机.无; }


    // ==================== 条件判断 ====================

    @Override
    public boolean 可以使用(Player player) {
        // 常态可用，不做前置条件判断
        // 实际效果由开启时/关闭时的服务端逻辑决定
        return true;
    }

    // ==================== 切换类判断 ====================

    @Override
    public boolean 是否开启(Player player) {
        // 录制者自己在时删中
        阶段 current = 预知状态管理.获取阶段(player.getUUID());
        if (current == 阶段.时间删除) return true;

        // 非录制者被复刻引擎标记为时删中
        复刻引擎.复刻会话 session = 复刻引擎.查找玩家所在会话(player.getUUID());
        if (session != null && session.时删中玩家.contains(player.getUUID())) return true;

        return false;
    }

    // ==================== 核心逻辑 ====================

    @Override
    public void 执行(Player player, Level level) {
        // 切换类不使用此方法
    }

    @Override
    public void 开启时(Player player, Level level) {
        if (!(player instanceof ServerPlayer sp)) return;

        // 阶段分流全归时删触发器，本类不判断状态（避免与其他触发源各写一份）
        时删触发器.请求进入时删(sp, 时删触发器.触发原因.玩家按键);
    }

    @Override
    public void 关闭时(Player player, Level level) {
        if (!(player instanceof ServerPlayer sp)) return;
        java.util.UUID playerUUID = sp.getUUID();

        // 录制者自己的时删第二段
        阶段 current = 预知状态管理.获取阶段(playerUUID);
        if (current == 阶段.时间删除) {
            处理_结束能力(sp);
            return;
        }

        // 非录制者的时删第二段（检查复刻引擎的时删中玩家集合）
        复刻引擎.复刻会话 session = 复刻引擎.查找玩家所在会话(playerUUID);
        if (session != null && session.时删中玩家.contains(playerUUID)) {
            处理_结束能力(sp);
        }
    }

    // ==================== 阶段处理 ====================
    // 「进入时删」的全部分流已迁至 时删触发器（唯一入口）：
    //   原 处理_进入时间删除 / 处理_被锁定玩家进入时删 两个私有方法整体删除，
    //   否则录制中按键、致命伤触发等新入口只能把同样的逻辑再抄一遍。

    /**
     * 结束能力（跳到结尾）
     *
     * 跳到复刻结尾（应用最后一帧 + 所有剩余方块变化）
     * 任何时删中的玩家按第二段都触发全局跳到结尾
     */
    private void 处理_结束能力(ServerPlayer player) {
        // 跳到结尾会结束整个录制组的回放
        复刻引擎.跳到结尾(player.getUUID());

        // 清理所有录制者的预知状态
        // 由结束复刻流程中处理
        预知状态管理.结束(player.getUUID());

        PuellaMagi.LOGGER.info("玩家 {} 触发时间删除结束（全局跳到结尾）", player.getName().getString());
    }
}
