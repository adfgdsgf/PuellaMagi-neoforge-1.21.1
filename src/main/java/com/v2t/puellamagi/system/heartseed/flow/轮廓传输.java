package com.v2t.puellamagi.system.heartseed.flow;

import com.v2t.puellamagi.foundation.geometry.球组;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;

/** 顺序由造型确定，只传发生形变的坐标分量。每份快照能独立还原，晚加入的观察者无需前帧。 */
final class 轮廓传输 {
    private 轮廓传输() {}

    static void 写入(FriendlyByteBuf b,球组 自由,球组 实际) {
        if(!自由.equals(实际)) {
            int 上次=-1;
            for(int i=0;i<实际.各球().size();i++) {
                var 差=实际.各球().get(i).偏移().subtract(自由.各球().get(i).偏移());
                var 径=实际.各球().get(i).半径();
                int 轴=(Math.abs(差.x)>1e-8?1:0)|(Math.abs(差.y)>1e-8?2:0)|(Math.abs(差.z)>1e-8?4:0)
                        |(径!=自由.各球().get(i).半径()?8:0)|(实际.各球().get(i).横径()!=径?16:0);
                if(轴==0) continue;
                b.writeVarInt((i-上次)<<5 | 轴);
                if((轴&1)!=0) b.writeFloat((float)差.x);
                if((轴&2)!=0) b.writeFloat((float)差.y);
                if((轴&4)!=0) b.writeFloat((float)差.z);
                if((轴&8)!=0) b.writeFloat((float)径);
                if((轴&16)!=0) b.writeFloat((float)实际.各球().get(i).横径());
                上次=i;
            }
        }
        b.writeVarInt(0);
    }

    static 球组 读取(FriendlyByteBuf b,球组 自由) {
        int 项=b.readVarInt();
        if(项==0) return 自由;
        var 点=自由.各球().stream().map(球组.球::偏移).toArray(Vec3[]::new);
        var 径=自由.各球().stream().mapToDouble(球组.球::半径).toArray();
        var 横=径.clone();
        int i=-1;
        while(项!=0) {
            int 间隔=项>>>5;
            if(间隔<1 || 间隔>=点.length-i) throw new IllegalArgumentException("形变样本越界");
            i+=间隔;
            点[i]=点[i].add((项&1)!=0?b.readFloat():0,(项&2)!=0?b.readFloat():0,(项&4)!=0?b.readFloat():0);
            if((项&8)!=0) 径[i]=b.readFloat();
            横[i]=(项&16)!=0?b.readFloat():径[i];
            项=b.readVarInt();
        }
        return 自由.变形(点,径,横);
    }
}
