package com.v2t.puellamagi.client.heartseed.workspace;

import com.v2t.puellamagi.system.heartseed.魔力底色;
import com.v2t.puellamagi.client.transformation.preview.模型表面;
import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.foundation.client.surface.*;
import com.v2t.puellamagi.foundation.geometry.球形摆放;
import com.v2t.puellamagi.foundation.geometry.预览视角;
import com.v2t.puellamagi.foundation.world.方块碰撞;
import com.v2t.puellamagi.system.heartseed.workspace.*;
import net.minecraft.client.player.AbstractClientPlayer;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import static com.v2t.puellamagi.client.heartseed.workspace.工坊幕.*;
import static com.v2t.puellamagi.client.heartseed.workspace.样品光绘.*;
import static java.lang.Math.*;

/** 两幕共享一份分布。每个微元的插值位置跨幕连续，取消、撤回与重新落下均从当前帧接续。 */
final class 魔力光幕 {
    private final 光幕组<工坊幕> 幕组=new 光幕组<>();
    private final 模型表面 人偶=new 模型表面(130);
    private final 雾团投影 投影=new 雾团投影();
    private final java.util.Map<工坊幕,操作表面> 展台=java.util.Map.of(塑造,投影.展台,对象,人偶);
    private final java.util.Map<工坊幕,操作表面> 掌上=java.util.Map.of(塑造,投影.掌面,对象,人偶);
    private final 雾光浓度 浓度=new 雾光浓度(),台上叠光=new 雾光浓度(),掌上叠光=new 雾光浓度();
    private final 雾团过渡 过渡=new 雾团过渡();
    private 雾层显影 覆盖;
    private final 空间画笔 笔=new 空间画笔();
    final long 起始;
    private long 前帧,采样刻;
    private 魔力试样 上次;
    private 光幕作品 当前稿;

    private 光幕作品 读取(魔力试样 样,long 刻) {
        if(样!=上次 || 样.回形().isPresent() && 刻!=采样刻 && !样.回形().get().暂停中()) {
            当前稿=样.此刻(刻);
            采样刻=刻;
            上次=样;
        }
        return 当前稿;
    }
    private double 时,亮,书页,投入,定形提示;
    double 掌中() {return 投影.掌中();}
    private 预览视角 角,塑造角;

    魔力光幕(魔力试样 样) {
        起始=样.起始();
        for (var 幕:工坊幕.values()) 幕组.加入(幕,幕.半宽,幕.半高,幕==对象?.105:0);
        角=样.构图().光幕().orElseThrow().视角();
        塑造角=样.构图().光幕().orElseThrow().塑造视角();
    }

    void 绘制(RenderLevelStageEvent 事件,空间取景 视,魔力试样 样,AbstractClientPlayer 人,工坊操纵 手,boolean 收起) {
        long now=System.nanoTime();
        double 秒=前帧==0?.016:clamp((now-前帧)*1e-9,0,.06);
        前帧=now;
        时+=秒;
        var 原=读取(样,人.level().getGameTime());
        var 布局=手==null?原:手.显示(原);
        var 环境=new 光幕.环境(样.环心(),样.右(),样.下(),样.朝向(),new 球形摆放(new 方块碰撞(人)));
        幕组.收起(收起);
        幕组.更新(环境,幕->幕.位置(布局),秒);
        var 模型幕=幕组.读取(对象);
        角=角.靠近(布局.视角(),-expm1(-秒*21));
        人偶.更新(人,模型幕.面(),视.眼(),角,手!=null && 模型幕.进度()>.45);
        塑造角=塑造角.靠近(布局.塑造视角(),-expm1(-秒*21));
        boolean 近景=事件.getCamera().getEntity()==人 && !事件.getCamera().isDetached();
        投影.更新(幕组.读取(塑造),视,样.环心(),人,事件.getCamera().getPartialTickTime(),近景,塑造角,样.掌上(),秒);
        书页+=((手!=null && 手.翻开()?1:0)-书页)*-expm1(-秒*13);
        if(书页<.001) 书页=0;
        if(书页>.999) 书页=1;
        var 正面=幕组.读取(塑造).面();
        幕组.摆放(塑造,投影.承载面(正面,书页));
        if (手!=null) 手.更新(样,原,幕组,投影.收在手边()?掌上:展台,投影,手.指针.投射(事件,人,12));
        var 图=手==null?原:手.显示(原);
        浓度.采样(图.雾());
        推进(图.雾(),手,秒);
        for (var 名:工坊幕.values()) {
            var 幕=幕组.读取(名);
            if(幕.进度()<.01) continue;
            double 明度=名==塑造?1:1-.57*投影.掌中();
            工坊光绘.底幕(事件,幕,时,明度);
            if(名==对象) {
                人偶.绘制(事件,人,幕.面());
                if(手!=null && 图.雾().存在(名.区域) && 人偶.准备表面()) {
                    if(覆盖==null) 覆盖=new 雾层显影(名.半宽,名.半高);
                    if(覆盖.计算(图.雾(),名.区域,人偶,人偶.版本(),过渡))
                        覆盖.显示(事件,幕.面(),时,幕.进度(),魔力底色.读取(人));
                }
            }
            if(幕.进度()<.22) continue;
            var 页=new 悬浮书页(幕.面());
            笔.清空();
            var 画=页.new 绘制(笔,视);
            var 栏=new 光幕工具条(画,名,手,时);
            if(名==对象 || 手!=null && (手.翻开() || !手.掌上())) 栏.标题(投入);
            if(手!=null) {
                if(名==塑造 && !手.翻开() && 投影.收在手边()) {
                    var 近页=new 悬浮书页(投影.空间().取景());
                    光幕工具条.掌上星饰(近页.new 绘制(笔,视),手);
                } else 栏.内容(人.getExistingData(模组附件.空间目录).orElse(试样册.目录.空),书页);
            }
            if(手!=null && 手.指向>=0 && 手.悬停!=null && 手.悬停.名()==名 && 手.使用==null) {
                if(手.悬于空间()) 画=new 悬浮书页(投影.空间().取景()).new 绘制(笔,视);
                var 点=手.悬停.点();
                var 取=手.取材();
                double 量=取!=null?取.占比():图.雾().占比(手.指向);
                double x=名==对象?copySign(49,点.x):clamp(点.x+16,10-名.半宽,名.半宽-10),y=点.y-13;
                画.底(x,y,7,7,0x131933,.72);
                画.弧(x,y,7,7,-PI/2,TAU*量-PI/2,金,1);
                if(取!=null) {
                    画.名(取.接画()?"mana_space.continue":取.整团()?"mana_space.whole":"mana_space.part",x,y-13,雪);
                }
                if(取==null && 手.左键预览()==工坊操纵.手势.移动) 画.星(x,y,4,雪);
                else 画.弧(x,y,3.5,3.5,0,TAU,蓝,.93);
            }
            画.提交(事件);
        }
        亮+=((手!=null && 手.翻开()?0:1)-亮)*-expm1(-秒*17);
        定形提示+=((手!=null && 手.显示保形()?1:0)-定形提示)*-expm1(-秒*20);
        if(亮>.01 && 图.雾().存在(塑造.区域)) {
            笔.清空();
            投影星轨.绘制(笔,投影,视,时,亮*幕组.读取(塑造).进度(),手!=null && 手.正在旋转(塑造));
            笔.绘制(事件,视);
        }
        显示雾团(事件,视,图.雾(),手,投影.展台,台上叠光,魔力底色.读取(人));
        if(投影.掌中()>.01 && 亮>.01 && 图.雾().存在(塑造.区域))
            显示雾团(事件,视,图.雾(),手,投影.掌面,掌上叠光,魔力底色.读取(人));
        if(手!=null && 手.使用==工坊操纵.手势.切分 && 手.悬停!=null && 手.刀面()==手.悬停.名()) {
            var 面=手.刀面()==塑造?投影.空间().取景():幕组.读取(对象).面();
            笔.清空();
            var 线=new 悬浮书页(面).new 绘制(笔,视);
            var 起=手.刀起();var 止=手.悬停.点();
            线.线(起.x,起.y,止.x,止.y,雪,.75);
            线.星(起.x,起.y,3,蓝);线.星(止.x,止.y,5,金);
            笔.提交图面(事件,视,false);
        } else if(手!=null && 手.操纵深度() && 手.悬于空间()) {
            笔.清空();
            投影星轨.笔尖(笔,投影,视,手.悬停.点(),手.当前笔径(),时);
            笔.绘制(事件,视);
        } else if(手!=null && 手.显示笔尖()) {
            var 处=手.笔尖();
            光幕 面;
            操作表面.笔圈 圈;
            if(处==null) {
                // 只预览笔径。即使背对展台、指向近处墙面，也不需要生成一个虚假的编辑落点。
                面=投影.幕外预览(视,手.射线);
                圈=投影.空间().取圈(net.minecraft.world.phys.Vec3.ZERO,手.笔.半径());
            } else {
                面=处.幕().面();
                圈=手.笔圈(处);
            }
            // 沿视线等比移近，笔尖与实际扫过的范围重合，模型不会挡住光圈。
            var 页=new 悬浮书页(视.眼().lerp(面.中心(),.5),面.右(),面.下(),面.前(),面.单位()*.5);
            笔.清空();
            var 画=页.new 绘制(笔,视);
            var 点=圈.中心();
            double 半径=圈.半径();
            光幕工具条.笔尖(画,点.x,点.y,半径);
            if(手.推拉中()) 光幕工具条.聚散(画,点.x,点.y,半径,时,手.浓淡变化());
            笔.提交图面(事件,视,false);
        }
    }

    private void 显示雾团(RenderLevelStageEvent 事件,空间取景 视,魔力分布 雾,工坊操纵 手,
                         立体投影 空间,雾光浓度 叠光,魔力底色 底色) {
        boolean 掌=空间==投影.掌面;
        叠光.沿视线(雾,空间);
        var 云=new 工坊光绘.云(事件,视,时);
        for(int i=0;i<雾.各份().size();i++) {
            var 微=雾.各份().get(i);
            boolean 贴=微.所属()==对象.区域;
            if(掌 && 贴) continue;
            double 光=幕组.读取(贴?对象:塑造).进度()*(贴?1:亮);
            double 提示=!贴 && 微.定形()?定形提示:0;
            float 实际=浓度.读取(i);
            // 单位面积的浓度决定颜色。沿线重叠的片数随光径收窄而减少，按实际线宽折算光学厚度。
            float 比=浓度.光径比(i);
            var 影=雾光浓度.显影(微.份额(),实际,贴?实际:叠光.读取(i),比);
            float 面密度=影.面密度();
            double 贡献=光*影.贡献();
            if(掌) 过渡.映现(云,i,提示,贡献*投影.掌中(),面密度,投影.展台.基座(),空间.基座());
            else 过渡.显示(云,i,提示,贡献,面密度,手!=null);
        }
        云.显示(底色);
    }

    private void 推进(魔力分布 雾,工坊操纵 手,double 秒) {
        double 到达=0;
        过渡.准备(雾.各份().size());
        for(int i=0;i<雾.各份().size();i++) {
            var 微=雾.各份().get(i);
            boolean 贴=微.所属()==对象.区域;
            var 页=幕组.读取(贴?对象:塑造);
            var 面=贴?页.面():投影.展台.基座();
            var 点=贴?人偶.转向(微.点()):微.点();
            if(手!=null && 手.使用==工坊操纵.手势.切分 && 微.组()==手.拿起) {
                点=贴?手.分雾(对象,点):投影.空间().反投影(手.分雾(塑造,投影.空间().投影(点)));
            }
            boolean 握=手!=null && 手.牵动(i,微);
            boolean 悬空=握 && 手.悬空();
            if(!贴) {
                // 细微流动留在物体坐标中。接触时收束到实际落点。
                double u=点.x*.054,v=点.y*.054;
                double 幅=握?0:2.1*浓度.光径比(i);
                点=点.add(幅*sin(时*.96+v+sin(u+时*.43)),幅*cos(u-时*.78+cos(v+时*.64)),幅*sin(v-u+时*.75));
            }
            var 目标=贴?面.世界(点):投影.展台.世界(点);
            if(贴 && 悬空) 目标=手.持起(微.点());
            boolean 跟随=!贴 && (投影.掌中()>.01 || 手!=null && 手.正在旋转(塑造));
            // 新接上的雾从自己的落点显现，避免从展台中心穿过其他笔迹。
            过渡.推进(i,微.笔迹() && !贴?目标:面.中心(),目标,秒,面.单位()*浓度.光径比(i),贴 && !悬空,握 || 跟随);
            if(贴) 到达+=微.占比()*过渡.贴合(i);
        }
        投入+=(到达-投入)*-expm1(-秒*20);
    }
}
