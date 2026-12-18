package com.v2t.puellamagi.foundation.energy;

/** 用有理数表示串联效率。净需求反推投入，给定投入正推可用量。仅在分配整数额度时进位。 */
public record 转换效率(int 有效份, int 总份) {
    public static final 转换效率 无损 = new 转换效率(1,1);

    public 转换效率 {
        if (有效份 <= 0 || 总份 < 有效份) throw new IllegalArgumentException("Invalid efficiency");
    }

    public 能量预算 可用(能量预算 input) {
        return new 能量预算(input.总量() * 有效份 / 总份, input.出力() * 有效份 / 总份);
    }

    public double 所需总量(double net) {
        if (!Double.isFinite(net) || net < 0) throw new IllegalArgumentException("Invalid energy demand");
        return 有效份 == 总份 ? net : net * 总份 / 有效份;
    }

    public int 所需出力(double net) {
        return (int)Math.ceil(所需总量(net));
    }

    /** 性质归调用方定义，例如已凝成的绳材。损耗与额度的整数进位分开。 */
    public <T> 运用<T> 试算(T nature, 能量预算 net) {
        return new 运用<>(nature,net,this);
    }

    /** 有效作用随可用出力连续变化，只有分配表的预留额度取整。 */
    public record 供给(double 比例, int 占用, float 消耗) {}

    public record 运用<T>(T 性质, 能量预算 有效, 转换效率 效率) {
        public int 占用() { return 效率.所需出力(有效.出力()); }
        public float 消耗() { return (float)效率.所需总量(有效.总量()); }
        public 能量预算 投入() {
            return new 能量预算(效率.所需总量(有效.总量()),效率.所需总量(有效.出力()));
        }
        public 供给 按余量供给(int 空余出力) {
            var 所需 = 投入();
            int 余量 = Math.max(0, 空余出力);
            if (所需.出力() <= 余量) return new 供给(1, 占用(), 消耗());
            double 比例 = 余量 / 所需.出力();
            return new 供给(比例, 余量, (float)(所需.总量() * 比例));
        }

        /** 连续可分的作用可再受余额限制。付费和预留按同一份实际比例换算。 */
        public 供给 按余量供给(int 空余出力, float 可用总量) {
            var 限流 = 按余量供给(空余出力);
            if (限流.消耗() <= 可用总量) return 限流;
            if (!(可用总量 > 0)) return new 供给(0, 0, 0);
            var 所需 = 投入();
            double 比例 = 可用总量 / 所需.总量();
            // 余额按 float 存储，恰好够整数出力时，不让换算尾差再多占一单位。
            int 整额 = (int)(所需.出力() * 比例);
            if (整额 > 0) {
                var 整份 = 按余量供给(整额);
                if (整份.消耗() == 可用总量) return 整份;
            }
            int 额度 = Math.min(限流.占用(), (int)Math.ceil(所需.出力() * 比例));
            return new 供给(比例, 额度, 可用总量);
        }

        public 能量预算 损耗() {
            var input = 投入();
            return new 能量预算(input.总量()-有效.总量(),input.出力()-有效.出力());
        }
    }
}
