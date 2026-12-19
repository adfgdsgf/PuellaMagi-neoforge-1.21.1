package com.v2t.puellamagi.system.heartseed.workspace;

import com.v2t.puellamagi.foundation.geometry.球形摆放;
import com.v2t.puellamagi.foundation.world.方块碰撞;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import java.util.Optional;
import static com.v2t.puellamagi.system.heartseed.workspace.魔力试样.*;

/** 手持预览、落手、展开和载入都通过同一个场地。只裁定空间，不修改份量和比例。 */
public record 试样场地(球形摆放 场地,Vec3 眼,Vec3 向) {
    public 试样场地(Player 人) {
        this(new 球形摆放(new 方块碰撞(人)),人.getEyePosition(),人.getLookAngle());
    }

    public static double 外缘(double 半径) {
        // 为尖端和主刻度留出轮廓，衬光不参与碰撞。
        return 半径*1.09+.015;
    }

    public Optional<魔力试样> 引出(试样构图 图,long 刻) {
        var 样=魔力试样.引出(眼.add(向.scale(部件.星核.环距)),向,刻).采用(图);
        if (图.光幕().isPresent()) return Optional.of(样);
        double 径=各部.stream().mapToDouble(样::半径).max().orElseThrow();
        return 场地.靠近(眼,样.中心(),外缘(径)).flatMap(点->摆放(new 魔力试样(眼,点,向.normalize(),刻,刻,图,-1,0,Vec3.ZERO)));
    }

    public Optional<魔力试样> 摆放(魔力试样 样) {
        if(样.构图().光幕().isPresent()) return Optional.of(样);
        var 新=样;
        for (var 件:各部) {
            var 目标=样.位置(件,眼,向);
            var 点=场地.靠近(眼,目标,外缘(样.半径(件)));
            if (点.isEmpty()) return Optional.empty();
            if (点.get().distanceToSqr(目标)>1e-12) 新=新.放到(件,点.get());
        }
        return Optional.of(新);
    }

    public Vec3 手持(魔力试样 样) {
        var 件=各部.get(样.手中());
        var 目标=样.位置(件,眼,向);
        var 原=样.放置点(件);
        return 场地.靠近(眼,目标,外缘(样.半径(件))).filter(v->v.distanceToSqr(样.中心())<=活动范围*活动范围)
                .orElse(原);
    }

    public 魔力试样 放下(魔力试样 样) {
        return 样.抓取中()?样.放到(各部.get(样.手中()),手持(样)):样;
    }

    public Optional<魔力试样> 调整(魔力试样 样,部件 件,int 方向) {
        var 新=样.滚动(件,方向);
        if (样.抓取中() || 方向<=0) return Optional.of(新);
        var 目标=新.位置(件,眼,向);
        return 场地.靠近(眼,目标,外缘(新.半径(件))).map(v->新.放到(件,v));
    }
}
