package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.foundation.client.ui.自适应界面;
import com.v2t.puellamagi.system.heartseed.flow.星图册;
import com.v2t.puellamagi.system.skill.技能条目;
import com.v2t.puellamagi.foundation.client.ui.文本输入对话框;
import com.v2t.puellamagi.core.network.packets.c2s.魔力构型包;
import com.v2t.puellamagi.foundation.client.ui.GUI按钮;
import com.v2t.puellamagi.foundation.client.ui.界面外观;
import com.v2t.puellamagi.foundation.network.网络工具;
import com.v2t.puellamagi.system.heartseed.flow.星纹;
import com.v2t.puellamagi.system.heartseed.flow.魔力构型;
import com.v2t.puellamagi.system.heartseed.魔力技能;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

import static com.v2t.puellamagi.client.heartseed.画板图元.*;
import static com.v2t.puellamagi.system.heartseed.flow.魔力构型.*;

public final class 魔力构型界面 extends 自适应界面 {
    private static final 星纹[] 纹样 = 星纹.values();
    private static final int 每排 = 3;
    private final Screen 上页;
    private final ResourceLocation 编号;
    private final ArrayDeque<魔力构型> 历史 = new ArrayDeque<>();
    private 魔力构型 草稿;
    private 星纹 手中;
    private int 选中 = -1, 按下 = -1, 起横, 起纵;
    private boolean 拖入, 反接, 拖图;
    private int 接口;
    private long 错至;
    private static final int x=0, y=0, w=星图画幅.宽, h=星图画幅.高;
    private int 上, 纹宽, 纹高, 底;
    private 星图绘制 盘;

    public 魔力构型界面(Screen 上页, ResourceLocation 编号) {
        super(文案("edit"),星图画幅.宽,星图画幅.高);
        this.上页 = 上页;
        this.编号 = 编号;
    }

    private static Component 文案(String key) { return Component.translatable("flow." + key); }

    @Override protected void init() {
        super.init();
        if (草稿 == null) 草稿 = 星图册.读取(minecraft.player).构型(编号);
        上 = y + 30;
        底 = y + h - 29;
        纹宽 = Math.min(36, (w - 24) / 10);
        纹高 = (底 - 上 - 5) / Math.ceilDiv(纹样.length, 每排);
        int 左 = x + 15 + 每排 * 纹宽;
        if (盘==null) 盘 = new 星图绘制(左, 上-2, x+w-11-左, 底-上-3);
        放下();
        addRenderableWidget(重置按钮.全部(x + 13, 底, () -> 修改(默认)));
    }

    private int 纹左(int i) { return x + 12 + i % 每排 * 纹宽; }
    private int 纹上(int i) { return 上 + i / 每排 * 纹高; }
    private 星纹 纹样处(int a, int b) {
        for (int i = 0; i < 纹样.length; i++)
            if (GUI按钮.命中检测(a,b,纹左(i),纹上(i),纹宽,纹高)) return 纹样[i];
        return null;
    }

    private boolean 拖动(int mx,int my) { return 按下 >= 0 && Math.hypot(mx-起横,my-起纵) >= 3; }

    @Override protected void 绘制页面(GuiGraphics g, int mx, int my, float partial) {
        界面外观.主面板(g,0,0,版宽,版高);
        int 半 = font.width(title)/2 + 9;
        int 翼 = w/2-半-20;
        界面外观.分隔线(g,x+15,y+15,翼);
        界面外观.分隔线(g,x+w/2+半+5,y+15,翼);
        g.drawCenteredString(font,title,x+w/2,y+13,亮);
        菱形(g,x+w/2-半,y+17,2,金);
        菱形(g,x+w/2+半,y+17,2,金);
        var 悬停 = 纹样处(mx,my);
        for (int i=0; i<纹样.length; i++) {
            boolean 亮起 = 纹样[i]==悬停 || 纹样[i]==手中;
            星图绘制.印章(g,纹样[i],纹左(i)+纹宽/2,纹上(i)+纹高/2,纹高,亮起);
        }
        int 格 = 盘.命中(草稿,mx,my);
        int 移位 = 拖动(mx,my) && 接口==0 ? 按下 : -1;
        int 起点 = 接口!=0 ? 按下 : 移位 < 0 ? 选中 : -1;
        var 指针 = 空手() ? 盘.选取(草稿,mx,my) : new 星图绘制.指向(格,-1,-1);
        盘.绘制(g,font,草稿,指针,起点,接口!=0 ? 接口<0 : 反接,移位,手中,
                移位>=0 ? 盘.移位横(移位,mx-起横) : mx,移位>=0 ? 盘.移位纵(移位,my-起纵) : my);
        for (var 控件 : renderables) 控件.render(g,mx,my,partial);
        GUI按钮.绘制(g,font,x+34,底,每排*纹宽-23,17,文案("undo"),mx,my,false,!历史.isEmpty());
        if (!编号.equals(星图册.基础())) GUI按钮.绘制(g,font,x+w-166,底,48,17,文案("copy"),mx,my);
        GUI按钮.绘制(g,font,x+w-114,底,48,17,Component.translatable("gui.puellamagi.button.cancel"),mx,my);
        GUI按钮.绘制(g,font,x+w-62,底,50,17,Component.translatable("gui.puellamagi.button.save"),mx,my);
        String 状态 = Util.getMillis() < 错至 ? "invalid" : 指针.在线上() ? "unlink" : 手中 != null ? "place" : 起点 >= 0 ? "wire"
                : 魔力技能.INSTANCE.是否开启(minecraft.player) ? "next" : 草稿.星图().size() == 容量 ? "full"
                : 草稿.路().可用() ? "ready" : 草稿.星图().isEmpty() ? "idle" : "hint";
        GUI按钮.绘制标签(g,font,文案(状态),盘.左(),底,x+w-(编号.equals(星图册.基础()) ? 119 : 171)-盘.左(),17,状态.equals("invalid") ? 红 : 0xffd2c2ea);
        if (拖入 || 按下 >= 0 || 指针.在线上()) return;
        if (悬停 != null) {
            var 键 = 悬停.getSerializedName();
            setTooltipForNextRenderPass(List.of(文案(键).copy().withColor(星图绘制.色(悬停) & 0xffffff),文案(键+".tip")).stream().map(Component::getVisualOrderText).toList());
        } else if (格 >= 0 && 选中 < 0 && 手中 == null) {
            var 纹 = 草稿.取(格).纹();
            var 键 = 纹.getSerializedName();
            setTooltipForNextRenderPass(List.of(文案(键),文案(键+".tip"),
                    文案(盘.接口(草稿.取(格),mx,my)==0 ? 纹==星纹.数字 ? "edit_number" : "drag" : "connect"))
                    .stream().map(Component::getVisualOrderText).toList());
        } else if (my >= y+8 && my < 上-5 && Math.abs(mx-x-w/2) < 44)
            setTooltipForNextRenderPass(文案("hint"));
    }

    private boolean 空手() { return 手中==null && 选中<0 && 按下<0 && !拖图 && !拖入; }

    private void 放下() {
        手中 = null;
        按下 = 选中 = -1;
        拖入 = 反接 = 拖图 = false;
        接口 = 0;
        错至 = 0;
    }

    private void 修改(魔力构型 新图) {
        放下();
        if (新图 == 草稿) return;
        if (历史.size() >= 64) 历史.removeLast();
        历史.push(草稿);
        草稿 = 新图;
    }

    private void 放置(int a,int b) {
        int 位 = 盘.落位(草稿,a,b,-1);
        if (位 < 0) return;
        if (手中==星纹.数字) {
            放下();
            输入数字(位,草稿.放置(位,星纹.数字));
        } else 修改(草稿.放置(位,手中));
    }

    @Override protected boolean 点击页面(double a, double b, int button) {
        int mx=(int)Math.floor(a), my=(int)Math.floor(b), 格=盘.命中(草稿,mx,my);
        if (button == 1) {
            if (空手()) 修改(盘.选取(草稿,mx,my).删除(草稿));
            else 放下();
            return true;
        }
        if (button != 0) return false;
        if (GUI按钮.命中检测(mx,my,x+34,底,每排*纹宽-23,17)) {
            放下();
            if (!历史.isEmpty()) 草稿 = 历史.pop();
        } else if (GUI按钮.命中检测(mx,my,x+w-114,底,48,17)) onClose();
        else if (GUI按钮.命中检测(mx,my,x+w-62,底,50,17)) {
            保存(编号);
        } else if (!编号.equals(星图册.基础()) && GUI按钮.命中检测(mx,my,x+w-166,底,48,17)) {
            保存(星图册.基础());
        } else if (纹样处(mx,my) != null) {
            放下();
            if (草稿.星图().size() < 容量) {
                手中 = 纹样处(mx,my);
                拖入 = true;
            }
        } else if (盘.在内(mx,my)) {
            if (手中 != null) 放置(mx,my);
            else if (格 >= 0) {
                按下 = 格;
                起横 = mx;
                起纵 = my;
                接口 = 盘.接口(草稿.取(格),mx,my);
            } else {
                放下();
                拖图 = true;
            }
        } else return super.点击页面(mx,my,button);
        return true;
    }

    @Override protected boolean 滚动页面(double a,double b,double dx,double dy) {
        if (!盘.在内((int)Math.floor(a),(int)Math.floor(b)) || dy==0) return false;
        盘.缩放((int)Math.floor(a),(int)Math.floor(b),dy);
        return true;
    }

    @Override protected boolean 拖动页面(double a,double b,int button,double dx,double dy) {
        if (button!=0 || !拖图) return super.拖动页面(a,b,button,dx,dy);
        盘.平移(dx,dy);
        return true;
    }

    @Override protected boolean 松开页面(double a, double b, int button) {
        if (button==0 && 拖图) {
            拖图 = false;
            return true;
        }
        if (button != 0 || !拖入 && 按下 < 0) return super.松开页面((int)Math.floor(a),(int)Math.floor(b),button);
        int mx=(int)Math.floor(a), my=(int)Math.floor(b);
        if (拖入) {
            拖入 = false;
            放置(mx,my);
            return true;
        }
        int 格 = 盘.命中(草稿,mx,my);
        int 起 = 按下;
        boolean 移位 = 拖动(mx,my) && 接口==0;
        按下 = -1;
        boolean 从端 = 接口!=0;
        boolean 从左 = 接口 < 0;
        接口 = 0;
        if (移位) {
            int 位 = 盘.落位(草稿,盘.移位横(起,mx-起横),盘.移位纵(起,my-起纵),起);
            放下();
            if (位>=0 && 位!=起) 修改(草稿.移动(起,位));
        } else if (格<0 || 格==选中) 放下();
        else if (选中>=0 || 格!=起) {
            int 源=选中>=0 ? 选中 : 起;
            boolean 倒接=选中>=0 ? 反接 : 从左;
            int 从=倒接 ? 格 : 源, 到=倒接 ? 源 : 格;
            var 新图=草稿.连线(从,到);
            if (新图==草稿 && !草稿.已连接(从,到)) 错至=Util.getMillis()+1200;
            else 修改(新图);
        } else if (从端) {
            选中=起;
            反接=从左;
        } else if (草稿.取(格).纹()==星纹.数字) 输入数字(格,草稿);
        return true;
    }

    private void 输入数字(int 格,魔力构型 图) {
        double 原=图.取(格).数();
        文本输入对话框.显示(文案("number"),星图绘制.数字文本(原),10,
                s -> {
                    if (!s.matches("[+-]?(?:[0-9]+(?:[.][0-9]*)?|[.][0-9]+)")) return false;
                    double 数=Double.parseDouble(s);
                    return 数==原 || 图.写数(格,数)!=图;
                }, 文案("invalid_number"), s -> { if (s!=null) 修改(图.写数(格,Double.parseDouble(s))); });
    }

    private void 保存(ResourceLocation 目标) {
        var 名录 = 星图册.读取(minecraft.player).名册();
        int i = 名录.size()+1;
        String 默认名;
        do 默认名 = 文案("name").getString()+i++; while (名录.containsValue(默认名));
        文本输入对话框.显示(文案("save").getString(),名录.getOrDefault(目标,默认名),技能条目.名称长度,
                名 -> 技能条目.可命名(名录,目标,名), 名 -> {
                    if (名 == null) return;
                    网络工具.发送到服务端(new 魔力构型包(目标,名,Optional.of(草稿)));
                    onClose();
                });
    }

    @Override public void onClose() { minecraft.setScreen(上页); }
    @Override public boolean isPauseScreen() { return false; }
}
