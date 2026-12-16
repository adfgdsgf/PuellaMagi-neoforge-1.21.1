package com.v2t.puellamagi.system.adaptation;

import com.v2t.puellamagi.api.adaptation.I适应内容;
import com.v2t.puellamagi.api.adaptation.I适应证据;
import net.minecraft.resources.ResourceLocation;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** 适应内容的有序注册表。注册顺序也是证据匹配的稳定遍历顺序。 */
public final class 适应内容注册表 {
    private static final Map<ResourceLocation,I适应内容> 内容=new LinkedHashMap<>();
    private 适应内容注册表(){}
    public static void 注册(I适应内容 适应内容){
        if(适应内容==null||适应内容.获取现象ID()==null)throw new IllegalArgumentException("适应内容及其现象ID不能为空");
        ResourceLocation ID=适应内容.获取现象ID();
        I适应内容 旧内容=内容.putIfAbsent(ID,适应内容);
        if(旧内容!=null&&旧内容!=适应内容)throw new IllegalStateException("重复的适应内容ID: "+ID);
    }
    public static boolean 是否由专用事件接管(I适应证据 证据) {
        return 内容.values().stream()
                .anyMatch(内容 -> 内容.是否由专用事件接管() && 内容.匹配证据(证据));
    }
    public static Optional<I适应内容> 获取(ResourceLocation ID){return Optional.ofNullable(内容.get(ID));}
    public static List<I适应内容> 获取全部(){return List.copyOf(内容.values());}
    public static boolean 是否已注册(ResourceLocation ID){return ID!=null&&内容.containsKey(ID);}
    public static void 清空(){内容.clear();}
}
