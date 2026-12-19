package com.v2t.puellamagi.system.heartseed.workspace;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.VarInt;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.phys.Vec3;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.stream.IntStream;

import static com.v2t.puellamagi.system.heartseed.workspace.魔力分布.*;

/** 存档与网络共用坐标及分段格式。连续同组、同份额的落点只写一次描述，组号使用完整索引。 */
final class 分布编解码 {
    private 分布编解码() {}
    private static final int 精度=64;
    private static final int 贴身=1,保持=2,已画=4;
    private static int 标记(微元 v) {
        return (v.所属()==参照.自身?贴身:0) | (v.定形()?保持:0) | (v.笔迹()?已画:0);
    }
    static final StreamCodec<ByteBuf,魔力分布> 传输=StreamCodec.of(分布编解码::写,分布编解码::读);
    static final Codec<魔力分布> 存档=Codec.either(Codec.BYTE_BUFFER.fieldOf("runs").codec(),Codec.INT_STREAM)
            .comapFlatMap(值->值.map(分布编解码::读取,分布编解码::旧稿),图->Either.left(保存(图)));

    private static void 写(ByteBuf b,魔力分布 图) {
        var 点=图.各份();
        VarInt.write(b,点.size());
        for(int i=0;i<点.size();) {
            var 首=点.get(i);
            int 末=i+1;
            while(末<点.size()) {
                var v=点.get(末);
                if(v.组()!=首.组() || v.份额()!=首.份额() || 标记(v)!=标记(首)) break;
                末++;
            }
            VarInt.write(b,末-i);
            VarInt.write(b,首.组());
            b.writeByte(标记(首));
            b.writeDouble(首.份额());
            for(;i<末;i++) {
                Vec3 p=点.get(i).点();
                b.writeShort((int)Math.round(p.x*精度));
                b.writeShort((int)Math.round(p.y*精度));
                b.writeShort((int)Math.round(p.z*精度));
            }
        }
    }

    private static 魔力分布 读(ByteBuf b) {
        int n=VarInt.read(b);
        // 先检查报文是否真的包含这些坐标，不能信任对方申报的长度。
        if(n<份数 || n>b.readableBytes()/(3*Short.BYTES)) throw new DecoderException("魔力坐标长度不符");
        var 点=new ArrayList<微元>(n);
        while(点.size()<n) {
            int 长=VarInt.read(b),组=VarInt.read(b),标记=b.readUnsignedByte();
            double 量=b.readDouble();
            if(长<=0 || 长>n-点.size() || 组<0 || 组>点.size() || (标记&~(贴身|保持|已画))!=0 || !微元.份额有效(量))
                throw new DecoderException("无效的魔力分段");
            for(int i=0;i<长;i++) {
                Vec3 p=坐标(b.readShort(),b.readShort(),b.readShort());
                点.add(new 微元(组,(标记&贴身)==0?参照.空间:参照.自身,p,(标记&保持)!=0,量,(标记&已画)!=0));
            }
        }
        var 图=new 魔力分布(点);
        if(!图.有效()) throw new DecoderException("无效的魔力分布");
        return 图;
    }

    static boolean 同一落点(Vec3 a,Vec3 b) {
        return a.distanceToSqr(b)<=.75/(精度*精度);
    }

    private static Vec3 坐标(int x,int y,int z) {return new Vec3(x,y,z).scale(1d/精度);}

    private static ByteBuffer 保存(魔力分布 图) {
        var b=Unpooled.buffer();
        try {
            写(b,图);
            byte[] 数据=new byte[b.readableBytes()];
            b.readBytes(数据);
            return ByteBuffer.wrap(数据);
        } finally {b.release();}
    }

    private static DataResult<魔力分布> 读取(ByteBuffer 数据) {
        var b=Unpooled.wrappedBuffer(数据);
        try {
            var 图=读(b);
            if(b.isReadable()) return DataResult.error(()->"分布含多余数据");
            return DataResult.success(图);
        } catch(DecoderException | IndexOutOfBoundsException e) {
            return DataResult.error(()->"损坏的魔力分布");
        } finally {b.release();}
    }

    /** 仅迁移旧版的等量坐标对和版本 47 的整数份额，旧位宽不参与新作品的存储。 */
    private static DataResult<魔力分布> 旧稿(IntStream 流) {
        int[] 数据=流.toArray();
        boolean 等量=数据.length==份数*2;
        int 步=等量?2:3;
        if(数据.length%步!=0) return DataResult.error(()->"不完整的旧稿");
        var 点=new ArrayList<微元>(数据.length/步);
        for(int i=0;i<数据.length;i+=步) {
            int a=数据[i],b=数据[i+1];
            int 组=等量?(b&255):数据[i+2]&4095;
            double 量=等量?1:(数据[i+2]>>>12)/65536d;
            点.add(new 微元(组,(b&256)!=0?参照.自身:参照.空间,
                    坐标(a>>16,(short)a,b>>16),(b&512)!=0,量));
        }
        var 图=new 魔力分布(点);
        return 图.有效()?DataResult.success(图):DataResult.error(()->"无效的旧稿");
    }
}
