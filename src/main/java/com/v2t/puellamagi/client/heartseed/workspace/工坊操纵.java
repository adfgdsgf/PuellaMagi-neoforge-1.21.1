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
    private static final double 拖动阈值=.002;
    enum 手势 { 看向,移动,塑形,描绘,整形,切分,移幕,转身,推拉,定形,解形 }
    private 工坊缩放 缩放中;
    private 魔力塑形 整形中;
    private 塑造取材 取材预览;
    private 聚散笔触 笔触;
    private double 推量,浓淡变化;

    boolean 推拉中() {return 使用==手势.推拉;}
    double 浓淡变化() {return 浓淡变化;}
    落点<工坊幕> 笔尖() {
        if(推拉中()) return 各幕.起手();
        return 悬停;
    }
    操作表面.笔圈 笔圈(落点<工坊幕> 处) {
        if(取材预览!=null && 使用==null) return 取材预览.圈();
        return 推拉中()?笔触.圈:雾.方式(处.名()).表面().取圈(处.点(),笔.半径());
    }

    private final 空间操纵 通道;
    final 幕间指针 指针=new 幕间指针();
    手势 使用;
    private 光幕组<工坊幕> 各幕;
    private 雾团操作 雾;
    private 雾团投影 投影;
    private com.v2t.puellamagi.foundation.client.surface.编辑空间.握持 握持;
    private java.util.function.Function<Vec3,魔力分布> 局部牵引;
    private 雾团操作.一笔 描绘中;
    private 光幕作品 悬浮稿;
    double 当前笔径() {
        if(使用==手势.移动) return 0;
        return 整形中==null?笔.半径():整形中.半径();
    }
    boolean 牵动(int i,魔力分布.微元 微) {
        return 拿起==微.组() && (整形中==null || 整形中.牵动(i));
    }
    boolean 操纵深度() {return 握持!=null && 握持.深度()!=null
            && (使用==手势.移动 || 使用==手势.塑形 || 使用==手势.整形 || 使用==手势.描绘);}
    private 光幕 转动面;
    boolean 悬于空间() {return 投影!=null && 投影.立体(悬停);}
    boolean 掌上() {return 投影!=null && 投影.收在手边();}
    boolean 正在旋转(工坊幕 幕) {return 使用==手势.转身 && 各幕.起手().名()==幕;}
    private 光幕作品 当前,原稿,预览;
    final 雾团画笔 笔=new 雾团画笔();
    private Vec3 上次涂抹;
    private long 会话,下次预览;
    private boolean 已预览,已拖动;
    private double 转向距离;
    boolean 查看定形() {return 定形中() || 使用==null && net.minecraft.client.gui.screens.Screen.hasShiftDown();}
    boolean 定形中() {return 使用==手势.定形 || 使用==手势.解形;}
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

    void 更新(魔力试样 样,光幕作品 稿,光幕组<工坊幕> 各幕,Map<工坊幕,操作表面> 表面,雾团投影 投影,光幕.光标射线 射线) {
        if(this.各幕!=各幕) {
            取消();
            this.各幕=各幕;
            this.投影=投影;
            雾=null;
            会话=样.起始();
        }
        if(雾==null || 雾.方式(塑造).表面()!=表面.get(塑造)) {
            if(使用!=null) 取消();
            雾=new 雾团操作(表面,笔);
        }
        当前=稿;
        if(使用==null) {
            var 点=当前.雾().各份();
            选组=选组<点.size()?点.get(选组).组():0;
        }
        this.射线=射线;
        按钮=null;
        取材预览=null;
        if(!使用指针()) {
            悬停=null;
            指向=-1;
            return;
        }
        var 分布=缩放中==null?当前.雾():缩放中.当前().雾();
        悬停=各幕.命中(射线);
        if(!翻开() && 使用!=手势.转身 && 使用!=手势.移幕) {
            悬停=投影.命中(射线,悬停,分布,选组,握持==null?null:握持.深度());
        }
        指向=翻开() && 悬停!=null && 悬停.名()==塑造?-1:雾.选取(分布,悬停,-1);
        if(使用==null) {
            if(指向>=0 && 悬于空间() && 左键预览()==手势.整形) 取材预览=雾.取材(分布,指向,悬停.名(),悬停.点());
            return;
        }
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
        if(缩放中!=null) return 缩放中.当前();
        if(使用==null || 使用==手势.看向) return 稿;
        if(预览==null && 悬浮稿!=null) return 悬浮稿;
        return 预览==null || 使用==手势.切分?原稿:预览;
    }

    boolean 悬空() { return 使用==手势.移动 && 预览==null; }
    Vec3 持起(Vec3 p) {
        return 各幕.携带(射线,雾.幕点(对象,p));
    }
    Vec3 分雾(工坊幕 幕,Vec3 点) {
        if(使用!=手势.切分 || 悬停==null || 悬停.名()!=幕 || 各幕.起手().名()!=幕) return 点;
        var 差=悬停.点().subtract(刀起()).multiply(1,1,0);
        if(差.lengthSqr()<1) return 点;
        var 近=刀起().add(差.scale(clamp(点.subtract(刀起()).dot(差)/差.lengthSqr(),0,1)));
        var 法线=new Vec3(-差.y,差.x,0).normalize();
        double 侧=点.subtract(近).dot(法线);
        return 点.add(法线.scale(copySign(9*exp(-近.subtract(点).multiply(1,1,0).lengthSqr()/215),侧)));
    }
    工坊幕 刀面() {return 各幕.起手().名();}
    Vec3 刀起() { return 各幕.起手().点(); }
    private void 传递(光幕作品 稿,boolean 落定) {
        var 参照=原稿==null?当前:原稿;
        var 编辑=Optional.ofNullable(稿).map(图->图.相对(参照));
        网络工具.发送到服务端(new 光幕编辑包(会话,落定,编辑));
    }

    void 发送(动作 动,int 号) {
        通道.发送(动,号);
        待删=0;
        if (动==动作.新建 || 动==动作.还原 || 动==动作.载入 || 动==动作.召回) {
            翻至(书页.创作);
            选组=0;
        }
    }

    void 取消() {
        if(已预览) 传递(null,false);
        结束();
        缩放中=null;
        指针.桌面模式(false);
        按钮=null;
        悬停=null;
        指向=-1;
        待删=0;
    }

    private void 结束() {
        指针.放开();
        if(各幕!=null) 各幕.结束();
        使用=null;
        笔触=null;
        推量=浓淡变化=0;
        预览=原稿=null;
        拿起=-1;
        持键=-1;
        已预览=false;
        已拖动=false;
        握持=null;
        悬浮稿=null;
        局部牵引=null;
        描绘中=null;
        整形中=null;
        取材预览=null;
        转向距离=0;
        上次预览=null;
    }
    private 魔力试样 已通知;
    void 检查回形(魔力试样 样) {
        if(样.回形().isEmpty()) {已通知=null;return;}
        boolean 暂停=查看定形() || 缩放中!=null || 使用!=null && 使用!=手势.看向 || 翻开();
        if(样.回形().get().暂停中()==暂停) 已通知=null;
        else if(已通知!=样) {
            通道.发送(暂停?动作.暂停回形:动作.继续回形);
            已通知=样;
        }
    }

    void 清空() {
        已通知=null;
        已预览=false;
        取消();
        各幕=null;
        指针.复位();
        翻至(书页.创作);
        选组=0;
    }

    boolean 使用指针() {return 使用!=手势.看向;}

    void 转向(double dx,double dy) {
        if(!使用指针()) 转向距离+=hypot(dx,dy);
    }

    手势 左键预览() {
        return 起手().判断(GLFW.GLFW_MOUSE_BUTTON_LEFT,查看定形(),net.minecraft.client.gui.screens.Screen.hasControlDown());
    }

    塑造取材 取材() {return 取材预览;}

    /** 握中心移动整团，牵外缘改变局部。只有抓住时才锁定，越过别的目标不会换手。 */
    private boolean 抓住整体() {
        if(指向<0 || 悬停==null) return false;
        var 图=缩放中==null?当前.雾():缩放中.当前().雾();
        var 中=雾.幕点(悬停.名(),图.形心(指向));
        double 径=max(4,(悬停.名()==对象?10:魔力分布.扩散半径*1.5)*sqrt(图.占比(指向)));
        return hypot(悬停.点().x-中.x,悬停.点().y-中.y)<=径;
    }

    /** 金色只表示保形。普通抓取、整团重排和聚散都不会给经过的雾染色。 */
    boolean 显示保形() {
        return !翻开() && 缩放中==null && 查看定形();
    }

    private 工坊起手 起手() {
        var 区=工坊起手.区域.空处;
        if(悬停!=null) {
            if(悬停.点().y<-79) 区=工坊起手.区域.幕顶;
            else if(悬停.点().y>=79) 区=工坊起手.区域.幕底;
            else if(悬于空间()) 区=工坊起手.区域.空间;
            else if(悬停.名()==对象 && 雾团操作.内容(悬停))
                区=雾.可落笔(悬停)?工坊起手.区域.模型:工坊起手.区域.模型旁;
        }
        return new 工坊起手(区,指向>=0,抓住整体());
    }

    private void 按下(int 键,boolean 修饰,boolean 局部) {
        if(使用!=null) return;
        完成缩放();
        if(键==GLFW.GLFW_MOUSE_BUTTON_LEFT && 按钮!=null) {按钮.run();return;}
        if(翻开() && 悬停!=null && 悬停.名()==塑造) {
            if(键==GLFW.GLFW_MOUSE_BUTTON_RIGHT) 翻至(书页.创作);
            if(键!=GLFW.GLFW_MOUSE_BUTTON_LEFT || 悬停.点().y>=-79) return;
        }
        var 计划=起手().判断(键,修饰,局部);
        if(计划==null) return;
        if(计划==手势.看向) {
            使用=计划;
            持键=键;
            指针.桌面模式(false);
            return;
        }
        var 幕=悬停.名();
        if(计划==手势.描绘) {
            var 各份=当前.雾().各份();
            if(各份.get(选组).所属()!=幕.区域) {
                var 首=各份.stream().filter(v->v.所属()==幕.区域).findFirst();
                if(首.isEmpty()) return;
                选组=首.get().组();
            }
        }
        if(!各幕.开始(悬停)) return;
        使用=计划;
        if(计划==手势.转身) {
            // 和竖直的人物光幕共用拖动尺度。桌面本身的透视压缩不放大俯仰量。
            var 面=悬停.幕().面();
            var 向=幕==塑造?投影.空间().取景():面;
            转动面=new 光幕(面.世界(悬停.点()),向.右(),向.下(),向.前(),面.单位());
        }
        持键=键;
        起横=指针.横(); 起纵=指针.纵();
        原稿=预览=当前;
        if(指向>=0) 选组=指向;
        拿起=使用==手势.描绘?选组:指向;
        var 笔尖=悬停.点();
        if(使用==手势.整形) {
            var 取=取材预览!=null?取材预览:雾.取材(原稿.雾(),拿起,幕,笔尖);
            笔尖=取.起点();
            整形中=取.起笔();
        }
        if(使用==手势.描绘) {
            描绘中=雾.起笔(原稿.雾(),拿起,幕);
            笔尖=描绘中.起点(笔尖);
        }
        if(计划!=手势.转身 && 计划!=手势.移幕) 握持=雾.方式(幕).抓取(笔尖);
        if(使用==手势.塑形 && 握持.锁定选区()) {
            局部牵引=new 局部笔触(原稿.雾(),拿起,雾.方式(幕).表面(),笔).牵起(笔尖);
        }
        if(推拉中()) {
            指针.定住();
            锁定笔尖();
        }
        上次涂抹=笔尖;
        if(定形中()) 刷过(幕,上次涂抹);
        下次预览=0;
    }

    private void 刷过(工坊幕 幕,Vec3 终) {
        var 从=上次涂抹==null?终:上次涂抹;
        var 图=雾.定形(预览.雾(),拿起,幕,从,终,使用==手势.定形);
        if(图!=预览.雾()) 预览=原稿.加工(图);
        上次涂抹=终;
    }

    private void 锁定笔尖() {
        var 起=各幕.起手();
        笔触=雾.锁定(原稿.雾(),拿起,起.名(),起.点());
    }

    /** 按下锁定位置，位移连续指定同一笔触的强弱。回到原高时精确返回原稿。 */
    private 光幕作品 推拉() {
        double 纵移=指针.纵移();
        已拖动|=hypot(指针.横移(),纵移)>=拖动阈值;
        double 新量=abs(纵移)<拖动阈值?0:-纵移*各幕.起手().幕().半高()/魔力分布.扩散半径;
        if(新量==推量) return 预览;
        推量=新量;
        return 更新聚散();
    }

    private 光幕作品 更新聚散() {
        var 图=笔触.推拉(推量);
        浓淡变化=笔触.浓淡变化(图);
        return 图==原稿.雾()?原稿:原稿.加工(图);
    }

    /** 拖动只有一个形状。超出可放置范围时仅作本地显影，不给服务器发送越界坐标。 */
    private 光幕作品 搬运空间雾(落点<工坊幕> 起) {
        if(悬停!=null && 悬停.名()==对象) {
            var 贴合=雾.搬动(原稿.雾(),拿起,起,悬停);
            if(贴合!=null) return 原稿.加工(贴合);
        }
        var 交=投影.延伸(射线,握持.深度());
        if(交==null) return null;
        var 位移=握持.平移(交.点());
        var 新=原稿.雾().重排(拿起,塑造.区域,p->p.add(位移));
        悬浮稿=原稿.加工(新);
        return 悬于空间() && 雾团操作.内容(悬停) && 新.有效()?悬浮稿:null;
    }

    private 光幕作品 试算() {
        var 起=各幕.起手();
        var 幕=起.名();
        var 分布=原稿.雾();
        double dx=指针.横()-起横,dy=指针.纵()-起纵;
        if(使用==手势.转身) {
            var 终=转动面.相交(new 光幕.光标射线(射线.眼(),射线.向(),Double.MAX_VALUE));
            if(终==null) return 预览;
            var 差=终.点();
            已拖动|=差.lengthSqr()>=4;
            if(!已拖动) return 原稿;
            return 幕.转动(原稿,幕.视角(原稿).拖动(差.x,差.y,起.幕().半高()*4));
        }
        if(使用==手势.移幕) return 幕.摆放(原稿,各幕.移幕(幕.位置(原稿),射线));
        if(推拉中()) return 推拉();
        if(定形中()) {
            if(!雾团操作.内容(悬停) || 悬停.名()!=幕) 上次涂抹=null;
            else if(上次涂抹==null || 上次涂抹.distanceToSqr(悬停.点())>.001) 刷过(幕,悬停.点());
            return 预览;
        }
        已拖动|=hypot(dx,dy)>=拖动阈值;
        if(!已拖动) return 原稿;
        if(使用==手势.移动) {
            if(幕==塑造) return 搬运空间雾(起);
            if(翻开() && 悬停!=null && 悬停.名()==塑造) return null;
            var 新=雾.搬动(分布,拿起,起,悬停);
            if(新==null) return null;
            return 原稿.加工(新);
        }
        if(!雾团操作.内容(悬停) || 悬停.名()!=幕) {
            if(使用==手势.整形) return 预览;
            if(使用!=手势.描绘 && 使用!=手势.塑形) return null;
            上次涂抹=null;
            return 预览;
        }
        var 终=悬停.点();
        return switch(使用) {
            case 塑形 -> {
                if(局部牵引!=null) yield 原稿.加工(局部牵引.apply(终));
                // 连续拖抹。增量沿弧长细分，快速划过时同样会带动途中的雾。
                var 上=上次涂抹;
                if(上==null) {上次涂抹=终;yield 预览;}
                if(终.distanceToSqr(上)<.12) yield 预览;
                var 现=预览==null?分布:预览.雾();
                int n=max(1,(int)ceil(上.distanceTo(终)/笔.步长()));
                for(int i=0;i<n;i++)
                    现=雾.揉捏(现,拿起,幕,上.lerp(终,i/(double)n),上.lerp(终,(i+1d)/n));
                上次涂抹=终;
                yield 原稿.加工(现);
            }
            case 整形 -> {
                if(!整形中.延伸(雾.方式(幕).笔尖(终))) yield 预览;
                yield 原稿.加工(整形中.结果());
            }
            case 描绘 -> {
                var 上=上次涂抹==null?终:上次涂抹;
                if(上次涂抹!=null && 上.distanceToSqr(终)<.12) yield 预览;
                上次涂抹=终;
                yield 原稿.加工(描绘中.延伸(上,终));
            }
            case 切分 -> 原稿.加工(雾.切开(分布,拿起,幕,起.点(),终));
            default -> throw new IllegalStateException();
        };
    }

    /** 同一个左键手势，松手前没有拖动才点涂。允许从已有覆盖上补画，不移走整团。 */
    private boolean 可点涂() {
        if(使用==手势.整形 || 定形中() || 已拖动 || 拿起<0 || 持键!=GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;
        var 起=各幕.起手();
        return 雾团操作.内容(起) && (使用==手势.描绘 || 雾.方式(起.名()).表面().附着());
    }

    private 光幕作品 放开后() {
        if(使用!=手势.移动 || !已拖动) return 预览;
        return 预览.加工(雾.放下(预览.雾(),拿起,悬停));
    }

    private void 召回() {
        取消();
        发送(动作.召回,0);
        指针.复位();
    }

    boolean 按键(int 键,int 状态,boolean 修饰) {
        return 按键(键,状态,修饰,net.minecraft.client.gui.screens.Screen.hasControlDown());
    }

    boolean 按键(int 键,int 状态,boolean 修饰,boolean 局部) {
        if(键<0 || 键>2) return false;
        if(状态==GLFW.GLFW_RELEASE) {
            if(使用!=null && 持键==键) {
                if(使用==手势.看向) {
                    boolean 点按=键==GLFW.GLFW_MOUSE_BUTTON_MIDDLE && 转向距离<2;
                    if(点按) 召回(); else 结束();
                    return true;
                }
                if(正在旋转(塑造) && !已拖动 && 各幕.起手().点().y>=79) {
                    结束();
                    发送(动作.收放投影,0);
                    return true;
                }
                if(推拉中()) {
                    预览=推拉();
                    if(!已拖动) {召回();return true;}
                }
                if(可点涂()) {
                    var 起=各幕.起手();
                    var 画=描绘中!=null?描绘中:雾.起笔(原稿.雾(),拿起,起.名());
                    var 点=描绘中!=null?画.起点(起.点()):起.点();
                    预览=原稿.加工(画.延伸(点,点));
                    预显至=Util.getMillis()+450;
                }
                if(预览!=null && !原稿.equals(预览)) 预览=放开后();
                if(预览!=null && 预览.有效() && !原稿.equals(预览)) {
                    传递(预览,true);
                    if(拿起>=0) 选组=预览.雾().各份().get(拿起).组();
                } else if(已预览) 传递(null,false);
                结束();
            }
        } else if(状态==GLFW.GLFW_PRESS) {
            按下(键,修饰,局部);
        }
        return true;
    }

    private long 预显至;
    boolean 显示笔尖() {
        if(推拉中()) return true;
        if(!使用指针() || 翻开() && (悬停==null || 悬停.名()==塑造)) return false;
        if(悬停==null) return 使用==null && 射线!=null && 投影!=null && (Util.getMillis()<预显至 || 查看定形());
        if(!雾团操作.内容(悬停)) return false;
        if(使用!=null) return (定形中() || 可点涂() || 使用==手势.描绘 || 使用==手势.塑形) && 各幕.起手().名()==悬停.名();
        return Util.getMillis()<预显至 || 悬停.名()==塑造 && 查看定形()
                || 取材预览!=null && !取材预览.整团() && !取材预览.接画();
    }

    void 完成缩放() {
        if(缩放中==null) return;
        var 终=缩放中.当前();
        缩放中=null;
        if(!终.equals(当前)) {
            传递(终,true);
            当前=终;
        }
    }

    private void 调笔(double 刻度) {
        if(使用==null && 取材预览!=null) 笔.调整(刻度,取材预览.半径());
        else 笔.调整(刻度);
        取材预览=null;
        预显至=Util.getMillis()+950;
    }

    void 滚动(double 刻度,boolean 缩放) {
        if(!Double.isFinite(刻度) || 刻度==0) return;
        if(推拉中()) {
            笔.调整(刻度);
            锁定笔尖();
            预览=更新聚散();
            已拖动=true;
            return;
        }
        if(!使用指针()) return;
        if(!缩放) 完成缩放();
        if(缩放中!=null) {
            缩放中.滚动(雾,刻度);
            return;
        }
        if(悬停==null) {
            if(使用==null && !翻开() && !缩放) 调笔(刻度);
            return;
        }
        if(操纵深度() && 悬于空间() && 握持.推拉(刻度)) {
            已拖动=true;
            悬停=投影.命中(射线,各幕.命中(射线),原稿.雾(),选组,握持.深度());
            预览=试算();
            return;
        }
        boolean 作画=定形中() || 使用==手势.塑形 || 使用==手势.描绘;
        if(使用!=null && (!作画 || 各幕.起手().名()!=悬停.名())) return;
        int 步=刻度>0?1:-1;
        if(翻开() && 悬停.名()==塑造) {
            if(在页(书页.作品)) 发送(动作.翻页,-步);
            return;
        }
        var 幕=悬停.名();
        if(缩放 && !作画) {
            if(指向<0) return;
            缩放中=new 工坊缩放(当前,幕,指向);
            缩放中.滚动(雾,刻度);
            return;
        }
        if(作画 || 雾团操作.内容(悬停)) {
            调笔(刻度);
            if(定形中()) 刷过(幕,悬停.点());
            return;
        }
        if(悬于空间()) return;
        double 倍=exp(步*.086);
        var 位=幕.位置(当前);
        var 新=幕.摆放(当前,悬停.点().y<-79?位.推拉(1/倍):位.缩放(倍));
        if(新.有效() && !新.equals(当前)) 传递(新,true);
    }
}
