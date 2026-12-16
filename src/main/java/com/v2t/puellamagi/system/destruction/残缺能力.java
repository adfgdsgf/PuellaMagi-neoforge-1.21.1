// 文件路径: src/main/java/com/v2t/puellamagi/system/destruction/残缺能力.java

package com.v2t.puellamagi.system.destruction;

import com.v2t.puellamagi.api.destruction.I残缺能力;
import com.v2t.puellamagi.api.destruction.破坏切面;
import com.v2t.puellamagi.api.destruction.残缺数据;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.common.util.INBTSerializable;
import net.minecraft.core.HolderLookup;

/**
 * 残缺能力的 Capability 实现
 *
 * 附着到【所有 LivingEntity】上，持有该实体的 {@link 残缺数据}（唯一真相），
 * 并负责随实体存盘（NBT 序列化）。
 *
 * 实现模式与项目内既有 Capability（如 切断能力/污浊度能力）保持一致：
 * - 内部持有一个纯数据对象（{@link 残缺数据}）。
 *
 * 本类只负责「存」，不负责「同步」：同步由写入方（破坏服务）显式触发（数据与通信分离）。
 */
public class 残缺能力 implements I残缺能力, INBTSerializable<CompoundTag> {

    private final 残缺数据 数据 = new 残缺数据();

    // ==================== I残缺能力 实现 ====================

    @Override
    public 残缺数据 获取残缺数据() {
        return 数据;
    }

    @Override
    public void 添加破坏切面(破坏切面 切面) {
        数据.添加(切面);
    }

    @Override
    public boolean 按cutId移除(int cutId) {
        return 数据.按cutId移除(cutId);
    }

    @Override
    public void 清空() {
        数据.清空();
    }

    @Override
    public boolean 是否被破坏() {
        return !数据.是否为空();
    }

    @Override
    public void 复制自(I残缺能力 源) {
        if (源 != null) {
            数据.复制自(源.获取残缺数据());
        }
    }

    // ==================== INBTSerializable 实现 ====================


    @Override
    public CompoundTag serializeNBT(HolderLookup.Provider registries) {
        return 数据.写入NBT();
    }

    @Override
    public void deserializeNBT(HolderLookup.Provider registries, CompoundTag nbt) {
        数据.从NBT读取(nbt);
    }

}
