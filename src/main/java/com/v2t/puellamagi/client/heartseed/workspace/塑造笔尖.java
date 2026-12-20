package com.v2t.puellamagi.client.heartseed.workspace;

import com.v2t.puellamagi.foundation.geometry.绘制平面;
import com.v2t.puellamagi.foundation.geometry.球组;
import com.v2t.puellamagi.system.heartseed.魔力底色;
import net.minecraft.world.phys.Vec3;

import static java.lang.Math.*;

/** 用星尖标记笔面范围，金色落点提供深度参照。 */
final class 塑造笔尖 {
    private static final Vec3 上=new Vec3(0,1,0);
    private static final int 金=0xffdf9f;
    private 塑造笔尖() {}

    static void 绘制(空间画笔 笔,空间取景 视,绘制平面 面,Vec3 起,球组.球 末,Vec3 倾向,魔力底色 色) {
        var 心=起.add(末.偏移());
        double 径=末.半径();
        var 法=面.法向();
        var 横=abs(法.y)>.9999 ? new Vec3(1,0,0) : 上.cross(法).normalize();
        var 纵=法.cross(横);
        var 深=心.subtract(视.眼()).dot(视.前());
        if(深<.12) return;
        var 亮色=色.着色(0xc3faff);
        double 比例=clamp(空间取景.焦距*径/深/32,.5,1);
        if(末.偏移().lengthSqr()==0) for(int i=0;i<4;i++) {
            var 向=(i%2==0?横:纵).scale(i<2?径:-径);
            var 点=视.投影(心.add(向));
            笔.线(点,视.投影(心.add(向.scale(1.11))),1.25,亮色,.82);
            笔.星(点,比例*(i==1?4.8:2.7),i==1?金:亮色,.9);
        }

        // 在点放状态先滚轮也要看得到倾角。虚线只表示下一次伸展的方向。
        if(末.偏移().lengthSqr()==0 && 倾向.y!=0) {
            var 标=心.add(倾向.scale(径*2));
            if(标.subtract(视.眼()).dot(视.前())>.12) {
                for(int i=0;i<4;i++) {
                    double t=.28+.18*i;
                    笔.线(视.投影(心.lerp(标,t)),视.投影(心.lerp(标,t+.105)),1,金,.78);
                }
                笔.星(视.投影(标),比例*4.8,金,.95);
            }
            return;
        }
        // 高度变化时，金色标记留在起笔高度，便于对照鼠标移动和滚轮升降。
        if(abs(末.偏移().y)>径/4) {
            var 基点=new Vec3(心.x,起.y,心.z);
            if(基点.subtract(视.眼()).dot(视.前())<.12) return;
            笔.星(视.投影(基点),3.4*比例,金,.96);
            for(int i=0;i<8;i++) {
                double t=i/8.;
                笔.线(视.投影(基点.lerp(心,t)),视.投影(基点.lerp(心,t+.058)),.85,金,比例*.62);
            }
            return;
        }

        // 贴面时，准星所指的是接触平面上的点。沿法向标出厚度，避免把球心误作落点。
        if(面.贴面()) {
            var 落点=心.subtract(法.scale(径));
            var 投影=视.投影(落点);
            笔.星(投影,4.5*比例,金,.95);
            for(int i=0;i<4;i++) {
                double t=.24+i*.18;
                笔.线(视.投影(心.lerp(落点,t)),视.投影(心.lerp(落点,t+.08)),1,金,比例*.65);
            }
            return;
        }

        // 空中保留水平参照，供观察者比较倾角。
        double 斜度=上.cross(法).length();
        if(斜度<.02) return;
        var 底=心.add(0,-径*1.35,0);
        double 亮=斜度*比例;
        for(int i=0;i<5;i++) {
            double t=.18+i*.16;
            笔.线(视.投影(心.lerp(底,t)),视.投影(心.lerp(底,t+.09)),1,金,.6*亮);
        }
        笔.星(视.投影(底),3.8*比例,金,亮);
    }
}
