// 文件路径: src/main/java/com/v2t/puellamagi/client/destruction/残肢碎块缓存.java

package com.v2t.puellamagi.client.destruction;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** 一刀一次冻结。每个碎块有独立标识，重绘时再按原模型部件汇集，复用对应的材质。 */
public final class 残肢碎块缓存 {
    private 残肢碎块缓存() {}
    private static final Map<Long, Map<String,切割结构.碎块>> 碎块表 = new ConcurrentHashMap<>();

    private static long 键(int id, int cut) {
        return ((long) id << 32) | (cut & 0xFFFFFFFFL);
    }

    static void 设置(int id,int cut,切割结构.碎块 block) {
        碎块表.computeIfAbsent(键(id,cut),k -> new ConcurrentHashMap<>()).putIfAbsent(block.标识(),block);
    }

    static Map<String,List<残缺多边形>> 汇集(int id,int cut,List<String> identifiers) {
        var all=碎块表.get(键(id,cut));
        if (all==null) return Map.of();
        Map<String,List<残缺多边形>> result=new java.util.LinkedHashMap<>();
        for (String key:identifiers) {
            var block=all.get(key);
            if (block!=null)
                result.computeIfAbsent(block.来源().部件(),k -> new java.util.ArrayList<>()).addAll(block.网格());
        }
        return result;
    }

    /** 清除某实体的全部碎块（该实体移除/破坏恢复时）。 */
    public static void 清除实体(int 来源实体ID) {
        碎块表.keySet().removeIf(键 -> (int) (键 >> 32) == 来源实体ID);
    }

    /** 清除全部（客户端断开连接时）。 */
    public static void 清除全部() {
        碎块表.clear();
    }
}
