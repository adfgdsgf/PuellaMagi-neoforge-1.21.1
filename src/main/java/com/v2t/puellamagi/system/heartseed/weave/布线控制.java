package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.foundation.input.拖动输入;
import com.v2t.puellamagi.foundation.rope.联合张力;
import com.v2t.puellamagi.foundation.world.实体动力;
import com.v2t.puellamagi.system.heartseed.weave.anchor.方块锚点;
import com.v2t.puellamagi.system.heartseed.weave.anchor.线端;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/** 让每条线保有自己的接触历史与收放时钟。只在可见轨迹或操纵反馈变化时同步。 */
final class 布线控制 {
    void 位置(int 编号,java.util.function.Consumer<Vec3> 收集) { 在场.get(编号).位置(收集); }
    丝线快照 轨迹(int 编号) { return 在场.get(编号).快照(); }
    List<Vec3> 固定支点(int 编号) { return 在场.get(编号).固定支点(); }
    材料帧 线形(int 编号) { return 在场.get(编号).线形(); }
    void 恢复(int 编号,List<Vec3> 支点,double 应变,材料帧 形状) { 在场.get(编号).恢复(支点,应变,形状); }

    private Set<线端> 多支点 = Set.of();

    private boolean 平移(连线 line) {
        return line.线根().orElse(null) instanceof 方块锚点
                && 多支点.contains(line.线头().主体());
    }

    private Vec3 阻力 = Vec3.ZERO;
    private final 拉弓 弹射 = new 拉弓();
    private final Map<Integer, 牵引控制> 在场 = new LinkedHashMap<>();

    void 更新(ServerPlayer p, 丝线 state) {
        多支点 = 拉弓.多支点(state.连接());
        var ids = state.连接().stream().map(连线::编号).collect(Collectors.toSet());
        在场.entrySet().removeIf(entry -> {
            if (ids.contains(entry.getKey())) return false;
            entry.getValue().结束();
            return true;
        });
        for (var line : state.连接()) {
            var control = 在场.computeIfAbsent(line.编号(),key -> new 牵引控制());
            if (state.在场() && line.限长().isPresent() && (control.快照().限长() != line.上限() || !control.已限长()))
                p.displayClientMessage(Component.literal(
                        String.format(Locale.ROOT,"↔ %.1f",line.上限())),true);
            control.更新(p,line);
        }
        发布(p,state);
    }

    private void 同步残段(ServerPlayer p,丝线 state) {
        var segments=new ArrayList<垂线快照.残段>();
        for(var line:state.连接()) if(line.已断()) 在场.get(line.编号()).收集垂线(p,segments);
        var tails=segments.isEmpty() ? 垂线快照.空 : new 垂线快照(segments);
        if (tails.各段().isEmpty()) {
            if(p.hasData(模组附件.连线悬丝)) p.removeData(模组附件.连线悬丝);
        }
        else if (!tails.equals(p.getExistingData(模组附件.连线悬丝).orElse(null))) p.setData(模组附件.连线悬丝,tails);
    }

    private void 发布(ServerPlayer p, 丝线 state) {
        同步残段(p,state);
        var frames = new ArrayList<线组快照.条目>();
        for (var line : state.连接()) {
            if (!line.已断() && 在场.get(line.编号()).可见() && !(p.isFakePlayer() && line.手持())) frames.add(new 线组快照.条目(line.编号(),在场.get(line.编号()).快照(),
                    line.手势().isPresent(),平移(line),在场.get(line.编号()).垂度帧(),线形(line.编号()),line.材料().物性().半径()));
        }
        if (frames.isEmpty() || state.当前().map(连线::已断).orElse(true))
            frames.add(new 线组快照.条目(0,丝线快照.准备.并股(state.出线().股数())));
        var image = new 线组快照(frames,state.在场(),阻力);
        if (!image.equals(p.getExistingData(模组附件.丝线显现).orElse(null))) p.setData(模组附件.丝线显现,image);
    }

    double 实际长度(ServerPlayer p, 连线 line) {
        var control = 在场.get(line.编号());
        return control == null ? line.目标长度() : control.实际长度(p);
    }

    /** 换手或接到第二个支点时，原线若有余量就继续保留。新连接只放出所需长度。 */
    double 接续长度(ServerPlayer p,int id,double span) {
        var control=在场.get(id);
        return control==null ? span : Math.max(span,control.实际长度(p));
    }

    丝线 拖动(ServerPlayer p, 丝线 state, 连线 line, 拖动输入 drive) {
        var control = 在场.get(line.编号());
        if (control == null) return state;
        long now = p.level().getGameTime();
        连线.手势操作 action = 平移(line) ? new 连线.牵拉(drive,now,false) : new 连线.甩动(drive,now);
        return state.松手().更新(line.施力(action,control.实际长度(p)));
    }

    List<Vec3> 继承支点(int id, 线端 head) {
        var control = 在场.get(id);
        return control == null ? List.of() : control.继承支点(head);
    }

    丝线 推进(ServerPlayer p, 丝线 state) {
        var batch = new 联合张力();
        var finish = 采样(p,state,batch);
        batch.求解();
        return finish.get();
    }

    Supplier<丝线> 采样(ServerPlayer p, 丝线 state, 联合张力 batch) {
        var forces = new 实体动力.合力();
        var draw = 弹射.采样(p,state.换线(state.连接().stream()
                .filter(l->在场.get(l.编号()).可见() && !(p.isFakePlayer() && l.手持())).toList()),在场);
        // 同一只手在整组里只有一种运动状态。主动起飞时，已绷紧的牵引线也能把负载传回手上。
        boolean mobile = state.连接().stream().anyMatch(line -> line.手持()
                && draw.containsKey(line.编号()) && draw.get(line.编号()).可动());
        var pending = state.连接().stream().map(line -> {
            var action = draw.get(line.编号());
            return 在场.get(line.编号()).采样(p,batch,forces,
                    action == null ? null : action.释放源(),mobile);
        }).toList();
        return () -> {
            var active = new ArrayList<连线>();
            for (var line : pending) line.get().ifPresent(active::add);
            丝线掌控.展开(p,state);
            阻力 = 弹射.施加控制(p,active,draw,在场,forces);
            forces.施加(p,心之种配置.牵引破坏方块,线端::可连接);
            if (!active.equals(state.连接())) return state.换线(active);
            发布(p,state);
            return state;
        };
    }

    void 结束(ServerPlayer p) {
        在场.values().forEach(牵引控制::结束);
        在场.clear();
        弹射.清空();
        多支点 = Set.of();
        阻力 = Vec3.ZERO;
        p.removeData(模组附件.丝线显现);
        p.removeData(模组附件.连线悬丝);
    }
}
