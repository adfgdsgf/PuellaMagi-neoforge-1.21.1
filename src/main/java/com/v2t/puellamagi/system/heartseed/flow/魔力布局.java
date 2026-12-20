package com.v2t.puellamagi.system.heartseed.flow;

import net.minecraft.world.phys.Vec3;
import java.util.*;

/** 一个技能会话拥有多份放置物和至多一个受控作品。改动只替换对应编号。 */
record 魔力布局(Map<Long,一份> 各份) {
    record 一份(操纵意图 意图,Vec3 法向,魔力作用 作用) {
        一份(操纵意图 意图,Vec3 法向) {this(意图,法向,魔力作用.普通);}
    }
    static final 魔力布局 空=new 魔力布局(Map.of());
    魔力布局 {各份=Collections.unmodifiableMap(new LinkedHashMap<>(各份));}

    魔力用量 用量() {
        double 长=0;
        int 份数=0;
        for(var 项:各份.values()) {
            var 意=项.意图();
            份数+=项.作用().各项().size();
            if(意.模式()==操纵意图.方式.临场) 长+=意.参照().方案().造型().路径长度()*项.作用().各项().size();
        }
        return new 魔力用量(份数,长);
    }

    魔力布局 设置(long id,一份 新) {
        if(Objects.equals(各份.get(id),新)) return this;
        var 表=new LinkedHashMap<>(各份);
        if(新==null) 表.remove(id); else 表.put(id,新);
        return 表.isEmpty()?空:new 魔力布局(表);
    }

    操纵意图 作品() {
        var 项=各份.get(雾群快照.作品);
        return 项==null?操纵意图.空:项.意图();
    }

    魔力布局 作品(操纵意图 值) {
        return 设置(雾群快照.作品,值==操纵意图.空?null:new 一份(值,Vec3.ZERO));
    }

    魔力布局 放置(long id,临场造型 稿,Vec3 法) {
        var 旧=各份.get(id);
        return 放置(id,稿,法,旧==null?魔力作用.普通:旧.作用());
    }

    魔力布局 调整(long id,魔力作用.种类 项,boolean 添加) {
        var 旧=各份.get(id);
        if(旧==null || id==雾群快照.作品) return this;
        var 新=旧.作用().调整(项,添加);
        return 设置(id,新.各项().isEmpty()?null:new 一份(旧.意图(),旧.法向(),新));
    }

    魔力布局 放置(long id,临场造型 稿,Vec3 法,魔力作用 作用) {
        if(id==雾群快照.作品) throw new IllegalArgumentException("放置物需要独立编号");
        return 设置(id,new 一份(稿.引出(),法,作用));
    }
}
