// 文件路径: src/main/java/com/v2t/puellamagi/system/adaptation/适应记录.java

package com.v2t.puellamagi.system.adaptation;

import com.v2t.puellamagi.api.adaptation.I适应内容;
import com.v2t.puellamagi.api.adaptation.适应快照;
import com.v2t.puellamagi.core.config.适应配置;
import com.v2t.puellamagi.api.adaptation.适应推进结果;
import com.v2t.puellamagi.api.adaptation.适应路线状态;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** 单个现象的持久成长与并行路线运行状态。 */
public final class 适应记录 {
    private final ResourceLocation 现象ID;
    private final Map<ResourceLocation, 进行中路线> 进行中路线表 = new LinkedHashMap<>();
    private double 已提交最高DPS;
    private double 待提交最高DPS;
    private final 现象DPS记录 DPS记录 = new 现象DPS记录();
    private final Set<ResourceLocation> 已完成路线 = new LinkedHashSet<>();
    private final Map<ResourceLocation, Integer> 路线完成次数 = new LinkedHashMap<>();
    private final Set<ResourceLocation> 本轮路线 = new LinkedHashSet<>();
    private final Set<ResourceLocation> 本轮已完成路线 = new LinkedHashSet<>();
    private int 已完成现象轮数;
    private int 当前转动等级;
    private final Set<ResourceLocation> 已获得方向 = new LinkedHashSet<>();
    private final Set<ResourceLocation> 转动前方向 = new LinkedHashSet<>();
    private final Set<ResourceLocation> 本次新增方向 = new LinkedHashSet<>();
    private final Set<ResourceLocation> 已获得成果 = new LinkedHashSet<>();
    private final Set<ResourceLocation> 已禁用成果 = new LinkedHashSet<>();
    private CompoundTag 已完成成果状态 = new CompoundTag();
    private CompoundTag 过程状态 = new CompoundTag();

    private static final class 进行中路线 {
        private final ResourceLocation 锁定方向;
        private long 本轮目标时长;
        private double 本轮已用时间;
        private CompoundTag 过程状态;

        private 进行中路线(ResourceLocation 锁定方向, long 本轮目标时长,
                           double 本轮已用时间, CompoundTag 过程状态) {
            if (本轮目标时长 < 0L) throw new IllegalArgumentException("路线目标时长不能为负数");
            this.锁定方向 = 锁定方向;
            this.本轮目标时长 = 本轮目标时长;
            this.本轮已用时间 = Math.min(本轮目标时长, Math.max(0L, 本轮已用时间));
            this.过程状态 = 过程状态.copy();
        }

        private 适应路线状态 快照(ResourceLocation 路线ID) {
            return new 适应路线状态(路线ID, 锁定方向, 本轮目标时长, (long) 本轮已用时间, 过程状态);
        }
    }

    public 适应记录(ResourceLocation 现象ID) {
        if (现象ID == null) throw new IllegalArgumentException("现象ID不能为空");
        this.现象ID = 现象ID;
    }

    public ResourceLocation 获取现象ID() { return 现象ID; }
    int 完成总轮数() { return 已完成现象轮数; }
    public boolean 是否适应中() { return !进行中路线表.isEmpty(); }

    public void 推进时间() {
        for (进行中路线 路线 : 进行中路线表.values()) {
            if (路线.本轮已用时间 < 路线.本轮目标时长) 路线.本轮已用时间 = Math.min(路线.本轮目标时长, 路线.本轮已用时间 + 1);
        }
    }

    /** 旧接口兼容：返回首条进行中的路线视图。 */
    public 适应快照 获取快照(ResourceLocation 下一轮方向) {
        ResourceLocation 当前路线 = 进行中路线表.keySet().stream().findFirst().orElse(null);
        return 获取快照(当前路线, 下一轮方向);
    }

    public 适应快照 获取快照(ResourceLocation 路线ID, ResourceLocation 下一轮方向) {
        Map<ResourceLocation, 适应路线状态> 路线状态 = 获取进行中路线快照();
        适应路线状态 当前 = 路线ID == null ? null : 路线状态.get(路线ID);
        return new 适应快照(现象ID, 路线ID,
                Collections.unmodifiableSet(new LinkedHashSet<>(已完成路线)),
                Collections.unmodifiableMap(new LinkedHashMap<>(路线完成次数)),
                已完成成果状态, 当前 == null ? 过程状态 : 当前.过程状态(),
                Collections.unmodifiableSet(new LinkedHashSet<>(已获得成果)),
                已禁用成果.stream().filter(已获得成果::contains).collect(java.util.stream.Collectors.toSet()),
                当前 == null ? 0L : 当前.本轮目标时长(),
                当前 == null ? 0L : 当前.本轮已用时间(),
                已提交最高DPS, 待提交最高DPS,
                当前 == null ? 下一轮方向 : 当前.锁定方向(), 路线状态,
                已完成现象轮数, 当前转动等级,
                Collections.unmodifiableSet(new LinkedHashSet<>(已获得方向)));
    }

    public Map<ResourceLocation, 适应路线状态> 获取进行中路线快照() {
        Map<ResourceLocation, 适应路线状态> 结果 = new LinkedHashMap<>();
        进行中路线表.forEach((ID, 路线) -> 结果.put(ID, 路线.快照(ID)));
        return Collections.unmodifiableMap(结果);
    }

    public void 记录观察到的DPS(double DPS, long 时间毫秒) {
        DPS记录.记录(时间毫秒, DPS);
        待提交最高DPS = Math.max(待提交最高DPS, DPS记录.获取最高DPS());
    }
    public boolean 有待提交DPS() { return 待提交最高DPS > 已提交最高DPS; }
    public void 提交待定DPS() { 已提交最高DPS = 待提交最高DPS; }

    public void 更新状态(CompoundTag 新成果状态, CompoundTag 新过程状态, Set<ResourceLocation> 新增成果) {
        已完成成果状态 = 新成果状态.copy();
        过程状态 = 新过程状态.copy();
        已获得成果.addAll(新增成果);
    }

    /** 写入统一转动结算后的成果状态，并登记本次新获得的方向。 */
    public void 应用转动结算(CompoundTag 新成果状态, Set<ResourceLocation> 新方向) {
        更新状态(新成果状态, 过程状态, 新方向);
        获得方向(新方向);
    }

    /** 应用一条路线的推进结果，不影响同一现象的其他进行中路线。 */
    public boolean 应用(适应推进结果 结果, ResourceLocation 当前方向) {
        return 应用(结果, 当前方向, false);
    }

    boolean 应用(适应推进结果 结果, ResourceLocation 当前方向, boolean 独立结算) {
        ResourceLocation 路线ID = 结果.路线ID();
        CompoundTag 新成果状态 = 结果.已完成成果状态();

        已完成成果状态 = 新成果状态;
        过程状态 = 结果.过程状态();
        已获得成果.addAll(结果.新增成果());
        if (结果.路线完成()) {
            路线完成登记(路线ID, 独立结算);
            return true;
        }

        本轮路线.add(路线ID);
        进行中路线 当前 = 进行中路线表.get(路线ID);
        if (当前 == null) {
            当前 = new 进行中路线(当前方向, 结果.本轮目标时长(), 0L, 结果.过程状态());
            进行中路线表.put(路线ID, 当前);
        } else {
            当前.本轮目标时长 = 结果.本轮目标时长();
            当前.过程状态 = 结果.过程状态();
        }
        当前.本轮已用时间 = Math.min(当前.本轮目标时长,
                当前.本轮已用时间 + 结果.本轮时间增量());
        return false;
    }

    private void 路线完成登记(ResourceLocation 路线ID, boolean 独立结算) {
        提交待定DPS();
        已完成路线.add(路线ID);
        路线完成次数.merge(路线ID, 1, Integer::sum);
        进行中路线表.remove(路线ID);
        if (独立结算) {
            本轮路线.remove(路线ID);
            已完成现象轮数++;
            return;
        }
        本轮路线.add(路线ID);
        本轮已完成路线.add(路线ID);
        if (本轮路线.equals(本轮已完成路线)) {
            已完成现象轮数++;
            本轮路线.clear();
            本轮已完成路线.clear();
        }
    }

    public boolean 本轮已完成(ResourceLocation 路线ID) {
        return 本轮已完成路线.contains(路线ID);
    }

    public int 当前转动等级() { return 当前转动等级; }
    public Set<ResourceLocation> 已获得方向() { return Collections.unmodifiableSet(new LinkedHashSet<>(已获得方向)); }
    public Set<ResourceLocation> 转动前方向() { return Collections.unmodifiableSet(new LinkedHashSet<>(转动前方向)); }
    public Set<ResourceLocation> 本次新增方向() { return Collections.unmodifiableSet(new LinkedHashSet<>(本次新增方向)); }

    public void 开始转动(int 转动等级) {
        if (转动等级 < 0) throw new IllegalArgumentException("转动等级不能为负数");
        当前转动等级 = 转动等级;
        转动前方向.clear();
        转动前方向.addAll(已获得方向);
        本次新增方向.clear();
    }

    public void 获得方向(Set<ResourceLocation> 方向) {
        本次新增方向.addAll(方向);
        已获得方向.addAll(方向);
    }

    public void 关闭(boolean 保留已完成成果) {
        进行中路线表.clear();
        本轮路线.clear();
        本轮已完成路线.clear();
        过程状态 = new CompoundTag();
        当前转动等级 = 0;
        转动前方向.clear();
        本次新增方向.clear();
        if (!保留已完成成果) {
            已完成路线.clear();
            路线完成次数.clear();
            已完成现象轮数 = 0;
            已获得成果.clear();
            已禁用成果.clear();
            已完成成果状态 = new CompoundTag();
            DPS记录.清空();
            已提交最高DPS = 0.0D;
            待提交最高DPS = 0.0D;
        }
    }

    /** 从旧版一轮交付的存档恢复独立解法，修正浮点累加额外多转的一轮。 */
    void 校准轮次(I适应内容 内容) {
        int 满轮 = 适应轮次.满轮数();
        if (内容.独立解法()) {
            for (var id : 已获得成果) {
                var 成果 = 内容.获取成果(id).orElseThrow();
                int 已完成 = 路线完成次数.getOrDefault(id, 满轮);
                路线完成次数.put(id, 成果.逐轮增强() ? Math.min(已完成, 满轮) : 满轮);
                已完成路线.add(id);
            }
            已完成现象轮数 = 路线完成次数.values().stream().mapToInt(Integer::intValue).sum();
        } else if (内容.获取全部路线().size() == 1 && 已完成现象轮数 > 满轮) {
            已完成现象轮数 = 满轮;
            路线完成次数.replaceAll((id, 次数) -> Math.min(次数, 满轮));
        }
    }

    /** 以轮为单位保留不足一刻的部分，显示与回退使用同一时钟。 */
    double 路线进度(ResourceLocation id) {
        var 当前 = 进行中路线表.get(id);
        double 部分 = 当前 == null || 当前.本轮目标时长 == 0 ? 0 : 当前.本轮已用时间 / 当前.本轮目标时长;
        return 路线完成次数.getOrDefault(id, 0) + 部分;
    }

    boolean 衰减(I适应内容 内容, double 轮数) {
        if (轮数 <= 0) return true;
        for (var 路线 : 内容.获取全部路线()) {
            var id = 路线.获取ID();
            if (!进行中路线表.containsKey(id) && !已完成路线.contains(id)) continue;
            double 保留 = Math.max(0, 路线进度(id) - 轮数);
            // 消除重复减法在整轮边界产生的浮点尾差。
            if (Math.abs(保留 - Math.rint(保留)) < 1e-10) 保留 = Math.rint(保留);
            int 完整轮 = (int) 保留;
            if (完整轮 == 0) {
                路线完成次数.remove(id);
                已完成路线.remove(id);
            } else {
                路线完成次数.put(id, 完整轮);
            }
            if (内容.独立解法() && !适应轮次.已形成(内容.获取成果(id).orElseThrow(), 完整轮)) {
                已获得成果.remove(id);
                已获得方向.remove(id);
            }
            本轮已完成路线.remove(id);
            if (保留 == 0) {
                进行中路线表.remove(id);
                本轮路线.remove(id);
                continue;
            }
            本轮路线.add(id);
            var 当前 = 进行中路线表.computeIfAbsent(id, key -> new 进行中路线(null,
                    适应配置.获取适应时长tick(内容.获取现象描述().级别()), 0, new CompoundTag()));
            当前.本轮已用时间 = (保留 - 完整轮) * 当前.本轮目标时长;
        }
        var 各轮 = 路线完成次数.values().stream().mapToInt(Integer::intValue);
        已完成现象轮数 = 内容.独立解法() ? 各轮.sum() : 各轮.min().orElse(0);
        if (已完成现象轮数 == 0) {
            已获得成果.clear();
            已获得方向.clear();
        }
        return 是否适应中() || 已完成现象轮数 > 0;
    }

    boolean 设置出力(ResourceLocation id, int 百分比) {
        if (!已获得成果.contains(id) || 百分比 < 0 || 百分比 > 100) return false;
        var 设置 = 已完成成果状态.getCompound(适应快照.出力设置键);
        if (百分比 == 0 || 百分比 == 100) 设置.remove(id.toString());
        else 设置.putInt(id.toString(), 百分比);
        if (设置.isEmpty()) 已完成成果状态.remove(适应快照.出力设置键);
        else 已完成成果状态.put(适应快照.出力设置键, 设置);
        设置成果启用(id, 百分比 > 0);
        return true;
    }

    public boolean 设置成果启用(ResourceLocation 成果ID, boolean 启用) {
        if (!已获得成果.contains(成果ID)) return false;
        return 启用 ? 已禁用成果.remove(成果ID) : 已禁用成果.add(成果ID);
    }

    public boolean 是否为空() {
        return 进行中路线表.isEmpty() && 本轮路线.isEmpty() && 本轮已完成路线.isEmpty()
                && 已完成路线.isEmpty() && 已获得成果.isEmpty() && 已完成成果状态.isEmpty();
    }

    public CompoundTag 保存() {
        CompoundTag n = new CompoundTag();
        n.putString("id", 现象ID.toString());
        n.putDouble("committedDps", 已提交最高DPS);
        n.putDouble("pendingDps", 待提交最高DPS);
        n.put("results", 已完成成果状态.copy());
        n.put("process", 过程状态.copy());
        n.putInt("phenomenonRounds", 已完成现象轮数);
        n.putInt("turnLevel", 当前转动等级);
        CompoundTag directions = new CompoundTag();
        已获得方向.forEach(id -> directions.putBoolean(id.toString(), true));
        n.put("directions", directions);
        CompoundTag roundRoutes = new CompoundTag();
        本轮路线.forEach(id -> roundRoutes.putBoolean(id.toString(), true));
        n.put("roundRoutes", roundRoutes);
        CompoundTag roundCompletedRoutes = new CompoundTag();
        本轮已完成路线.forEach(id -> roundCompletedRoutes.putBoolean(id.toString(), true));
        n.put("roundCompletedRoutes", roundCompletedRoutes);
        CompoundTag rounds = new CompoundTag();
        路线完成次数.forEach((id, count) -> rounds.putInt(id.toString(), count));
        n.put("rounds", rounds);
        CompoundTag effects = new CompoundTag();
        已获得成果.forEach(id -> effects.putBoolean(id.toString(), !已禁用成果.contains(id)));
        n.put("effects", effects);
        CompoundTag 暂停 = new CompoundTag();
        已禁用成果.stream().filter(id -> !已获得成果.contains(id)).forEach(id -> 暂停.putBoolean(id.toString(), true));
        n.put("muted", 暂停);
        CompoundTag activeRoutes = new CompoundTag();
        进行中路线表.forEach((ID, 路线) -> {
            CompoundTag route = new CompoundTag();
            if (路线.锁定方向 != null) route.putString("direction", 路线.锁定方向.toString());
            route.putLong("target", 路线.本轮目标时长);
            route.putDouble("elapsed", 路线.本轮已用时间);
            route.put("process", 路线.过程状态.copy());
            activeRoutes.put(ID.toString(), route);
        });
        n.put("activeRoutes", activeRoutes);
        return n;
    }

    public static 适应记录 加载(CompoundTag n) {
        适应记录 r = new 适应记录(ResourceLocation.parse(n.getString("id")));
        r.已提交最高DPS = n.getDouble("committedDps");
        r.待提交最高DPS = Math.max(r.已提交最高DPS, n.getDouble("pendingDps"));
        r.已完成成果状态 = n.getCompound("results").copy();
        r.过程状态 = n.getCompound("process").copy();
        r.已完成现象轮数 = Math.max(0, n.getInt("phenomenonRounds"));
        r.当前转动等级 = Math.max(0, n.getInt("turnLevel"));
        CompoundTag directions = n.getCompound("directions");
        for (String key : directions.getAllKeys()) {
            if (directions.getBoolean(key)) r.已获得方向.add(ResourceLocation.parse(key));
        }
        CompoundTag roundRoutes = n.getCompound("roundRoutes");
        for (String key : roundRoutes.getAllKeys()) {
            if (roundRoutes.getBoolean(key)) r.本轮路线.add(ResourceLocation.parse(key));
        }
        CompoundTag roundCompletedRoutes = n.getCompound("roundCompletedRoutes");
        for (String key : roundCompletedRoutes.getAllKeys()) {
            if (roundCompletedRoutes.getBoolean(key)) r.本轮已完成路线.add(ResourceLocation.parse(key));
        }
        CompoundTag rounds = n.getCompound("rounds");
        for (String key : rounds.getAllKeys()) {
            ResourceLocation id = ResourceLocation.parse(key);
            int count = rounds.getInt(key);
            if (count > 0) { r.路线完成次数.put(id, count); r.已完成路线.add(id); }
        }
        CompoundTag effects = n.getCompound("effects");
        for (String key : effects.getAllKeys()) {
            ResourceLocation id = ResourceLocation.parse(key);
            r.已获得成果.add(id);
            if (!effects.getBoolean(key)) r.已禁用成果.add(id);
        }
        for (String key : n.getCompound("muted").getAllKeys()) r.已禁用成果.add(ResourceLocation.parse(key));
        CompoundTag activeRoutes = n.getCompound("activeRoutes");
        for (String key : activeRoutes.getAllKeys()) {
            ResourceLocation id = ResourceLocation.parse(key);
            CompoundTag route = activeRoutes.getCompound(key);
            r.进行中路线表.put(id, new 进行中路线(
                    适应存档.读取可选ID(route, "direction"),
                    Math.max(0L, route.getLong("target")),
                    Math.max(0L, route.getDouble("elapsed")),
                    route.getCompound("process")));
        }
        r.获取快照(null);
        return r;
    }
}
