package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.foundation.client.render.渲染工具;
import com.v2t.puellamagi.foundation.client.ui.GUI按钮;
import com.v2t.puellamagi.foundation.data.资源工具;
import com.v2t.puellamagi.system.heartseed.flow.星纹;
import com.v2t.puellamagi.system.heartseed.flow.魔力构型;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import static com.v2t.puellamagi.client.heartseed.画板图元.*;
import static com.v2t.puellamagi.system.heartseed.flow.魔力构型.*;

/** 坐标转换、命中与绘制共享同一块画布。 */
final class 星图绘制 {
    private final int 左, 上, 宽, 高;
    private final 星图曲线 曲线 = new 星图曲线();

    record 指向(int 格,int 源,int 到) {
        static final 指向 空 = new 指向(-1,-1,-1);
        boolean 在线上() { return 源>=0; }
        魔力构型 删除(魔力构型 图) {
            if (在线上()) return 图.断开(源,到);
            return 格>=0 ? 图.移除(格) : 图;
        }
    }
    private double 倍率 = 1, 偏横, 偏纵;

    星图绘制(int 左,int 上,int 宽,int 高) {
        this.左 = 左;
        this.上 = 上;
        this.宽 = 宽;
        this.高 = 高;
    }

    int 左() { return 左; }

    void 平移(double dx,double dy) {
        偏横 = Math.clamp(偏横+dx,宽*(1-倍率),0);
        偏纵 = Math.clamp(偏纵+dy,高*(1-倍率),0);
    }

    void 缩放(double x,double y,double 滚动) {
        double 原 = 倍率;
        倍率 = Math.clamp(原*Math.pow(1.2,滚动),1,2.5);
        平移((x-左-偏横)*(1-倍率/原),(y-上-偏纵)*(1-倍率/原));
    }

    private int 图左() { return 左+(int)Math.round(偏横); }
    private int 图上() { return 上+(int)Math.round(偏纵); }
    private int 图宽() { return (int)Math.round(宽*倍率); }
    private int 图高() { return (int)Math.round(高*倍率); }

    private static final ResourceLocation 底图 = 资源工具.GUI纹理("heart_seed/astral_sky");
    private static final ResourceLocation 纹章 = 资源工具.GUI纹理("heart_seed/astral_seals");
    private static final int 端距 = 16, 端半径 = 5, 横留白 = 端距+端半径;

    boolean 在内(int x, int y) { return GUI按钮.命中检测(x,y,左,上,宽,高); }
    private int 横(int 格) { return 图左()+横留白+Math.round((格%横向)*(图宽()-2f*横留白)/(横向-1)); }
    private int 纵(int 格) { return 图上()+13+Math.round((格/横向)*(图高()-36f)/(纵向-1)); }

    int 落位(魔力构型 图, int x, int y, int 原位) {
        if (!在内(x,y)) return -1;
        int 列 = Math.clamp(Math.round((x-图左()-横留白)*(横向-1)/(图宽()-2*横留白)),0,横向-1);
        int 行 = Math.clamp(Math.round((y-图上()-13f)*(纵向-1)/(图高()-36)),0,纵向-1);
        int 格 = 行*横向+列;
        for (var 点 : 图.星图())
            if (点.格()!=原位 && Math.abs(横(点.格())-横(格))<2*横留白 && Math.abs(纵(点.格())-纵(格))<30) return -1;
        return 格;
    }

    指向 选取(魔力构型 图,int x,int y) {
        if (!在内(x,y)) return 指向.空;
        int 格=命中(图,x,y);
        if (格>=0 && 接口(图.取(格),x,y)==0) return new 指向(格,-1,-1);
        double 最近=4*4;
        指向 结果=指向.空;
        for (var 点 : 图.星图()) {
            for (int 源 : 点.来路()) {
                曲线.采样(横(源)+端距,纵(源),横(点.格())-端距,纵(点.格()),上+高/2);
                double 距离=曲线.距离平方(x,y);
                // 交叉时选最近的一条，等距离取绘制在上面的那条。
                if (距离<=最近) {
                    结果=new 指向(-1,源,点.格());
                    最近=距离;
                }
            }
        }
        return 结果;
    }

    int 命中(魔力构型 图, int x, int y) {
        if (!在内(x,y)) return -1;
        // 旧图或缩小时端点可能靠近别的圆章，圆章本体与标签拥有移动优先权。
        for (var 点 : 图.星图()) {
            int dx=x-横(点.格()),dy=y-纵(点.格());
            if (dx*dx+dy*dy<=121 || Math.abs(dx)<=12 && dy>=10 && dy<=20) return 点.格();
        }
        for (var 点 : 图.星图()) if (接口(点,x,y)!=0) return 点.格();
        return -1;
    }

    int 接口(星 点,int x,int y) {
        int dx=x-横(点.格()),dy=y-纵(点.格());
        int 边距=Math.abs(dx)-端距;
        if (Math.abs(dx)<=11 || 边距*边距+dy*dy>端半径*端半径) return 0;
        if (点.纹().有出口() && dx>0) return 1;
        if (点.纹().有入口() && dx<0) return -1;
        return 0;
    }

    int 移位横(int 格,int 位移) { return 横(格)+位移; }
    int 移位纵(int 格,int 位移) { return 纵(格)+位移; }

    static String 数字文本(double 值) {
        return java.math.BigDecimal.valueOf(值).stripTrailingZeros().toPlainString();
    }

    static int 色(星纹 纹) {
        return switch (纹.类) {
            case 取向 -> 蓝;
            case 变化 -> 0xffe0baff;
            case 条件 -> 0xffffb4da;
            case 数值 -> 0xff9bfde0;
            case 施力 -> 金;
        };
    }

    static void 印章(GuiGraphics g, 星纹 纹, int x, int y, int 直径, boolean 亮起) {
        int i = 纹.图标, d = 直径 + (亮起 ? 4 : 0);
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        g.blit(纹章,x-d/2,y-d/2,d,d,(float)(i%3),(float)(i/3),1,1,3,8);
        com.mojang.blaze3d.systems.RenderSystem.disableBlend();
        if (纹 == 星纹.波向) {
            // 图集最后一格是留空的印框。沿用画板本身的菱形与弧线，跟随印面缩放。
            int 色 = 色(纹);
            菱形(g, x, y, Math.max(1, d / 17), 色);
            for (int 侧 = 0; 侧 < 2; 侧++) {
                double 中 = 侧 * Math.PI;
                for (int 层 = 2; 层 <= 3; 层++) {
                    int 径 = Math.max(2, d * 层 / 14);
                    弧(g, x, y, 径, 径, 中 - .84, 中 + .84, 色);
                }
            }
        }
        if (亮起) {
            弧(g,x,y,d*2/5,d*2/5,0,Math.TAU,亮);
            菱形(g,x,y-d*2/5,2,亮);
        }
    }

    void 绘制(GuiGraphics g, Font 字, 魔力构型 图, 指向 指针, int 起点, boolean 反接, int 移位, 星纹 手中, int mx, int my) {
        渲染工具.局部裁剪(g,左,上,左+宽,上+高);
        g.blit(底图,图左(),图上(),图宽(),图高(),0f,0f,1,1,1,1);
        int 悬停=指针.格();
        int 预览 = 落位(图,mx,my,移位);
        double 相 = Util.getMillis()%1400 / 1400d;
        try (var 缎 = new 星图连缎(g,上+高/2,曲线)) {
            for (var 星 : 图.星图()) {
                int 到 = 星.格(), 终 = 到==移位 && 预览>=0 ? 预览 : 到;
                for (int 源 : 星.来路()) {
                    int 始 = 源==移位 && 预览>=0 ? 预览 : 源;
                    boolean 选 = 源==指针.源() && 到==指针.到();
                    boolean 通 = 图.路().已接通(源) && 图.路().已接通(到);
                    缎.铺(横(始)+端距,纵(始),横(终)-端距,纵(终),选,通 ? 相 : -1);
                }
            }
            if (起点>=0 && 在内(mx,my) && 悬停!=起点) {
                boolean 吸附=悬停>=0 && (反接 ? 图.取(悬停).纹().有出口() : 图.取(悬停).纹().有入口());
                int 端横=吸附 ? 横(悬停)+(反接?端距:-端距) : mx;
                int 端纵=吸附 ? 纵(悬停) : my;
                if (反接) 缎.牵出(端横,端纵,横(起点)-端距,纵(起点),true,相);
                else 缎.牵出(横(起点)+端距,纵(起点),端横,端纵,false,相);
            }
        }
        for (var 星 : 图.星图()) {
            int 格 = 星.格()==移位 && 预览>=0 ? 预览 : 星.格();
            落印(g,字,格,星.纹(),图.数值(星),接口(星,mx,my),星.格()==起点 || 星.格()==悬停 || 星.格()==移位);
        }
        if (手中 != null && 预览>=0) 落印(g,字,预览,手中,手中.初值,0,true);
        g.disableScissor();
    }

    private void 落印(GuiGraphics g, Font 字, int 格, 星纹 纹, double 数,int 端,boolean 选) {
        int x=横(格), y=纵(格);
        印章(g,纹,x,y,24,选);
        if (纹.有入口()) 星图连缎.端星(g,x-端距,y,端<0);
        if (纹.有出口()) 星图连缎.端星(g,x+端距,y,端>0);
        var 名称 = switch (纹.量纲) {
            case 数字 -> Component.literal(数字文本(数));
            case 倍 -> Component.literal("×"+数字文本(数));
            case 度 -> Component.literal(数字文本(数)+"°");
            case 秒 -> Component.literal(数字文本(数)+"s");
            default -> Component.translatable("flow."+纹.getSerializedName());
        };
        var pose = g.pose();
        pose.pushPose();
        pose.translate(x,y+12,0);
        float 比例 = Math.min(1f,22f/Math.max(1,字.width(名称)));
        pose.scale(比例,比例,1);
        g.drawCenteredString(字,名称,0,0,选 ? 亮 : 色(纹));
        pose.popPose();
    }
}
