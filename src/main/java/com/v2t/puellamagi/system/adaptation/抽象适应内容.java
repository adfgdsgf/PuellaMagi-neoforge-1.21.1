package com.v2t.puellamagi.system.adaptation;

import com.v2t.puellamagi.api.adaptation.I适应内容;
import com.v2t.puellamagi.api.adaptation.I适应成果;
import com.v2t.puellamagi.api.adaptation.I适应路线;
import com.v2t.puellamagi.api.adaptation.I适应证据;
import com.v2t.puellamagi.api.adaptation.适应快照;
import com.v2t.puellamagi.api.adaptation.适应数值贡献;
import com.v2t.puellamagi.api.adaptation.适应特征条件;
import com.v2t.puellamagi.api.adaptation.适应推进结果;
import com.v2t.puellamagi.api.adaptation.适应现象描述;
import com.v2t.puellamagi.api.adaptation.适应结果判定;
import com.v2t.puellamagi.api.adaptation.适应结算上下文;
import com.v2t.puellamagi.core.registry.ModSounds;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.sounds.SoundSource;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * 适应内容的通用实现。
 *
 * 统一负责：事实匹配、路线筛选与转发、成果查找、成果生命周期和最终结果判定。
 * 具体现象只需要声明现象描述、匹配条件、路线和成果，不重复实现这些通用流程。
 */
public abstract class 抽象适应内容 implements I适应内容 {

    private final 适应现象描述 现象描述;
    private final 适应特征条件 匹配条件;
    private final Map<ResourceLocation, I适应路线> 路线表;
    private final Map<ResourceLocation, I适应成果> 成果表;

    protected 抽象适应内容(
            适应现象描述 现象描述,
            适应特征条件 匹配条件,
            List<I适应路线> 路线,
            List<I适应成果> 成果) {
        this.现象描述 = Objects.requireNonNull(现象描述, "现象描述");
        this.匹配条件 = Objects.requireNonNull(匹配条件, "匹配条件");
        this.路线表 = 建立路线表(路线);
        this.成果表 = 建立成果表(成果);
    }

    @Override
    public final 适应现象描述 获取现象描述() {
        return 现象描述;
    }

    public final 适应特征条件 获取匹配条件() {
        return 匹配条件;
    }

    @Override
    public final List<I适应路线> 获取全部路线() {
        return List.copyOf(路线表.values());
    }

    @Override
    public final List<I适应成果> 获取全部成果() {
        return List.copyOf(成果表.values());
    }

    @Override
    public final Optional<I适应路线> 获取路线(ResourceLocation 路线ID) {
        return 路线ID == null ? Optional.empty() : Optional.ofNullable(路线表.get(路线ID));
    }

    public final Optional<I适应成果> 获取成果(ResourceLocation 成果ID) {
        return 成果ID == null ? Optional.empty() : Optional.ofNullable(成果表.get(成果ID));
    }

    @Override
    public final double 获取成果进度(ResourceLocation 成果ID, 适应快照 状态) {
        return 获取成果(成果ID).map(成果 -> 成果.获取进度(状态)).orElse(0.0D);
    }

    @Override
    public boolean 匹配证据(I适应证据 证据) {
        ResourceLocation 直接ID = 证据.获取现象ID();
        if (直接ID != null) return 直接ID.equals(获取现象ID());
        return !匹配条件.是否无要求() && 匹配条件.匹配(证据.获取描述());
    }

    @Override
    public List<I适应路线> 获取候选路线(Player 玩家, 适应快照 状态, I适应证据 证据) {
        List<I适应路线> 候选 = new ArrayList<>();
        if (!是否存在可继续转动(玩家, 状态)) return List.of();
        for (I适应路线 一条 : 路线表.values()) {
            if (证据 != null && !一条.匹配证据(证据)) continue;
            if (!一条.仍有可适应内容(玩家, 状态, 证据)) continue;
            if (!一条.符合方向(状态.玩家方向())) continue;
            候选.add(一条);
        }
        候选.sort(java.util.Comparator.comparingInt(I适应路线::方向等级));
        return List.copyOf(候选);
    }

    @Override
    public Optional<适应推进结果> 处理遭遇(Player 玩家, 适应快照 状态, I适应证据 证据) {
        return 获取候选路线(玩家, 状态, 证据).stream()
                .filter(路线 -> !状态.是否进行中(路线.获取ID()))
                .map(路线 -> 路线.处理遭遇(玩家, 状态, 证据))
                .flatMap(Optional::stream)
                .findFirst();
    }

    @Override
    public Optional<适应推进结果> 持续解析(Player 玩家, 适应快照 状态) {
        return 状态.进行中路线().keySet().stream()
                .map(路线ID -> 获取路线(路线ID).flatMap(路线 -> 路线.持续解析(玩家, 状态)))
                .flatMap(Optional::stream)
                .findFirst();
    }

    @Override
    public List<适应数值贡献> 获取数值贡献(Player 玩家, 适应快照 状态) {
        List<适应数值贡献> 贡献 = new ArrayList<>();
        for (ResourceLocation 成果ID : 状态.已获得成果()) {
            if (!状态.成果已启用(成果ID)) continue;
            获取成果(成果ID).orElseThrow(() -> 未注册成果(成果ID))
                    .获取数值贡献(玩家, 状态).ifPresent(贡献::add);
        }
        return List.copyOf(贡献);
    }

    @Override
    public void 应用成果(Player 玩家, ResourceLocation 成果ID, 适应快照 状态) {
        获取成果(成果ID).orElseThrow(() -> 未注册成果(成果ID)).应用(玩家, 状态);
    }

    @Override
    public void 移除成果(Player 玩家, ResourceLocation 成果ID, 适应快照 状态) {
        获取成果(成果ID).orElseThrow(() -> 未注册成果(成果ID)).移除(玩家, 状态);
    }

    @Override
    public void 更新成果(Player 玩家, ResourceLocation 成果ID, 适应快照 旧状态, 适应快照 新状态) {
        获取成果(成果ID).orElseThrow(() -> 未注册成果(成果ID)).更新(玩家, 旧状态, 新状态);
    }

    @Override
    public void 现象轮次完成(Player 玩家, 适应快照 状态) {
        发送法轮旋转(玩家);
    }

    private void 发送法轮旋转(Player 玩家) {
        if (玩家 instanceof net.minecraft.server.level.ServerPlayer 服务端玩家) {
            com.v2t.puellamagi.foundation.network.网络工具.发送给追踪者和自己(
                    服务端玩家,
                    new com.v2t.puellamagi.core.network.packets.s2c.法轮旋转包(服务端玩家.getUUID(), 45.0F));
        }
    }

    @Override
    public 适应结果判定 判定结果(Player 玩家, 适应结算上下文 上下文, 适应快照 状态) {
        for (ResourceLocation 成果ID : 状态.已获得成果()) {
            if (!状态.成果已启用(成果ID)) continue;
            I适应成果 成果 = 获取成果(成果ID).orElseThrow(() -> 未注册成果(成果ID));
            if (!成果.结果有效(玩家, 上下文, 状态)) {
                return 适应结果判定.无效();
            }
        }
        return 适应结果判定.有效();
    }

    private static Map<ResourceLocation, I适应路线> 建立路线表(List<I适应路线> 路线) {
        Map<ResourceLocation, I适应路线> 结果 = new LinkedHashMap<>();
        for (I适应路线 一条 : Objects.requireNonNull(路线, "路线")) {
            I适应路线 非空路线 = Objects.requireNonNull(一条, "路线");
            ResourceLocation ID = Objects.requireNonNull(非空路线.获取ID(), "路线ID");
            if (结果.putIfAbsent(ID, 非空路线) != null) throw new IllegalArgumentException("重复的路线ID: " + ID);
        }
        if (结果.isEmpty()) throw new IllegalArgumentException("适应内容至少需要一条路线");
        return Collections.unmodifiableMap(结果);
    }

    private static Map<ResourceLocation, I适应成果> 建立成果表(List<I适应成果> 成果) {
        Map<ResourceLocation, I适应成果> 结果 = new LinkedHashMap<>();
        for (I适应成果 一个 : Objects.requireNonNull(成果, "成果")) {
            I适应成果 非空成果 = Objects.requireNonNull(一个, "成果");
            ResourceLocation ID = Objects.requireNonNull(非空成果.获取ID(), "成果ID");
            if (结果.putIfAbsent(ID, 非空成果) != null) throw new IllegalArgumentException("重复的成果ID: " + ID);
        }
        return Collections.unmodifiableMap(结果);
    }

    private IllegalStateException 未注册成果(ResourceLocation 成果ID) {
        return new IllegalStateException("现象 " + 获取现象ID() + " 引用了未注册成果: " + 成果ID);
    }
}
