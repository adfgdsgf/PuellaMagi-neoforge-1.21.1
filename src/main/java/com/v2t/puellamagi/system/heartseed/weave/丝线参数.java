package com.v2t.puellamagi.system.heartseed.weave;

import com.mojang.serialization.Codec;
import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.foundation.physics.弹性碰撞;
import com.v2t.puellamagi.foundation.rope.绳材;
import java.util.List;
import java.math.BigDecimal;

/** 只存相对调整量。零刻度始终继承所在服务器的基础物性。 */
public record 丝线参数(List<Integer> 刻度) {
    public enum 项 {
        并股("strands"), 强度("strength"), 韧性("toughness"), 刚度("stiffness"),
        回弹("rebound"), 摩擦("friction"), 线密度("density");
        public final String key;
        项(String key) { this.key = "thread.design." + key; }
        public String 单位() { return this==并股 ? "" : this==回弹 ? "%" : "×"; }

        public 范围 编辑范围() {
            return switch (this) {
                case 并股 -> new 范围(1,心之种配置.并股上限.get(),1,1);
                case 回弹 -> {
                    double base = 心之种配置.轻载恢复系数.get();
                    yield new 范围(0,百分数(恢复上限(base)),百分数(base),.25);
                }
                default -> new 范围(.5,2,1,.01);
            };
        }
        private static double 百分数(double n) { return Math.round(n*10000)/100.0; }
        int 下限() { return this==并股 ? 0 : this==回弹 ? -10000 : -50; }
        int 上限() { return this==并股 ? 心之种配置.股数上界-1 : this==回弹 ? 2500 : 100; }
    }

    /** 保存相对默认值的整数偏移。倍率精确到百分之一，回弹精确到百分之一个百分点。 */
    public record 范围(double 最小,double 最大,double 默认值,double 步长) {
        public boolean 合法(String s) {
            if (s.isBlank() || s.length()>16 || s.indexOf('e')>=0 || s.indexOf('E')>=0) return false;
            try {
                var n = new BigDecimal(s);
                return n.scale() <= (步长==1 ? 0 : 2) && n.doubleValue()>=最小 && n.doubleValue()<=最大;
            } catch (NumberFormatException ex) { return false; }
        }
        public int 编码(String s) {
            if (!合法(s)) throw new IllegalArgumentException("Invalid thread value");
            return (int)Math.round((Double.parseDouble(s)-默认值)*(步长==1 ? 1 : 100));
        }
        public String 显示(int n) {
            double value = Math.clamp(默认值 + n/(步长==1 ? 1 : 100.0),最小,最大);
            return BigDecimal.valueOf(value).setScale(2,java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
        }
    }
    public static final 丝线参数 默认 = new 丝线参数(java.util.Collections.nCopies(项.values().length,0));
    public static final Codec<丝线参数> CODEC = Codec.INT.listOf().xmap(丝线参数::new,丝线参数::刻度);

    public 丝线参数 {
        刻度 = List.copyOf(刻度);
        if (刻度.size()!=项.values().length) throw new IllegalArgumentException("Invalid profile");
        for (var key : 项.values()) {
            int n = 刻度.get(key.ordinal());
            if (n < key.下限() || n > key.上限()) throw new IllegalArgumentException("Invalid thread setting");
        }
    }

    public int 值(项 key) { return 刻度.get(key.ordinal()); }
    public 丝线参数 修改(项 key,int value) {
        var copy = new java.util.ArrayList<>(刻度);
        copy.set(key.ordinal(),value);
        return new 丝线参数(copy);
    }
    public int 股数() { return 1+值(项.并股); }
    double 倍率(项 key) { return 1 + 值(key)/100.0; }
    private static double 恢复上限(double base) { return 1-(1-base)*(1-base); }
    double 恢复(double base) {
        return Math.clamp(base+值(项.回弹)/10000.0,0,恢复上限(base));
    }

    // 同一份魔力可以集中在少数强线上，也可以分散铺开。按极限拉力比例计费。
    int 消耗万分比() { return (100+值(项.强度))*(100+值(项.韧性)); }

    线材 生成(线材.注入 input) {
        int strands = Math.min(心之种配置.并股上限.get(),input.股数()+股数()-1);
        var power = new 线材.注入(strands,input.投入());
        var section = power.截面(心之种配置.丝线强度.get()*倍率(项.强度),
                心之种配置.强化增幅.get(),心之种配置.丝线韧性.get()*倍率(项.韧性));
        var rope = new 绳材(section,心之种配置.丝线半径.get(),心之种配置.线弹性模量.get()*倍率(项.刚度),
                心之种配置.单股线密度.get()*倍率(项.线密度),心之种配置.绕线摩擦.get()*倍率(项.摩擦),
                new 弹性碰撞(恢复(心之种配置.轻载恢复系数.get())));
        return new 线材(power,rope,消耗万分比());
    }

    public record 试算(绳材 物性,int 出力,float 魔耗) {}
    public 试算 预览(int level) {
        var line = 生成(new 线材.注入(1,level));
        return new 试算(line.物性(),line.单段出力(心之种配置.每段出力.get()),线材.魔耗(line.用量()));
    }
}
