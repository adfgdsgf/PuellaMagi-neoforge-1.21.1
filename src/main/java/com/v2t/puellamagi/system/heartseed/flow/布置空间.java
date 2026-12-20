package com.v2t.puellamagi.system.heartseed.flow;

import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.foundation.geometry.球形表面;
import com.v2t.puellamagi.foundation.geometry.球组;
import com.v2t.puellamagi.foundation.world.方块碰撞;
import com.v2t.puellamagi.system.magic.魔力表面;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Set;
import java.util.HashSet;

/** 客户端预览和服务端提交共用材料边界。空洞不参与占用，受阻时保留具体样本供显示。 */
public final class 布置空间 {
    private final BitSet 受阻=new BitSet();

    public static double 射程() {return 在场魔力团.范围();}

    public boolean 可用() {return 受阻.isEmpty();}
    public boolean 受阻(int 序号) {return 受阻.get(序号);}

    public static 布置空间 检查(Player 人,Vec3 中心,球组 形) {
        return 检查(人,中心,形,Set.of());
    }

    /** 已存在的相切材料由运动碰撞负责。续画只为新增或改变的体积申请空间。 */
    public static 布置空间 续接(Player 人,Vec3 中心,球组 形) {
        var 已有=人.getExistingData(模组附件.魔力显现).orElse(雾团快照.空);
        return 检查(人,中心,形,已占用(中心,已有));
    }

    static Set<球组.球> 已占用(Vec3 中心,雾团快照 已有) {
        if(已有.模式()!=操纵意图.方式.临场 || !已有.位置().equals(中心)) return Set.of();
        return new HashSet<>(已有.轮廓().各球());
    }

    private static 布置空间 检查(Player 人,Vec3 中心,球组 形,Set<球组.球> 已有) {
        var 结果=new 布置空间();
        var 场景=new 方块碰撞(人);
        var 眼=人.getEyePosition();
        var 区域=形.范围(中心);
        if(!场景.已加载(区域.minmax(new AABB(眼,眼)))) {
            结果.受阻.set(0,形.各球().size());
            return 结果;
        }
        var 障碍=new ArrayList<AABB>();
        场景.收集(区域,障碍::add);
        for(var 实体:人.level().getEntities((Entity)null,区域,魔力表面::参与碰撞))
            障碍.add(实体.getBoundingBox().deflate(Shapes.EPSILON));
        int 序=0;
        for(var 球:形.各球()) {
            if(已有.contains(球)) {序++;continue;}
            var 点=中心.add(球.偏移());
            if(!球组.点可达(场景,眼,点,射程())) 结果.受阻.set(序);
            else for(var 盒:障碍) {
                if(球形表面.相交(点,球.半径(),盒)) {
                    结果.受阻.set(序);
                    break;
                }
            }
            序++;
        }
        return 结果;
    }
}
