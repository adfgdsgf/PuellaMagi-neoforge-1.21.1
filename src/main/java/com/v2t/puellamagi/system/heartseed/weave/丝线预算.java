package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.core.config.通用资源配置;
import com.v2t.puellamagi.foundation.energy.能量预算;
import com.v2t.puellamagi.foundation.energy.转换效率;
import com.v2t.puellamagi.system.heartseed.cost.魔力掌控;
import com.v2t.puellamagi.system.heartseed.weave.丝线参数.范围;
import com.v2t.puellamagi.system.heartseed.weave.丝线参数.项;
import com.v2t.puellamagi.system.resource.impl.出力占用;
import com.v2t.puellamagi.system.resource.资源管理器;
import net.minecraft.world.entity.player.Player;

/** 一段新线的设计空间。只读完整出力上限，临时占用和长度留到实际布线时检查。 */
public record 丝线预算(int 上限, 转换效率 效率, int 每段出力, int 投入, double 基础回弹) {
    // 其余承载参数取下界时，单项能达到的最大值。轨道只随预算变化，与正在编辑的草稿无关。
    private static final 丝线参数 最低承载 = 丝线参数.默认
            .修改(项.强度, 丝线参数.最小倍率刻度 - 100)
            .修改(项.延展, 丝线参数.最小倍率刻度 - 100);

    public double 量程上限(项 key) { return 编辑范围(key,最低承载).最大(); }

    public static 丝线预算 读取(Player p) {
        // 测试能力没有心之种资源池，仍用本服的标称出力预览正常费用。
        double capacity = 资源管理器.是否拥有资源(p,出力占用.ID)
                ? 资源管理器.获取有效上限(p,出力占用.ID) : 通用资源配置.出力上限.get();
        return new 丝线预算((int)capacity,魔力掌控.效率(p,魔力掌控.织命),
                心之种配置.每段出力.get(),丝线技能.INSTANCE.获取投入档位(p),心之种配置.轻载恢复系数.get());
    }

    // 先反推可以支付的整数净出力，再按单段计价的逆运算求上界，避免小数误差多放一格。
    private long 可用万分比() {
        int net = (int)效率.可用(new 能量预算(0,上限)).出力();
        return net * 10000L / 每段出力 / 投入;
    }

    public 范围 编辑范围(项 key, 丝线参数 draft) {
        long units = 可用万分比();
        if (key == 项.耗散) return new 范围(丝线参数.损耗刻度(丝线参数.恢复上限(基础回弹))/100.0,
                100,丝线参数.损耗刻度(基础回弹)/100.0,.25);
        if (key == 项.并股) return new 范围(1,Math.max(1,units / draft.消耗万分比()),1,1);
        long ticks = switch (key) {
            case 强度 -> units / draft.股数() / draft.倍率刻度(项.延展);
            case 延展 -> units / draft.股数() / draft.倍率刻度(项.强度);
            // 其余物性只受单段塑形能力约束，不重复收取承载费用。始终允许原始物性。
            case 刚度, 摩擦, 线密度 -> Math.max(100,units / 100);
            default -> throw new IllegalStateException();
        };
        return new 范围(key.最小值(),Math.max(key.最小值(),ticks/100.0),1,.01);
    }

    int 起手股数(丝线参数 draft) {
        return Math.max(1,(int)编辑范围(项.并股,draft).最大() - draft.股数() + 1);
    }

    public boolean 可保存(丝线参数 draft) {
        return draft.股数() <= 可用万分比() / draft.消耗万分比() && 可塑形(draft);
    }

    /** 承载费用在实际布线时按总长度结算，这里只校验无需额外付费的物性。 */
    boolean 可塑形(丝线参数 draft) {
        return 编辑范围(项.刚度,draft).包含(draft.值(项.刚度))
                && 编辑范围(项.线密度,draft).包含(draft.值(项.线密度))
                && 编辑范围(项.摩擦,draft).包含(draft.值(项.摩擦))
                && 编辑范围(项.耗散,draft).包含(draft.值(项.耗散));
    }
}
