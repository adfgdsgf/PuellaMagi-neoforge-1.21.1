package com.v2t.puellamagi.system.adaptation;

import com.v2t.puellamagi.api.adaptation.适应数值贡献;
import net.minecraft.resources.ResourceLocation;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** 只汇总贡献，不保存现象成长、不修改玩家属性。 */
public final class 数值成果聚合器 {
    private 数值成果聚合器() {}

    public static Map<ResourceLocation, Double> 按类型取最高(Collection<适应数值贡献> 贡献列表) {
        Map<ResourceLocation, Double> 结果 = new LinkedHashMap<>();
        for (适应数值贡献 贡献 : 贡献列表) {
            结果.merge(贡献.类型(), 贡献.数值(), Math::max);
        }
        return Collections.unmodifiableMap(结果);
    }
}
