package com.v2t.puellamagi.system.heartseed.weave;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** 人体表面用周向和相对高度寻址。从正面起算一周，跨接缝时沿短弧连续插值。每一笔都是独立的线。 */
public record 环绕图(List<笔画> 各笔) {
    public static final 环绕图 空 = new 环绕图(List.of());
    private static final int 精度 = 4096;
    public static final StreamCodec<FriendlyByteBuf, 环绕图> CODEC = StreamCodec.ofMember(环绕图::写入,环绕图::读取);

    public 环绕图 {
        各笔 = List.copyOf(各笔);
    }

    public record 定位(int 周向,int 高度) {
        public 定位 {
            if (周向 < 0 || 周向 >= 精度 || 高度 < 0 || 高度 > 精度) throw new IllegalArgumentException("Invalid thread coordinate");
        }
        public static 定位 取(double u, double h) {
            return new 定位(Math.floorMod((int)Math.round(u * 精度),精度), (int)Math.round(Math.clamp(h,0,1)*精度));
        }
        public double u() { return (double)周向/精度; }
        public double h() { return (double)高度/精度; }
        public double 距离(定位 other,double radius,double height) {
            return Math.hypot(到(other)*Math.TAU*radius,(other.h()-h())*height);
        }
        public double 到(定位 p) { return 短弧(p.u() - u()); }
    }

    public static double 短弧(double distance) { return distance - Math.floor(distance + .5); }

    public record 笔画(List<定位> 点) {
        public 笔画 {
            点 = List.copyOf(点);
            if (点.size() < 2 || 点.stream().allMatch(点.getFirst()::equals)) throw new IllegalArgumentException("Invalid stroke");
        }

        public double 长度(double radius, double height) {
            double sum = 0;
            for (int i = 1; i < 点.size(); i++) {
                var a = 点.get(i-1);
                var b = 点.get(i);
                sum += a.距离(b,radius,height);
            }
            return sum;
        }

        public List<Vec3> 展开(Vec3 base, double radius, double height, double yaw) {
            var path = new ArrayList<Vec3>();
            for (int i = 1; i < 点.size(); i++) {
                var a = 点.get(i-1);
                var b = 点.get(i);
                double arc = a.到(b);
                int steps = Math.max(1, (int)Math.ceil(Math.abs(arc) * 64));
                for (int j = i == 1 ? 0 : 1; j <= steps; j++) {
                    double t = (double)j/steps;
                    double angle = Math.TAU * (a.u()+arc*t) - yaw;
                    path.add(base.add(Math.sin(angle)*radius, (a.h()+(b.h()-a.h())*t)*height, Math.cos(angle)*radius));
                }
            }
            return List.copyOf(path);
        }
    }

    static double 半径(double width) { return width * .85; }
    public static double 半径(Player p) { return 半径(p.getBbWidth()); }

    public double 总长(double radius,double height) {
        return 各笔.stream().mapToDouble(line -> line.长度(radius,height)).sum();
    }

    public int[] 编码() {
        int[] data = new int[各笔.stream().mapToInt(s -> s.点.size()+1).sum()];
        int n = 0;
        for (var stroke : 各笔) {
            data[n++] = stroke.点.size();
            for (var at : stroke.点) data[n++] = at.高度 * 精度 + at.周向;
        }
        return data;
    }

    public static 环绕图 解码(int[] data) {
        var strokes = new ArrayList<笔画>();
        for (int i = 0; i < data.length;) {
            int size = data[i++];
            if (size < 2 || size > data.length-i) throw new IllegalArgumentException("Invalid thread point count");
            var points = new ArrayList<定位>(size);
            for (int j = 0; j < size; j++) {
                int packed = data[i++];
                points.add(new 定位(packed % 精度, packed / 精度));
            }
            strokes.add(new 笔画(points));
        }
        return new 环绕图(strokes);
    }

    private void 写入(FriendlyByteBuf buf) { buf.writeVarIntArray(编码()); }
    private static 环绕图 读取(FriendlyByteBuf buf) { return 解码(buf.readVarIntArray()); }
}
