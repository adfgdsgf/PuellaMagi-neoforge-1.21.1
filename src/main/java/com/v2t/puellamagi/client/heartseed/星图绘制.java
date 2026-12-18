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
    private static final int 端距 = 11;

    boolean 在内(int x, int y) { return GUI按钮.命中检测(x,y,左,上,宽,高); }
    private int 横(int 格) { return 图左()+15+Math.round((格%横向)*(图宽()-30f)/(横向-1)); }
    private int 纵(int 格) { return 图上()+13+Math.round((格/横向)*(图高()-36f)/(纵向-1)); }

    int 落位(魔力构型 图, int x, int y, int 原位) {
        if (!在内(x,y)) return -1;
        int 列 = Math.clamp(Math.round((x-图左()-15f)*(横向-1)/(图宽()-30)),0,横向-1);
        int 行 = Math.clamp(Math.round((y-图上()-13f)*(纵向-1)/(图高()-36)),0,纵向-1);
        int 格 = 行*横向+列;
        for (var 点 : 图.星图())
            if (点.格()!=原位 && Math.abs(横(点.格())-横(格))<26 && Math.abs(纵(点.格())-纵(格))<30) return -1;
        return 格;
    }

    int 命中(魔力构型 图, int x, int y) {
        if (!在内(x,y)) return -1;
        for (var 点 : 图.星图())
            if (Math.abs(横(点.格())-x)<=13 && y>=纵(点.格())-10 && y<=纵(点.格())+20) return 点.格();
        return -1;
    }

    int 接口(星 点,int x,int y) {
        if (Math.abs(y-纵(点.格()))>6) return 0;
        if (点.纹().类 != 星纹.类别.施力 && x >= 横(点.格())+6) return 1;
        if (点.纹().类 != 星纹.类别.取向 && x <= 横(点.格())-6) return -1;
        return 0;
    }

    static int 色(星纹 纹) {
        return switch (纹.类) {
            case 取向 -> 蓝;
            case 变化 -> 0xffe0baff;
            case 施力 -> 金;
        };
    }

    static void 印章(GuiGraphics g, 星纹 纹, int x, int y, int 直径, boolean 亮起) {
        int i = 纹.ordinal(), d = 直径 + (亮起 ? 4 : 0);
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        g.blit(纹章,x-d/2,y-d/2,d,d,(float)(i%3),(float)(i/3),1,1,3,7);
        com.mojang.blaze3d.systems.RenderSystem.disableBlend();
        if (亮起) {
            弧(g,x,y,d*2/5,d*2/5,0,Math.TAU,亮);
            菱形(g,x,y-d*2/5,2,亮);
        }
    }

    void 绘制(GuiGraphics g, Font 字, 魔力构型 图, int 悬停, int 起点, boolean 反接, int 移位, 星纹 手中, int mx, int my) {
        渲染工具.局部裁剪(g,左,上,左+宽,上+高);
        g.blit(底图,图左(),图上(),图宽(),图高(),0f,0f,1,1,1,1);
        int 预览 = 落位(图,mx,my,移位);
        double 相 = Util.getMillis()%1400 / 1400d;
        try (var 缎 = new 星图连缎(g,上+高/2)) {
            for (var 星 : 图.星图()) {
                int 到 = 星.格(), 终 = 到==移位 && 预览>=0 ? 预览 : 到;
                for (int 源 : 星.来路()) {
                    int 始 = 源==移位 && 预览>=0 ? 预览 : 源;
                    boolean 选 = 源==起点 || 源==悬停 || 到==悬停;
                    boolean 通 = 图.路().已接通(源) && 图.路().已接通(到);
                    缎.铺(横(始)+端距,纵(始),横(终)-端距,纵(终),选,通 ? 相 : -1);
                }
            }
            if (起点>=0 && 在内(mx,my) && 悬停!=起点) {
                if (反接) 缎.铺(mx,my,横(起点)-端距,纵(起点),true,相);
                else 缎.铺(横(起点)+端距,纵(起点),mx,my,true,相);
            }
        }
        for (var 星 : 图.星图()) {
            int 格 = 星.格()==移位 && 预览>=0 ? 预览 : 星.格();
            落印(g,字,格,星.纹(),星.格()==起点 || 星.格()==悬停 || 星.格()==移位);
        }
        if (手中 != null && 预览>=0) 落印(g,字,预览,手中,true);
        g.disableScissor();
    }

    private void 落印(GuiGraphics g, Font 字, int 格, 星纹 纹, boolean 选) {
        int x=横(格), y=纵(格);
        印章(g,纹,x,y,24,选);
        if (纹.类 != 星纹.类别.取向) 星图连缎.端星(g,x-端距,y,选);
        if (纹.类 != 星纹.类别.施力) 星图连缎.端星(g,x+端距,y,选);
        var 名称 = Component.translatable("flow."+纹.getSerializedName());
        var pose = g.pose();
        pose.pushPose();
        pose.translate(x,y+12,0);
        float 比例 = Math.min(1f,22f/Math.max(1,字.width(名称)));
        pose.scale(比例,比例,1);
        g.drawCenteredString(字,名称,0,0,选 ? 亮 : 色(纹));
        pose.popPose();
    }
}
