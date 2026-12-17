package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.system.heartseed.weave.anchor.方块锚点;
import com.v2t.puellamagi.system.heartseed.weave.anchor.线端选取;
import net.minecraft.server.level.ServerPlayer;

import java.util.Optional;

/** 备线是起手保留的投入。接到远处时自动追加线段，解除连接后退还追加部分。 */
record 丝线(int 备线, 线材 材料, Optional<连线> 连接) {
    static final 丝线 收回 = new 丝线(0, new 线材(1, 1), Optional.empty());
    static 丝线 准备(int level) { return new 丝线(1, new 线材(1, level), Optional.empty()); }
    static final double 最短 = .5;

    static double 最长() { return (double) 心之种配置.每段长度.get() * 心之种配置.最多段数.get(); }

    int 段数() {
        return 连接.map(line -> Math.max(备线, (int) Math.ceil(line.目标长度() / 心之种配置.每段长度.get()))).orElse(备线);
    }

    int 占用() { return 段数() * 材料.用量() * 心之种配置.每段出力.get(); }
    float 魔耗() { return 段数() * 材料.用量() * 心之种配置.每段魔耗.get().floatValue(); }
    boolean 在场() { return 备线 > 0; }
    丝线 松开() { return new 丝线(备线, 材料, Optional.empty()); }

    丝线 调整投入(int level) {
        return new 丝线(备线, new 线材(材料.股数(), level), 连接);
    }

    Optional<丝线> 改股(int delta) {
        if (!在场()) return Optional.empty();
        int next = Math.clamp(材料.股数() + delta, 1, 心之种配置.并股上限.get());
        return Optional.of(new 丝线(备线, new 线材(next, 材料.投入()), 连接));
    }

    Optional<丝线> 改长(int delta) {
        if (!在场()) return Optional.empty();
        if (连接.isEmpty()) {
            int next = Math.clamp(备线 + delta, 1, 心之种配置.最多段数.get());
            return Optional.of(new 丝线(next, 材料, Optional.empty()));
        }
        var line = 连接.get();
        var length = Math.clamp(line.目标长度() + delta * 心之种配置.收放步长.get(), 最短, 最长());
        return Optional.of(new 丝线(备线, 材料, Optional.of(new 连线(line.线根(), line.线头(), length))));
    }

    Optional<丝线> 固定(ServerPlayer p) {
        if (!在场()) return Optional.empty();
        if (连接.isPresent() && 连接.get().线根().isPresent()) return Optional.of(this);
        var hit = 线端选取.瞄准(p, 最长(), 连接.isPresent()).orElse(null);
        if (hit == null) return Optional.empty();
        Optional<方块锚点> root = Optional.empty();
        if (连接.isPresent()) {
            if (!(hit instanceof 方块锚点 block)) return Optional.empty();
            root = Optional.of(block);
        }
        var head = 连接.map(连线::线头).orElse(hit);
        var pair = new 连线(root, head, 最长()).解析(p).orElse(null);
        if (pair == null) return Optional.empty();
        double span = pair.起().位置().distanceTo(pair.止().位置());
        if (span < 最短 || span > 最长()) return Optional.empty();
        return Optional.of(new 丝线(备线, 材料, Optional.of(new 连线(root, head, span))));
    }
}
