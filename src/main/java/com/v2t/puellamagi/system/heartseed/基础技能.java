package com.v2t.puellamagi.system.heartseed;

import com.v2t.puellamagi.api.I技能;
import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.core.registry.ModCapabilities;
import com.v2t.puellamagi.core.network.packets.s2c.变身同步包;
import com.v2t.puellamagi.util.网络工具;
import com.v2t.puellamagi.system.ability.能力管理器;
import com.v2t.puellamagi.system.resource.出力管理器;
import com.v2t.puellamagi.system.resource.impl.魔力值;
import com.v2t.puellamagi.system.resource.资源管理器;
import com.v2t.puellamagi.util.本地化工具;
import com.v2t.puellamagi.util.资源工具;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.Optional;

/** 只保存技能定义。玩家选择的档位随变身数据保存，实际占用由出力分配表持有。 */
public enum 基础技能 implements I技能 {
    飞行("flight", 心之种配置.飞行, 按键类型.切换, false) {
        @Override void 生效(ServerPlayer p, int level) { 身体能力.飞行(p, true); }
        @Override void 结束(ServerPlayer p) { 身体能力.飞行(p, false); }
    },
    身体强化("enhancement", 心之种配置.强化, 按键类型.切换, true) {
        @Override void 生效(ServerPlayer p, int level) { 身体能力.强化(p, level); }
        @Override void 结束(ServerPlayer p) { 身体能力.强化(p, 0); }
    },
    魔力放出("mana_burst", 心之种配置.放出, 按键类型.瞬发, true) {
        @Override void 生效(ServerPlayer p, int level) { 魔力弹场.放出(p, level); }
    },
    魔力感知("mana_sense", 心之种配置.感知, 按键类型.切换, false) {
        @Override void 生效(ServerPlayer p, int level) { 魔力运用.感知(p, true); }
        @Override public boolean 需要开启tick() { return true; }
        @Override public void 开启tick(Player player, Level world) {
            if (player instanceof ServerPlayer p && p.tickCount % 20 == 0) 魔力运用.感知(p, false);
        }
    };

    public static final List<I技能> 全部 = List.of(values());
    private final ResourceLocation id;
    private final 心之种配置.费用 费用;
    private final 按键类型 按键;
    private final boolean 可调;

    基础技能(String key, 心之种配置.费用 cost, 按键类型 input, boolean adjustable) {
        id = 资源工具.本mod(key);
        费用 = cost;
        按键 = input;
        可调 = adjustable;
    }

    abstract void 生效(ServerPlayer p, int level);
    void 结束(ServerPlayer p) {}

    @Override public ResourceLocation 获取ID() { return id; }
    @Override public Component 获取名称() { return 本地化工具.技能名(id.getPath()); }
    @Override public Component 获取描述() { return Component.translatable(id.toLanguageKey("skill") + ".desc"); }
    @Override public String 获取简记() { return Component.translatable(id.toLanguageKey("skill") + ".short").getString(); }
    @Override public ResourceLocation 获取图标() { return 资源工具.技能图标(id.getPath()); }
    @Override public 按键类型 获取按键类型() { return 按键; }
    @Override public int 获取冷却时间() { return 费用.冷却().get(); }
    @Override public boolean 支持修饰键() { return 可调; }
    @Override public boolean 回放重演时跳过执行() { return true; }
    @Override public Optional<ResourceLocation> 获取施法资源(Player p) { return Optional.of(魔力值.ID); }
    @Override public 消耗时机 获取消耗时机() { return 支持开关状态() ? 消耗时机.持续_每秒 : 消耗时机.释放时; }
    @Override public float 获取激活消耗(Player p) { return 魔耗(档位(p)); }
    @Override public float 获取持续消耗(Player p) { return 支持开关状态() ? 魔耗(档位(p)) : 0; }

    @Override public int 获取投入上限() { return 可调 ? 心之种配置.档数.get() : 0; }

    @Override public int 获取投入档位(Player p) {
        if (!可调) return 0;
        int saved = p.getData(ModCapabilities.变身能力).获取能力数据().getInt(id.toString());
        return Math.clamp(saved, 1, 获取投入上限());
    }

    private int 档位(Player p) {
        return Math.max(1, 获取投入档位(p));
    }

    private int 出力(int level) { return 费用.出力().get() * level; }
    private float 魔耗(int level) { return 费用.魔力().get().floatValue() * level; }

    @Override public boolean 是否开启(Player p) {
        return p.hasData(ModCapabilities.出力分配表) && 出力管理器.分配(p).已占用(id);
    }

    private float 可用上限(Player p) {
        return 能力管理器.是否豁免施法资源(p) ? Float.MAX_VALUE : 出力管理器.上限(p);
    }

    private boolean 出力足够(Player p, int level) {
        return 出力管理器.分配(p).可容纳(id, 出力(level), 可用上限(p), p.level().getGameTime());
    }

    @Override public boolean 可以使用(Player p) {
        return p.level().isClientSide() || 是否开启(p) || (出力足够(p, 档位(p))
                && (能力管理器.是否豁免施法资源(p) || 资源管理器.是否足够(p, 魔力值.ID, 获取激活消耗(p))));
    }

    @Override public Component 获取不可用提示(Player p) {
        return Component.translatable(出力足够(p, 档位(p)) ? "heart.mana_low" : "heart.output_low");
    }

    @Override public void 修饰键按下时(Player player, Level world) {
        if (!(player instanceof ServerPlayer p) || !可调) return;
        int current = 档位(p);
        int next = current % 获取投入上限() + 1;
        if (是否开启(p)) {
            // 升档要能随时退回一档，不能因出力不足而卡在当前档。
            if (!出力足够(p, next)) next = 1;
            float extra = 魔耗(next) - 魔耗(current);
            if (extra > 0 && !能力管理器.是否豁免施法资源(p)
                    && !资源管理器.尝试消耗(p, 魔力值.ID, extra)) {
                next = 1;
            }
            维持(p, next);
        }
        var data = p.getData(ModCapabilities.变身能力);
        data.获取能力数据().putInt(id.toString(), next);
        网络工具.发送给玩家(p, new 变身同步包(p.getUUID(), data.写入NBT()));
        String key = 支持开关状态() ? "heart.invest_rate" : "heart.invest";
        p.displayClientMessage(Component.translatable(key, 获取名称(), 出力(next), 魔耗(next)), true);
    }

    private void 维持(ServerPlayer p, int level) {
        if (出力管理器.分配(p).调整(id, 出力(level), 可用上限(p), p.level().getGameTime(), () -> 结束(p))) {
            生效(p, level);
            出力管理器.更新(p);
        }
    }

    @Override public void 开启时(Player player, Level world) {
        if (player instanceof ServerPlayer p) 维持(p, 档位(p));
    }

    @Override public void 关闭时(Player player, Level world) {
        if (player instanceof ServerPlayer p) {
            出力管理器.分配(p).释放(id);
            出力管理器.更新(p);
        }
    }

    @Override public void 执行(Player player, Level world) {
        if (!(player instanceof ServerPlayer p) || 支持开关状态()) return;
        int level = 档位(p);
        if (出力管理器.分配(p).瞬发(出力(level), 可用上限(p), world.getGameTime())) {
            生效(p, level);
            出力管理器.更新(p);
        }
    }
}
