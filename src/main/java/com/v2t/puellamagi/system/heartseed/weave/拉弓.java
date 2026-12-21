package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.foundation.animation.操作手位;

import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.foundation.physics.可用功;
import com.v2t.puellamagi.foundation.physics.弹性碰撞;
import com.v2t.puellamagi.foundation.rope.联合张力;
import com.v2t.puellamagi.foundation.rope.弹射行程;
import com.v2t.puellamagi.foundation.world.实体动力;
import com.v2t.puellamagi.system.heartseed.weave.anchor.方块锚点;
import com.v2t.puellamagi.system.heartseed.weave.anchor.线端;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** 玩家和实体共享储能规则。只有原有的支线参与放能，其他连接仍可传递冲量。 */
final class 拉弓 {
    /** 有释放源的支线输出储能，握持中的支线只提供操纵反馈。 */
    record 动作(boolean 可动, 联合张力.释放源 释放源) {
        static final 动作 握紧 = new 动作(false,null);
    }
    private Vec3 上次手位;
    private final Map<Optional<线端>, 支线组> 各组 = new HashMap<>();

    private static final class 支线组 {
        Set<Integer> 编号 = Set.of();
        可用功 储能;
        boolean 随动;
    }

    private static boolean 有支撑(List<连线> lines) {
        return lines.stream().map(line -> line.线根().orElse(line.线头()))
                .filter(方块锚点.class::isInstance).map(方块锚点.class::cast)
                .map(方块锚点::方块).distinct().limit(2).count() == 2;
    }

    /** 拓扑变化时重建。相机、手势和服务端拖动使用同一份判定。 */
    static Set<线端> 多支点(List<连线> lines) {
        var groups = new HashMap<线端,List<连线>>();
        for (var line : lines) {
            if (line.已断() || line.线头() instanceof 方块锚点 || !(line.线根().orElse(null) instanceof 方块锚点)) continue;
            groups.computeIfAbsent(line.线头().主体(),k -> new ArrayList<>()).add(line);
        }
        groups.values().removeIf(group -> !有支撑(group));
        return Set.copyOf(groups.keySet());
    }

    /** 水平拉力定方向，最靠近断裂的支线决定还能继续拉多快。 */
    static Vec3 阻力(Vec3 point, List<连线> lines, Map<Integer,牵引控制> controls) {
        var sum = Vec3.ZERO;
        double peak = 0;
        for (var line : lines) {
            var control = controls.get(line.编号());
            double load = control.负荷();
            sum = sum.add(control.近支点().subtract(point).normalize().scale(load));
            peak = Math.max(peak,load);
        }
        return new Vec3(sum.x,0,sum.z).normalize().scale(peak);
    }

    Vec3 施加控制(ServerPlayer p, List<连线> active, Map<Integer,动作> draw,
                 Map<Integer,牵引控制> controls, 实体动力.合力 forces) {
        var hands = new ArrayList<连线>();
        for (var it = active.listIterator(); it.hasNext();) {
            var line = it.next();
            if (line.手持() && draw.get(line.编号()) == 动作.握紧) hands.add(line);
            if (!(line.手势().orElse(null) instanceof 连线.牵拉)) continue;
            var supports = active.stream().filter(l -> !l.已断() && l.线头().同体(line.线头())
                    && draw.get(l.编号()) == 动作.握紧).toList();
            var body = line.线头().解析(p).flatMap(线端.落点::实体).orElse(null);
            if (body == null || !有支撑(supports)) {
                it.set(line.停手());
                continue;
            }
            var resistance = 阻力(body.getBoundingBox().getCenter(),supports,controls);
            controls.get(line.编号()).牵拉(p,body,forces,resistance);
        }
        return hands.isEmpty() ? Vec3.ZERO : 阻力(操作手位.手掌(p,1),hands,controls);
    }

    void 清空() { 各组.clear(); 上次手位 = null; }

    Map<Integer,动作> 采样(ServerPlayer p, 丝线 state, Map<Integer,牵引控制> controls) {
        if (!state.在场() || state.连接().size() < 2) {
            清空();
            return Map.of();
        }
        var hand = 操作手位.手掌(p,1);
        var movement = 上次手位 == null ? Vec3.ZERO : hand.subtract(上次手位);
        上次手位 = hand;
        var held = new HashSet<Optional<线端>>();

        for (var line : state.连接()) {
            if (line.手势().orElse(null) instanceof 连线.牵拉 pull && (!pull.松手() || controls.get(line.编号()).传递中()))
                held.add(Optional.of(line.线头().主体()));
        }
        var self = Optional.<线端>empty();
        var previous = 各组.get(self);
        boolean returning = previous != null && (previous.储能 != null || previous.随动);
        double before = 0, now = 0;
        var groups = new HashMap<Optional<线端>,List<连线>>();
        for (var line : state.连接()) {
            if (line.已断() || line.编号() == state.待接编号()) continue;
            if (line.甩动中() || line.手持() && !line.随行()) continue;
            var key = line.手持() ? Optional.<线端>empty() : Optional.of(line.线头().主体());
            var prior = 各组.get(key);
            if (line.手持() && !returning) {
                if (!(line.线头() instanceof 方块锚点)) continue;
                var control = controls.get(line.编号());
                double energy = control.手持储能(hand);
                if (energy <= 0) continue;
                now += energy;
                before += control.储能();
            } else if (!held.contains(key) && (prior == null || !prior.编号.contains(line.编号()))) continue;
            if (!(line.线根().orElse(line.线头()) instanceof 方块锚点 block) || block.解析(p).isEmpty()) continue;
            groups.computeIfAbsent(key,k -> new ArrayList<>()).add(line);
        }
        // 线仍在吸收外界做功时蓄能。无论输入来自行走、击退还是另一根线，卸载都走同一条路径。
        if (now > before && groups.containsKey(self)) {
            var guides = groups.get(self).stream().map(l -> controls.get(l.编号()).近支点()).distinct().toList();
            if (previous != null || 弹射行程.两侧支撑(hand,movement,guides)) held.add(self);
        }
        各组.keySet().retainAll(groups.keySet());
        var actions = new HashMap<Integer,动作>();
        groups.forEach((key,lines) -> {
            var center = key.isEmpty() ? 线端.落点.手持(p) : key.get().解析(p).orElse(null);
            if (center == null || !有支撑(lines)) {
                各组.remove(key);
                return;
            }
            if (!held.contains(key) && !各组.containsKey(key)) return;
            var group = 各组.computeIfAbsent(key,k -> new 支线组());
            boolean taut = lines.stream().anyMatch(line -> controls.get(line.编号()).已绷紧());
            if (held.contains(key)) {
                group.编号 = lines.stream().map(连线::编号).collect(Collectors.toSet());
                group.储能 = null;
                group.随动 = false;
                for (var line : lines) actions.put(line.编号(),动作.握紧);
                return;
            }
            // 储能只限制这一次能做多少功。松弛后仍保留原连接，下次绷紧照常计算张力。
            if (!taut) {
                // 实体端一直由物理控制。手持端在惯性耗尽后才交还玩家，飞行中再绷紧仍会真实减速。
                if (key.isPresent() || movement.lengthSqr() <= Math.pow(心之种配置.停摆速度.get(),2)) {
                    各组.remove(key);
                    return;
                }
                if (!group.随动) {
                    var blend = new 弹性碰撞.合成();
                    for (var line : lines) {
                        var rope = line.材料().物性();
                        blend.加入(rope.碰撞(),controls.get(line.编号()).刚度());
                    }
                    group.储能 = 可用功.回摆(blend.结果().轻载恢复系数());
                }
                group.随动 = true;
            }
            if (group.储能 == null)
                group.储能 = new 可用功(lines.stream().mapToDouble(line -> controls.get(line.编号()).储能()).sum());
            var body = center.实体().orElseThrow();
            var release = new 动作(true,new 联合张力.释放源(body.getId(),body.getDeltaMovement(),实体动力.逆质量(body),group.储能,!group.随动));
            for (var line : lines) actions.put(line.编号(),release);
        });
        return actions;
    }
}
