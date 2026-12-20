package com.v2t.puellamagi.system.heartseed.flow;

import com.v2t.puellamagi.foundation.geometry.准星选取;
import com.v2t.puellamagi.foundation.world.交互工具;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** 只能拾取自己实际可见的放置物，手势开始之后按同一个编号操作。 */
public record 魔力选取(雾群快照.一团 项,boolean 靠起点,Vec3 命中点) {
    public long 编号() {return 项.编号();}
    public boolean 可延展() {return 项.雾().姿态().形().截点().size()<=2;}

    public static 魔力选取 瞄准(Player 人) {
        var 群=雾群快照.读取(人);
        if(群.各团().isEmpty()) return null;
        var 射线=交互工具.准星(人,布置空间.射程(),e->true);
        return 选取(群,射线.起点(),射线.终点());
    }

    static 魔力选取 选取(雾群快照 群,Vec3 眼,Vec3 末) {
        var 候选=new 准星选取<魔力选取>(眼,末,null);
        for(var 项:群.各团().values()) {
            if(项.编号()==雾群快照.作品) continue;
            var 雾=项.雾();
            var 点列=雾.轮廓().各球();
            候选.体积(雾.位置(),雾.轮廓(),碰->{
                var 局部=碰.subtract(雾.位置());
                return new 魔力选取(项,局部.distanceToSqr(点列.getFirst().偏移())<局部.distanceToSqr(点列.getLast().偏移()),碰);
            });
        }
        return 候选.结果();
    }

    /** 取命中的实际截面，再求其上方新球心。球体相切，避免准星稍偏就层层向玩家漂移。 */
    public 临场造型 上层() {
        var 雾=项.雾();
        var 局部=命中点.subtract(雾.位置());
        var 截面=雾.轮廓().各球().stream().min(java.util.Comparator.comparingDouble(
                球->Math.abs(球.偏移().distanceTo(局部)-球.半径()))).orElseThrow();
        var 中=雾.位置().add(截面.偏移());
        double 径=魔力造型.初始半径;
        var 上=new Vec3(中.x,雾.轮廓().范围(雾.位置()).maxY+2*径,中.z);
        var 碰=雾.轮廓().首碰(雾.位置(),上,中,径);
        return new 临场造型(碰.相交()?碰.交点():中.add(0,截面.半径()+径,0),魔力造型.初始);
    }

    /** 抓住起点调长度时，延展算法从另一端起算。写回时仍保持原先的起终顺序。 */
    public 临场造型 按原方向(临场造型 稿) {
        if(!靠起点 || 项.雾().姿态().形().路径长度()==0 || 稿.长度()==0) return 稿;
        var 点=稿.形().截点();
        var 起=点.getFirst();
        var 末=点.getLast();
        return 临场造型.取(java.util.List.of(
                new com.v2t.puellamagi.foundation.geometry.球组.球(稿.原点().add(末.偏移()),末.半径()),
                new com.v2t.puellamagi.foundation.geometry.球组.球(稿.原点(),起.半径())));
    }

    public Vec3 起端() {return 项.雾().位置();}
    public Vec3 末端() {return 起端().add(项.雾().姿态().形().截点().getLast().偏移());}
    public Vec3 固定端() {return 靠起点?末端():起端();}
    public Vec3 活动端() {return 靠起点?起端():末端();}
}
