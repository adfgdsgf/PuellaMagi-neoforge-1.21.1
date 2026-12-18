package com.v2t.puellamagi.foundation.world;

import com.v2t.puellamagi.foundation.physics.弹性碰撞;
import com.v2t.puellamagi.foundation.physics.盒体运动;
import com.v2t.puellamagi.foundation.physics.质量属性;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** 服务器上的盒体与方块、其他盒体之间的接触。实体位置取中心，姿态同步留给载体。 */
public final class 世界刚体 {
    public interface 载体 extends 质量属性.载体 {
        世界刚体 刚体();
    }

    private final Entity entity;
    private final 盒体运动 body;
    private final 弹性碰撞 material;
    private List<AABB> resting;
    private Vec3 restCenter;

    public 世界刚体(Entity entity, 盒体运动 body, 弹性碰撞 material) {
        this.entity=entity;
        this.body=body;
        this.material=material;
    }

    public 盒体运动 运动() { return body; }

    private double 滑度(Vec3 point) {
        var pos=BlockPos.containing(point);
        var level=entity.level();
        return level.getBlockState(pos).getFriction(level,pos,entity);
    }

    private boolean 静止() {
        return entity.position().equals(restCenter) && entity.getDeltaMovement().lengthSqr()==0;
    }

    public void 推进() {
        var level=entity.level();
        Vec3 v=entity.getDeltaMovement(), c=entity.position();
        double gravity=entity.getGravity();
        var region=new AABB(c,c.add(v)).inflate(body.半径()+gravity);
        List<AABB> terrain=new ArrayList<>();
        for (var shape:level.getBlockCollisions(entity,region)) terrain.addAll(shape.toAabbs());

        // 下方受支撑的接触面在重力方向传递压力。横向撞击仍能推走它。
        var others=new ArrayList<世界刚体>();
        for (var e:level.getEntities(entity,region,candidate -> candidate instanceof 载体)) {
            var other=((载体)e).刚体();
            if (other==null) continue;
            var box=e.getBoundingBox();
            if (other.静止() && entity.getBoundingBox().minY>=box.maxY-1e-6) terrain.add(box);
            else others.add(other);
        }
        if (静止() && terrain.equals(resting)) return;

        var result=body.推进(c,v,gravity,material,terrain,this::滑度);
        entity.setPos(result.中心());
        entity.setDeltaMovement(result.速度());
        entity.setOnGround(result.着地());
        boolean sleep=result.着地() && result.速度().lengthSqr()==0 && body.角速度().lengthSqr()==0;
        resting=sleep ? terrain : null;
        restCenter=sleep ? entity.position() : null;
        for (var other:others) {
            var e=other.entity;
            if (!entity.getBoundingBox().intersects(e.getBoundingBox())) continue;
            var pair=body.互碰(entity.position(),entity.getDeltaMovement(),other.body,e.position(),
                    e.getDeltaMovement(),material,gravity);
            if (pair==null) continue;
            Vec3 blocked=other.应用接触(pair.对方(),Vec3.ZERO);
            Vec3 left=应用接触(pair.本体(),blocked);
            if (left.lengthSqr()>0) other.限位(left.reverse());
        }
    }

    private Vec3 应用接触(盒体运动.校正 correction,Vec3 blocked) {
        resting=null;
        restCenter=null;
        entity.setDeltaMovement(correction.速度());
        return 限位(correction.位移().subtract(blocked));
    }

    /** 被地板或墙挡住的位移交给另一侧承担。 */
    private Vec3 限位(Vec3 shift) {
        Vec3 allowed=Entity.collideBoundingBox(entity,shift,entity.getBoundingBox(),entity.level(),List.of());
        entity.setPos(entity.position().add(allowed));
        return shift.subtract(allowed);
    }
}
