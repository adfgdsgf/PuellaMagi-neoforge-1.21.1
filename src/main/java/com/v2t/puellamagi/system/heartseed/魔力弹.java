package com.v2t.puellamagi.system.heartseed;

import com.v2t.puellamagi.foundation.energy.脉冲干涉;
import com.v2t.puellamagi.foundation.physics.直线行程;
import com.v2t.puellamagi.foundation.geometry.球体扫掠;
import com.v2t.puellamagi.foundation.world.方块碰撞;
import com.v2t.puellamagi.foundation.energy.能量截面;
import com.v2t.puellamagi.core.network.packets.s2c.魔力弹事件包;
import com.v2t.puellamagi.foundation.network.网络工具;
import com.v2t.puellamagi.system.magic.魔力场;
import com.v2t.puellamagi.foundation.magic.魔力结构;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;


/** 每一段行程内匀速前进。干涉只替换后半程，剩余时间和射程均不能凭空增加。 */
final class 魔力弹 implements 魔力场.载体 {
    private final int 编号;
    private final ServerPlayer 主人;
    private final long 起飞刻;
    private final 放出命中 结算;
    private 魔力弹道 轨迹;
    private 能量截面 截面;
    private int 剩余弹射;
    private double 已行;
    private double 余时;

    魔力弹(int 编号, ServerPlayer 主人, 魔力弹道 轨迹, 放出命中 结算, int 弹射) {
        this.剩余弹射 = 弹射;
        this.编号 = 编号;
        this.主人 = 主人;
        this.结算 = 结算;
        this.起飞刻 = 主人.level().getGameTime() + 魔力弹道.凝聚时间;
        this.轨迹 = 轨迹;
        this.截面 = 轨迹.初始();
        this.余时 = 轨迹.行程().耗时(轨迹.射程());
    }

    @Override public ServerPlayer 来源() { return 主人; }
    boolean 正在凝聚(ServerPlayer 玩家, long 时刻) { return 主人 == 玩家 && 时刻 < 起飞刻; }
    @Override public boolean 就绪(long 时刻) { return 时刻 > 起飞刻; }
    @Override public double 余时() { return 余时; }
    @Override public Vec3 位置() { return 轨迹.位置(已行); }
    @Override public Vec3 速度() { return 轨迹.方向().scale(轨迹.行程().速度()); }
    @Override public 魔力结构 结构() { return 魔力弹道.离体结构(截面); }
    @Override public 能量截面 截面() { return 截面; }

    @Override public double 直行时限(double 时长) {
        if (剩余弹射==0) return 时长;
        var 路径=new 球体扫掠(位置(),位置().add(速度().scale(时长)),截面.半径());
        var 地形=new 方块碰撞(主人);
        if(!地形.已加载(路径.范围())) return 时长;
        var 碰撞=路径.扫过(地形);
        // 跨过接触的数值容差，保证下一段从离面侧开始，零距离接触也能推进。
        return Math.min(时长,时长*碰撞.时刻()+1e-8);
    }

    @Override public void 前进(double 时长) {
        while (时长>0 && 余时>0) {
            var 行程=轨迹.行程();
            double 里程=Math.min(轨迹.射程(),已行+时长*行程.速度());
            var 结果=结算.扫掠(位置(),轨迹.位置(里程),截面);
            boolean 衰减=!截面.equals(结果.截面());
            截面=结果.截面();
            var 碰撞=结果.终止().orElse(null);
            if (碰撞==null) {
                已行=里程;
                余时=里程>=行程.全长()?0:Math.max(0,余时-时长);
                if (衰减) 同步(魔力弹事件包.衰减(编号,截面.份量()));
                return;
            }
            if (剩余弹射>0 && 碰撞.外法向()!=null) {
                var 反射=行程.反弹(碰撞.球心(),碰撞.外法向());
                if (反射.isPresent()) {
                    var 新=反射.get();
                    时长-=Math.max(0,(行程.全长()-已行-新.全长())/行程.速度());
                    剩余弹射--;
                    改道(新);
                    continue;
                }
            }
            if(碰撞.对象()!=null) 结算.命中(碰撞.对象(),截面);
            消散(碰撞.球心());
        }
    }

    @Override public void 结算接触() {结算.提交();}

    @Override public void 干涉后(脉冲干涉.响应 变化) {
        if (变化.消散()) {
            消散(位置());
            return;
        }
        double 速度 = 变化.速度().length();
        double 长度 = Math.min(轨迹.射程() - 已行, 速度 * 余时);
        if (长度 <= 1e-9) {
            消散(位置());
            return;
        }
        截面 = 截面.保留(变化.保留比例());
        改道(new 直线行程(位置(), 变化.速度(), 长度, 速度));
    }

    private void 改道(直线行程 行程) {
        轨迹 = new 魔力弹道(行程, 截面, 轨迹.左手());
        已行 = 0;
        余时 = 行程.耗时(行程.全长());
        同步(魔力弹事件包.转向(编号, 轨迹));
    }

    private void 同步(魔力弹事件包 包) { 网络工具.发送给追踪者和自己(主人, 包); }

    private void 消散(Vec3 位置) {
        余时 = 0;
        同步(魔力弹事件包.命中(编号, 轨迹.行程().起点().distanceTo(位置), 截面.份量()));
        主人.level().playSound(null, 位置.x, 位置.y, 位置.z, SoundEvents.AMETHYST_BLOCK_BREAK,
                SoundSource.PLAYERS, .65f, 1.3f);
    }
}
