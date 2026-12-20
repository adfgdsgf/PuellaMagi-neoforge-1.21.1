package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.system.heartseed.cost.魔力观测;
import com.v2t.puellamagi.system.heartseed.cost.魔力观测.指标;
import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.foundation.input.拖动输入;
import com.v2t.puellamagi.foundation.rope.受载路径;
import com.v2t.puellamagi.foundation.rope.柔索运动;
import com.v2t.puellamagi.foundation.rope.附着跨度;
import com.v2t.puellamagi.foundation.rope.垂度;
import com.v2t.puellamagi.foundation.rope.张力;
import com.v2t.puellamagi.foundation.rope.弹射行程;
import com.v2t.puellamagi.foundation.rope.断裂运动;
import com.v2t.puellamagi.foundation.rope.沿线传递;
import com.v2t.puellamagi.foundation.rope.绕线路径;
import com.v2t.puellamagi.foundation.rope.绳摆;
import com.v2t.puellamagi.foundation.rope.联合张力;
import com.v2t.puellamagi.foundation.world.实体动力;
import com.v2t.puellamagi.foundation.world.方块碰撞;
import com.v2t.puellamagi.foundation.geometry.碰撞场景;
import com.v2t.puellamagi.foundation.world.游离方块;
import com.v2t.puellamagi.system.heartseed.weave.anchor.方块锚点;
import com.v2t.puellamagi.system.heartseed.weave.anchor.线端;
import com.v2t.puellamagi.system.heartseed.weave.physics.丝线承载;
import com.v2t.puellamagi.system.heartseed.weave.physics.方块牵出;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/** 每份会话独立持有运动轨迹。目标长度来自操作，实际长度由同一条收放曲线供两端采样。 */
final class 牵引控制 {
    private 连线 当前;
    private final 垂线跟踪 残段=new 垂线跟踪();
    private final 线端支撑 支撑=new 线端支撑();

    void 收集垂线(ServerPlayer p,List<垂线快照.残段> result) {
        残段.采样(p,当前,result);
    }
    private boolean 等待端点;
    private List<Vec3> 最近路径=List.of();

    boolean 可见() { return !等待端点; }
    private 受载路径 上刻线形;
    private 线端场景 上刻附着=new 线端场景(null,null);
    List<Vec3> 固定支点() { return 上刻附着.固定(轨迹.支点()); }
    private final 柔索运动 运动=new 柔索运动();
    private List<Vec3> 已采样=List.of();
    private 材料帧 形状=材料帧.空;
    材料帧 线形() {
        if(当前.已断()) return 材料帧.空;
        if(已采样!=运动.点列()) {
            已采样=运动.点列();
            形状=材料帧.采样(已采样);
        }
        return 形状;
    }
    private final 垂度 松垂 = new 垂度();
    垂度.帧 垂度帧() { return 松垂.当前帧(); }
    private 丝线快照 轨迹 = 丝线快照.准备;

    private double 路长;
    private double 自然长度;

    boolean 传递中() { return 传力.有信号(); }
    boolean 已绷紧() { return 路长 > 松弛长度() && 线.拉力() > 0; }
    Vec3 近支点() {
        var pivots = 轨迹.支点();
        if (!pivots.isEmpty()) return 当前.手持() ? pivots.getFirst() : pivots.getLast();
        return (当前.手持() ? 轨迹.固定点() : 轨迹.线根()).orElseThrow();
    }

    private double 松弛长度() { return 自然长度 * (1+线.永久应变()); }

    double 刚度() { return 当前.材料().物性().刚度(自然长度); }

    double 储能() {
        return 当前.材料().物性().曲线().储能(自然长度,路长,线.永久应变());
    }

    /** 供线未到上限时材料没有被拉伸。以既有绕点计算新位置对伸长的贡献。 */
    double 手持储能(Vec3 point) {
        var anchor = 轨迹.固定点().orElse(null);
        if (anchor == null) return 0;
        double span = 绕线路径.长度(point,anchor,轨迹.支点());
        return 当前.材料().物性().曲线().储能(当前.上限(),span,线.永久应变());
    }

    double 负荷() {
        return Math.min(1,线.拉力()/当前.材料().物性().截面().极限拉力());
    }

    private final 沿线传递<拖动输入> 传力 = new 沿线传递<>();
    private double 甩动朝向;

    double 实际长度(ServerPlayer p) {
        return 轨迹.工作长度(p.level().getGameTime(), 路长, 当前.甩动中());
    }

    private final 实线 线 = new 实线(() -> 悬丝.约束.连线(轨迹,松弛长度()),() -> {});
    丝线快照 快照() { return 轨迹; }
    boolean 已限长() { return 当前 != null && 当前.限长().isPresent(); }
    List<Vec3> 继承支点(线端 head) {
        if (当前 == null || 当前.已断()) return List.of();
        if (当前.线头().equals(head)) return 固定支点();
        return 当前.线根().filter(head::equals).isPresent() ? 固定支点().reversed() : List.of();
    }

    void 更新(ServerPlayer p, 连线 next) {
        if (next.equals(当前)) return;
        var material = next.材料();
        var pivots = 继承支点(next.线头());
        var previous = 当前;
        double before = previous == null ? next.目标长度() : 实际长度(p);
        // 方块脱离地形只更换了端点的表示，同一次甩动仍沿原线传递。
        var gesture = next.手势().orElse(null);
        var last = previous == null ? null : previous.手势().orElse(null);
        if (gesture == null || last == null || last.getClass() != gesture.getClass()
                || !next.同一条(previous) && !gesture.equals(last)) {
            传力.清空();
            甩动朝向 = 0;
        }
        if (gesture != null && !gesture.松手() && !gesture.equals(last)) 传力.送入(gesture.手势());
        当前 = next;
        等待端点 = false;
        if (next.已断()) {
            残段.更新(next,线.线体()==null ? List.of() : 线.线体().路径());
            上刻线形 = null;
            线.释放();
            return;
        }
        boolean same = next.同一条(previous);
        if (!same) {
            支撑.清空();
            上刻线形 = null;
            松垂.清空();
            运动.清空();
        }
        long now = p.level().getGameTime();
        double speed = 心之种配置.收线速度.get();
        if (same) {
            if (!next.同一收放(previous)) {
                var base = 轨迹.定长(before, now);
                轨迹 = next.方式() == 连线.收放方式.静置
                        ? base.定长(next.目标长度(),now)
                        : base.收放(next.目标长度(), speed, 心之种配置.收放步长.get(), 心之种配置.牵引限速.get(), now);
            }
        } else {
            var pair = next.解析(p).orElse(null);
            if (pair == null) { 等待端点=true; return; }
            支撑.跟踪(pair);
            var start = pair.起();
            var end = pair.止();
            最近路径=List.of(start.位置(),end.位置());
            int rootId = next.手持() ? 0 : start.实体().map(Entity::getId).orElse(0);
            int headId = end.实体().map(Entity::getId).orElse(0);
            自然长度 = 路长 = next.目标长度();
            轨迹 = new 丝线快照(next.手持() || rootId != 0 ? Optional.empty() : Optional.of(start.位置()),
                    headId == 0 ? Optional.of(end.位置()) : Optional.empty(),headId,pivots,
                    自然长度,自然长度,speed,now,List.of(),material.股数(),rootId,next.上限(),0,
                    next.线根().map(线端::局部).orElse(Vec3.ZERO),next.线头().局部());
        }
        轨迹 = 轨迹.并股(material.股数()).限制(next.上限());
    }

    void 位置(java.util.function.Consumer<Vec3> 收集) {
        if (线.线体()!=null) 最近路径=线.线体().路径();
        com.v2t.puellamagi.foundation.world.区块维持.沿线(最近路径,收集);
    }

    /** 目标下线时只撤下该段的碰撞和显示，保留材料、路径与锚点的 UUID。 */
    private Supplier<Optional<连线>> 等待() {
        if (!等待端点) {
            if (线.线体()!=null) 最近路径=线.线体().路径();
            线.释放();
            上刻线形=null;
            等待端点=true;
            传力.清空();
        }
        return () -> Optional.of(当前);
    }

    void 恢复(List<Vec3> 支点, double 应变, 材料帧 历史) {
        运动.恢复(历史.点());
        线.延展(应变);
        轨迹 = 轨迹.绕过(支点,List.of()).延展(应变);
    }

    void 结束() { 线.释放(); }

    Optional<连线> 推进(ServerPlayer p) {
        var batch = new 联合张力();
        var forces = new 实体动力.合力();
        var finish = 采样(p,batch,forces,null,false);
        batch.求解();
        var next = finish.get();
        forces.施加(p,心之种配置.牵引破坏方块,线端::可连接);
        return next;
    }

    Supplier<Optional<连线>> 采样(ServerPlayer p, 联合张力 batch, 实体动力.合力 forces,
                              联合张力.释放源 source, boolean mobile) {
        if (当前.手持() && p.isFakePlayer()) return () -> Optional.of(当前);
        if (当前.已断()) {
            return () -> 残段.检查支撑(p,当前,支撑);
        }
        if (线.已断()) return () -> 当前.保留(线.挂住());
        var pair = 当前.解析(p).orElse(null);
        if (pair == null) {
            var lost=支撑.脱落(p,当前);
            if(lost.isEmpty()) return 等待();
            return () -> 支撑.解开(p,当前,lost,轨迹,松弛长度(),线.线体()==null ? 最近路径 : 线.线体().路径());
        }
        支撑.跟踪(pair);
        if (等待端点) {
            var 旧=当前;
            var 先前=轨迹;
            var 地形=固定支点();
            var 旧形=线形();
            当前=null;
            更新(p,旧.停手());
            恢复(地形,先前.永久应变(),旧形);
        }
        var a = pair.起();
        var b = pair.止();
        var attached=pair.场景(p,当前.材料().物性().半径());
        var terrain=new 方块碰撞(p);
        var world = attached.加入(terrain,a.位置(),b.位置());
        var bends = 绕线路径.求解(a.位置(), b.位置(), 固定支点(), world,attached.半径()).orElse(null);
        if (bends == null) return 等待();
        var material = 当前.材料();
        var rope = material.物性();
        var tension = rope.约束(心之种配置.牵引限速.get()).已延展(线.永久应变());
        var spring = source != null && source.主动() ? tension.释放(rope.碰撞().轻载恢复系数()) : tension;
        long now = p.level().getGameTime();
        路长 = 绕线路径.长度(a.位置(), b.位置(), bends);
        double supply = 轨迹.工作长度(now,路长);
        boolean returning = 当前.手持() && source != null;
        boolean self = returning || 当前.手持() && 轨迹.收紧中(now)
                && (当前.方式() == 连线.收放方式.牵身 || b.实体().isEmpty());
        double density = rope.线密度();
        if (传力.有信号() && 当前.手势().isPresent()) {
            var gesture = 当前.手势().orElseThrow().手势();
            double distance = Math.max(路长,当前.目标长度()) * (1 - gesture.响应());
            传力.推进(distance, rope.抗拉刚度(), density);
        }
        var target = b.实体().orElse(null);
        if (target instanceof 游离方块 block) block.维持();
        if (a.实体().orElse(null) instanceof 游离方块 block) block.维持();
        double restSpeed = 心之种配置.停摆速度.get();
        var velocity = target == null ? Vec3.ZERO : target.getDeltaMovement();
        boolean swinging = 当前.甩动中() && (传力.有信号()
                || target != null && velocity.lengthSqr() > restSpeed * restSpeed);
        var next = 当前;
        if (!swinging) {
            if (轨迹.随行(now, 路长)) next = 当前.随行(supply);
            else if (当前.甩动中()) next = 当前.停手();
        }
        // 位移、伸长和收线速度必须对应同一段时间。连续输入会重设曲线，以上次实际结算的长度为准。
        double previous = 自然长度;
        自然长度 = next.随行() ? supply : 实际长度(p);
        if (next.随行() && (轨迹.目标长度()!=supply || 轨迹.起始长度()!=supply))
            轨迹 = 轨迹.定长(supply,now);
        double reel = next.随行() ? 0 : previous - 自然长度;
        double reach = 心之种配置.接触扫掠距离.get();
        var last = bends.equals(轨迹.支点()) ? 上刻线形 : null;
        var load = 丝线承载.检测(p,轨迹.根实体(),轨迹.目标实体(),a.位置(),b.位置(),bends,last,reach,world).orElse(null);
        if (load == null) return 等待();
        var span=attached.分跨(load.路径());
        var start = 受力端(a,last == null ? null : last.起点(),reach,!当前.手持() || self || mobile).随体(span.根段());
        var end = 受力端(b,last == null ? null : last.终点(),reach,!self).随体(span.头段());
        var drive = swinging && 传力.有信号() ? 驱动(p,span.自由(),material,velocity,end.逆质量()) : Vec3.ZERO;
        var swing = swinging
                ? 绳摆.求解(span.自由(),Math.max(0,松弛长度()-span.贴附长()),velocity,end.逆质量(),drive,心之种配置.摆动限速.get(),density)
                : 绳摆.静止;
        double reserve = next.随行() && !returning ? Math.max(0,next.上限()-自然长度) : 0;
        var sample = spring.采样(start,end,load.路径().支点(),自然长度,load.侧压(),reel,swing,reserve);
        double arrival = 线.拉力() > 0 || swinging || reel != 0 ? 0 : load.首触();
        var ticket = batch.登记(sample,线.拉力(),arrival,source);
        var result = next;
        return () -> {
            var change = ticket.结果();
            if (!线.已断()) 丝线掌控.反馈(p,rope,sample,change.拉力(),load.路径());
            if (!change.断裂() && !线.已断()) 线.延展(sample.永久应变());
            var geometry=new 本刻线形(pair,attached,bends,load,span,terrain,world);
            return 落实(p,result,geometry,spring,drive,change,forces);
        };
    }

    /** 联算前采集的同一刻几何。施力、分断、拦截和同步都使用这次采样。 */
    private record 本刻线形(连线.两端 两端,线端场景 附着,List<Vec3> 支点,丝线承载 负载,
                         附着跨度 跨度,碰撞场景 地形,碰撞场景 场景) {}

    private Optional<连线> 落实(ServerPlayer p, 连线 next, 本刻线形 geometry, 张力 spring,
                            Vec3 drive, 张力.结果 change, 实体动力.合力 forces) {
        if (线.已断()) return 当前.保留(线.挂住());
        魔力观测.记录(p, 指标.张力, change.拉力());
        var a=geometry.两端.起();
        var b=geometry.两端.止();
        var bends=geometry.支点;
        var load=geometry.负载;
        var contact = load.接触();
        var path = load.路径();
        a.实体().ifPresent(first -> b.实体().ifPresent(second -> forces.相连(first,second)));
        a.实体().ifPresent(e -> forces.加入(e,change.起点增速()));
        b.实体().ifPresent(e -> forces.加入(e,change.终点增速()));
        load.汇入(p,forces,change.接触(),next.材料().物性());
        上刻附着=geometry.附着;
        if (!bends.equals(轨迹.支点()) || !contact.equals(轨迹.接触())) {
            轨迹 = 轨迹.绕过(bends, contact);
        }
        轨迹 = 轨迹.延展(线.永久应变());
        // 张力只取拉直所需的最短路径，拦截、切断与选线取实际铺开的材料。
        var fall = 松垂.推进(绕线路径.长度(path.起点(),path.终点(),path.支点()),松弛长度());
        上刻线形 = 运动.推进(geometry.跨度,松弛长度(),next.材料().物性(),geometry.地形,geometry.场景,fall,change.拉力());
        var points=运动.点列().isEmpty() ? path.点列() : 运动.点列();
        if (change.断裂()) {
            var recoil = 断裂运动.释放(next.材料().物性(),change.拉力(),spring.限速(),Vec3.ZERO,自然长度);
            double cut=path.受力里程(path.主要受力体());
            // 有明确受力里程时沿承力弧分割。自由甩断沿本刻真实的材料路径分割。
            线.拉断(p,next.材料().股数(),cut<0 ? points : path.点列(),cut,recoil);
            return 当前.保留(线.挂住());
        }
        线.布设(p,points,next.材料(),change.拉力());
        if (drive.lengthSqr() > 0 && 当前.手持() && 当前.线头() instanceof 方块锚点 block) {
            var loose = 方块牵出.尝试(p,block,drive,spring,自然长度).orElse(null);
            if (loose != null) {
                double distance = 绕线路径.长度(a.位置(),loose.getBoundingBox().getCenter(),bends);
                return Optional.of(当前.换头(线端.附着(loose,Vec3.ZERO),distance));
            }
        }
        return Optional.of(next);
    }

    /** 普通张力与侧压全部汇入后才施加一次手势，不能按支线数量重复拖动同一实体。 */
    void 牵拉(ServerPlayer p, Entity body, 实体动力.合力 forces, Vec3 pullAxis) {
        var material = 当前.材料();
        Vec3 input = Vec3.ZERO;
        for (拖动输入 signal; (signal = 传力.取出()) != null;) input = input.add(signal.力度());
        if (input.lengthSqr() > 1) input = input.normalize();
        var front = Vec3.directionFromRotation(0,p.getYRot());
        var right = new Vec3(-front.z,0,front.x);
        input = 弹射行程.限制(input,new Vec3(right.dot(pullAxis),front.dot(pullAxis),0));
        double response = 绳摆.切向逆质量(实体动力.逆质量(body), 路长, material.物性().线密度());
        var force = 绳摆.平面牵拉(input,front,forces.预计速度(body),response,
                心之种配置.甩动推力.get()*material.股数(),心之种配置.摆动限速.get());
        forces.加入(body,force);
    }

    private Vec3 驱动(ServerPlayer p, 受载路径 path, 线材 material, Vec3 velocity, double inverseMass) {
        var right = Vec3.directionFromRotation(0,p.getYRot()+90);
        if (甩动朝向 == 0) 甩动朝向 = 绳摆.起摆朝向(path,right);
        double radius = path.终点().distanceTo(path.点(path.支点().size()));
        double response = 绳摆.切向逆质量(inverseMass,radius,material.物性().线密度());
        double impulse = 心之种配置.甩动推力.get()*material.股数();
        var total = Vec3.ZERO;
        for (拖动输入 signal; (signal = 传力.取出()) != null;) {
            var input = signal.力度();
            var motion = 绳摆.环向输入(path,input.x*甩动朝向,input.y,right);
            var force = 绳摆.切向驱动(path,motion.scale(impulse),material.物性().绕线摩擦());
            total = total.add(绳摆.随手施力(force,signal.转角(),radius,velocity.add(total.scale(response)),response,signal.响应()));
        }
        return total;
    }

    private static 张力.端 受力端(线端.落点 end,Vec3 previous,double reach,boolean dynamic) {
        var e = end.实体().orElse(null);
        if (e == null) return new 张力.端(end.位置(), Vec3.ZERO, 0);
        // 受控端参与线速和扫掠，但不分摊冲量。
        double inverse = dynamic ? 实体动力.逆质量(e) : 0;
        // 手持端以操作手位、实体端以实际挂点为准。传送和支点切换不折算成一刻的速度。
        var velocity = previous != null && end.位置().distanceToSqr(previous)<=reach*reach
                ? end.位置().subtract(previous) : e.getDeltaMovement();
        return new 张力.端(end.位置(),velocity,inverse,e.getId());
    }
}
