package com.v2t.puellamagi.system.heartseed.flow;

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

    static final double 空中初距=3;

    public static double 射程() {return 在场魔力团.范围();}

    public boolean 可用() {return 受阻.isEmpty();}
    public boolean 受阻(int 序号) {return 受阻.get(序号);}

    public static 布置空间 检查(Player 人,Vec3 中心,球组 形,魔力作用 作用) {
        var 结果=new 布置空间();
        结果.检查区域(人,new 方块碰撞(人),中心,形,Set.of(),形.范围(中心),0,形.各球().size(),true,作用);
        return 结果;
    }

    /** 已存在的相切材料由运动碰撞负责。续画只为新增或改变的体积申请空间。 */
    public static 布置空间 续接(Player 人,long 编号,Vec3 中心,球组 形,魔力作用 作用) {
        var 已有=雾群快照.读取(人).取(编号);
        return 沿线(人,中心,形,已占用(中心,已有),作用);
    }

    static Set<球组.球> 已占用(Vec3 中心,雾团快照 已有) {
        if(已有.模式()!=操纵意图.方式.临场 || !已有.位置().equals(中心)) return Set.of();
        return new HashSet<>(已有.轮廓().各球());
    }

    /** 固定段已经通过起手选取和沿程扫掠。按连续样本分段查询，不要求从眼睛看得到整条旧段。 */
    static 布置空间 沿线(Player 人,Vec3 中心,球组 形,Set<球组.球> 已有,魔力作用 作用) {
        var 结果=new 布置空间();
        var 场景=new 方块碰撞(人);
        var 列=形.各球();
        for(int 首=0;首<列.size();) {
            int 末=首+1;
            var 区域=列.get(首).范围();
            while(末<列.size() && 列.get(末).偏移().distanceToSqr(列.get(首).偏移())
                    <=net.minecraft.core.SectionPos.SECTION_SIZE*net.minecraft.core.SectionPos.SECTION_SIZE) {
                区域=区域.minmax(列.get(末++).范围());
            }
            结果.检查区域(人,场景,中心,形,已有,区域.move(中心),首,末,false,作用);
            首=末;
        }
        return 结果;
    }

    private void 检查区域(Player 人,方块碰撞 场景,Vec3 中心,球组 形,Set<球组.球> 已有,AABB 区域,int 首,int 末,boolean 需瞄准,魔力作用 作用) {
        var 眼=人.getEyePosition();
        if(!场景.可查询(需瞄准?区域.minmax(new AABB(眼,眼)):区域)) {
            受阻.set(首,末);
            return;
        }
        var 障碍=new ArrayList<AABB>();
        场景.收集(区域,障碍::add);
        if(作用.实体化()) for(var 实体:人.level().getEntities((Entity)null,区域,魔力表面::参与碰撞))
            障碍.add(实体.getBoundingBox().deflate(Shapes.EPSILON));
        for(int 序=首;序<末;序++) {
            var 球=形.各球().get(序);
            if(已有.contains(球)) continue;
            var 点=中心.add(球.偏移());
            if(需瞄准 && !球组.点可达(场景,眼,点,射程())) 受阻.set(序);
            else for(var 盒:障碍) if(球形表面.相交(点,球.半径(),盒)) {
                受阻.set(序);
                break;
            }
        }
    }
}
