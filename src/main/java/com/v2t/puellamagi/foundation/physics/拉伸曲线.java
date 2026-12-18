package com.v2t.puellamagi.foundation.physics;

/** 同一条双线性曲线的位移、力、功三种入口。所有应变以未拉伸材料长度为基准。 */
public record 拉伸曲线(受拉材料.截面 截面, double 模量) {
    public 拉伸曲线 {
        if (!(模量 > 0 && Double.isFinite(模量))) throw new IllegalArgumentException("Invalid elastic modulus");
    }

    /** 存在于实际受力物体上，不能放在共享的材料定义上。试算均为纯计算，确认后才提交。 */
    public static final class 历史 {
        private double 塑性;
        public double 永久应变() { return 塑性; }
        public void 提交(double strain) { 塑性 = Math.max(塑性,strain); }
    }

    public record 形变(double 永久应变,double 弹性伸长) {}
    public record 冲击(double 永久应变,double 塑性功) {}

    private double 极限() { return 截面.材料().延展率(); }
    private double 轴向刚度() { return 模量 * 截面.面积(); }
    private double 强化斜率() { return (截面.极限拉力()-截面.屈服拉力()) / 极限(); }
    private double 再屈服(double prior) { return 截面.屈服拉力() + 强化斜率()*prior; }

    public 形变 拉伸(double original,double span,double prior) {
        double extension = span-original;
        if (极限()==0) return new 形变(0,extension);
        double strain = extension/original;
        double plastic = Math.clamp((轴向刚度()*strain-截面.屈服拉力())/(轴向刚度()+强化斜率()),prior,极限());
        return new 形变(plastic,extension-original*plastic);
    }

    public double 储能(double original,double span,double prior) {
        double x = Math.max(0,拉伸(original,span,prior).弹性伸长());
        double k = 截面.刚度(模量,original);
        double limit = 截面.极限拉力();
        return .5*k*Math.pow(Math.min(x,limit/k),2);
    }

    /** 剩余塑性功是当前再屈服点到断裂点间力对永久伸长的积分。 */
    public double 剩余功(double length,double tension,double prior) {
        double elastic = 截面.剩余弹性功(模量,length,tension);
        if (极限()==0 || 截面.断裂(tension)) return elastic;
        return elastic + .5*(再屈服(prior)+截面.极限拉力())*(极限()-prior)*length;
    }

    public double 受力(double force,double prior) {
        if (极限()==0) return 0;
        return Math.clamp((force-截面.屈服拉力())/强化斜率(),prior,极限());
    }

    /** 先补足到再屈服点的弹性功。此后两段柔度按比例分摊新增功，只有弹性部分能返还。 */
    public 冲击 吸收(double length,double tension,double prior,double work) {
        if (极限()==0 || length<=0 || work<=0 || prior>=极限()) return new 冲击(prior,0);
        double yieldForce = 再屈服(prior);
        double threshold = (yieldForce*yieldForce-tension*tension)/(2*截面.刚度(模量,length));
        double extra = Math.min(work,剩余功(length,tension,prior))-Math.max(0,threshold);
        if (extra<=0) return new 冲击(prior,0);
        double slope = 强化斜率();
        double plastic = extra * 轴向刚度() / (轴向刚度()+slope);
        double peak = Math.sqrt(yieldForce*yieldForce + 2*slope*plastic/length);
        double next = Math.min(极限(),prior + 2*plastic/(length*(peak+yieldForce)));
        return new 冲击(next,.5*(yieldForce+再屈服(next))*(next-prior)*length);
    }
}
