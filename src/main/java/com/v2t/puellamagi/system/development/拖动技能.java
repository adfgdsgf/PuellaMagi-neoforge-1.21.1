package com.v2t.puellamagi.system.development;

import com.v2t.puellamagi.foundation.input.拖动轴;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import java.util.OptionalInt;

/** 连续手势的输入、镜头和界面从同一能力声明发现。 */
public interface 拖动技能 extends 可开发技能 {
    /** 客户端选择输入目标，服务端独立复核。未接管时保持原版转向。 */
    OptionalInt 拖动目标(Player player);
    /** 按住期间只验证起手目标，不能重新拾取准星下的其他对象。 */
    boolean 可继续拖动(Player player,int handle);
    /** 正值表示在水平面移动牵引点，单位为一刻满行程的格数。 */
    default double 平移行程(Player player,int handle) { return 0; }
    default Vec3 读取拖动(拖动轴 axis, double interval) { return axis.取甩速(interval); }
    /** 按起手时选中的连接解析服务端仍在驱动的实体。未起摆或已停摆时不接管镜头。 */
    default OptionalInt 跟拍实体(Player player, int handle) { return OptionalInt.empty(); }
}
