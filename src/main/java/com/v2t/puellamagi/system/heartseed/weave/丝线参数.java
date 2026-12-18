package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.foundation.growth.修习记录;
import com.v2t.puellamagi.system.heartseed.cost.魔力掌控;
import com.v2t.puellamagi.foundation.energy.能量预算;
import com.v2t.puellamagi.foundation.energy.转换效率;
import com.mojang.serialization.Codec;
import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.foundation.physics.弹性碰撞;
import com.v2t.puellamagi.foundation.rope.绳材;
import java.util.List;
import java.math.BigDecimal;

/** 只存相对调整量。零刻度始终继承所在服务器的基础物性。 */
public record 丝线参数(List<Integer> 刻度) {
    public enum 项 {
        并股("strands"), 强度("strength"), 延展("ductility"), 刚度("stiffness"),
        耗散("loss"), 摩擦("friction"), 线密度("density");
        public final String key;
        final String 通道;
        项(String key) {
            this.key = "thread.design." + key;
            this.通道 = "weave/" + key;
        }
        public String 单位() { return this==并股 ? "" : this==耗散 ? "%" : "×"; }

        double 最小值() {
            return switch (this) {
                case 并股 -> 1;
                case 摩擦, 耗散 -> 0;
                default -> 最小倍率;
            };
        }

        // 编解码只验证存储边界。当前角色的可调范围由丝线预算推导，不能拿它过滤旧存档。
        boolean 可存储(int offset) {
            return switch (this) {
                case 并股 -> offset >= 0 && offset < 最大股数;
                case 耗散 -> offset >= -10000 && offset <= 10000;
                default -> offset >= Math.round(最小值()*100)-100 && offset <= 最大倍率刻度-100;
            };
        }
    }

    static final int 最小倍率刻度 = 10;
    static final double 最小倍率 = 最小倍率刻度 / 100.0;
    // 单股、单段、单位基础出力，另一项取下界时，所有合法服端配置能表达的最大规模。
    static final int 最大倍率刻度 = Math.toIntExact(
            com.v2t.puellamagi.core.config.通用资源配置.最大可配置出力 * 10000L / 最小倍率刻度);
    static final int 最大股数 = 最大倍率刻度 / 最小倍率刻度;

    /** 保存相对默认值的整数偏移。倍率精确到百分之一，耗散精确到百分之一个百分点。 */
    public record 范围(double 最小,double 最大,double 默认值,double 步长) {
        /** 输入中的数可以超过本次预算，保留原值供玩家调整其他项，绝不静默截短。 */
        public java.util.OptionalInt 解析(项 key,String s) {
            if (s.isBlank() || s.length()>16 || s.indexOf('e')>=0 || s.indexOf('E')>=0)
                return java.util.OptionalInt.empty();
            try {
                var n = new BigDecimal(s);
                int places = 步长==1 ? 0 : 2;
                if (n.scale() <= places && n.doubleValue()>=最小) {
                    int offset = n.subtract(BigDecimal.valueOf(默认值)).movePointRight(places).intValueExact();
                    if (key.可存储(offset)) return java.util.OptionalInt.of(offset);
                }
            } catch (NumberFormatException | ArithmeticException ignored) {}
            return java.util.OptionalInt.empty();
        }
        public boolean 包含(int offset) {
            int scale = 步长==1 ? 1 : 100;
            return offset >= Math.round((最小-默认值)*scale) && offset <= Math.round((最大-默认值)*scale);
        }
        public String 区间() {
            return BigDecimal.valueOf(最小).stripTrailingZeros().toPlainString()+" – "
                    +BigDecimal.valueOf(最大).stripTrailingZeros().toPlainString();
        }
        public String 显示(int n) {
            double value = 默认值 + n/(步长==1 ? 1 : 100.0);
            return BigDecimal.valueOf(value).setScale(2,java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
        }
    }
    public static final 丝线参数 默认 = new 丝线参数(java.util.Collections.nCopies(项.values().length,0));
    // 旧档是七个相对刻度。原韧性刻度保留为延展倍率，回弹速度偏移仅在读取旧档时换算一次。
    public static final Codec<丝线参数> CODEC = Codec.either(
            Codec.INT.listOf().fieldOf("strain").codec(), Codec.INT.listOf())
            .xmap(v -> v.map(丝线参数::new,old -> 迁移(old,心之种配置.轻载恢复系数.get())),
                    v -> com.mojang.datafixers.util.Either.left(v.刻度));

    static 丝线参数 迁移(List<Integer> old,double base) {
        var profile = new 丝线参数(old);
        double rebound = Math.clamp(base+profile.值(项.耗散)/10000.0,0,恢复上限(base));
        return profile.修改(项.耗散,损耗刻度(rebound)-损耗刻度(base));
    }

    public 丝线参数 {
        刻度 = List.copyOf(刻度);
        if (刻度.size()!=项.values().length) throw new IllegalArgumentException("Invalid profile");
        for (var key : 项.values()) {
            int n = 刻度.get(key.ordinal());
            if (!key.可存储(n)) throw new IllegalArgumentException("Invalid thread setting");
        }
    }

    public int 值(项 key) { return 刻度.get(key.ordinal()); }
    public 丝线参数 修改(项 key,int value) {
        var copy = new java.util.ArrayList<>(刻度);
        copy.set(key.ordinal(),value);
        return new 丝线参数(copy);
    }
    public int 股数() { return 1+值(项.并股); }
    int 倍率刻度(项 key) { return 100 + 值(key); }
    double 倍率(项 key) { return 倍率刻度(key)/100.0; }
    static double 恢复上限(double base) { return 1-(1-base)*(1-base); }
    static int 损耗刻度(double rebound) { return (int)Math.round((1-rebound*rebound)*10000); }

    double 恢复(double base) {
        if (值(项.耗散)==0) return base;
        int loss = Math.clamp(损耗刻度(base)+值(项.耗散),0,10000);
        return Math.min(恢复上限(base),Math.sqrt(1-loss/10000.0));
    }

    // 同一份魔力可以集中在少数强线上，也可以分散铺开。强度和延展分别计入塑形成本，互不放大实际极限拉力。
    long 消耗万分比() { return (long)倍率刻度(项.强度)*倍率刻度(项.延展); }

    线材 生成(线材.注入 input) {
        int strands = input.股数()+股数()-1;
        var power = new 线材.注入(strands,input.投入());
        var section = power.截面(心之种配置.丝线强度.get()*倍率(项.强度),
                心之种配置.强化增幅.get(),心之种配置.屈服比例.get(),心之种配置.永久延展率.get()*倍率(项.延展));
        var rope = new 绳材(section,心之种配置.丝线半径.get(),心之种配置.线弹性模量.get()*倍率(项.刚度),
                心之种配置.单股线密度.get()*倍率(项.线密度),心之种配置.绕线摩擦.get()*倍率(项.摩擦),
                new 弹性碰撞(恢复(心之种配置.轻载恢复系数.get())));
        return new 线材(power,rope,this);
    }

    public 转换效率.运用<绳材> 预览(int 档位, 转换效率 效率, 修习记录 成长) {
        var 材料 = 生成(new 线材.注入(1,档位));
        var 需求 = 材料.需求(成长);
        return 魔力掌控.织命计量(效率, 成长)
                .试算(材料.物性(), 需求);
    }
}
