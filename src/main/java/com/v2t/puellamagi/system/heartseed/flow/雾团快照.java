package com.v2t.puellamagi.system.heartseed.flow;

import com.v2t.puellamagi.foundation.geometry.球组;
import com.v2t.puellamagi.foundation.physics.柔性接触;
import com.v2t.puellamagi.foundation.world.方块碰撞;
import net.minecraft.world.entity.player.Player;
import com.v2t.puellamagi.foundation.geometry.空间参照;
import net.minecraft.network.codec.ByteBufCodecs;
import com.v2t.puellamagi.foundation.world.移动表面;
import com.v2t.puellamagi.system.magic.魔力表面;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.attachment.AttachmentSyncHandler;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;

/** 只同步已经结算的世界位置。观察者不重复推演操作者的鼠标与碰撞。 */
public record 雾团快照(Vec3 位置,操纵意图.方式 模式,int 平移参照,造型姿态 姿态,球组 轮廓,Vec3 参照原点,Vec3 摆放偏移) {
    public 雾团快照(Vec3 位置,操纵意图.方式 模式,int 平移参照,造型姿态 姿态,球组 轮廓,Vec3 参照原点) {
        this(位置,模式,平移参照,姿态,轮廓,参照原点,参照原点==null?Vec3.ZERO:位置.subtract(参照原点));
    }
    public 雾团快照(Vec3 位置,操纵意图.方式 模式,int 平移参照,造型姿态 姿态,球组 轮廓) {
        this(位置,模式,平移参照,姿态,轮廓,null);
    }
    public 雾团快照(Vec3 位置,float 半径,操纵意图.方式 模式,int 平移参照) {
        this(位置,模式,平移参照,new 造型姿态(魔力造型.点(半径),造型姿态.正面,Vec3.ZERO),球组.单球(半径));
    }
    public float 半径() {return 模式==操纵意图.方式.收回 ? 0 : (float)姿态.形().半径();}

    public static boolean 牵引中(net.minecraft.world.entity.player.Player p) {
        return p!=null && p.getExistingData(com.v2t.puellamagi.core.registry.模组附件.魔力显现)
                .map(v->v.模式.接手中()).orElse(false);
    }

    public static final 雾团快照 空=new 雾团快照(Vec3.ZERO,(float)魔力造型.初始半径,操纵意图.方式.收回,移动表面.无参照);
    private static final 球组 单团=造型姿态.初始.展开();
    private static final StreamCodec<io.netty.buffer.ByteBuf,魔力造型> 图稿=ByteBufCodecs.fromCodec(魔力造型.编码);
    public static final StreamCodec<FriendlyByteBuf,雾团快照> 编码=StreamCodec.of(雾团快照::写入,b->读取(b,null));

    /** 普通平移沿用自由轮廓，接触期间补充局部形变。 */
    private static void 写入(FriendlyByteBuf b,雾团快照 v) {
        b.writeVec3(v.位置);
        b.writeEnum(v.模式);
        b.writeVarInt(v.平移参照);
        b.writeBoolean(v.参照原点!=null);
        if(v.参照原点!=null) {b.writeVec3(v.参照原点);b.writeVec3(v.摆放偏移);}
        var 图=v.姿态;
        boolean 传统=图.equals(造型姿态.初始) && v.轮廓.equals(单团);
        b.writeBoolean(传统);
        if(传统) return;
        图稿.encode(b,图.形());
        b.writeFloat(图.系().偏航());
        b.writeFloat(图.系().俯仰());
        if(图.形().沿面()) {
            b.writeVec3(图.系().半轴());
            b.writeVec3(图.贴点());
        }
        轮廓传输.写入(b,图.展开(),v.轮廓);
    }

    private static 雾团快照 读取(FriendlyByteBuf b,雾团快照 旧) {
        var 位置=b.readVec3();
        var 模式=b.readEnum(操纵意图.方式.class);
        int 参照=b.readVarInt();
        var 原点=b.readBoolean()?b.readVec3():null;
        var 偏移=原点!=null?b.readVec3():Vec3.ZERO;
        var 图=造型姿态.初始;
        boolean 常规=b.readBoolean();
        if(!常规) {
            var 形=图稿.decode(b);
            float 偏航=b.readFloat(),俯仰=b.readFloat();
            var 轴=形.沿面()?b.readVec3():Vec3.ZERO;
            var 点=形.沿面()?b.readVec3():Vec3.ZERO;
            图=new 造型姿态(形,new 空间参照(Vec3.ZERO,轴,偏航,俯仰),点);
        }
        var 自由=常规?单团:图.展开();
        var 轮廓=常规 ? 自由 : 轮廓传输.读取(b,自由);
        if(旧!=null && 轮廓.equals(旧.轮廓)) 轮廓=旧.轮廓;
        return new 雾团快照(位置,模式,参照,图,轮廓,原点,偏移);
    }

    /** 参照物本身可能已走出旧包围盒。先求可达表面，再判断接触；旁观物体仍接触已提交的世界轮廓。 */
    public 移动表面 接触面(Player 施法者,Entity 实体,AABB 盒) {
        if(半径()<=0) return null;
        if(参照原点==null || 平移参照!=实体.getId() || 参照原点.equals(实体.position()))
            return 轮廓.相交(位置,盒) ? 表面() : null;
        var 当前=补偿(施法者,实体);
        return 当前.形().相交(当前.位置(),盒) ? new 移动表面(当前.位置(),当前.形()) : null;
    }

    // 一次移动会查询多次碰撞。仅复用同刻、同一快照和同一参照姿态的扫掠，不持有实体或世界。
    private record 取样(雾团快照 快照,long 时刻,Vec3 原点,AABB 边界,柔性接触.结果 结果) {}
    private static final ThreadLocal<取样> 上次=new ThreadLocal<>();

    public 柔性接触.结果 补偿(Player 施法者,Entity 参照) {
        var 旧=上次.get();
        long 时刻=施法者.level().getGameTime();
        if(旧!=null && 旧.快照==this && 旧.时刻==时刻 && 旧.原点.equals(参照.position())
                && 旧.边界.equals(参照.getBoundingBox())) return 旧.结果;
        var 当前=随动轮廓(施法者,参照);
        上次.set(new 取样(this,时刻,参照.position(),参照.getBoundingBox(),当前));
        return 当前;
    }

    /** 只补偿两次物理步之间的参照运动。用当前形状做起点，不能在本机再恢复一遍。 */
    private 柔性接触.结果 随动轮廓(Player 施法者,Entity 参照) {
        var 差=参照.position().subtract(参照原点);
        var 末=位置.add(差);
        var 场景=new 方块碰撞(施法者);
        var 结构=在场魔力团.原型;
        var 推力=在场魔力团.推力(结构.截面().份量());
        if(差.lengthSqr()<1e-12 || 差.length()>在场魔力团.范围()
                || !场景.已加载(轮廓.范围(位置).minmax(轮廓.范围(末))))
            return new 柔性接触.结果(位置,轮廓,Vec3.ZERO);
        return 结构.随形(场景,位置,末,轮廓,轮廓,轮廓,推力,1)
                .约束原形(参照.position().add(摆放偏移),姿态.展开()).推进(
                Vec3.ZERO,0,结构.流动性(轮廓),参照.getBoundingBox());
    }

    public 移动表面 表面() {return new 移动表面(位置,轮廓);}

    public void 移动至(Level 世界,雾团快照 新) {
        if(半径()>0 && 新.半径()>0 && !位置.equals(新.位置))
            表面().平移(世界,新.位置.subtract(位置),魔力表面::参与碰撞,新.平移参照);
    }

    public static final AttachmentSyncHandler<雾团快照> 同步=new AttachmentSyncHandler<>() {
        @Override public void write(RegistryFriendlyByteBuf buf,雾团快照 现,boolean 首次) {编码.encode(buf,现);}
        @Override public 雾团快照 read(IAttachmentHolder 来源,RegistryFriendlyByteBuf buf,雾团快照 旧) {
            var 新=读取(buf,旧);
            if(旧!=null && 来源 instanceof Entity e) 旧.移动至(e.level(),新);
            return 新;
        }
    };
}
