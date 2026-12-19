package com.v2t.puellamagi.client.heartseed.workspace;

import com.v2t.puellamagi.foundation.client.surface.*;
import com.v2t.puellamagi.foundation.client.surface.光幕组.落点;
import com.v2t.puellamagi.foundation.geometry.预览视角;
import com.v2t.puellamagi.system.heartseed.workspace.魔力分布;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import static com.v2t.puellamagi.client.heartseed.workspace.工坊幕.*;
import static com.v2t.puellamagi.system.heartseed.workspace.魔力分布.*;
import static java.lang.Math.*;

/** 同一作品的两个取景位置。展台始终在场，唤出掌上投影只切换拾取的位置。 */
final class 雾团投影 {
    private static final double 展示比例=1.61,台面比例=.74,台面落差=85;
    final 立体投影 展台=new 立体投影(空间半径-.02);
    final 立体投影 掌面=new 立体投影(展台.半径());
    立体投影 空间() {return 收在手边()?掌面:展台;}
    private double 收放;
    private boolean 初次=true;
    private 光幕组.幕<工坊幕> 窗;
    private Vec3 手位;
    private 光幕 台面;
    double 掌中() {return 收放;}
    Vec3 手位() {return 手位;}

    光幕 承载面(光幕 正面,double 展开) {
        台面=正面.平放(1-展开,台面落差).缩放(台面比例+(1-台面比例)*展开);
        return 台面;
    }

    Vec3 落影(Vec3 位置) {
        if(收在手边()) return null;
        var p=台面.局部(位置);
        if(p.z<=0 || abs(p.x)>塑造.半宽 || abs(p.y)>塑造.半高) return null;
        return 台面.世界(new Vec3(p.x,p.y,0));
    }

    void 更新(光幕组.幕<工坊幕> 幕,空间取景 视,Vec3 环心,Player 人,float 帧,boolean 近景,
            预览视角 角,boolean 掌上,double 秒) {
        var 面=幕.面();
        double 距=max(.1,环心.distanceTo(面.中心()));
        // 投影台独立占据世界空间，光幕只提供移动、旋转与作品收纳。
        double 尺度=min(面.单位()*展示比例,距/(空间半径+扩散半径));
        展台.更新(面.缩放(尺度/面.单位()),视.眼(),角);
        收放+=((掌上?1:0)-收放)*(初次?1:-expm1(-秒*11));
        初次=false;
        if(abs(收放-(掌上?1:0))<.001) 收放=掌上?1:0;
        if(收放>0) {
            var 手=投影手位.摆弄(视,人,帧,近景);
            手位=手.掌心();
            掌面.更新(手.承载面(面.单位()*.16,收放),视.眼(),角);
        }
        窗=new 光幕组.幕<>(塑造,幕.半宽(),幕.半高(),空间().取景(),幕.进度());
    }

    boolean 收在手边() {return 收放>.5;}
    boolean 立体(落点<工坊幕> 点) {return 点!=null && 点.名()==塑造 && 点.幕().面()==空间().取景();}
    private 落点<工坊幕> 取点(光幕.命中 点) {return 点==null?null:new 落点<>(窗,点);}

    /** 在视线前方按雾团的视角大小显示笔径。世界与掌上投影各自提供比例。 */
    光幕 幕外预览(空间取景 视,光幕.光标射线 射线) {
        double 距=min(1,射线.限());
        double 深=距*射线.向().dot(视.前());
        return new 光幕(射线.沿线(距),视.右(),视.下(),视.前(),深/空间().眼距());
    }

    /** 只给握持提供坐标，不授予空白处命中、落笔或放下的资格。 */
    落点<工坊幕> 延伸(光幕.光标射线 射线,Double 笔深) {
        return 窗==null || 射线==null?null:取点(空间().延伸(射线,笔深==null?0:笔深));
    }

    /** 由前向后找实际与射线接触的一层，空处落在所选团的中心平面。起笔后深度随这一笔保持。 */
    落点<工坊幕> 命中(光幕.光标射线 射线,落点<工坊幕> 背板,魔力分布 雾,int 选组,Double 笔深) {
        if(窗.进度()<.55) return 背板;
        var 空间=空间();
        if(收在手边() && 背板!=null && 背板.名()==塑造) 背板=null;
        boolean 在幕=背板!=null && 背板.名()==塑造;
        var 零=空间.瞄准(射线,0);
        if(收在手边() && 笔深==null && 零!=null && (零.位于(0,89,35,10) || 零.位于(-46,90,10,10))) return 取点(零);
        double 限=背板==null?射线.限():背板.命中().距();
        if(笔深==null) {
            double 最近=Double.POSITIVE_INFINITY;
            Vec3 锚=null;
            for(var v:雾.各份()) {
                if(v.所属()!=参照.空间) continue;
                var 中=空间.世界(v.点());
                double 距=立体投影.首交(射线,中,扩散半径*空间.基座().单位());
                if(距<最近 && 距<=限) {最近=距;锚=中;}
            }
            if(锚!=null) {
                var 近=空间.瞄准(射线,空间.取景().局部(锚).z);
                if(近!=null) return 取点(近);
            }
        }
        if(在幕 && abs(背板.点().y)>=79 && 笔深==null) return 背板;
        if(零==null) return 在幕?null:背板;
        if(背板!=null && !在幕 && (收放<.5 || !零.位于(0,0,78,74))) return 背板;
        if(!零.位于(0,0,塑造.半宽-6,79) || 收放>.5 && !零.位于(0,0,塑造半宽,79)) return 在幕?null:背板;
        double 深=笔深!=null?笔深:选组>=0 && 选组<雾.各份().size() && 雾.各份().get(选组).所属()==参照.空间
                ?空间.投影(雾.形心(选组)).z:0;
        return 取点(空间.瞄准(射线,深));
    }
}
