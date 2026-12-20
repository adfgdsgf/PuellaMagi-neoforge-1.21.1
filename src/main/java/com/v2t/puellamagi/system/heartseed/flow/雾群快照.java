package com.v2t.puellamagi.system.heartseed.flow;

import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.system.magic.约束场;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.attachment.AttachmentSyncHandler;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import java.util.*;

/** 一份显现对应一个独立物体。编号只在主人名下有意义，零号留给主动引导的作品。 */
public record 雾群快照(Map<Long,一团> 各团) {
    public static final long 作品=0;
    public static final 雾群快照 空=new 雾群快照(Map.of());
    public record 一团(long 编号,Vec3 法向,雾团快照 雾,魔力作用 作用,约束场 约束) {
        public 一团 {
            if(作用.有(魔力作用.种类.约束)!=(约束!=null)) throw new IllegalArgumentException("约束参数与作用不符");
        }
        public 一团(long 编号,Vec3 法向,雾团快照 雾,魔力作用 作用) {
            this(编号,法向,雾,作用,作用.约束场());
        }
        public 一团(long 编号,Vec3 法向,雾团快照 雾) {this(编号,法向,雾,魔力作用.普通);}
    }
    public 雾群快照 {各团=Collections.unmodifiableMap(new LinkedHashMap<>(各团));}

    public static 雾群快照 读取(Player 人) {
        return 人.getExistingData(模组附件.魔力显现).orElse(空);
    }
    public 雾团快照 取(long 编号) {
        var 项=各团.get(编号);
        return 项==null ? 雾团快照.空 : 项.雾();
    }

    static void 发布(Player 人,long 编号,Vec3 法向,雾团快照 雾,魔力作用 作用,约束场 约束) {
        var 旧=读取(人);
        var 新=雾==null ? null : new 一团(编号,法向,雾,作用,约束);
        if(Objects.equals(旧.各团.get(编号),新)) return;
        var 表=new LinkedHashMap<>(旧.各团);
        if(新==null) 表.remove(编号); else 表.put(编号,新);
        if(表.isEmpty()) 人.removeData(模组附件.魔力显现);
        else 人.setData(模组附件.魔力显现,new 雾群快照(表));
    }

    public static final StreamCodec<FriendlyByteBuf,雾群快照> 编码=StreamCodec.ofMember(雾群快照::写入,b->读入(b,空));

    private void 写入(FriendlyByteBuf b) {
        b.writeVarInt(各团.size());
        for(var 团:各团.values()) {
            b.writeLong(团.编号());
            b.writeVec3(团.法向());
            团.作用().写入(b);
            if(团.约束()!=null) b.writeDouble(团.约束().冲量()).writeDouble(团.约束().限速()).writeDouble(团.约束().点半径());
            雾团快照.编码.encode(b,团.雾());
        }
    }

    private static 雾群快照 读入(FriendlyByteBuf b,雾群快照 旧) {
        var 表=new LinkedHashMap<Long,一团>();
        for(int i=b.readVarInt();i>0;i--) {
            long id=b.readLong();
            var 法=b.readVec3();
            var 作用=魔力作用.读入(b);
            var 约束=作用.有(魔力作用.种类.约束)?new 约束场(b.readDouble(),b.readDouble(),b.readDouble()):null;
            var 前=旧.各团.get(id);
            var 新=new 一团(id,法,雾团快照.读取(b,前==null?null:前.雾()),作用,约束);
            表.put(id,新.equals(前)?前:新);
        }
        return new 雾群快照(表);
    }

    public static final AttachmentSyncHandler<雾群快照> 同步=new AttachmentSyncHandler<>() {
        @Override public void write(RegistryFriendlyByteBuf b,雾群快照 现,boolean 首次) {现.写入(b);}
        @Override public 雾群快照 read(IAttachmentHolder 来源,RegistryFriendlyByteBuf b,雾群快照 旧) {
            var 新=读入(b,旧==null?空:旧);
            if(旧!=null && 来源 instanceof Player 人) for(var 前:旧.各团.values()) {
                var 后=新.各团.get(前.编号());
                if(后!=null && 后!=前 && 前.作用().实体化() && 后.作用().实体化() && (前.雾().模式()!=操纵意图.方式.临场
                        || 前.雾().姿态().equals(后.雾().姿态()) && 前.雾().位置().equals(后.雾().位置())))
                    前.雾().移动至(人.level(),后.雾());
            }
            return 新;
        }
    };
}
