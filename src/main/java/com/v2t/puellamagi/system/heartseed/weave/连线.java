package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.foundation.input.拖动输入;
import com.v2t.puellamagi.foundation.rope.受载路径;
import com.v2t.puellamagi.foundation.rope.线体分割;
import com.v2t.puellamagi.foundation.rope.绕线路径;
import com.v2t.puellamagi.foundation.world.方块碰撞;
import com.v2t.puellamagi.system.heartseed.weave.anchor.线端;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;

/** 未固定的这一端由玩家持有，线头可以附在方块或移动目标上。 */
record 连线(int 编号, Optional<线端> 线根, 线端 线头, double 目标长度, 收放方式 方式, List<悬丝> 垂线, OptionalDouble 限长, 线材 材料, Optional<手势操作> 手势) {
    连线 { java.util.Objects.requireNonNull(材料); 垂线 = List.copyOf(垂线); }
    连线(int id, Optional<线端> root, 线端 head, double length, 线材 material) {
        this(id,root,head,length,收放方式.静置,List.of(),OptionalDouble.empty(),material);
    }

    连线(int id, Optional<线端> root, 线端 head, double length, 收放方式 mode, List<悬丝> tails,
       OptionalDouble cap, 线材 material) {
        this(id,root,head,length,mode,tails,cap,material,Optional.empty());
    }

    // 收放改变材料长度，手势只负责传力。两个输入可在同一刻抵达。
    sealed interface 手势操作 permits 甩动, 牵拉 {
        拖动输入 手势();
        default boolean 松手() { return false; }
    }
    enum 收放方式 { 静置, 滚轮, 牵身 }
    record 甩动(拖动输入 手势, long 时刻) implements 手势操作 {}

    record 牵拉(拖动输入 手势, long 时刻, boolean 松手) implements 手势操作 {}

    boolean 甩动中() { return 手势.orElse(null) instanceof 甩动; }

    连线 施力(手势操作 action) {
        return 施力(action,目标长度);
    }

    连线 施力(手势操作 action, double span) {
        // 只有自由随行的手持端需要在起摆时捕获半径。固定线和正在收放的线已有自己的长度。
        double length = 随行() && action instanceof 甩动 ? Math.clamp(span,丝线.最短,上限()) : 目标长度;
        return new 连线(编号,线根,线头,length,方式,垂线,限长,材料,Optional.of(action));
    }

    连线 停手() {
        return new 连线(编号,线根,线头,目标长度,方式,垂线,限长,材料);
    }

    连线 换头(线端 end, double span) {
        return new 连线(编号,线根,end,Math.min(span,上限()),方式,垂线,限长,材料,手势);
    }

    boolean 同一收放(连线 before) {
        return 目标长度 == before.目标长度 && 方式 == before.方式;
    }

    boolean 手持() { return 线根.isEmpty() && !已断(); }
    boolean 随行() { return 手持() && 方式 == 收放方式.静置 && !甩动中(); }

    double 上限() { return Math.min(丝线.最长(), 限长.orElse(Double.POSITIVE_INFINITY)); }

    连线 改限长(double cap) {
        double bound = Math.clamp(cap,丝线.最短,丝线.最长());
        // 调高上限只增加可用余量，不会提前放出或收费。调低到现有长度以内才需要收线。
        var mode = bound >= 目标长度 ? 方式 : (手持() ? 收放方式.静置 : 收放方式.滚轮);
        return new 连线(编号,线根,线头,Math.min(目标长度,bound),mode,List.of(),OptionalDouble.of(bound),材料,手势);
    }

    连线 收放(double length, 收放方式 mode) {
        return new 连线(编号, 线根, 线头, Math.clamp(length, 丝线.最短, 上限()), mode, List.of(), 限长,材料, mode == 收放方式.牵身 ? Optional.empty() : 手势);
    }

    /** 随行时只有跨过计费段界才需要更新会话。每刻的精确路长由牵引控制采样。 */
    连线 随行(double span) {
        if (随行() && 线材.段数(span) == 线材.段数(目标长度)) return this;
        return new 连线(编号,线根,线头,span,收放方式.静置,List.of(),限长,材料);
    }

    boolean 已断() { return !垂线.isEmpty(); }

    double 维持长度() {
        return 已断() ? Math.min(目标长度,垂线.stream().mapToDouble(悬丝::线长).sum()) : 目标长度;
    }

    Optional<连线> 保留(List<悬丝> pieces) {
        if (pieces.isEmpty()) return Optional.empty();
        return Optional.of(垂线.equals(pieces) ? this : new 连线(编号,线根,线头,目标长度,收放方式.静置,pieces,限长,材料));
    }

    Optional<线端.落点> 解析(ServerPlayer p, 线体分割.原端 end) {
        if (end == 线体分割.原端.终点) return 线头.解析(p);
        return 线根.isPresent() ? 线根.get().解析(p) : Optional.of(线端.落点.手持(p));
    }

    record 两端(线端.落点 起, 线端.落点 止) {
        线端场景 场景(ServerPlayer p,double radius) {
            return new 线端场景(起.实体().filter(e -> e!=p).map(e -> e.getBoundingBox()).orElse(null),
                    止.实体().map(e -> e.getBoundingBox()).orElse(null),radius);
        }

        Optional<受载路径> 布设(ServerPlayer p, List<Vec3> previous,double radius) {
            return 绕线路径.求解(起.位置(),止.位置(),previous,场景(p,radius).加入(new 方块碰撞(p),起.位置(),止.位置()),radius)
                    .map(bends -> 受载路径.空载(起.位置(),止.位置(),bends));
        }
    }

    Optional<两端> 解析(ServerPlayer p) {
        var root = 解析(p,线体分割.原端.起点);
        return root.flatMap(a -> 线头.解析(p).map(b -> new 两端(a, b)));
    }

    boolean 同一条(连线 old) {
        return old != null && 线根.equals(old.线根) && 线头.equals(old.线头);
    }
}
