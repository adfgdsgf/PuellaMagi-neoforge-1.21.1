package com.v2t.puellamagi.system.heartseed.flow;

import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.foundation.energy.能量截面;
import com.v2t.puellamagi.foundation.geometry.球体扫掠;
import com.v2t.puellamagi.foundation.geometry.滑移碰撞;
import com.v2t.puellamagi.foundation.magic.魔力结构;
import com.v2t.puellamagi.foundation.physics.承托展开;
import com.v2t.puellamagi.foundation.physics.环境动力;
import com.v2t.puellamagi.foundation.physics.路径约束;
import com.v2t.puellamagi.foundation.physics.位置追随;
import com.v2t.puellamagi.foundation.physics.随动参照;
import com.v2t.puellamagi.foundation.world.交互工具;
import com.v2t.puellamagi.foundation.world.实体动力;
import com.v2t.puellamagi.foundation.world.方块碰撞;
import com.v2t.puellamagi.foundation.world.移动表面;
import net.minecraft.world.phys.AABB;
import com.v2t.puellamagi.system.magic.维持体;
import com.v2t.puellamagi.system.magic.魔力接触;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.Vec3;
import com.v2t.puellamagi.system.magic.接触感应;
import com.v2t.puellamagi.system.magic.约束场;
import java.util.Optional;

/** 一份受持续供给的魔力。目标位置来自玩家，世界中的位置只由实际运动产生。 */
final class 在场魔力团 extends 维持体 {
    static final 魔力结构 原型=new 魔力结构(new 能量截面(1,魔力造型.初始半径),1);
    static final double 半径=原型.截面().半径();
    static final double 最近=2*半径;
    private 造型姿态 姿态=造型姿态.初始;
    private boolean 在场=true;
    private long 编号;
    private Vec3 法向=Vec3.ZERO;

    private 魔力作用 作用=魔力作用.普通;
    private 接触感应 感应;
    private 约束场 约束;
    @Override public 接触感应 感应器() {return 感应;}
    @Override public 约束场 约束场() {return 约束;}
    @Override public 路径约束 接触路径(Vec3 中心) {
        return 姿态.接触路径(接触轮廓(),位置(),中心);
    }
    @Override public double 感应位置(Vec3 碰) {
        if(姿态.形().直段或点()) return super.感应位置(碰);
        var 形=接触轮廓();
        return (double)形.最近样本(碰.subtract(位置()))/Math.max(1,形.各球().size()-1);
    }
    @Override public long 约束编号() {return 编号;}

    void 标记(long 编号,Vec3 法向,魔力作用 作用) {
        if(!作用.有(魔力作用.种类.感应)) 感应=null;
        else if(感应==null || this.编号!=编号) 感应=new 接触感应(编号);
        约束=作用.约束场();
        this.作用=作用;
        this.编号=编号;
        if(编号!=雾群快照.作品 || this.法向.lengthSqr()==0) this.法向=法向;
    }
    Vec3 放置方向() {return 法向;}
    private boolean 受扰;
    private int 平移参照;
    private final 随动参照 随动=new 随动参照();
    private 参照帧 布置帧;
    private 造型姿态 待提交=姿态;
    private 操纵意图.方式 模式;
    private Vec3 偏移=Vec3.ZERO;
    private Vec3 本刻移动=Vec3.ZERO;
    private 承托展开 展开;
    private long 引出时刻;

    static 位置追随 推力(double 份量) {
        return new 位置追随(份量,心之种配置.操纵驱动出力.get()*心之种配置.单位推力.get(),心之种配置.操纵速度.get());
    }

    static double 范围() {return 心之种配置.操纵范围.get();}
    private static Vec3 起点(ServerPlayer p) {
        return p.getEyePosition().add(p.getLookAngle().scale(最近));
    }

    static Optional<在场魔力团> 引出(ServerPlayer p,操纵意图 意图,魔力作用 作用) {
        var 场景=new 方块碰撞(p);
        var 参照=意图.参照();
        var 导向=参照.读取(p,false,参照.方案().造型().半径());
        var 系=导向.坐标();
        var 姿态=参照.姿态(系);
        var 形=姿态.展开();
        var 目标=导向.目标(意图.距离(),Vec3.ZERO);
        var 边界=系.局部边界().move(系.中心());
        if(作用.实体化() && 参照.方案().布置().filter(v->v.贴面()).isPresent() && 承托展开.贴底(边界,目标,形)) {
            if(!场景.已加载(形.范围(目标).minmax(边界))) return Optional.empty();
            return 承托展开.求解(场景,边界,目标,形).map(展开->{
                var 初=展开.初始();
                var 团=new 在场魔力团(p,初.中心());
                团.姿态=团.待提交=姿态;
                团.设置轮廓(初.轮廓());
                团.展开=展开;
                团.引出时刻=p.level().getGameTime();
                if(!参照.方案().跟随位置()) 团.偏移=系.转到局部(new Vec3(0,展开.抬升(),0));
                return 团;
            });
        }
        if(参照.方案().定点布置()) {
            // 固定作品在指定空间形成，不能把整个轮廓从眼前扫过途中的实体。
            var 空间=意图.模式()==操纵意图.方式.临场 && 形.各球().size()>1
                    ? 布置空间.沿线(p,目标,形,java.util.Set.of(),作用) : 布置空间.检查(p,目标,形,作用);
            if(!空间.可用()) return Optional.empty();
            var 团=new 在场魔力团(p,目标);
            团.姿态=团.待提交=姿态;
            团.设置轮廓(形);
            return Optional.of(团);
        }
        var 点=起点(p);
        var 路=new 球体扫掠(p.getEyePosition(),点,参照.方案().造型().半径());
        if(!场景.已加载(路.范围()) || 路.扫过(场景).命中() || !场景.可放置(形,点)) return Optional.empty();
        return Optional.of(new 在场魔力团(p,点));
    }

    private 在场魔力团(ServerPlayer p, Vec3 点) {super(p,原型,点,.3);}

    record 留影(Vec3 位置,Vec3 速度,Vec3 偏移,造型姿态 姿态) {}
    留影 留影() { return new 留影(位置(),速度(),偏移,姿态); }

    static 在场魔力团 恢复(ServerPlayer p, 留影 记录) {
        var 团 = new 在场魔力团(p,记录.位置());
        团.偏移 = 记录.偏移();
        团.姿态 = 团.待提交 = 记录.姿态();
        团.设置轮廓(团.姿态.展开());
        团.驱动(记录.速度(),推力(团.截面().份量()));
        return 团;
    }

    void 重置位移() {结束展开();偏移=本刻移动=Vec3.ZERO;}

    private void 结束展开() {
        if(展开==null) return;
        展开=null;
        目标轮廓(姿态.展开());
    }

    void 接收移动(Vec3 局部) {
        本刻移动=局部.yRot((float)-Math.toRadians(来源().getYRot()));
    }

    @Override protected boolean 供能中() {return 在场 && 来源().isAlive() && !来源().isSpectator();}
    /** 从准星取一次可见落点，实际飞行仍从魔力团所在位置开始。 */
    Vec3 瞄准点() {
        return 交互工具.准星(来源(),范围(),this::可触及).终点();
    }

    @Override protected void 运动受扰() {受扰=true;}

    操纵意图 操纵(操纵意图 意图) {
        var 人=来源();
        var 推力=推力(截面().份量());
        var 参照=意图.参照();
        var 导向=参照.读取(人,意图.模式()==操纵意图.方式.引导,参照.方案().造型().半径());
        var 系=导向.坐标();
        if(展开!=null) {
            if(意图.模式()!=操纵意图.方式.随行 || 受扰 || 本刻移动.lengthSqr()>0 || 意图.距离()!=参照.初距()) {
                结束展开();
            } else {
                // 先提交接触，再长出厚度。随行参照从展开后的站位起算，避免把抬升再次作为输入。
                if(人.level().getGameTime()==引出时刻) return 意图;
                var 步=展开.推进(轮廓(),推力);
                展开至(步.中心(),步.轮廓(),推力);
                if(展开.完成(步)) {
                    展开=null;
                    布置帧=null;
                    随动.重置(null);
                }
                return 意图;
            }
        }
        if(意图.接手中()) 更新姿态(参照,导向);
        if (意图.接手中() && 本刻移动.lengthSqr()>0) {
            // 按输入积分相对位移。遇阻不积攒指令，解除阻挡后不会补走整段行程。
            double 步长=Math.min(推力.巡航速度(),推力.每刻冲量()/推力.惯性());
            var 中心=导向.目标(意图.距离(),Vec3.ZERO);
            var 期望=中心.add(系.转到世界(偏移)).add(本刻移动.scale(步长));
            var 下步=滑移碰撞.限长(位置(),期望,步长);
            偏移=系.转到局部(滑移碰撞.限长(人.getEyePosition(),下步,范围()).subtract(中心));
        }
        本刻移动=Vec3.ZERO;
        var 目标=导向.目标(意图.距离(),偏移);
        布置帧=null;
        if(意图.接手中() && 平移参照!=0) {
            布置帧=new 参照帧(参照.指定().orElse(人),目标);
            驱动(随动.驱动(推力,布置帧.位置(),位置(),速度(),目标),推力);
            return 意图;
        }
        // 固定布置仍有施放时的贴合边界。它只约束材料形变，不参与平移或实体跟踪。
        if(意图.接手中() && 参照.方案().布置().filter(v->v.贴面()).isPresent())
            布置帧=new 参照帧(系.局部边界().move(系.中心()),目标);
        var 步=意图.推进(推力,位置(),速度(),目标,受扰);
        驱动(步.速度(),推力);
        return 步.后续();
    }

    @Override protected boolean 可触及(Entity e) {
        if(!e.isAlive() || e.isSpectator() || e.noPhysics || e.isPassenger() || 实体动力.逆质量(e)==0) return false;
        return e instanceof ItemEntity || e instanceof LivingEntity 目标 && 目标.isPushable()
                && 魔力接触.可作用(来源(),目标);
    }

    @Override protected 参照帧 参照快照() {return 布置帧;}
    @Override protected int 平移参照() { return 平移参照; }

    @Override public 环境动力 动力() {
        if(!作用.有施力或阻滞()) return 环境动力.空;
        double 冲量=驱动冲量();
        double 阻力=作用.有(魔力作用.种类.阻滞)?冲量:0;
        return new 环境动力(作用.方向(姿态,法向).scale(冲量),阻力,阻力/(截面().份量()*截面().半径()));
    }

    @Override public boolean 实体化() {return 作用.实体化();}
    @Override protected 移动表面 接触面(Entity 实体,AABB 盒) {
        if(!实体化()) return null;
        if(实体.getId()==平移参照) {
            var 已提交=雾群快照.读取(来源()).取(编号);
            if(已提交.半径()>0 && 已提交.平移参照()==平移参照) return 已提交.接触面(来源(),实体,盒);
        }
        return super.接触面(实体,盒);
    }

    /** 原地延展只应用已按路径验过的轮廓，避免结算后重新扫描整片外接空间。 */
    void 应用轮廓(造型姿态 新,com.v2t.puellamagi.foundation.geometry.球组 形) {
        设置轮廓(形);
        姿态=待提交=新;
    }

    /** 同一作品转动时只改变期望轮廓，实际触面由本次世界步连续扫掠。 */
    private boolean 更新造型(造型姿态 新) {
        if(待提交.equals(新)) return true;
        var 形=新.展开();
        if(!新.形().equals(姿态.形()) || 形.各球().size()!=轮廓().各球().size()) {
            if(!可放置(形)) return false;
            应用轮廓(新,形);
        } else 目标轮廓(形);
        待提交=新;
        return true;
    }

    private boolean 更新姿态(施放参照 参照,施放参照.导向 导向) {
        if(!更新造型(参照.姿态(导向.坐标()))) return false;
        if(作用.有(魔力作用.种类.施力) && 参照.方案().造型().类别()==魔力造型.种类.点)
            法向=导向.朝向();
        return true;
    }

    boolean 显现(操纵意图 意图) {
        var 参照=意图.参照();
        if(意图.接手中()
                && !更新姿态(参照,参照.读取(来源(),意图.模式()==操纵意图.方式.引导,参照.方案().造型().半径()))) return false;
        受扰=false;
        模式=意图.模式();
        int 新参照=参照.平移参照(来源(),模式);
        if(新参照!=平移参照) {
            平移参照=新参照;
            布置帧=平移参照==0?null:new 参照帧(参照.指定().orElse(来源()),位置());
            随动.重置(布置帧==null?null:布置帧.位置());
        }
        同步();
        return true;
    }
    @Override protected void 移动后(Vec3 从,Vec3 到) {
        姿态=待提交;
        同步();
    }
    private void 同步() {
        var 随行=平移参照==0 || 展开!=null?null:布置帧;
        var 现=new 雾团快照(位置(),模式,平移参照,姿态,接触轮廓(),
                随行==null?null:随行.位置(),随行==null?Vec3.ZERO:随行.偏移());
        if(在场) 雾群快照.发布(来源(),编号,法向,现,作用,约束);
    }
    void 收回() {
        在场=false;
        雾群快照.发布(来源(),编号,法向,null,作用,约束);
    }
}
