// 文件路径: src/main/java/com/v2t/puellamagi/system/resource/资源池能力.java

package com.v2t.puellamagi.system.resource;

import com.v2t.puellamagi.api.resource.I资源池;
import com.v2t.puellamagi.api.resource.I资源类型;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.util.INBTSerializable;
import net.minecraft.core.HolderLookup;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * 资源池能力的 Capability 实现 —— 挂在玩家身上，持有其全部通用资源的余额
 *
 * <h2>一个 Capability 装 N 种资源</h2>
 * 内部是一张 {@code 资源ID → 资源数据} 的表。这是本系统"新增资源零基础设施成本"的关键：
 * 加一种资源只需注册 {@link I资源类型}，不需要新的 Capability、不需要新的附着代码、
 * 不需要新的同步包。对照既有的 {@code 污浊度能力}（一种资源一个 Capability），
 * 那条路每加一种资源都要重复六处样板。
 *
 * <h2>为什么用 LinkedHashMap</h2>
 * 与 {@link 资源类型注册表} 同理：HUD 需要稳定的资源排列顺序，哈希序会让资源条位置随机变化。
 *
 * <h2>本类只存不算</h2>
 * 与 {@code 残缺能力} 的分工一致：能力负责持有与持久化，业务规则（恢复节流、防白嫖、
 * 消耗合法性）全在 {@code 资源管理器}。故本类的写方法都是无条件生效的低层操作。
 *
 * <h2>关于"惰性创建"</h2>
 * 玩家不会一上线就拥有所有资源——只有当某个能力真正需要某资源时才由
 * {@link #确保存在} 建立条目。这样"这名玩家使用哪些资源"由实际玩法决定，
 * 而非把全部已注册资源一股脑塞给每个人（灵魂宝石系玩家不该有魔力值条目）。
 */
public class 资源池能力 implements I资源池, INBTSerializable<CompoundTag> {

    /** NBT 根键：资源条目列表。 */
    private static final String KEY_资源表 = "Resources";

    /** 资源ID → 该资源的余额数据。 */
    private final Map<ResourceLocation, 资源数据> 资源表 = new LinkedHashMap<>();


    // ==================== 存在性 ====================

    @Override
    public boolean 是否有资源(ResourceLocation 资源ID) {
        return 资源ID != null && 资源表.containsKey(资源ID);
    }

    @Override
    public Set<ResourceLocation> 获取全部资源ID() {
        return Collections.unmodifiableSet(资源表.keySet());
    }

    @Override
    public void 确保存在(ResourceLocation 资源ID) {
        if (资源ID == null || 资源表.containsKey(资源ID)) {
            return;
        }
        // 上限与初始值需要玩家上下文（上限可能随等级/装备变化），故这里只建空条目，
        // 真正的上限与初始值由 资源管理器 在拿得到 Player 时填入（见 资源管理器.确保资源就绪）。
        资源表.put(资源ID, new 资源数据());
    }

    @Override
    public void 移除资源(ResourceLocation 资源ID) {
        if (资源ID != null) {
            资源表.remove(资源ID);
        }
    }

    // ==================== 读取 ====================

    @Override
    public float 获取当前值(ResourceLocation 资源ID) {
        资源数据 数据 = 资源表.get(资源ID);
        return (数据 != null) ? 数据.获取当前值() : 0f;
    }

    @Override
    public float 获取基础上限(ResourceLocation 资源ID) {
        资源数据 数据 = 资源表.get(资源ID);
        return (数据 != null) ? 数据.获取基础上限() : 0f;
    }

    @Override
    public float 获取预留额度(ResourceLocation 资源ID) {
        资源数据 数据 = 资源表.get(资源ID);
        return (数据 != null) ? 数据.获取预留额度() : 0f;
    }

    @Override
    public float 获取有效上限(ResourceLocation 资源ID) {
        资源数据 数据 = 资源表.get(资源ID);
        return (数据 != null) ? 数据.获取有效上限() : 0f;
    }

    @Override
    public float 获取百分比(ResourceLocation 资源ID) {
        资源数据 数据 = 资源表.get(资源ID);
        return (数据 != null) ? 数据.获取百分比() : 0f;
    }

    @Override
    public long 获取上次消耗时刻(ResourceLocation 资源ID) {
        资源数据 数据 = 资源表.get(资源ID);
        return (数据 != null) ? 数据.获取上次消耗时刻() : Long.MIN_VALUE;
    }

    // ==================== 写入 ====================

    @Override
    public void 设置当前值(ResourceLocation 资源ID, float 值) {
        资源数据 数据 = 资源表.get(资源ID);
        if (数据 != null) {
            数据.设置当前值(值);
        }
    }

    @Override
    public void 设置基础上限(ResourceLocation 资源ID, float 值) {
        资源数据 数据 = 资源表.get(资源ID);
        if (数据 != null) {
            数据.设置基础上限(值);
        }
    }

    @Override
    public void 设置预留额度(ResourceLocation 资源ID, float 值) {
        资源数据 数据 = 资源表.get(资源ID);
        if (数据 != null) {
            数据.设置预留额度(值);
        }
    }

    @Override
    public void 标记消耗时刻(ResourceLocation 资源ID, long 游戏时刻) {
        资源数据 数据 = 资源表.get(资源ID);
        if (数据 != null) {
            数据.标记消耗时刻(游戏时刻);
        }
    }

    // ==================== 内部访问（供管理器做批量/原子操作）====================

    /**
     * 取某资源的数据对象本体（可为 null）。
     *
     * <p>仅供 {@code 资源管理器} 使用：管理器常需在一次操作里连续读写多个字段
     * （扣值 + 记消耗时刻），逐个走接口方法会重复查表。此处返回本体避免多余查找。
     * 不对外暴露（同包可见），防止业务代码绕过管理器直接改数据。</p>
     */
    资源数据 取数据(ResourceLocation 资源ID) {
        return 资源表.get(资源ID);
    }

    // ==================== 序列化 ====================

    @Override
    public CompoundTag 写入NBT() {
        CompoundTag tag = new CompoundTag();
        CompoundTag 表 = new CompoundTag();
        for (Map.Entry<ResourceLocation, 资源数据> 项 : 资源表.entrySet()) {
            表.put(项.getKey().toString(), 项.getValue().写入NBT());
        }
        tag.put(KEY_资源表, 表);
        return tag;
    }

    @Override
    public void 从NBT读取(CompoundTag tag) {
        资源表.clear();
        if (tag == null || !tag.contains(KEY_资源表)) {
            return;
        }
        CompoundTag 表 = tag.getCompound(KEY_资源表);
        for (String 键 : 表.getAllKeys()) {
            ResourceLocation 资源ID = ResourceLocation.tryParse(键);
            if (资源ID == null) {
                continue; // 无法解析的键（手改存档/旧版本残留）直接丢弃，不让坏数据污染运行期
            }
            资源数据 数据 = new 资源数据();
            数据.从NBT读取(表.getCompound(键));
            资源表.put(资源ID, 数据);
        }
    }

    // ==================== 客户端同步应用 ====================

    /**
     * 用服务端下发的数据<b>全量替换</b>本池内容（仅客户端调用）。
     *
     * <h3>为什么客户端也用同一个 Capability 存，而不另设一份客户端缓存</h3>
     * 若客户端另存一份，就会出现"同一件事有两个读取入口"：服务端逻辑读 Capability、
     * HUD 读缓存。届时任何"取污浊度百分比"的工具方法都必须分端写两套，
     * 漏掉一侧就表现为<b>HUD 恒为 0 而实际数值在变</b>（症状隐蔽，因为服务端一切正常）。
     *
     * <p>共用同一结构后，{@code 能力工具.获取污浊度百分比} 这类方法天然双端可用。</p>
     *
     * <h3>为什么传"有效上限"而非"预留额度"</h3>
     * 网络包传的是渲染直接需要的三个量（当前值/基础上限/有效上限），
     * 预留额度由 {@code 基础上限 − 有效上限} 反算。这样包里不含任何需要客户端
     * 二次推导的中间量，避免两端算法分歧。
     *
     * @param 资源ID   资源类型ID
     * @param 当前值   当前可用量
     * @param 基础上限 未扣预留的上限
     * @param 有效上限 已扣预留的上限
     */
    public void 应用同步(ResourceLocation 资源ID, float 当前值, float 基础上限, float 有效上限) {
        if (资源ID == null) {
            return;
        }
        资源数据 数据 = 资源表.computeIfAbsent(资源ID, k -> new 资源数据());
        数据.设置基础上限(基础上限);
        // 反算预留：有效上限 = 基础上限 − 预留额度
        数据.设置预留额度(Math.max(0f, 基础上限 - 有效上限));
        数据.设置当前值(当前值);
    }

    /**
     * 移除同步包中未出现的资源（客户端调用，配合 {@link #应用同步} 实现全量替换语义）。
     *
     * <p>包里没有的资源意味着"玩家已不再拥有它"（例如换了体系），必须从 HUD 上消失。
     * 否则旧资源条会永久残留。</p>
     */
    public void 保留仅(Set<ResourceLocation> 保留集) {
        if (保留集 == null) {
            return;
        }
        资源表.keySet().removeIf(id -> !保留集.contains(id));
    }

    // ==================== 复制（死亡/维度切换时的数据迁移）====================

    /**
     * 从另一个资源池复制全部资源（{@code PlayerEvent.Clone} 时用）。
     */
    public void 复制自(资源池能力 其他) {
        if (其他 == null) {
            return;
        }
        资源表.clear();
        for (Map.Entry<ResourceLocation, 资源数据> 项 : 其他.资源表.entrySet()) {
            资源数据 副本 = new 资源数据();
            副本.复制自(项.getValue());
            资源表.put(项.getKey(), 副本);
        }
    }

    /**
     * 死亡重生时的处理：把所有资源<b>回满</b>，并清掉全部预留。
     *
     * <p>清预留是必须的——预留是"某个开启中的技能冻结了上限"，而死亡已经把所有技能都关了，
     * 若不清则玩家重生后上限凭空缺一块，且再也没有对应的技能去释放它（永久损失）。</p>
     */
    public void 重生重置() {
        for (资源数据 数据 : 资源表.values()) {
            数据.设置预留额度(0f);
            数据.设置当前值(数据.获取有效上限());
            数据.清除消耗记录();
        }
    }

    // ==================== INBTSerializable ====================


    @Override
    public CompoundTag serializeNBT(HolderLookup.Provider registries) {
        return 写入NBT();
    }

    @Override
    public void deserializeNBT(HolderLookup.Provider registries, CompoundTag nbt) {
        从NBT读取(nbt);
    }

}
