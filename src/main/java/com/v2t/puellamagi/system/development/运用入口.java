package com.v2t.puellamagi.system.development;

import com.v2t.puellamagi.foundation.input.拖动输入;
import com.v2t.puellamagi.system.ability.玩家能力;
import com.v2t.puellamagi.system.development.runtime.世界造物;
import com.v2t.puellamagi.foundation.operation.技巧;
import com.v2t.puellamagi.foundation.input.技能交互;
import net.minecraft.resources.ResourceLocation;
import com.v2t.puellamagi.api.restriction.限制类型;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.system.ability.time.epitaph.复刻引擎;
import com.v2t.puellamagi.system.ability.time.epitaph.预知状态管理;
import com.v2t.puellamagi.foundation.operation.运用会话;
import com.v2t.puellamagi.foundation.operation.起手设置;
import com.v2t.puellamagi.system.restriction.行动限制管理器;
import com.v2t.puellamagi.system.skill.技能注册表;
import com.v2t.puellamagi.system.skill.技能管理器;
import net.minecraft.server.level.ServerPlayer;

import java.util.Optional;

/** 开发命令只从技能面板的授权列表中选择，优先操作使用中的技能。 */
public final class 运用入口 {
    private 运用入口() {}

    public static Optional<可开发技能> 当前(ServerPlayer p) {
        var skills = 技能管理器.获取可用技能(p).stream()
                .flatMap(id -> 技能注册表.获取实例(id).stream())
                .filter(可开发技能.class::isInstance).map(可开发技能.class::cast).toList();
        return skills.stream().filter(s -> 使用中(p, s)).findFirst().or(() -> skills.stream().findFirst());
    }

    public static 运用会话<ServerPlayer, ?> 会话(ServerPlayer p, 可开发技能 skill) {
        var 当前 = p.getData(模组附件.技能运用).获取(skill);
        世界造物.获取(p.server).登记(p,skill,当前);
        return 当前;
    }

    public static 起手设置 设置(ServerPlayer p, 可开发技能 skill) {
        return new 起手设置(p.getData(模组附件.变身能力).获取能力数据(), skill.获取ID());
    }

    static boolean 使用中(ServerPlayer p, 可开发技能 skill) {
        return 玩家能力.是否已变身(p) && p.hasData(模组附件.技能运用) && p.getData(模组附件.技能运用).使用中(skill.获取ID());
    }

    static void 结束(ServerPlayer p, 可开发技能 skill) {
        if (p.hasData(模组附件.技能运用)) p.getData(模组附件.技能运用).结束(p, skill.获取ID());
    }

    /** 先转交已经形成的造物，再拆除这一代玩家持有的输入与结算。 */
    public static void 交存(ServerPlayer p) {
        if (p.hasData(模组附件.技能运用)) 世界造物.获取(p.server).交存(p);
        结束(p);
    }

    private static void 结束(ServerPlayer p) {
        if (p.hasData(模组附件.技能运用)) {
            p.getData(模组附件.技能运用).清空(p);
            p.removeData(模组附件.技能运用);
        }
    }

    public static void 维持后台(ServerPlayer p) {
        if (!p.hasData(模组附件.技能运用)) return;
        if (!p.isAlive() || p.isSpectator() || p.isRemoved()) 交存(p);
        else p.getData(模组附件.技能运用).维持后台(p, 玩家能力.是否已变身(p));
    }

    public static boolean 可操作(ServerPlayer p, 可开发技能 skill) {
        return p.isAlive() && !p.isSpectator() && !p.isRemoved() && 玩家能力.是否已变身(p)
                && 技能注册表.是否开放(skill.获取ID()) && 世界造物.获取(p.server).可接手(p,skill.获取ID())
                && skill.可以使用(p) && !行动限制管理器.是否被限制(p, 限制类型.释放技能)
                && !复刻引擎.玩家是否被锁定(p.getUUID()) && !预知状态管理.是否复刻中(p.getUUID());
    }

    static void 按下(ServerPlayer p, 可开发技能 skill) {
        if (!可操作(p, skill)) return;
        会话(p, skill).按键(p, 设置(p, skill).读取()).ifPresent(msg -> skill.操作反馈(p, msg));
    }

    /** 鼠标不能直接激活技能。迟到的输入和不属于当前玩家的技能均忽略。 */
    public static void 交互(ServerPlayer p, ResourceLocation id, 技能交互 input, int target, 拖动输入 speed) {
        if (!技能注册表.是否已注册(id) || !(技能注册表.获取实例(id).orElse(null) instanceof 可开发技能 skill)
                || !使用中(p, skill) || !可操作(p, skill) || !技能管理器.获取可用技能(p).contains(id)) return;
        if (input.槽位组合() && 技能管理器.槽位技能(p,target)
                .filter(entry -> com.v2t.puellamagi.system.skill.技能条目.匹配(p,skill,entry)).isEmpty()) return;
        if (input == 技能交互.拖动) {
            会话(p, skill).拖动(p, target, speed, p.level().getGameTime())
                    .ifPresent(msg -> p.displayClientMessage(msg, true));
            return;
        }
        var plan = skill.交互表().get(input);
        if (plan != null) 会话(p, skill).执行(p, plan).ifPresent(msg -> p.displayClientMessage(msg, true));
    }

    public static boolean 执行(ServerPlayer p, 技巧 manual) {
        var skill = 当前(p).orElse(null);
        if (skill == null || !可操作(p, skill)) return false;
        var error = 会话(p, skill).执行(p, manual);
        error.ifPresent(msg -> p.displayClientMessage(msg, true));
        return error.isEmpty();
    }
}
