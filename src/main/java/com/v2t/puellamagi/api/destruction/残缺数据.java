// 文件路径: src/main/java/com/v2t/puellamagi/api/destruction/残缺数据.java

package com.v2t.puellamagi.api.destruction;

import com.v2t.puellamagi.foundation.physics.分离运动;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 残缺数据（DamageData）——一个实体身上所有「破坏切面」的容器
 *
 * 这是通用肢体破坏系统挂在实体 Capability 上的持久化数据，是该实体「被破坏成什么样」的唯一真相。
 * 通用模块（破坏服务/渲染/后果判定）全部读写本容器，触发器（斩击等）不直接碰它。
 *
 * 承载的是【破坏切面】（刀面+范围+cutId，本地空间，轻量），【不含模型 mesh】：
 * - 服务端没有模型顶点，只能产出/存/同步这份纯几何数学（端划分铁律，见设计§3）。
 * - 客户端收到切面后，才据此把模型顶点切一次、存进客户端缓存（mesh 是客户端产物）。
 *
 * 本类是纯数据容器（POJO），不含任何判定/渲染逻辑（数据与逻辑分离）。
 *
 * 生命周期：
 * - 破坏发生：服务端追加一个或多个破坏切面（同一次破坏共享 cutId）。
 * - 恢复：按 cutId 移除对应整组切面。
 * - 存档：随实体 NBT 存盘（切面是纯数学，可安全存盘）。
 * - 同步：网络快照推送给跟踪客户端。
 */
public class 残缺数据 {
    /** 等待客户端返回分块时保留服务端命中瞬间的运动。旧存档的切面不重复发射碎块。 */
    private final java.util.Map<Integer,分离运动> 运动表 = new java.util.HashMap<>();

    public void 记录运动(int id, 分离运动 motion) { 运动表.put(id,motion); }
    public 分离运动 获取运动(int id) { return 运动表.get(id); }


    /** NBT 键：破坏切面列表 */
    private static final String NBT_切面列表 = "Cuts";

    /** NBT 键：已物化掉落件集合（服务端防重复生成残肢的存证） */
    private static final String NBT_已物化 = "MaterializedPieces";

    /** 该实体身上所有破坏切面（按发生先后累积） */
    private final List<破坏切面> 切面列表 = new ArrayList<>();

    /**
     * 已物化过残肢实体的【掉落件签名】集合（服务端存证）。
     * 一刀可切出多个互不相连的掉落件，故记账粒度是"件"而非 cutId（见 {@link #掉落件签名}）。
     */
    private final java.util.Set<String> 已物化件s = new java.util.HashSet<>();

    // ==================== 基础操作 ====================

    /** 追加一个破坏切面。 */
    public void 添加(破坏切面 切面) {
        if (切面 != null) {
            切面列表.add(切面);
        }
    }

    /** 批量追加（同一刀产生多个切面时调用）。 */
    public void 批量添加(List<破坏切面> 切面集) {
        if (切面集 != null) {
            for (破坏切面 切面 : 切面集) {
                添加(切面);
            }
        }
    }

    /** 按 cutId 移除对应的整组切面（恢复一处破坏时调用）。 */
    public boolean 按cutId移除(int cutId) {
        运动表.remove(cutId);
        已物化件s.removeIf(签名 -> 签名.startsWith(cutId + ":"));
        return 切面列表.removeIf(切面 -> 切面.cutId() == cutId);
    }

    /** 清空全部破坏切面。 */
    public void 清空() {
        切面列表.clear();
        运动表.clear();
        已物化件s.clear();
    }

    // ==================== 查询 ====================

    /** 获取所有破坏切面（只读视图）。 */
    public List<破坏切面> 获取所有切面() {
        return Collections.unmodifiableList(切面列表);
    }

    /** 是否存在任何破坏。 */
    public boolean 是否为空() {
        return 切面列表.isEmpty();
    }

    /** 当前破坏切面数量。 */
    public int 数量() {
        return 切面列表.size();
    }

    // ==================== 复制 ====================

    /** 从另一份数据复制（玩家克隆/维度切换迁移用）。破坏切面为不可变 record，可直接共享引用。 */
    public void 复制自(残缺数据 other) {
        if (other == null) return;
        切面列表.clear();
        运动表.clear();
        切面列表.addAll(other.切面列表);
        已物化件s.clear();
        已物化件s.addAll(other.已物化件s);
    }

    // ==================== 物化存证（阶段3：服务端防重复生成残肢） ====================

    /**
     * 一个掉落件的稳定签名（cutId + 部件名单，名单排序后拼接）。
     * 同一件无论由哪个客户端上报、顺序如何，签名恒等 → 可靠去重。
     */
    public static String 掉落件签名(int cutId, java.util.List<String> 部件名s) {
        return cutId + ":" + 部件名s.stream().sorted().collect(java.util.stream.Collectors.joining(","));
    }

    /** 该掉落件是否已物化过残肢实体。 */
    public boolean 是否已物化(String 件签名) {
        return 已物化件s.contains(件签名);
    }

    /** 标记该掉落件已物化（残肢实体生成后调用，随 NBT 持久化）。 */
    public void 标记已物化(String 件签名) {
        已物化件s.add(件签名);
    }

    // ==================== NBT 存档序列化 ====================

    public CompoundTag 写入NBT() {
        CompoundTag tag = new CompoundTag();
        ListTag 列表 = new ListTag();
        for (破坏切面 切面 : 切面列表) {
            // 借用 FriendlyByteBuf 复用网络序列化逻辑，避免 NBT/网络两套重复代码。
            FriendlyByteBuf buf = new FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
            切面.写入(buf);
            byte[] 字节 = new byte[buf.readableBytes()];
            buf.readBytes(字节);
            buf.release();

            CompoundTag 切面Tag = new CompoundTag();
            切面Tag.putByteArray("Data", 字节);
            列表.add(切面Tag);
        }
        tag.put(NBT_切面列表, 列表);
        ListTag 已物化表 = new ListTag();
        for (String 签名 : 已物化件s) {
            已物化表.add(net.minecraft.nbt.StringTag.valueOf(签名));
        }
        tag.put(NBT_已物化, 已物化表);
        return tag;
    }

    public void 从NBT读取(CompoundTag tag) {
        切面列表.clear();
        运动表.clear();
        已物化件s.clear();
        if (tag == null) return;
        if (tag.contains(NBT_已物化)) {
            ListTag 已物化表 = tag.getList(NBT_已物化, Tag.TAG_STRING);
            for (int i = 0; i < 已物化表.size(); i++) {
                已物化件s.add(已物化表.getString(i));
            }
        }
        ListTag 列表 = tag.getList(NBT_切面列表, Tag.TAG_COMPOUND);
        for (int i = 0; i < 列表.size(); i++) {
            CompoundTag 切面Tag = 列表.getCompound(i);
            byte[] 字节 = 切面Tag.getByteArray("Data");
            FriendlyByteBuf buf = new FriendlyByteBuf(io.netty.buffer.Unpooled.wrappedBuffer(字节));
            try {
                破坏切面 切面 = 破坏切面.读取(buf);
                // 数据卫生：历史坏构建曾写入覆盖盒横跨上百格的垃圾切面，
                // 载入时按几何合理性丢弃（它们会污染后续所有切割判定）。
                if (切面.是否几何合理()) {
                    切面列表.add(切面);
                } else {
                    com.v2t.puellamagi.PuellaMagi.LOGGER.warn(
                            "[残缺数据] 丢弃几何不合理的破坏切面（历史坏数据）：{}", 切面);
                }
            } catch (Exception e) {
                // 旧版本存档的切面格式不含 存储偏航，解析失败时跳过该条而非整份崩溃。
                com.v2t.puellamagi.PuellaMagi.LOGGER.warn(
                        "[残缺数据] 跳过无法解析的旧格式破坏切面（存档升级后会自动消失）", e);
            } finally {
                buf.release();
            }
        }
    }

    // ==================== 网络序列化 ====================

    public void 写入网络(FriendlyByteBuf buf) {
        buf.writeVarInt(切面列表.size());
        for (破坏切面 切面 : 切面列表) {
            切面.写入(buf);
        }
    }

    public static 残缺数据 读取网络(FriendlyByteBuf buf) {
        残缺数据 数据 = new 残缺数据();
        int 数量 = buf.readVarInt();
        for (int i = 0; i < 数量; i++) {
            数据.切面列表.add(破坏切面.读取(buf));
        }
        return 数据;
    }
}
