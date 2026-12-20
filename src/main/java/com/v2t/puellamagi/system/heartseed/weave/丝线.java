package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.foundation.growth.修习记录;
import com.v2t.puellamagi.foundation.energy.能量预算;
import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.system.heartseed.weave.anchor.方块锚点;
import com.v2t.puellamagi.system.heartseed.weave.anchor.线端;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** 架线的临时端和持有的线分别记录。收放始终按编号操作，列表顺序不决定牵引对象。 */
record 丝线(int 备线, 线材.注入 出线, List<连线> 连接, int 待接编号) {
    丝线 { 连接 = List.copyOf(连接); }
    丝线(int count, 线材.注入 material, List<连线> lines) { this(count,material,lines,0); }
    static final 丝线 收回 = new 丝线(0, new 线材.注入(1, 1), List.of());
    static 丝线 准备(int level) { return new 丝线(1,new 线材.注入(1,level),List.of()); }
    static final double 最短 = .5;
    static double 最长() { return (double) 心之种配置.每段长度.get() * 心之种配置.最多段数.get(); }
    boolean 在场() { return 备线 > 0; }
    Optional<连线> 当前() { return 连接.isEmpty() ? Optional.empty() : Optional.of(连接.getLast()); }
    boolean 手持() { return 连接.stream().anyMatch(连线::手持); }
    Optional<连线> 待接() { return 连接.stream().filter(l -> l.编号() == 待接编号 && l.手持()).findFirst(); }

    /** 同一受力主体不与自己连成一条边。旧线留在手里，新线仍可接向下一处。 */
    Optional<连线> 可续接(线端 hit,java.util.function.Predicate<线端> valid) {
        return 待接().filter(line -> !line.线头().同体(hit) && valid.test(line.线头()));
    }

    丝线 换线(List<连线> lines) {
        int pending = lines.stream().anyMatch(l -> l.编号() == 待接编号 && l.手持()) ? 待接编号 : 0;
        return new 丝线(备线,出线,lines,pending);
    }

    丝线 起笔(连线 line) {
        return new 丝线(备线,出线,更新(line).连接,line.编号());
    }

    /** 备线只预留基础用量，增强魔力在出线时才计入。改选下一根线或撤线都不会额外扣费。 */
    能量预算 需求(修习记录 记录) {
        return 心之种配置.魔力流率().持续(维持出力(记录, 心之种配置.每段长度.get(), 心之种配置.每段出力.get()));
    }

    /** 按每根线成形时的参数计算，手里的备线只补足未使用的基本额度。 */
    double 维持出力(修习记录 记录, int 段长, int 基准出力) {
        double 出力 = 0;
        for (var 连接线 : 连接) {
            int 段数 = 线材.段数(连接线.维持长度(), 段长);
            出力 += 连接线.材料().维持出力(记录, 基准出力) * 段数;
        }
        double 预留 = 备线 * 丝线掌控.需求比例(记录, 丝线参数.默认, 1);
        return Math.max(出力, 基准出力 * 预留);
    }

    /** 断口两侧分别归属各自的原端，删除末段才释放整根线的编号。 */
    丝线 解除(牵引选取.命中 hit) {
        for(var line:连接) {
            if(line.编号()!=hit.编号()) continue;
            var key=hit.残段();
            if(key==null) return line.已断() ? this : 松开(Set.of(hit.编号()));
            if(!line.已断() || key.编号()!=line.编号()) return this;
            var keep=line.垂线().stream().filter(t -> t.原端()!=key.端() || t.起始刻()!=key.断裂刻()).toList();
            if(keep.size()==line.垂线().size()) return this;
            return line.保留(keep).map(this::更新).orElseGet(() -> 松开(Set.of(hit.编号())));
        }
        return this;
    }

    丝线 松开(Set<Integer> ids) {
        return ids.isEmpty() ? this : 换线(连接.stream().filter(l -> !ids.contains(l.编号())).toList());
    }

    丝线 更新(连线 next) {
        var list = new ArrayList<>(连接);
        int index = 0;
        while (index < list.size() && list.get(index).编号() != next.编号()) index++;
        if (index == list.size()) list.add(next);
        else list.set(index, next);
        return 换线(list);
    }

    丝线 调整投入(int level) { return new 丝线(备线, new 线材.注入(出线.股数(), level), 连接,待接编号); }
    Optional<丝线> 改股(int delta,int maximum) {
        if (!在场()) return Optional.empty();
        int next = Math.clamp(出线.股数() + delta, 1, maximum);
        return Optional.of(new 丝线(备线, new 线材.注入(next, 出线.投入()), 连接,待接编号));
    }

    Optional<丝线> 改备线(int delta) {
        if (!在场() || !连接.isEmpty()) return Optional.empty();
        int next = Math.clamp(备线 + delta,1,心之种配置.最多段数.get());
        return Optional.of(new 丝线(next,出线,连接));
    }

    int 新编号() { return 连接.stream().mapToInt(连线::编号).max().orElse(0) + 1; }

    丝线 开始(int level) {
        return 连接.isEmpty() ? 准备(level) : new 丝线(1,new 线材.注入(出线.股数(),level),连接,待接编号);
    }

    丝线 松手() {
        for (var line : 连接) {
            if (line.手势().orElse(null) instanceof 连线.牵拉 pull && !pull.松手())
                return 更新(line.施力(new 连线.牵拉(pull.手势(),pull.时刻(),true)));
        }
        return this;
    }

    丝线 停操() {
        var fixed = 连接.stream().filter(line -> line.线根().isPresent())
                .map(line -> line.手势().orElse(null) instanceof 连线.牵拉 ? line.停手() : line).toList();
        return fixed.isEmpty() ? 收回 : new 丝线(0,出线,fixed);
    }

    线端 复用锚点(线端 hit) {
        if (!(hit instanceof 方块锚点 block)) return hit;
        for (var line : 连接) {
            if (line.已断()) continue;
            if (line.线根().orElse(null) instanceof 方块锚点 root && root.邻近(block)) return root;
            if (line.线头() instanceof 方块锚点 head && head.邻近(block)) return head;
        }
        return hit;
    }
}
