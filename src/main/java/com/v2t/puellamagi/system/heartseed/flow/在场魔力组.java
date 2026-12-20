package com.v2t.puellamagi.system.heartseed.flow;

import com.v2t.puellamagi.system.magic.魔力场;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import java.util.*;
import java.util.function.Consumer;
import static com.v2t.puellamagi.system.heartseed.flow.雾群快照.作品;

/** 布局持有意图，这里持有对应的物理实例。先检查变更，结算成功才替换世界中的实例。 */
final class 在场魔力组 {
    private final Map<Long,在场魔力团> 在场=new LinkedHashMap<>();
    private final Map<Long,在场魔力团> 待加入=new LinkedHashMap<>();
    private final Map<Long,Runnable> 待调整=new LinkedHashMap<>();
    private 魔力布局 现状=魔力布局.空;

    在场魔力团 取(long id) {return 在场.get(id);}

    void 位置(魔力布局 局,Consumer<Vec3> 收集) {
        for(var e:局.各份().entrySet()) {
            var 意=e.getValue().意图();
            var 团=取(e.getKey());
            if(意.接手中() && 意.参照().指定().orElse(null)==团.来源()) continue;
            if(意.模式()==操纵意图.方式.临场) {
                var 路=意.参照().方案().造型().截点().stream().map(点->团.位置().add(点.偏移())).toList();
                com.v2t.puellamagi.foundation.world.区块维持.沿线(路,收集);
            } else 收集.accept(团.位置());
            if(意.接手中()) 意.参照().指定().ifPresent(v->收集.accept(v.position()));
        }
    }

    boolean 准备(ServerPlayer 人,魔力布局 新) {
        for(var e:新.各份().entrySet()) {
            long id=e.getKey();
            var 旧=现状.各份().get(id);
            var 意=e.getValue().意图();
            if(待加入.containsKey(id) || e.getValue().equals(旧)) continue;
            if(旧!=null) {
                if(意.equals(旧.意图())) continue;
                // 仅改变操纵指令时保留惯性，原地调整长度保留接触。
                if(id==作品 && (意.参照().equals(旧.意图().参照()) || !意.参照().方案().定点布置())) continue;
                if(id!=作品 && 意.锚点().equals(旧.意图().锚点())) {
                    var 团=取(id);
                    var 姿态=意.参照().姿态(造型姿态.正面);
                    var 形=姿态.展开();
                    if(!布置空间.续接(人,id,团.位置(),形,e.getValue().作用()).可用()) return false;
                    待调整.put(id,()->团.应用轮廓(姿态,形));
                    continue;
                }
            }
            var 团=在场魔力团.引出(人,意,e.getValue().作用());
            if(团.isEmpty()) return false;
            待加入.put(id,团.get());
        }
        return true;
    }

    void 放弃() {待加入.clear();待调整.clear();}

    void 应用(魔力布局 新) {
        在场.entrySet().removeIf(e->{
            if(新.各份().containsKey(e.getKey()) && !待加入.containsKey(e.getKey())) return false;
            e.getValue().收回();
            return true;
        });
        for(var e:新.各份().entrySet()) {
            long id=e.getKey();
            var 前=现状.各份().get(id);
            if(e.getValue().equals(前)) continue;
            var 团=待加入.get(id);
            var 意=e.getValue().意图();
            if(团!=null) {
                在场.put(id,团);
                魔力场.加入(团);
            } else {
                团=取(id);
                if(id==作品 && !意.参照().equals(前.意图().参照())) 团.重置位移();
            }
            团.标记(id,e.getValue().法向(),e.getValue().作用());
            var 调整=待调整.get(id);
            if(调整!=null) 调整.run();
            if(!团.显现(意)) 团.收回();
        }
        现状=新;
        放弃();
    }

    /** 旧格式以 NBT 类型开头。保留旧档读取，未记录作用的魔力沿用实体碰撞。 */
    private static final byte 带作用=-1;
    void 写入(魔力布局 局,FriendlyByteBuf b) {
        b.writeByte(带作用);
        for(var e:局.各份().entrySet()) {
            var 团=取(e.getKey());
            var 意=e.getValue().意图();
            if(意.模式()==操纵意图.方式.引导 ||
                    意.接手中() && 意.参照().指定().isEmpty() && 意.参照().方案().使用视线())
                意=意.定点(团.位置());
            new 魔力团存档(意,团.留影()).写入(b);
            b.writeLong(e.getKey());
            b.writeVec3(e.getValue().法向());
            e.getValue().作用().写入(b);
        }
    }

    Optional<魔力布局> 读取(ServerPlayer 人,FriendlyByteBuf b) {
        var 表=new LinkedHashMap<Long,魔力布局.一份>();
        boolean 缺失=false;
        boolean 扩展=b.isReadable() && b.getByte(b.readerIndex())==带作用;
        if(扩展) b.readByte();
        while(b.isReadable()) {
            var 档=魔力团存档.读取(人,b);
            boolean 旧=!b.isReadable() && 表.isEmpty();
            long id=旧 ? 作品 : b.readLong();
            var 法=旧 ? Vec3.ZERO : b.readVec3();
            var 作用=扩展?魔力作用.读入(b):魔力作用.普通;
            if(档.isEmpty()) {缺失=true;continue;}
            var 意=档.get().意图();
            var 影=档.get().留影();
            if(旧) {
                if(魔力作品.使用基础(人) && 意.参照().方案().equals(魔力构思.引导预设))
                    意=new 临场造型(影.位置(),意.参照().方案().造型()).引出();
                if(意.模式()==操纵意图.方式.临场) id=魔力放置.新编号();
            }
            if(表.put(id,new 魔力布局.一份(意,法,作用))!=null) throw new IllegalArgumentException("魔力编号重复");
            待加入.put(id,在场魔力团.恢复(人,影));
        }
        if(缺失 || 表.isEmpty()) {
            放弃();
            return Optional.empty();
        }
        return Optional.of(new 魔力布局(表));
    }
}
