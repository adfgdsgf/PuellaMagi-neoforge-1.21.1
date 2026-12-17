// 文件路径: src/main/java/com/v2t/puellamagi/system/adaptation/适应管理器.java

package com.v2t.puellamagi.system.adaptation;

import com.v2t.puellamagi.system.ability.玩家能力;
import com.v2t.puellamagi.PuellaMagi;
import com.v2t.puellamagi.client.adaptation.客户端适应界面缓存;
import com.v2t.puellamagi.api.adaptation.I适应内容;
import com.v2t.puellamagi.api.adaptation.I适应证据;
import com.v2t.puellamagi.api.adaptation.适应快照;
import com.v2t.puellamagi.api.adaptation.适应事实键;
import com.v2t.puellamagi.api.adaptation.适应事实快照;
import com.v2t.puellamagi.api.adaptation.适应数值贡献;
import net.minecraft.nbt.CompoundTag;
import com.v2t.puellamagi.api.adaptation.适应结果判定;
import com.v2t.puellamagi.api.adaptation.适应结算上下文;
import com.v2t.puellamagi.api.adaptation.适应推进结果;
import com.v2t.puellamagi.api.adaptation.I适应路线;
import com.v2t.puellamagi.core.config.适应配置;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * 适应会话管理器
 *
 * <h3>职责</h3>
 * <ul>
 *   <li>管理每个玩家的适应会话（开启、关闭、方向意图）；</li>
 *   <li>把一次遭遇分发给所有匹配的现象内容；</li>
 *   <li>按服务端时钟推进正在解析的路线；</li>
 *   <li>在成果集合变化时调度成果的应用与移除；</li>
 *   <li>转发最终结果判定。</li>
 * </ul>
 *
 * <h3>不做什么</h3>
 * <p>本类<b>不选择路线</b>、不解释现象语义、不计算进度公式。路线选择的唯一去处是
 * 内容模块的 {@code 处理遭遇}（通用实现见 {@link 抽象适应内容}）——若管理器也挑一遍，
 * 同一件事就有两处真相，两边迟早给出不同答案。</p>
 *
 * <p>所有入口必须在服务器线程调用；可变的 {@link 适应记录} 不向外暴露，
 * 外部只能拿到 {@link 适应快照}。</p>
 */
public final class 适应管理器 {

    private static final Map<UUID, 会话> 玩家会话 = new HashMap<>();

    private static final class 会话 {
        boolean 开启;
        /** 玩家选择的适应倾向；只影响下一条启动的路线。 */
        ResourceLocation 方向;
        final Map<ResourceLocation, 适应记录> 记录 = new LinkedHashMap<>();
        适应事实快照 事实 = 适应事实快照.空();
    }

    private 适应管理器() {}
    private static final String 存档键 = "puellamagi_adaptation";
    private static final Set<UUID> 待离线保存 = new java.util.HashSet<>();
    private static final Set<UUID> 界面订阅 = new java.util.HashSet<>();

    public static void 保存(ServerPlayer 玩家, CompoundTag 存档) {
        会话 s = 玩家会话.get(玩家.getUUID());
        if (s == null) { 存档.remove(存档键); 待离线保存.remove(玩家.getUUID()); return; }
        CompoundTag n = new CompoundTag();
        n.putBoolean("active", s.开启);
        if (s.方向 != null) n.putString("direction", s.方向.toString());
        net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
        s.记录.values().forEach(r -> list.add(r.保存()));
        n.put("records", list);
        存档.put(存档键, n);
        if (待离线保存.remove(玩家.getUUID())) 玩家会话.remove(玩家.getUUID());
    }

    public static void 加载(ServerPlayer 玩家, CompoundTag 存档) {
        玩家会话.remove(玩家.getUUID());
        if (!存档.contains(存档键)) return;
        CompoundTag n = 存档.getCompound(存档键);
        会话 s = new 会话();
        s.开启 = n.getBoolean("active");
        s.方向 = 适应存档.读取可选ID(n, "direction");
        for (var tag : n.getList("records", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
            适应记录 r = 适应记录.加载((CompoundTag) tag);
            适应内容注册表.获取(r.获取现象ID()).ifPresent(内容 -> {
                r.校准轮次(内容);
                s.记录.put(r.获取现象ID(), r);
            });
        }
        玩家会话.put(玩家.getUUID(), s);
    }

    public static void 恢复上线(ServerPlayer 玩家) {
        会话 s = 玩家会话.get(玩家.getUUID());
        if (s == null || !s.开启) return;
        s.开启 = false;
        开启(玩家);
    }

    /** 玩家存档由原版保存；这里只释放离线实例相关运行态，不清除成长。 */
    public static void 释放离线(ServerPlayer 玩家) {
        待离线保存.add(玩家.getUUID());
        界面订阅.remove(玩家.getUUID());
        适应事实管理器.清理玩家(玩家.getUUID());
    }

    public static void 清理运行态() {
        玩家会话.clear();
        待离线保存.clear();
        界面订阅.clear();
        适应事实管理器.清理全部();
    }


    // ==================== 会话开关 ====================

    /**
     * 开启适应：已保留的成果需要重新应用到玩家身上。
     *
     * <p>成果效果不随会话持久化（属性、状态等在关闭时已被移除），
     * 故重新开启时必须逐个重放，否则记录里"有成果"而玩家身上没有。</p>
     */
    public static void 开启(ServerPlayer 玩家) {
        if (!玩家能力.是否已变身(玩家)) return;
        会话 状态 = 玩家会话.computeIfAbsent(玩家.getUUID(), key -> new 会话());
        if (状态.开启) return;
        状态.开启 = true;
        com.v2t.puellamagi.foundation.network.网络工具.发送给追踪者和自己(玩家,
                new com.v2t.puellamagi.core.network.packets.s2c.法轮状态包(玩家.getUUID(), true));

        for (适应记录 记录 : List.copyOf(状态.记录.values())) {
            I适应内容 内容 = 内容(记录);
            适应快照 快照 = 记录.获取快照(状态.方向);
            内容.能力开启(玩家, 快照);
            for (ResourceLocation 成果ID : 快照.已获得成果()) {
                if (快照.成果已启用(成果ID)) 内容.应用成果(玩家, 成果ID, 快照);
            }
        }
        同步界面(玩家);
    }

    public static boolean 是否开启(ServerPlayer 玩家) {
        会话 状态 = 玩家会话.get(玩家.getUUID());
        return 状态 != null && 状态.开启 && 玩家能力.是否已变身(玩家);
    }

    public static void 变身状态变化(ServerPlayer 玩家) {
        var 状态 = 玩家会话.get(玩家.getUUID());
        if (状态 == null) return;
        if (状态.开启 && !玩家能力.是否已变身(玩家)) 关闭(玩家);
        else 同步界面(玩家);
    }

    public static void 关闭(ServerPlayer 玩家) {
        会话 状态 = 玩家会话.get(玩家.getUUID());
        if (状态 == null || !状态.开启) return;
        状态.开启 = false;
        com.v2t.puellamagi.foundation.network.网络工具.发送给追踪者和自己(玩家,
                new com.v2t.puellamagi.core.network.packets.s2c.法轮状态包(玩家.getUUID(), false));

        for (适应记录 记录 : List.copyOf(状态.记录.values())) {
            I适应内容 内容 = 内容(记录);
            适应快照 快照 = 记录.获取快照(状态.方向);

            for (ResourceLocation 成果ID : 快照.已获得成果()) {
                if (快照.成果已启用(成果ID)) 内容.移除成果(玩家, 成果ID, 快照);
            }
            内容.能力关闭(玩家, 快照, true);
        }
        同步界面(玩家);
    }

    // ==================== 方向意图 ====================

    /**
     * 设置玩家的适应倾向。
     *
     * <p>不影响正在解析的路线（那条已锁定自己的方向），只决定下一条路线的候选范围。
     * 具体内容可以使用或忽略这个倾向。</p>
     */
    public static void 设置方向(ServerPlayer 玩家, ResourceLocation 方向) {
        玩家会话.computeIfAbsent(玩家.getUUID(), key -> new 会话()).方向 = 方向;
    }

    public static Optional<ResourceLocation> 获取方向(ServerPlayer 玩家) {
        会话 状态 = 玩家会话.get(玩家.getUUID());
        return 状态 == null ? Optional.empty() : Optional.ofNullable(状态.方向);
    }

    public static void 清除方向(ServerPlayer 玩家) {
        会话 状态 = 玩家会话.get(玩家.getUUID());
        if (状态 != null) {
            状态.方向 = null;
        }
    }

    // ==================== 遭遇与推进 ====================

    /**
     * 提交一次遭遇证据。
     *
     * <p>证据指定了现象ID时只走该现象；未指定时交由每个内容自行判断是否匹配，
     * 因此<b>一次事件可以同时推进多个现象</b>（例如一次爆炸同时是生命损失与冲击位移）。</p>
     *
     * @return 是否至少推进了一个适应
     */
    public static boolean 遭遇(ServerPlayer 玩家, I适应证据 证据) {
        if (证据 == null) return false;
        会话 状态 = 玩家会话.get(玩家.getUUID());
        if (状态 != null) 状态.事实 = 适应事实管理器.获取快照(玩家);
        if (!是否开启(玩家)) return false;

        boolean 是否推进 = false;
        for (I适应内容 内容 : 适应内容注册表.获取全部()) {
            if (!内容.匹配证据(证据)) continue;
            适应记录 记录 = 状态.记录.computeIfAbsent(内容.获取现象ID(), 适应记录::new);
            CompoundTag 证据数据 = 证据.获取数据();
            if (证据数据.contains(适应事实键.数据_事件伤害量)) {
                记录.记录观察到的DPS(证据数据.getFloat(适应事实键.数据_事件伤害量),
                        玩家.level().getGameTime() * 50L);
            }

            for (var 路线 : 内容.获取候选路线(玩家, 记录.获取快照(状态.方向), 证据)) {
                适应快照 检查状态 = 记录.获取快照(状态.方向);
                if (检查状态.是否进行中(路线.获取ID()) || 记录.本轮已完成(路线.获取ID())) continue;
                路线.处理遭遇(玩家, 检查状态, 证据)
                        .ifPresent(结果 -> {
                            写入推进(玩家, 内容, 记录, 检查状态, 结果, 状态.方向);
                        });
                是否推进 = true;
            }
        }
        return 是否推进;
    }

    /**
     * 服务端时钟推进：时间驱动与遭遇驱动相互独立。
     *
     * <p>停止受击不会中断已经开始的解析——适应是"持续解析问题"，不是"挨打才前进"。</p>
     */
    public static void tick(ServerPlayer 玩家) {
        适应事实管理器.采集玩家状态(玩家);
        会话 状态 = 玩家会话.get(玩家.getUUID());
        if (状态 == null) return;
        状态.事实 = 适应事实管理器.获取快照(玩家);
        if (!玩家能力.是否已变身(玩家)) {
            关闭(玩家);
            if (状态.记录.isEmpty()) return;
            boolean 需同步 = 玩家.tickCount % 20 == 0;
            var 迭代 = 状态.记录.values().iterator();
            while (迭代.hasNext()) {
                var 记录 = 迭代.next();
                var 内容 = 内容(记录);
                int 原轮数 = 记录.完成总轮数();
                if (!记录.衰减(内容, 适应轮次.每刻衰减(内容.获取现象描述().级别()))) {
                    迭代.remove();
                    需同步 = true;
                } else if (记录.完成总轮数() != 原轮数) {
                    需同步 = true;
                }
            }
            if (需同步) 同步界面(玩家);
            return;
        }
        if (!状态.开启) return;

        for (适应记录 记录 : List.copyOf(状态.记录.values())) {
            if (!记录.是否适应中()) continue;
            记录.推进时间();
            I适应内容 内容 = 内容(记录);
            for (ResourceLocation 路线ID : List.copyOf(记录.获取进行中路线快照().keySet())) {
                适应快照 当前状态 = 记录.获取快照(路线ID, 状态.方向);
                内容.获取路线(路线ID)
                        .flatMap(路线 -> 路线.持续解析(玩家, 当前状态))
                        .ifPresent(结果 -> 写入推进(玩家, 内容, 记录, 当前状态, 结果, 状态.方向));
            }
        }
    }

    /**
     * 把一次推进落到记录上，并按"状态变化"驱动表现与成果。
     *
     * <p>遭遇与持续解析走同一条落地路径，避免两处各写一遍导致行为分叉。</p>
     */
    private static void 写入推进(ServerPlayer 玩家, I适应内容 内容, 适应记录 记录,
                             适应快照 旧状态, 适应推进结果 结果, ResourceLocation 当前方向) {
        Set<ResourceLocation> 原成果 = 旧状态.已获得成果();
        ResourceLocation 路线ID = 结果.路线ID();
        int 原现象轮数 = 旧状态.已完成总轮数();

        boolean 路线完成 = 记录.应用(结果, 当前方向, 内容.独立解法());
        适应快照 新状态 = 记录.获取快照(当前方向);
        boolean 现象轮次完成 = 新状态.已完成总轮数() > 原现象轮数;

        if (路线完成) {
            PuellaMagi.LOGGER.info("适应路线完成: player={}, phenomenon={}, route={}, dps={}",
                    玩家.getGameProfile().getName(), 内容.获取现象ID(), 路线ID, 新状态.已提交最高DPS());
        }
        if (现象轮次完成) {
            会话 玩家状态 = 玩家会话.get(玩家.getUUID());
            适应事实快照 事实 = 玩家状态 == null ? 适应事实快照.空() : 玩家状态.事实;
            结算转动(玩家, 内容, 记录, 新状态, 路线ID, 事实);
            新状态 = 记录.获取快照(当前方向);
        }

        for (var id : 新状态.已获得成果()) {
            if (!新状态.成果已启用(id)) continue;
            if (!原成果.contains(id)) {
                内容.应用成果(玩家, id, 新状态);
            } else if (内容.获取成果进度(id, 旧状态) != 内容.获取成果进度(id, 新状态)
                    || !旧状态.已完成成果状态().equals(新状态.已完成成果状态())) {
                内容.更新成果(玩家, id, 旧状态, 新状态);
            }
        }
        内容.状态更新(玩家, 新状态);
        if (现象轮次完成) {
            内容.现象轮次完成(玩家, 新状态);
            启动下一轮(玩家, 内容, 记录, 当前方向);
        }
        同步界面(玩家);
    }

    static void 结算转动(ServerPlayer 玩家, I适应内容 内容, 适应记录 记录, 适应快照 状态,
                         ResourceLocation 完成路线, 适应事实快照 事实) {
        记录.开始转动(内容.获取现象描述().级别());
        CompoundTag 成果状态 = 状态.已完成成果状态();
        Set<ResourceLocation> 新方向 = new java.util.LinkedHashSet<>();
        for (var 成果 : 内容.获取转动成果(玩家, 状态, 事实, 完成路线)) {
            成果.强化(玩家, 状态, 成果状态);
            if (!状态.已获得方向(成果.获取ID())) 新方向.add(成果.获取ID());
        }
        记录.应用转动结算(成果状态, 新方向);
    }

    public static void 探索新解法(ServerPlayer 玩家, ResourceLocation 现象ID, int 预期轮数) {
        会话 状态 = 玩家会话.get(玩家.getUUID());
        if (!是否开启(玩家)) return;
        适应记录 记录 = 状态.记录.get(现象ID);
        if (记录 == null) return;
        适应快照 快照 = 记录.获取快照(状态.方向);
        I适应内容 内容 = 内容(记录);
        if (快照.已完成总轮数() == 预期轮数) {
            var 推进 = 内容.获取探索路线(玩家, 快照).flatMap(路线 -> 路线.处理遭遇(玩家, 快照, null));
            if (推进.isPresent()) {
                写入推进(玩家, 内容, 记录, 快照, 推进.get(), 状态.方向);
                return;
            }
        }
        同步界面(玩家);
    }

    private static void 启动下一轮(ServerPlayer 玩家, I适应内容 内容,
                              适应记录 记录, ResourceLocation 当前方向) {
        List<I适应路线> 候选路线 = 内容.获取候选路线(玩家, 记录.获取快照(当前方向), null);
        for (I适应路线 路线 : 候选路线) {
            适应快照 状态 = 记录.获取快照(当前方向);
            if (状态.是否进行中(路线.获取ID()) || 记录.本轮已完成(路线.获取ID())) continue;
            路线.处理遭遇(玩家, 状态, null)
                    .ifPresent(结果 -> 写入推进(玩家, 内容, 记录, 状态, 结果, 当前方向));
        }
    }

    /** 只允许切换自己已获得的成果，不创建会话、不删除成长记录。 */
    public static boolean 设置成果启用(ServerPlayer 玩家, ResourceLocation 现象ID,
                                      ResourceLocation 成果ID, boolean 启用) {
        return 设置出力(玩家, 现象ID, 成果ID, 启用 ? 100 : 0);
    }

    /** 空成果 ID 代表当前现象的全部已获得词条。一次提交、一次同步。 */
    public static boolean 设置出力(ServerPlayer 玩家, ResourceLocation 现象ID, ResourceLocation 成果ID, int 百分比) {
        会话 状态 = 玩家会话.get(玩家.getUUID());
        if (状态 == null || 百分比 < 0 || 百分比 > 100) return false;
        适应记录 记录 = 状态.记录.get(现象ID);
        if (记录 == null) return false;
        var 内容 = 内容(记录);
        if (百分比 != 0 && 百分比 != 100 &&
                (成果ID == null || 内容.获取成果(成果ID).filter(成果 -> 成果.逐轮增强()).isEmpty())) return false;
        var 旧状态 = 记录.获取快照(状态.方向);
        var 目标 = 成果ID == null ? 旧状态.已获得成果() : Set.of(成果ID);
        if (!旧状态.已获得成果().containsAll(目标)) return false;
        var 变化 = 目标.stream().filter(id -> 旧状态.出力百分比(id) != 百分比).toList();
        if (变化.isEmpty()) return false;
        变化.forEach(id -> 记录.设置出力(id, 百分比));
        var 新状态 = 记录.获取快照(状态.方向);
        if (是否开启(玩家)) {
            for (var id : 变化) {
                if (百分比 == 0) 内容.移除成果(玩家, id, 旧状态);
                else if (!旧状态.成果已启用(id)) 内容.应用成果(玩家, id, 新状态);
                else 内容.更新成果(玩家, id, 旧状态, 新状态);
            }
            内容.状态更新(玩家, 新状态);
        }
        同步界面(玩家);
        return true;
    }

    /** 从现象记录即时计算，不另存一套数值真相；技能关闭时没有生效贡献。 */
    public static Map<ResourceLocation, Double> 获取生效数值(ServerPlayer 玩家) {
        会话 状态 = 玩家会话.get(玩家.getUUID());
        if (!是否开启(玩家)) return Map.of();
        List<适应数值贡献> 贡献 = new ArrayList<>();
        for (适应记录 记录 : 状态.记录.values()) {
            贡献.addAll(内容(记录).获取数值贡献(玩家, 记录.获取快照(状态.方向)));
        }
        return 数值成果聚合器.按类型取最高(贡献);
    }

    /** 获取通用生命恢复方向的当前强化进度。 */
    public static double 获取生命恢复进度(ServerPlayer 玩家) {
        会话 状态 = 玩家会话.get(玩家.getUUID());
        if (!是否开启(玩家)) return 0.0D;
        适应记录 记录 = 状态.记录.get(com.v2t.puellamagi.system.adaptation.content.survival.生存适应内容.现象ID);
        if (记录 == null) return 0.0D;
        适应快照 快照 = 记录.获取快照(状态.方向);
        I适应内容 内容 = 适应内容注册表.获取(记录.获取现象ID()).orElse(null);
        var id = com.v2t.puellamagi.system.adaptation.content.survival.生存适应内容.成果_生命恢复;
        return 内容 == null ? 0 : 快照.实际出力(id, 内容.获取成果进度(id, 快照));
    }

    public static boolean 生命恢复是否满级(ServerPlayer 玩家) {
        return 获取生命恢复进度(玩家) >= 1.0D;
    }

    /**
     * 检查本次伤害匹配到的全部非基础现象是否都已经完成过至少一轮适应。
     * 伤害上下文标签不会自动成为现象，只有注册内容匹配成功后才参与判定。
     */
    public static boolean 是否完全适应伤害来源(ServerPlayer 玩家, com.v2t.puellamagi.api.adaptation.适应证据描述 证据描述) {
        会话 状态 = 玩家会话.get(玩家.getUUID());
        if (!是否开启(玩家)) return false;

        com.v2t.puellamagi.api.adaptation.I适应证据 证据 =
                new com.v2t.puellamagi.system.adaptation.evidence.伤害适应证据(证据描述);
        boolean 匹配到现象 = false;
        for (I适应内容 内容 : 适应内容注册表.获取全部()) {
            if (内容.获取现象ID().equals(com.v2t.puellamagi.system.adaptation.content.survival.生存适应内容.现象ID)
                    || !内容.匹配证据(证据)) {
                continue;
            }
            匹配到现象 = true;
            适应记录 记录 = 状态.记录.get(内容.获取现象ID());
            if (记录 == null || 记录.获取快照(状态.方向).已完成总轮数() <= 0) return false;
        }
        return 匹配到现象;
    }

    // ==================== 结果判定与查询 ====================

    /**
     * 最终有效性判定：原有系统算完之后，问适应成果"剩下的结果还算不算有效"。
     *
     * <p>没有会话、未开启、没有该现象的记录时一律返回"有效"——适应只做减法，
     * 不存在因为"没适应过"而让结果变得更严重的情况。</p>
     */
    public static 适应结果判定 判定结果(ServerPlayer 玩家, 适应结算上下文 上下文) {
        会话 状态 = 玩家会话.get(玩家.getUUID());
        if (!是否开启(玩家)) return 适应结果判定.有效();

        适应记录 记录 = 状态.记录.get(上下文.现象ID());
        if (记录 == null) return 适应结果判定.有效();

        return 内容(记录).判定结果(玩家, 上下文, 记录.获取快照(状态.方向));
    }

    public static Optional<适应快照> 获取状态(ServerPlayer 玩家, ResourceLocation 现象ID) {
        会话 状态 = 玩家会话.get(玩家.getUUID());
        if (!是否开启(玩家)) return Optional.empty();

        适应记录 记录 = 状态.记录.get(现象ID);
        return 记录 == null ? Optional.empty() : Optional.of(记录.获取快照(状态.方向));
    }

    public static void 订阅界面(ServerPlayer 玩家, boolean 订阅) {
        if (订阅) {
            界面订阅.add(玩家.getUUID());
            同步界面(玩家);
        } else {
            界面订阅.remove(玩家.getUUID());
        }
    }

    public static void 同步界面(ServerPlayer 玩家) {
        if (!界面订阅.contains(玩家.getUUID())) return;
        com.v2t.puellamagi.foundation.network.网络工具.发送给玩家(
                玩家, new com.v2t.puellamagi.core.network.packets.s2c.适应界面同步包(获取界面条目(玩家)));
    }

    /** 构建当前玩家已发现的适应界面数据；不遍历注册表补全未知记录。 */
    public static List<客户端适应界面缓存.条目> 获取界面条目(ServerPlayer 玩家) {
        会话 状态 = 玩家会话.get(玩家.getUUID());
        if (状态 == null) return List.of();
        List<客户端适应界面缓存.条目> 条目 = new ArrayList<>();
        for (适应记录 记录 : 状态.记录.values()) {
            I适应内容 内容 = 适应内容注册表.获取(记录.获取现象ID()).orElse(null);
            if (内容 == null) continue;
            适应快照 快照 = 记录.获取快照(状态.方向);
            boolean 运行 = 是否开启(玩家);
            double 衰减 = 玩家能力.是否已变身(玩家) ? 0 : 适应轮次.每刻衰减(内容.获取现象描述().级别());
            var 成果 = 界面成果(内容, 记录, 快照, 运行, 衰减);
            if (成果.isEmpty()) continue;
            条目.add(new 客户端适应界面缓存.条目(
                    内容.获取现象ID(), 内容.获取现象名称键(), 内容.获取现象描述().级别(), 快照, 成果,
                    运行 && 内容.获取探索路线(玩家, 快照).isPresent(), 运行));
        }
        return List.copyOf(条目);
    }

    static List<客户端适应界面缓存.成果> 界面成果(I适应内容 内容, 适应记录 记录, 适应快照 快照,
                                                 boolean 运行, double 衰减) {
        var 列表 = new ArrayList<客户端适应界面缓存.成果>();
        for (var 成果 : 内容.获取全部成果()) {
            var id = 成果.获取ID();
            var 路线 = 内容.独立解法() ? id : 内容.获取全部路线().getFirst().获取ID();
            var 计时 = 快照.进行中路线().get(路线);
            double 轮数 = 记录.路线进度(路线);
            if (轮数 <= 0 && (计时 == null || !运行)) continue;
            double 速度 = 运行 && 计时 != null ? 1.0 / 计时.本轮目标时长() : -衰减;
            列表.add(new 客户端适应界面缓存.成果(id, 内容.获取成果名称键(id), 内容.获取成果描述键(id),
                    快照.成果已启用(id), 内容.获取成果进度(id, 快照), 成果.逐轮增强(), 轮数, 速度));
        }
        return List.copyOf(列表);
    }

    private static I适应内容 内容(适应记录 记录) {
        return 适应内容注册表.获取(记录.获取现象ID())
                .orElseThrow(() -> new IllegalStateException("适应记录引用了未注册的现象: " + 记录.获取现象ID()));
    }
}
