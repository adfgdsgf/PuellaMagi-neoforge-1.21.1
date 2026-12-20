package com.v2t.puellamagi.client.heartseed.workspace;

import com.v2t.puellamagi.system.heartseed.魔力底色;
import com.v2t.puellamagi.client.heartseed.flow.临场塑造;
import com.v2t.puellamagi.system.heartseed.flow.雾群快照;
import com.v2t.puellamagi.system.heartseed.flow.魔力用量;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.foundation.geometry.球组;
import net.minecraft.world.entity.player.Player;
import com.v2t.puellamagi.foundation.energy.能量截面;
import com.v2t.puellamagi.foundation.energy.截面分布;
import java.util.List;
import java.util.WeakHashMap;
import com.v2t.puellamagi.foundation.client.surface.正交取景;
import com.v2t.puellamagi.system.heartseed.flow.魔力造型;
import com.v2t.puellamagi.system.heartseed.flow.造型姿态;
import com.v2t.puellamagi.system.heartseed.flow.魔力作用;
import net.minecraft.client.gui.GuiGraphics;
import com.v2t.puellamagi.system.heartseed.flow.操纵意图;
import com.v2t.puellamagi.system.heartseed.flow.雾团快照;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import java.util.HashMap;
import java.util.Map;
import static java.lang.Math.*;

/** 一次提交所有在场的雾。只在相邻快照间插值，不预测命中或移动玩家视角。 */
public final class 魔力团绘制 {
    private 魔力团绘制() {}
    private record 标识(Player 人,long 编号) {}
    private static final Map<标识,显现> 过渡=new HashMap<>();
    private static final 空间画笔 笔=new 空间画笔();
    private static final 自由雾态 预览雾=new 自由雾态(0);

    // 几何不变时转动镜头或改变 UI 比例均不重新测量。缓存值不持有键。
    private record 雾材质(double 份量,List<雾光浓度.显影> 光) {}
    private static final Map<球组,雾材质> 材质=new WeakHashMap<>();
    private static final 能量截面 基准截面=new 能量截面(1,魔力造型.初始半径);
    public static void 清空() {过渡.clear();材质.clear();笔.清空();}

    public static void 回响(Player 人,long 编号,float 位置,float 强度) {
        var 项=雾群快照.读取(人).各团().get(编号);
        if(项==null || !项.作用().有(魔力作用.种类.感应)) return;
        var 团=项.雾();
        var 碰=团.位置().add(团.轮廓().样本位置(位置));
        var 刻=人.level().getGameTime();
        var 动=过渡.computeIfAbsent(new 标识(人,编号),k->new 显现(刻,编号));
        动.取样(团,人,刻);
        var 形=团.姿态().形();
        动.余波.激起(位置*形.路径长度()/形.半径(),刻,强度);
        com.v2t.puellamagi.client.heartseed.感应微光.回响(碰.subtract(人.getEyePosition()),强度,刻);
    }

    private static final class 显现 {
        private 雾团快照 上次;
        private Vec3 前中,现中,参照;
        private 球组 前形,现形,自由形;
        private double[] 前扰动,扰动;
        private final 雾光补形 补形=new 雾光补形();
        private final 星纱余波 余波=new 星纱余波();
        private final 自由雾态 雾缘;
        private double 起刻;
        private final double 出现;

        显现(double 时,long 编号) {出现=时;雾缘=new 自由雾态(编号);}

        /** 同一游戏刻只补偿一次网络快照以来的参照位移。补偿路径也受方块约束。 */
        void 取样(雾团快照 团,Player 人,double 时) {
            var 来源=团.参照原点()==null?null:人.level().getEntity(团.平移参照());
            var 原点=来源==null?Vec3.ZERO:来源.position();
            if(上次==团 && 原点.equals(参照)) return;
            if(上次==null || floor(时)!=floor(起刻)) {
                前中=现中;
                前形=现形;
                前扰动=扰动;
            }
            if(上次==null || !上次.姿态().equals(团.姿态())) 自由形=团.姿态().展开();
            现中=团.位置();
            现形=团.轮廓();
            if(来源!=null) {
                var 补偿=团.补偿(人,来源);
                现形=补偿.形();
                现中=补偿.位置();
            }
            var 新扰动=雾光浓度.扰动(自由形,现形);
            if(星纱绘制.适用(团.姿态().形())) 余波.更新(扰动,新扰动,团.姿态().形().路径长度()/团.姿态().形().半径(),时);
            扰动=新扰动;
            if(前形==null || 前形.各球().size()!=现形.各球().size()) {
                前中=现中;
                前形=现形;
                前扰动=扰动;
            }
            补形.取样(前中,前形,前扰动,扰动,时);
            参照=原点;
            上次=团;
            起刻=来源==null?时:floor(时);
        }
    }

    public static void 绘制(RenderLevelStageEvent 事件) {
        var mc=Minecraft.getInstance();
        if(mc.level==null) return;
        var 相机=事件.getCamera();
        double 时=mc.level.getGameTime()+ (double)相机.getPartialTickTime();
        double 远距=mc.options.getEffectiveRenderDistance()*16.;
        空间取景 视=null;
        工坊光绘.云 云=null;
        var 星纱=new 星纱绘制();
        魔力底色 底色=魔力底色.默认;
        过渡.keySet().removeIf(k->k.人().level()!=mc.level || k.人().isRemoved()
                || !雾群快照.读取(k.人()).各团().containsKey(k.编号()));
        var 命中=临场塑造.选中();
        for(var 人:com.v2t.puellamagi.system.magic.魔力表面.显示来源(mc.level)) {
            if(!人.hasData(模组附件.魔力显现) || 人.isSpectator() || 人.isInvisibleTo(mc.player)) continue;
            for(var 项:雾群快照.读取(人).各团().values()) {
                var 团=项.雾();
                if(团.半径()<=0 || 人==mc.player && 临场塑造.正在调整(项.编号())) continue;
                boolean 选中=人==mc.player && 命中!=null && 命中.编号()==项.编号();
                var 动=过渡.computeIfAbsent(new 标识(人,项.编号()),k->new 显现(时,项.编号()));
                动.取样(团,人,时);
                double 帧=clamp(时-动.起刻,0,1);
                var 中=动.前中.lerp(动.现中,帧);
                var 差=中.subtract(相机.getPosition());
                if(团.轮廓().范围(中).distanceToSqr(相机.getPosition())>远距*远距) continue;
                if(视==null) {
                    视=new 空间取景(相机.getPosition(),new Vec3(相机.getLeftVector()).reverse(),
                            new Vec3(相机.getUpVector()).reverse(),new Vec3(相机.getLookVector()));
                    笔.清空();
                }
                var 色=魔力底色.读取(人);
                double 进度=clamp((时-动.出现)/4,0,1);
                if(星纱绘制.适用(团.姿态().形())) {
                    星纱.加入(new 星纱绘制.光段(中,动.自由形,动.前形,动.现形,帧,项.作用(),
                            项.作用().方向(团.姿态(),项.法向()),色.值(),进度,选中,null,动.余波,项.约束()));
                    if(选中) 标出两端(视,命中.固定端(),命中.活动端(),色,进度);
                    continue;
                }
                if(云==null || !色.equals(底色)) {
                    if(云!=null) 云.显示(底色);
                    底色=色;
                    云=new 工坊光绘.云(事件,视,时/20);
                }
                double 深=差.dot(视.前());
                boolean 第一人称=人==mc.player && !相机.isDetached();
                double 亮=进度*clamp((深-.12)/团.半径(),0,1);
                double 径=团.半径()*sqrt(进度);
                var 形=动.现形;
                云.量深(中,形);
                var 影=显影(形,团.模式()==操纵意图.方式.临场 ? 团.姿态().形().路径长度() : 0);
                var 源=人.getPosition(相机.getPartialTickTime()).add(0,人.getBbHeight()*.5,0);
                int 序=0;
                for(var 球:形.各球()) {
                    var 点=中.add(动.前形.各球().get(序).偏移().lerp(球.偏移(),帧));
                    double 距=点.subtract(视.眼()).dot(视.前());
                    double 光=进度*clamp((距-.12)/球.半径(),0,1);
                    if(第一人称) 光*=.48+.52*min(1,距/(球.半径()*7));
                    double 宽=动.前形.各球().get(序).半径();
                    double 扰动=动.前扰动[序]+(动.扰动[序]-动.前扰动[序])*帧;
                    if(选中) 光*=1.42;
                    光*=动.补形.绘制(云,序,源,中.add(动.自由形.各球().get(序).偏移()),宽,时,光,影.get(序));
                    double 前横=动.前形.各球().get(序).横径();
                    double 竖=(宽+(球.半径()-宽)*帧)*sqrt(进度);
                    double 横=(前横+(球.横径()-前横)*帧)*sqrt(进度);
                    if(竖>0) {
                        boolean 独立=形.各球().size()==1;
                        if(独立) {
                            动.雾缘.更新(人,团.位置().add(球.偏移()),球);
                            动.雾缘.贴面微光(云,点,竖,横,光,影.get(序).面密度(),时);
                        }
                        云.横展(横/竖);
                        雾片(云,视,点,竖,横,光,影.get(序),时,独立?动.雾缘:null,扰动,序);
                        云.横展(1);
                    }
                    序++;
                }
                var 推向=项.作用().方向(团.姿态(),项.法向());
                if(星纱绘制.就绪()) 星纱.显出作用(中,形,团.姿态().形(),项.作用(),推向,色.值(),进度,动.余波);
                else 流向(视,中,形,项.作用(),推向,时,色,进度);
                if(深<.12) continue;
                if(选中) {
                    var 端=命中.活动端();
                    if(端.subtract(视.眼()).dot(视.前())>.12) 驻留(视,端,径,亮,时);
                    if(命中.固定端().subtract(视.眼()).dot(视.前())>.12)
                        笔.星(视.投影(命中.固定端()),4.6,0xffdf9f,亮);
                }
                if(团.模式()==操纵意图.方式.停驻) 驻留(视,中,径,亮,时);
                if(团.模式()==操纵意图.方式.引导)
                    for(int i=0;i<3;i++) {
                        double a=时*.09+TAU*i/3;
                        笔.星(视.投影(中.add(视.右().scale(径*cos(a))).add(视.下().scale(径*sin(a)))),3.2,底色.着色(0x9ffaff),亮);
                    }
            }
        }
        if(云!=null) 云.显示(底色);
        if(视!=null) 笔.绘制(事件,视);
        var 预览=临场塑造.取样();
        if(预览!=null) {
            if(视==null) 视=new 空间取景(相机.getPosition(),new Vec3(相机.getLeftVector()).reverse(),
                    new Vec3(相机.getUpVector()).reverse(),new Vec3(相机.getLookVector()));
            落笔(事件,视,预览,时,魔力底色.读取(mc.player),星纱);
        }
        if(视!=null) 星纱.绘制(事件,视,时);
    }

    private static void 标出两端(空间取景 视,Vec3 定,Vec3 动,魔力底色 色,double 亮) {
        if(定.subtract(视.眼()).dot(视.前())>.12) 笔.星(视.投影(定),4.5,0xffdf9f,亮);
        if(动.subtract(视.眼()).dot(视.前())>.12) 笔.星(视.投影(动),8,色.着色(0xb3ffff),亮);
    }

    private static void 落笔(RenderLevelStageEvent 事件,空间取景 视,临场塑造.预览 稿,double 时,魔力底色 色,星纱绘制 星纱) {
        笔.清空();
        if(星纱绘制.就绪()) {
            var 形=稿.形();
            星纱.加入(new 星纱绘制.光段(稿.原点(),形,形,形,1,稿.作用(),稿.方向(),色.值(),1,true,稿.空间(),null,稿.作用().约束场()));
            var 末=形.各球().getLast();
            var 端色=稿.有效()?色:new 魔力底色(0xff564b);
            塑造笔尖.绘制(笔,视,稿.平面(),稿.原点(),末,稿.倾向(),端色);
            if(形.各球().size()>1) 标出两端(视,稿.原点(),稿.原点().add(末.偏移()),端色,1);
            笔.绘制(事件,视);
            return;
        }
        var 云=new 工坊光绘.云(事件,视,时/20);
        var 警示=new 魔力底色(0xff564b);
        var 影=显影(稿.形(),稿.形().各球().getLast().偏移().length());
        var 球列=稿.形().各球();
        for(int 轮=0;轮<=1;轮++) {
            云.量深(稿.原点(),稿.形());
            boolean 有雾=false;
            var 底=轮==0 ? 色 : 警示;
            for(int i=0;i<球列.size();i++) {
                if(稿.空间().受阻(i)!=(轮==1)) continue;
                var 球=球列.get(i);
                var 点=稿.原点().add(球.偏移());
                if(点.subtract(视.眼()).dot(视.前())<.12) continue;
                雾片(云,视,点,球.半径(),球.横径(),.96,影.get(i),时,球列.size()==1?预览雾:null,0,i);
                有雾=true;
                if(i==0 && 球列.size()>1) 笔.星(视.投影(点),4,底.值(),.88);
            }
            if(有雾) {
                云.显示(底);
                if(轮==0 && !稿.空间().可用()) 云=new 工坊光绘.云(事件,视,时/20);
            }
        }
        流向(视,稿.原点(),稿.形(),稿.作用(),稿.方向(),时,色,1);
        var 末=球列.getLast();
        塑造笔尖.绘制(笔,视,稿.平面(),稿.原点(),末,稿.倾向(),稿.有效()?色:警示);
        if(!稿.有效()) 笔.星(视.投影(稿.原点().add(末.偏移())),10,警示.值(),1);
        笔.绘制(事件,视);
    }

    private static final 空间取景 画面=new 空间取景(Vec3.ZERO,new Vec3(1,0,0),new Vec3(0,1,0),new Vec3(0,0,1));

    /** 编辑器的轮廓、流纹和世界物体共用同一雾场。 */
    public static void 预览(GuiGraphics g,正交取景 镜头,造型姿态 姿态,球组 形,Vec3 支点,Vec3 点向,
                          魔力作用 作用,int x,int y,double 秒) {
        if(作用.各项().isEmpty()) return;
        g.flush();
        var 色=魔力底色.读取(Minecraft.getInstance().player);
        if(星纱绘制.适用(姿态.形())) {
            var 星纱=new 星纱绘制();
            星纱.加入(new 星纱绘制.光段(支点,形,形,形,1,作用,作用.方向(姿态,点向),色.值(),1,false,null,null,null));
            星纱.预览(g,镜头,x,y,秒*20);
            return;
        }
        var 云=new 工坊光绘.云(g.pose().last().pose(),画面,秒);
        var 影=显影(形,0);
        int i=0;
        for(var 球:形.各球()) {
            var 点=镜头.投影(支点.add(球.偏移()));
            雾片(云,画面,点.add(x,y,140),球.半径()*镜头.单位(),球.横径()*镜头.单位(),1,影.get(i++),秒*20,形.各球().size()==1?预览雾:null,0,i);
        }
        云.显示(色);
        if(星纱绘制.就绪()) {
            var 星纱=new 星纱绘制();
            星纱.显出作用(支点,形,姿态.形(),作用,作用.方向(姿态,点向),色.值(),1,null);
            星纱.预览(g,镜头,x,y,秒*20);
        }
    }

    private static List<雾光浓度.显影> 显影(球组 形,double 延展) {
        double 份量=new 魔力用量(1,延展).供给份量();
        var 旧=材质.get(形);
        if(旧!=null && 旧.份量()==份量) return 旧.光();
        double 单位=雾光浓度.基准/基准截面.面密度();
        var 供给=new 能量截面(份量,基准截面.单位半径());
        var 光=截面分布.测量(形,供给).stream()
                .map(v->雾光浓度.显影(v.自身密度()*单位,v.局部密度()*单位,0,1)).toList();
        材质.put(形,new 雾材质(份量,光));
        return 光;
    }

    private static void 雾片(工坊光绘.云 云,空间取景 视,Vec3 中,double 径,double 横,double 亮,雾光浓度.显影 影,double 时,自由雾态 独立,double 扰动,int 序) {
        if (亮<=0 || 径<=0 || 影.贡献()<=0) return;
        float 色=影.面密度();
        亮*=影.贡献();
        if(独立!=null) {
            独立.流动(云,中,径,横,亮,色,时);
            return;
        }
        if(扰动>0) {
            // 受扰区域的光从亮芯散到外晕。纹理跟随材料样本，绕行时不会拖着整条高亮轮廓。
            double 相位=序*2.399963+时*.09;
            double 半宽=径*扰动;
            var 余光=中.add(视.右().scale(半宽*cos(相位))).add(视.下().scale(半宽*sin(相位*1.7)));
            云.落点(余光,径*.24,径*(1.55+扰动),0,亮*扰动*.85,浮光(色,扰动));
            亮*=1-.85*扰动;
        }
        云.落点(中,径*(.78-.46*扰动),径*(1.65+.32*扰动),0,亮*3.8,浮光(色,扰动));
    }

    private static float 浮光(float 色,double 扰动) {
        return (float)(色/(1+扰动*3));
    }

    /** 方向取自施力本身。流星沿推力前行，向内收束的一对微光表示阻滞。 */
    private static void 流向(空间取景 视,Vec3 中,球组 形,魔力作用 作用,Vec3 方向,double 时,魔力底色 色,double 亮) {
        if(!作用.有施力或阻滞() || 亮<=0) return;
        var 列=形.各球();
        var 起=中.add(列.getFirst().偏移());
        var 终=中.add(列.getLast().偏移());
        double 径=列.getFirst().半径();
        if(终.subtract(起).dot(方向)<0) {var 换=终;终=起;起=换;}
        double 长=起.distanceTo(终);
        int 段=Math.max(1,(int)ceil(长/(径*5)));
        var 切=方向.cross(视.前()).normalize();
        if(切.lengthSqr()==0) 切=视.右();
        for(int i=0;i<段;i++) {
            if(作用.有(魔力作用.种类.施力)) {
                double t=时*.052+i*.36;
                t-=floor(t);
                var 点=起.lerp(终,(i+t)/段).add(方向.scale(长==0?(t*2-1)*径:0));
                double 光=亮*sin(t*PI);
                if(点.subtract(视.眼()).dot(视.前())>径*.5) {
                    var 尖=视.投影(点);
                    var 尾=点.subtract(方向.scale(径*.44));
                    for(int 边=-1;边<=1;边+=2)
                        笔.线(视.投影(尾.add(切.scale(边*径*.22))),尖,.75,色.着色(0xacfcff),光*.88);
                    笔.星(尖,2.6,色.着色(0xdfffff),光);
                }
            }
            if(作用.有(魔力作用.种类.阻滞)) {
                var 点=起.lerp(终,(i+.5)/段);
                if(点.subtract(视.眼()).dot(视.前())<=径) continue;
                double t=时*.031+i*.4;
                t-=floor(t);
                for(int 边=-1;边<=1;边+=2) {
                    var 外=视.右().scale(径*边);
                    var 心=视.投影(点.add(外.scale(.45+.82*(1-t)*(1-t))));
                    笔.星(心,2.4,0xffddab,亮*sin(t*PI));
                }
            }
        }
    }

    private static void 驻留(空间取景 视,Vec3 中,double 径,double 亮,double 时) {
        for(int i=0;i<3;i++) {
            double 始=TAU*i/3+时*.012;
            var 前=视.投影(中.add(cos(始)*径,sin(始)*径*.28,sin(始)*径));
            for(int j=1;j<=16;j++) {
                double a=始+j*TAU/60;
                var 后=视.投影(中.add(cos(a)*径,sin(a)*径*.28,sin(a)*径));
                笔.线(前,后,.85,0xffdf99,亮*sin(PI*j/16));
                if(j==8) 笔.星(后,3,0xffefbc,亮);
                前=后;
            }
        }
    }
}
