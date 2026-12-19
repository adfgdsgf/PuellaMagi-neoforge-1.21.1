package com.v2t.puellamagi.client.heartseed.workspace;

import com.v2t.puellamagi.foundation.client.surface.操作表面;
import com.v2t.puellamagi.core.network.packets.c2s.光幕编辑包;
import com.v2t.puellamagi.foundation.client.surface.光幕;
import com.v2t.puellamagi.foundation.client.surface.光幕组;
import com.v2t.puellamagi.foundation.client.surface.光幕组.落点;
import com.v2t.puellamagi.foundation.client.surface.幕间指针;
import com.v2t.puellamagi.foundation.network.网络工具;
import com.v2t.puellamagi.system.heartseed.workspace.*;
import com.v2t.puellamagi.system.heartseed.workspace.试样操纵.动作;
import net.minecraft.Util;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;
import java.util.*;
import static java.lang.Math.*;
import static com.v2t.puellamagi.client.heartseed.workspace.工坊幕.*;

final class 工坊操纵 {
    enum 手势 { 移动,塑形,描绘,切分,移幕,转身,推拉 }
    private 局部笔触 笔触;
    private double 推量;

    boolean 推拉中() {return 使用==手势.推拉;}
    double 聚散程度() {return 推量;}
    落点<工坊幕> 笔尖() {return 推拉中()?各幕.起手():悬停;}

    private final 空间操纵 通道;
    final 幕间指针 指针=new 幕间指针();
    手势 使用;
    private 光幕组<工坊幕> 各幕;
    private 雾团操作 雾;
    private 光幕作品 当前,原稿,预览;
    final 雾团画笔 笔=new 雾团画笔();
    private final List<魔力分布.笔点> 轨迹=new ArrayList<>();
    private Vec3 上次涂抹;
    private long 会话,下次预览;
    private boolean 已预览,转头,已拖动;
    private 光幕作品 上次预览;
    private int 持键=-1,选组;
    private double 起横,起纵;
    int 拿起=-1,指向=-1;
    Runnable 按钮;
    enum 书页 { 创作, 作品, 操作 }
    private 书页 页=书页.创作;
    boolean 在页(书页 哪页) {return 页==哪页;}
    boolean 翻开() {return 页!=书页.创作;}
    void 翻至(书页 哪页) {页=哪页;待删=0;}
    int 待删;
    long 确认至;
    落点<工坊幕> 悬停;
    光幕.光标射线 射线;

    工坊操纵(空间操纵 通道) {this.通道=通道;}

    void 更新(魔力试样 样,光幕组<工坊幕> 各幕,Map<工坊幕,操作表面> 表面,光幕.光标射线 射线) {
        if(this.各幕!=各幕) {
            取消();
            this.各幕=各幕;
            雾=new 雾团操作(表面,笔);
            会话=样.起始();
        }
        当前=样.构图().光幕().orElseThrow();
        if(使用==null) {
            var 点=当前.雾().各份();
            选组=选组<点.size()?点.get(选组).组():0;
        }
        this.射线=射线;
        悬停=各幕.命中(射线);
        按钮=null;
        指向=翻开() && 悬停!=null && 悬停.名()==塑造?-1:雾.选取(当前.雾(),悬停,-1);
        if(使用==null) return;
        预览=试算();
        if(预览!=null && 使用!=手势.切分 && Util.getMillis()>=下次预览
                && !预览.equals(原稿) && !预览.equals(上次预览) && 预览.有效()) {
            传递(预览,false);
            已预览=true;
            上次预览=预览;
            下次预览=Util.getMillis()+175;
        }
    }

    光幕作品 显示(光幕作品 稿) {
        return 使用==null?稿:预览==null || 使用==手势.切分?原稿:预览;
    }

    boolean 悬空() { return 拿起>=0 && (使用==手势.移动 || 使用==手势.塑形) && 预览==null; }
    Vec3 持起(Vec3 p) {
        return 各幕.携带(射线,p);
    }
    Vec3 分雾(工坊幕 幕,Vec3 点) {
        if(使用!=手势.切分 || 悬停==null || 悬停.名()!=幕 || 各幕.起手().名()!=幕) return 点;
        var 差=悬停.点().subtract(刀起());
        if(差.lengthSqr()<1) return 点;
        var 近=刀起().add(差.scale(clamp(点.subtract(刀起()).dot(差)/差.lengthSqr(),0,1)));
        var 法线=new Vec3(-差.y,差.x,0).normalize();
        double 侧=点.subtract(近).dot(法线);
        return 点.add(法线.scale(copySign(9*exp(-近.distanceToSqr(点)/215),侧)));
    }
    工坊幕 刀面() {return 各幕.起手().名();}
    Vec3 刀起() { return 各幕.起手().点(); }
    private void 传递(光幕作品 稿,boolean 落定) {
        var 参照=原稿==null?当前:原稿;
        网络工具.发送到服务端(new 光幕编辑包(会话,落定,Optional.ofNullable(稿).map(图->图.相对(参照))));
    }

    void 发送(动作 动,int 号) {
        通道.发送(动,号);
        待删=0;
        if (动==动作.新建 || 动==动作.载入 || 动==动作.召回) {
            翻至(书页.创作);
            选组=0;
        }
    }

    void 取消() {
        if(已预览) 传递(null,false);
        结束();
        转头=false;
        指针.桌面模式(false);
        按钮=null;
        悬停=null;
        指向=-1;
        待删=0;
    }

    private void 结束() {
        if(各幕!=null) 各幕.结束();
        使用=null;
        笔触=null;
        推量=0;
        预览=原稿=null;
        轨迹.clear();
        拿起=-1;
        持键=-1;
        已预览=false;
        已拖动=false;
        上次预览=null;
    }
    void 清空() {
        已预览=false;
        取消();
        各幕=null;
        指针.复位();
        翻至(书页.创作);
        选组=0;
    }

    boolean 使用指针() {return !转头;}

    /** 握中心移动整团，牵外缘改变局部。只有抓住时才锁定，越过别的目标不会换手。 */
    boolean 抓住整体() {
        if(指向<0 || 悬停==null) return false;
        var 图=当前.雾();
        var 中=雾.幕点(悬停.名(),图.形心(指向));
        double 径=max(4,(图.各份().get(指向).定形()?10:24)*sqrt(图.占比(指向)));
        return hypot(悬停.点().x-中.x,悬停.点().y-中.y)<=径;
    }

    private void 按下(int 键) {
        if(使用!=null) { 取消();return; }
        boolean 右=键==GLFW.GLFW_MOUSE_BUTTON_RIGHT;
        if(键==GLFW.GLFW_MOUSE_BUTTON_LEFT && 按钮!=null) {按钮.run();return;}
        if(悬停==null) {
            转头=右;
            if(右) 指针.桌面模式(false);
            return;
        }
        var 幕=悬停.名();
        if(翻开() && 幕==塑造) {
            if(右) 翻至(书页.创作);
            if(右 || 悬停.点().y>=-79) return;
        }
        手势 计划;
        if(键==GLFW.GLFW_MOUSE_BUTTON_MIDDLE) 计划=手势.推拉;
        else if(右) {
            计划=手势.切分;
        } else if(悬停.点().y<-79) 计划=手势.移幕;
        else if(幕==对象 && 悬停.点().y>=79) 计划=手势.转身;
        else if(!雾团操作.内容(悬停)) return;
        else if(指向>=0) 计划=抓住整体()?手势.移动:手势.塑形;
        else if(!雾.可落笔(悬停)) 计划=手势.转身;
        else {
            var 各份=当前.雾().各份();
            if(各份.get(选组).所属()!=幕.区域) {
                var 首=各份.stream().filter(v->v.所属()==幕.区域).findFirst();
                if(首.isEmpty()) return;
                选组=首.get().组();
            }
            计划=手势.描绘;
        }
        if(!各幕.开始(悬停)) return;
        使用=计划;
        持键=键;
        起横=指针.横(); 起纵=指针.纵();
        原稿=预览=当前;
        if(指向>=0) 选组=指向;
        拿起=使用==手势.描绘?选组:指向;
        if(使用==手势.描绘) 轨迹.add(笔.记录(悬停.点()));
        if(推拉中()) 锁定笔尖();
        上次涂抹=悬停.点();
        下次预览=0;
    }

    private void 锁定笔尖() {
        var 起=各幕.起手();
        笔触=雾.落笔(原稿.雾(),拿起,起.名());
        笔触.扫过(起.点(),起.点());
    }

    /** 按下锁定位置，位移连续指定同一笔触的强弱。回到原高时精确返回原稿。 */
    private 光幕作品 推拉(double 纵移) {
        double 新量=abs(纵移)<.002?0:-纵移*各幕.起手().幕().半高()/魔力分布.扩散半径;
        if(新量==推量) return 预览;
        推量=新量;
        return 新量==0?原稿:原稿.加工(笔触.聚散(新量));
    }

    private 光幕作品 试算() {
        var 起=各幕.起手();
        var 幕=起.名();
        var 分布=原稿.雾();
        double dx=指针.横()-起横,dy=指针.纵()-起纵;
        if(使用==手势.转身) {
            var 面=起.幕().面();
            var 终=面.相交(射线);
            if(终==null) return 预览;
            var 差=终.点().subtract(起.点());
            return 原稿.转动(原稿.视角().拖动(差.x,差.y,起.幕().半高()*4));
        }
        if(使用==手势.移幕) return 幕.摆放(原稿,各幕.移幕(幕.位置(原稿),射线));
        已拖动|=hypot(dx,dy)>=.002;
        if(推拉中()) return 推拉(dy);
        if(!已拖动) return 原稿;
        if(使用==手势.移动 || 使用==手势.塑形 && (悬停==null || 悬停.名()!=幕)) {
            if(使用==手势.塑形) 上次涂抹=起.点();
            if(翻开() && 悬停!=null && 悬停.名()==塑造) return null;
            var 新=雾.搬动(分布,拿起,起,悬停);
            if(新==null) return null;
            int 目标=雾.选取(分布,悬停,拿起);
            if(目标>=0 && 新.形心(目标).distanceTo(新.形心(拿起))<9)
                新=新.合流(拿起,目标);
            return 原稿.加工(新);
        }
        if(!雾团操作.内容(悬停) || 悬停.名()!=幕) {
            if(使用!=手势.描绘) return null;
            上次涂抹=null;
            return 预览;
        }
        var 终=悬停.点();
        return switch(使用) {
            case 塑形 -> {
                // 连续拖抹。增量沿弧长细分，快速划过时同样会带动途中的雾。
                var 上=上次涂抹;
                if(终.distanceToSqr(上)<.12) yield 预览;
                var 现=预览==null?分布:预览.雾();
                int n=max(1,(int)ceil(上.distanceTo(终)/笔.步长()));
                for(int i=0;i<n;i++)
                    现=雾.揉捏(现,拿起,幕,上.lerp(终,i/(double)n),上.lerp(终,(i+1d)/n));
                上次涂抹=终;
                yield 原稿.加工(现);
            }
            case 描绘 -> {
                if(雾.可续绘(分布,拿起,幕)) {
                    var 上=上次涂抹==null?终:上次涂抹;
                    if(上次涂抹!=null && 上.distanceToSqr(终)<.12) yield 预览;
                    上次涂抹=终;
                    yield 原稿.加工(雾.续绘(预览.雾(),拿起,幕,上,终));
                }
                if(雾.可落笔(悬停) && 终.distanceToSqr(轨迹.getLast().点())>1) 轨迹.add(笔.记录(终));
                if(轨迹.size()>=1024) for(int i=1;i<轨迹.size();i++) 轨迹.remove(i);
                if(轨迹.size()<2 || 轨迹.stream().allMatch(p->p.点().distanceToSqr(起.点())<4)) yield 原稿;
                yield 原稿.加工(雾.描绘(分布,拿起,幕,轨迹));
            }
            case 切分 -> 原稿.加工(雾.切开(分布,幕,起.点(),终));
            default -> throw new IllegalStateException();
        };
    }

    /** 同一个左键手势，松手前没有拖动才点涂。允许从已有覆盖上补画，不移走整团。 */
    private boolean 可点涂() {
        if(已拖动 || 拿起<0 || 持键!=GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;
        var 起=各幕.起手();
        return 雾团操作.内容(起) && 雾.可续绘(原稿.雾(),拿起,起.名());
    }

    private void 召回() {
        取消();
        发送(动作.召回,0);
        指针.复位();
    }

    boolean 按键(int 键,int 状态) {
        if(键<0 || 键>2) return false;
        if(状态==GLFW.GLFW_RELEASE) {
            if(键==GLFW.GLFW_MOUSE_BUTTON_RIGHT) 转头=false;
            if(使用!=null && 持键==键) {
                if(推拉中() && !已拖动) {召回();return true;}
                if(可点涂()) {
                    var 起=各幕.起手();
                    预览=原稿.加工(雾.续绘(原稿.雾(),拿起,起.名(),起.点(),起.点()));
                    预显至=Util.getMillis()+450;
                }
                if(预览!=null && 预览.有效() && !原稿.equals(预览)) {
                    传递(预览,true);
                    if(拿起>=0) 选组=预览.雾().各份().get(拿起).组();
                } else if(已预览) 传递(null,false);
                结束();
            }
        } else if(状态==GLFW.GLFW_PRESS) {
            if(键==GLFW.GLFW_MOUSE_BUTTON_MIDDLE && (指向<0 || 使用!=null || 翻开())) 召回();
            else 按下(键);
        }
        return true;
    }

    private long 预显至;
    boolean 显示笔尖() {
        if(推拉中()) return true;
        if(!雾团操作.内容(悬停) || 翻开() && 悬停.名()==塑造) return false;
        if(使用!=null) return (可点涂() || 使用==手势.描绘 || 使用==手势.塑形) && 各幕.起手().名()==悬停.名();
        return Util.getMillis()<预显至;
    }

    void 滚动(double 刻度,boolean 缩放) {
        if(!Double.isFinite(刻度) || 刻度==0) return;
        if(推拉中()) {
            笔.调整(刻度);
            锁定笔尖();
            预览=原稿.加工(笔触.聚散(推量));
            已拖动=true;
            return;
        }
        if(悬停==null) return;
        boolean 作画=使用==手势.塑形 || 使用==手势.描绘;
        if(使用!=null && (!作画 || 各幕.起手().名()!=悬停.名())) return;
        int 步=刻度>0?1:-1;
        if(翻开() && 悬停.名()==塑造) {
            if(在页(书页.作品)) 发送(动作.翻页,-步);
            return;
        }
        var 幕=悬停.名();
        if(作画 || !缩放 && 雾团操作.内容(悬停)) {
            笔.调整(刻度);
            预显至=Util.getMillis()+950;
            return;
        }
        double 倍=exp(步*.086);
        var 位=幕.位置(当前);
        var 新=指向>=0?当前.加工(雾.调整(当前.雾(),指向,幕,倍)):
                幕.摆放(当前,悬停.点().y<-79?位.推拉(1/倍):位.缩放(倍));
        if(新.有效() && !新.equals(当前)) 传递(新,true);
    }
}
