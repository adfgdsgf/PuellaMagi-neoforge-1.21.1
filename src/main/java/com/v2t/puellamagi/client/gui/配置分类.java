package com.v2t.puellamagi.client.gui;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.stream.Collectors;

/** 每个注册文件生成一个分类。只保存草稿引用，分类与全局搜索编辑同一份值。 */
record 配置分类(String 文件, String 名称, List<配置草稿> 项目) {
    static List<配置分类> 按文件(List<配置草稿> rows) {
        var groups = rows.stream().collect(Collectors.groupingBy(
                row -> row.文件, LinkedHashMap::new, Collectors.toList()));
        return groups.entrySet().stream().map(entry -> {
            var items = List.copyOf(entry.getValue());
            return new 配置分类(entry.getKey(), items.getFirst().分组, items);
        }).toList();
    }

    void 重置() {
        项目.forEach(row -> row.修改(row.默认));
    }

    long 已修改数() {
        return 项目.stream().filter(配置草稿::已修改).count();
    }

    boolean 有错误() {
        return 项目.stream().anyMatch(row -> !row.合法());
    }
}
