package com.v2t.puellamagi.foundation.world;

import com.v2t.puellamagi.foundation.geometry.球形表面;
import com.v2t.puellamagi.foundation.geometry.球组;
import com.v2t.puellamagi.foundation.geometry.球体扫掠;
import net.minecraft.world.phys.shapes.Shapes;
import java.util.List;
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
public final class 移动表面 {
    public static final double 探距=Shapes.BIG_EPSILON;
    /** Entity.move 仅在裁剪后的位移平方大于 1e-7 时提交坐标。 */
    public static final double 最小行程=Math.sqrt(Shapes.EPSILON);
    private final AABB 范围;
    private final VoxelShape[] 各面;
    private final Vec3 中心;
    private final 球组 轮廓;

    public 移动表面(VoxelShape 形状) {
        范围=形状.bounds();
        各面=new VoxelShape[]{形状};
        中心=Vec3.ZERO;
        轮廓=null;
    }

    public 移动表面(Vec3 中心,球组 轮廓) {
        this.中心=中心;
        this.轮廓=轮廓;
        范围=轮廓.范围(中心);
        各面=new VoxelShape[轮廓.各球().size()];
    }

    /** 仅为真正接近的局部创建原版碰撞形状，承重和平移始终以整个物体为单位。 */
    private VoxelShape 取面(int i,AABB 盒) {
        if(轮廓==null) return 各面[i].bounds().intersects(盒) ? 各面[i] : null;
        var 球=轮廓.各球().get(i);
        var 点=中心.add(球.偏移());
        if(!球.相交(点,盒)) return null;
        if(各面[i]==null) 各面[i]=new 球形表面(点,球.半径(),球.横径());
        return 各面[i];
    }

    public void 追加(AABB 盒,List<VoxelShape> 结果) {追加(盒,结果,null);}

    /** 参照物带着表面平移，不能把随行体积当作固定墙壁或低矮天花板。
     * 仍由脚下的实体表面承重。失去跟随关系后，所有方向均可阻挡。 */
    public void 追加(AABB 盒,List<VoxelShape> 结果,AABB 平移源) {
        if(!范围.intersects(盒)) return;
        if(平移源!=null) {
            // 参照物带着周围的形体一起走。只提交足底向下实际扫到的支撑平面。
            // 整颗球交回原版会同时裁剪横移，并让自动上台阶反向驱动自身。
            double 下探=盒.minY-平移源.minY;
            if(下探>=0) return;
            double 落差=下落距离(平移源,下探);
            if(落差>下探) 结果.add(net.minecraft.world.phys.shapes.Shapes.box(
                    平移源.minX,盒.minY-探距,平移源.minZ,平移源.maxX,平移源.minY+落差,平移源.maxZ));
            return;
        }
        for(int i=0;i<各面.length;i++) {
            var 面=取面(i,盒);
            if(面!=null) 结果.add(面);
        }
    }

    public void 追加(AABB 盒,List<VoxelShape> 结果,Entity 实体,int 平移参照) {
        var 自身=平移参照!=无参照 && 实体.getId()==平移参照 ? 实体.getBoundingBox() : null;
        追加(盒,结果,自身);
        if(自身==null || 轮廓==null || !范围.intersects(盒)) return;
        // 只对实际横移求夹在两物体之间的厚度。普通站姿、下落和沿面移动不产生反向牵引。
        var 差=盒.getCenter().subtract(自身.getCenter()).scale(2);
        if(Math.abs(差.x)+Math.abs(差.z)<=探距) return;
        var 障碍=new java.util.ArrayList<AABB>();
        double 外延=0;
        for(var 球:轮廓.各球()) 外延=Math.max(外延,球.半径()*2);
        for(var 块:实体.level().getBlockCollisions(实体,盒.inflate(外延))) 障碍.addAll(块.toAabbs());
        if(障碍.isEmpty()) return;
        夹持(自身,Direction.Axis.X,差.x,障碍,结果);
        夹持(自身,Direction.Axis.Z,差.z,障碍,结果);
    }

    /** 沿运动轴把材料往障碍方向推，球能继续移动的距离和身前空隙一起构成剩余行程。 */
    public void 夹持(AABB 源,Direction.Axis 轴,double 步,List<AABB> 地形,List<VoxelShape> 输出) {
        if(Math.abs(步)<=探距) return;
        double 符号=Math.signum(步);
        double 前=步>0?源.max(轴):源.min(轴);
        double 限=Math.abs(步);
        for(var 球:轮廓.各球()) {
            var 点=中心.add(球.偏移());
            if((点.get(轴)-源.getCenter().get(轴))*符号<=0) continue;
            var 侧=球体扫掠.离盒向量(点,源).with(轴,0);
            double 余=球.半径()*球.半径()-侧.lengthSqr();
            if(余<=0) continue;
            double 末=前+符号*(限+Math.sqrt(余));
            double 行程=(末-点.get(轴))*符号;
            if(行程<=0) continue;
            var 路=new 球体扫掠(点,点.with(轴,末),球.半径());
            var 碰=路.new 最近接触<Void>();
            for(var 块:地形) {
                // 只有相向的面之间才能夹住材料。侧边擦过的棱角允许材料沿切向让开。
                if(块.maxY<=源.minY || 块.minY>=源.maxY) continue;
                var 横=轴==Direction.Axis.X?Direction.Axis.Z:Direction.Axis.X;
                if(块.max(横)<=源.min(横) || 块.min(横)>=源.max(横)) continue;
                碰.检查(块,null);
            }
            if(!碰.命中() || 碰.外法向().get(轴)*符号>=0) continue;
            限=Math.max(0,限-行程*(1-碰.时刻()));
        }
        if(限>=Math.abs(步)) return;
        var 近=new Vec3(源.minX,源.minY,源.minZ).with(轴,前+符号*限);
        var 远=new Vec3(源.maxX,源.maxY,源.maxZ).with(轴,前+步+符号*探距);
        var 壁=new AABB(近,远);
        输出.add(Shapes.create(壁));
    }

    public double 下落距离(AABB 从,double 下探) {
        var 脚下=从.expandTowards(0,下探,0);
        if(!范围.intersects(脚下)) return 下探;
        double 剩=下探;
        for(int i=0;i<各面.length && 剩<0;i++) {
            var 面=取面(i,脚下);
            if(面!=null) 剩=面.collide(Direction.Axis.Y,从,剩);
        }
        return 剩;
    }

    public boolean 接住(AABB 盒) {
        double 落差=下落距离(盒.move(0,探距,0),-2*探距);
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

    /** 形变会移动质心。只把足底接触的那一小块材料的位移传给站立者。 */
    public Vec3 接触位移(AABB 盒,Vec3 新中心,球组 新形) {
        if(轮廓==null || 各面.length!=新形.各球().size()) return Vec3.ZERO;
        if(轮廓==新形) return 新中心.subtract(中心);
        var 从=盒.move(0,探距,0);
        var 脚下=从.expandTowards(0,-2*探距,0);
        for(int i=0;i<各面.length;i++) {
            var 面=取面(i,脚下);
            if(面==null) continue;
            double 落差=面.collide(Direction.Axis.Y,从,-2*探距);
            if(落差>=0 || 落差<=-2*探距) continue;
            var 旧=轮廓.各球().get(i);
            var 新=新形.各球().get(i);
            var 原点=中心.add(旧.偏移());
            var 位移=新中心.add(新.偏移()).subtract(原点);
            if(旧.横径()!=旧.半径() || 新.横径()!=新.半径()) {
                // 复原时横向收拢，站立者沿同一垂线升降，不能被拖向中心。
                var 新点=新中心.add(新.偏移());
                var 同步盒=盒.move(新中心.x-中心.x,0,新中心.z-中心.z);
                double 横距=球体扫掠.离盒向量(新点,同步盒).horizontalDistanceSqr();
                if(横距>=新.横径()*新.横径()) continue;
                double 高=新.半径()*Math.sqrt(1-横距/(新.横径()*新.横径()));
                return new Vec3(新中心.x-中心.x,新点.y+高-盒.minY,新中心.z-中心.z);
            }
            // 用接触时的单位法向跟踪球面上的同一点，压薄和复原都不应拖动贴住的一侧。
            var 径向=球体扫掠.离盒向量(原点,从.move(0,落差,0));
            return 位移.add(径向.scale(1-新.半径()/旧.半径()));
        }
        return Vec3.ZERO;
    }

    public void 平移(Level 世界,Vec3 新中心,球组 新形,Predicate<Entity> 可接触,int 平移参照) {
        if(中心.equals(新中心) && 轮廓==新形) return;
        for(var e:世界.getEntities((Entity)null,范围.inflate(探距),可接触)) {
            if(!(e instanceof Player 玩家 ? 玩家.isLocalPlayer() : e.isControlledByLocalInstance())) continue;
            if(!承重(e)) continue;
            var 盒=e.getBoundingBox();
            var 位移=接触位移(盒,新中心,新形);
            if(位移.y < -e.getGravity()) continue;
            // 只接触才能传递切向移动。表面下移时由物体自身重力决定是否跟得上。
            var 步=承载位移(位移,平移参照!=无参照 && e.getId()==平移参照);
            if(步.lengthSqr()<=最小行程*最小行程) continue;
            // 表面已经横移出足底时失去接触。墙壁、台阶等仍由原版裁剪位移。
            if(!接住(盒.move(步.x-位移.x,0,步.z-位移.z))) continue;
            Vec3 从=e.position();
            e.move(MoverType.SELF,步);
            // move 按静止地形判定着地。把移动后的脚底换回表面坐标系，按实际接触复核。
            if(!e.onGround() && 接住(e.getBoundingBox().move(位移.reverse())))
                e.setOnGroundWithMovement(true,e.position().subtract(从));
        }
    }
}
