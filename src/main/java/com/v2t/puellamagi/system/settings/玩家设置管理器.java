// 文件路径: src/main/java/com/v2t/puellamagi/system/settings/玩家设置管理器.java

package com.v2t.puellamagi.system.settings;

import com.v2t.puellamagi.system.contract.契约管理器;
import com.v2t.puellamagi.api.settings.I玩家设置;
import com.v2t.puellamagi.api.settings.玩家设置项;
import com.v2t.puellamagi.core.network.packets.s2c.玩家设置同步包;
import com.v2t.puellamagi.core.registry.ModCapabilities;
import com.v2t.puellamagi.system.ability.能力注册表;
import com.v2t.puellamagi.system.transformation.魔法少女类型注册表;
import com.v2t.puellamagi.foundation.network.网络工具;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.Set;
import java.util.Map;

/**
 * 玩家个人设置管理器（对外统一门面）
 *
 * <h2>职责</h2>
 * 所有"读/写/判定可见"的语义都从这里走，封装 Capability 的取用：
 * <ul>
 *     <li>跨系统查询：如友伤/觉醒/搜身/护盾拦截方式，传玩家 + key 即可。</li>
 *     <li>服务端写入 + 同步：改值后回发同步包给本人，客户端镜像随之更新。</li>
 *     <li>可见性判定：某项该不该出现在面板里（见下）。</li>
 * </ul>
 *
 * <p>服务端权威：值存服务端 Capability，客户端只持镜像。个人设置只影响自己，
 * 因此同步只发给本人，无需广播。</p>
 *
 * <h2>可见性：一条规则覆盖所有能力</h2>
 * {@link 玩家设置项#获取前提ID()} 声明"要拥有哪个能力/技能才看得到"。本类把它对照
 * <b>玩家当前能用到的功能集</b>（契约类型的固有能力 ID + 该能力的全部派生技能 ID）判定。
 *
 * <p>于是"灾厄专属项"与"护盾专属项"走的是<b>同一条</b>判定：前者的前提是能力 ID，
 * 后者是技能 ID，判定代码不认识"灾厄"或"护盾"这两个具体名字。新能力带专属配置进来时，
 * 只需在枚举里填自己的前提 ID，本类与 UI 都不动。</p>
 *
 * <p><b>为什么可见性放在这里而不是 UI 里</b>：它是"这个玩家有没有这项功能"的领域判断，
 * 服务端校验与客户端渲染都要用同一份答案。放在 UI 里则服务端无从复用，
 * 两侧各写一遍迟早分叉——那会表现为"面板看不到的项却能被改包改掉"。</p>
 */
public final class 玩家设置管理器 {

    private 玩家设置管理器() {}

    // ==================== 读取 ====================

    /**
     * 读取某玩家某项当前选中的选项 key。
     *
     * <p>无能力/key 非法 → 该项默认值（拿不到枚举则为 {@code null}）。</p>
     *
     * @param player 目标玩家（服务端或客户端皆可，各自读自己侧的 Capability）
     * @param key    设置项键名
     */
    @Nullable
    public static String 获取选项(Player player, String key) {
        if (player == null) {
            return 求默认选项(key);
        }
        String value = player.getData(ModCapabilities.玩家设置能力).获取选项(key);
        return value == null ? 求默认选项(key) : value;
    }

    /**
     * 读取某玩家的某布尔设置（跨系统查询用）。无能力/key 非法 → 该项默认或 false。
     */
    public static boolean 获取布尔(Player player, String key) {
        if (player == null) {
            玩家设置项 项 = 玩家设置项.按key查找(key);
            return 项 != null && 项.获取默认布尔();
        }
        return player.getData(ModCapabilities.玩家设置能力).获取布尔(key);
    }

    @Nullable
    private static String 求默认选项(String key) {
        玩家设置项 项 = 玩家设置项.按key查找(key);
        return 项 == null ? null : 项.获取默认选项();
    }

    // ==================== 写入 + 同步（服务端） ====================

    /**
     * 服务端写入某玩家某项的选中选项，并把最新整份设置同步回该玩家客户端。
     *
     * <p><b>会先校验可见性</b>：不可见的项不允许改（客户端根本看不到它，
     * 收到这种请求意味着数据不同步或来自伪造包）。</p>
     *
     * @return 是否写入成功（key/选项合法且该项对此玩家可见）
     */
    public static boolean 设置选项并同步(ServerPlayer player, String key, String 选项) {
        return key != null && 选项 != null && 批量设置并同步(player, Map.of(key, 选项));
    }

    public static boolean 批量设置并同步(ServerPlayer player, Map<String,String> 修改) {
        if (player == null || 修改.isEmpty()) return false;
        for (var entry : 修改.entrySet()) {
            玩家设置项 项 = 玩家设置项.按key查找(entry.getKey());
            if (项 == null || !项.是否合法选项(entry.getValue()) || !是否可见(player, 项)) return false;
        }
        修改.forEach(player.getData(ModCapabilities.玩家设置能力)::设置选项);
        同步给玩家(player);
        return true;
    }

    public static void 同步给玩家(ServerPlayer player) {
        if (player == null) return;
        CompoundTag 数据 = player.getData(ModCapabilities.玩家设置能力).写入NBT();
        网络工具.发送给玩家(player, new 玩家设置同步包(数据));
    }

    // ==================== 可见性 ====================

    /**
     * 某设置项是否该对这名玩家显示/允许调整。
     *
     * <p>无前提 ID 的项人人可见；有前提 ID 的项要求玩家<b>当前能用到</b>该能力或技能。</p>
     */
    public static boolean 是否可见(Player player, 玩家设置项 项) {
        ResourceLocation 前提 = 项.获取前提ID();
        if (前提 == null) {
            return true; // 人人可见
        }
        return 求可用功能集(player).contains(前提);
    }

    /**
     * 求玩家当前能用到的功能 ID 集合：契约类型的<b>固有能力 ID</b> + 该能力的<b>全部派生技能 ID</b>。
     *
     * <p>用"派生技能"而非"已装配到技能栏的技能"：设置项该在<b>拥有</b>这项功能时可调，
     * 而不是等它被放进某个预设槽位——否则玩家得先装上技能才能看到它的配置，
     * 而想调配置的时机往往正是装配之前。</p>
     *
     * <p>未契约/查不到类型时返回空集，于是所有带前提的项都不可见——这正确：
     * 没有能力的人不需要看到能力的配置。</p>
     */
    private static Set<ResourceLocation> 求可用功能集(Player player) {
        Set<ResourceLocation> 功能集 = new HashSet<>();
        if (player == null) {
            return 功能集;
        }

        契约管理器.获取契约(player).ifPresent(契约 -> {
            if (!契约.是否已契约()) return;

            ResourceLocation 类型ID = 契约.获取类型ID();
            if (类型ID == null) return;

            魔法少女类型注册表.获取(类型ID).ifPresent(类型 -> {
                ResourceLocation 能力ID = 类型.获取固有能力ID();
                if (能力ID == null) return;

                功能集.add(能力ID);
                能力注册表.创建实例(能力ID).ifPresent(能力 -> {
                    for (var 技能 : 能力.获取派生技能()) {
                        功能集.add(技能.获取ID());
                    }
                });
            });
        });

        return 功能集;
    }

    // ==================== 能力取用（内部/UI 用） ====================

    /**
     * 取某玩家的设置能力实例（可能为空）。供 UI 直接读取本地镜像渲染。
     */
    public static I玩家设置 获取能力(Player player) {
        if (player == null) return null;
        return player.getData(ModCapabilities.玩家设置能力);
    }
}
