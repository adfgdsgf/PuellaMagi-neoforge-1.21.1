package com.v2t.puellamagi.foundation.world;

import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import java.util.function.Predicate;

/** 由脚下的实际碰撞面提供相对位移。离地后不保留乘客关系，也不接管物体自己的速度。 */
public record 移动表面(VoxelShape 形状) {
    // 与原版检查脚下支撑用的薄层一致。
    public static final double 探距=1e-6;

    public boolean 接住(AABB 盒) {
        if(!形状.bounds().intersects(盒.expandTowards(0,-探距,0))) return false;
        double 落差=形状.collide(Direction.Axis.Y,盒.move(0,探距,0),-2*探距);
        return 落差<0 && 落差>-2*探距;
    }

    public boolean 承重(Entity e) {
        return e.onGround() && e.getDeltaMovement().y<=0 && 接住(e.getBoundingBox());
    }

    /** 上方遇到实体或屋顶时，载物和表面共享这一段净空。 */
    public static double 上方净空(Entity e,double 上升) {
        if(上升<=0) return 上升;
        var 盒=e.getBoundingBox();
        var 世界=e.level();
        var 障碍=世界.getEntityCollisions(e,盒.expandTowards(0,上升,0));
        return Entity.collideBoundingBox(e,new Vec3(0,上升,0),盒,世界,障碍).y;
    }

    /** 由参照物带出的平移不能沿接触面回传给它本身。所有承载物仍服从相同的法向支撑。 */
    public static Vec3 承载位移(Vec3 位移, boolean 同一参照) {
        double 上升=Math.max(0,位移.y);
        return 同一参照 ? new Vec3(0,上升,0) : new Vec3(位移.x,上升,位移.z);
    }

    public static final int 无参照=0;

    public void 平移(Level 世界,Vec3 位移,Predicate<Entity> 可接触,int 平移参照) {
        if(位移.lengthSqr()==0) return;
        for(var e:世界.getEntities((Entity)null,形状.bounds().inflate(探距),可接触)) {
            if(!(e instanceof Player 玩家 ? 玩家.isLocalPlayer() : e.isControlledByLocalInstance())) continue;
            if(!承重(e) || 位移.y < -e.getGravity()) continue;
            // 只接触才能传递切向移动。表面下移时由物体自身重力决定是否跟得上。
            var 步=承载位移(位移,平移参照!=无参照 && e.getId()==平移参照);
            if(步.lengthSqr()==0) continue;
            // 表面已经横移出足底时失去接触。墙壁、台阶等仍由原版裁剪位移。
            var 盒=e.getBoundingBox();
            if(!形状.bounds().move(位移.x,0,位移.z).intersects(盒.expandTowards(0,-探距,0))) continue;
            Vec3 从=e.position();
            e.move(MoverType.SELF,步);
            // move 按静止地形判定着地。把移动后的脚底换回表面坐标系，按实际接触复核。
            if(!e.onGround() && 接住(e.getBoundingBox().move(位移.reverse())))
                e.setOnGroundWithMovement(true,e.position().subtract(从));
        }
    }
}
