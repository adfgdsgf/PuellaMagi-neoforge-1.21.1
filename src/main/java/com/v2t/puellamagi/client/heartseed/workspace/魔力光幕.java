package com.v2t.puellamagi.client.heartseed.workspace;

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
    private final java.util.Map<工坊幕,操作表面> 表面=java.util.Map.of(塑造,new 操作表面.平面(魔力分布.塑造半宽,魔力分布.塑造半高),对象,人偶);
    private final 雾光浓度 浓度=new 雾光浓度();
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
    private 预览视角 角;

    魔力光幕(魔力试样 样) {
        起始=样.起始();
        for (var 幕:工坊幕.values()) 幕组.加入(幕,幕.半宽,幕.半高,幕==对象?.105:0);
        角=样.构图().光幕().orElseThrow().视角();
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
        if (手!=null) 手.更新(样,原,幕组,表面,手.指针.投射(事件,人,12));
        var 图=手==null?原:手.显示(原);
        推进(图.雾(),手,秒);
        书页+=((手!=null && 手.翻开()?1:0)-书页)*-expm1(-秒*16);
        for (var 名:工坊幕.values()) {
            var 幕=幕组.读取(名);
            if(幕.进度()<.01) continue;
            工坊光绘.底幕(事件,幕,时);
            if(名==对象) {
                人偶.绘制(事件,人,幕.面());
                if(手!=null && 覆盖==null) 覆盖=new 雾层显影(名.半宽,名.半高);
                if(手!=null && 覆盖.计算(图.雾(),名.区域,人偶,人偶.版本(),过渡))
                    覆盖.显示(事件,幕.面(),时,幕.进度());
            }
            if(幕.进度()<.22) continue;
            var 页=new 悬浮书页(幕.面());
            笔.清空();
            var 画=页.new 绘制(笔,视);
            var 栏=new 光幕工具条(画,名,手,时);
            栏.标题(投入);
            if(手!=null) 栏.内容(人.getExistingData(模组附件.空间目录).orElse(试样册.目录.空),书页);
            if(手!=null && 手.指向>=0 && 手.悬停!=null && 手.悬停.名()==名 && 手.使用==null) {
                var 点=手.悬停.点();
                double 量=图.雾().占比(手.指向);
                double x=名==对象?copySign(49,点.x):clamp(点.x+16,10-名.半宽,名.半宽-10),y=点.y-13;
                画.底(x,y,7,7,0x131933,.72);
                画.弧(x,y,7,7,-PI/2,TAU*量-PI/2,金,1);
                if(手.抓住整体()) 画.星(x,y,4,雪);
                else 画.弧(x,y,3.5,3.5,0,TAU,蓝,.93);
            }
            画.提交(事件);
        }
        亮+=((手!=null && 手.翻开()?0:1)-亮)*-expm1(-秒*17);
        定形提示+=((手!=null && 手.查看定形() && !手.翻开()?1:0)-定形提示)*-expm1(-秒*20);
        浓度.采样(图.雾());
        // 先画整团的外雾，再画所有雾心，消除后方雾丝遮暗前一个亮点的顺序依赖。
        for(var 层:工坊光绘.层.values()) {
            var 云=new 工坊光绘.云(事件,视,时,层);
            for(int i=0;i<图.雾().各份().size();i++) {
                var 微=图.雾().各份().get(i);
                boolean 贴=微.所属()==对象.区域;
                boolean 近=手!=null && (手.指向==微.组() || 手.拿起==微.组());
                double 光=幕组.读取(贴?对象:塑造).进度()*(贴?1:亮);
                boolean 提示=层==工坊光绘.层.光心?微.定形() && !贴:近;
                过渡.显示(云,i,提示,光*微.份额(),浓度.读取(i),手!=null);
            }
            云.显示(定形提示);
        }
        if(手!=null && 手.显示笔尖()) {
            var 面=手.笔尖().幕().面();
            // 沿视线等比移近，笔尖与实际扫过的范围重合，模型不会挡住光圈。
            var 页=new 悬浮书页(视.眼().lerp(面.中心(),.5),面.右(),面.下(),面.前(),面.单位()*.5);
            笔.清空();
            var 画=页.new 绘制(笔,视);
            var 点=手.笔尖().点();
            光幕工具条.笔尖(画,点.x,点.y,手.笔.半径());
            if(手.推拉中()) 光幕工具条.聚散(画,点.x,点.y,手.笔.半径(),时,手.浓淡变化());
            笔.提交图面(事件,视,false);
        }
    }

    private void 推进(魔力分布 雾,工坊操纵 手,double 秒) {
        double 到达=0;
        过渡.准备(雾.各份().size());
        for(int i=0;i<雾.各份().size();i++) {
            var 微=雾.各份().get(i);
            boolean 贴=微.所属()==对象.区域;
            var 页=幕组.读取(贴?对象:塑造);
            var 点=贴?人偶.转向(微.点()):微.点().add(0,0,4);
            if(手!=null) 点=手.分雾(页.名(),点);
            if (!贴) {
                // 同一位置的雾沿同一股气流运动，定形后只留下微弱起伏。
                double u=点.x*.054,v=点.y*.054;
                double 幅=微.定形()?1.35:4.7;
                点=点.add(幅*sin(时*.96+v+sin(u+时*.43)),幅*cos(u-时*.78+cos(v+时*.64)),幅*sin(v-u+时*.75));
            }
            var 目标=页.面().世界(点);
            boolean 握=手!=null && 手.拿起==微.组();
            boolean 悬空=握 && 手.悬空();
            if(悬空) 目标=手.持起(贴?人偶.投影(微.点()):点);
            boolean 近=手!=null && 手.指向==微.组();
            if(近 && 手.使用==null && 手.悬停!=null && !贴) {
                var 指=页.面().世界(手.悬停.点().add(0,0,12));
                目标=目标.lerp(指,.19*exp(-指.distanceToSqr(目标)*20));
            }
            过渡.推进(i,页.面().中心(),目标,秒,页.面().单位()*(悬空?.85:1),贴 && !悬空,微.定形(),握);
            if(贴) 到达+=微.占比()*过渡.贴合(i);
        }
        投入+=(到达-投入)*-expm1(-秒*20);
    }
}
