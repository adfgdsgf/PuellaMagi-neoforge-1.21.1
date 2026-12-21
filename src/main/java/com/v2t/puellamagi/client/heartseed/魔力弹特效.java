package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.system.heartseed.魔力底色;
import com.v2t.puellamagi.foundation.energy.能量截面;
import com.v2t.puellamagi.system.heartseed.魔力弹道;
import com.v2t.puellamagi.常量;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

@EventBusSubscriber(modid = 常量.MOD_ID, value = Dist.CLIENT)
public final class 魔力弹特效 {
    private static final Map<Integer, 光弹> 活跃 = new HashMap<>();
    private static final boolean 有光照 = ModList.get().isLoaded("photon");
    static final int 散逸时间 = 7;
    private 魔力弹特效() {}

    static final class 光弹 {
        final 魔力弹道 轨迹;
        final Vec3 横, 纵;
        能量截面 截面;
        final long 开始;
        double 落点, 结束, 扩散半径;
        boolean 命中;
        final boolean 离手;
        private final int 来源;
        private Vec3 发射点;
        private boolean 已起飞;

        final 魔力底色 底色;
        光弹(魔力弹道 path, long now, boolean 离手,魔力底色 底色,int 来源) {
            this.来源=来源;
            发射点=path.行程().起点();
            this.底色=底色;
            轨迹 = path;
            this.离手 = 离手;
            开始 = 离手 ? now - 魔力弹道.凝聚时间 : now;
            截面 = path.初始();
            var axis = path.方向();
            横 = axis.cross(Math.abs(axis.y) > .999 ? new Vec3(0, 0, 1) : new Vec3(0, 1, 0)).normalize();
            纵 = 横.cross(axis);
            落点 = path.射程();
            结束 = path.寿命();
        }

        /** 凝聚时跟随手掌，离手后冻结这一刻的起点。拖尾和光照只读同一条路径。 */
        void 取手位(net.minecraft.client.multiplayer.ClientLevel 世界,net.minecraft.client.Camera 镜头,double age) {
            if(离手 || 已起飞) return;
            if(世界.getEntity(来源) instanceof net.minecraft.world.entity.player.Player 人) {
                发射点=手部挂点.取景(人,镜头,镜头.getPartialTickTime()).手掌(轨迹.左手()?-1:1);
            }
            已起飞=age>=魔力弹道.凝聚时间;
        }

        Vec3 位置(double age) {
            double d = Math.min(落点, 轨迹.距离(age));
            if (离手 || d >= 落点) return 轨迹.位置(d);
            double t=Math.min(1,d/Math.min(落点,轨迹.行程().速度()));
            return 轨迹.位置(d).add(发射点.subtract(轨迹.行程().起点()).scale(1-t));
        }

        double 强度(double age) {
            if (age < 魔力弹道.凝聚时间) return Math.clamp(age / 魔力弹道.凝聚时间, 0, 1);
            if (age < 结束) return 1;
            return (命中 ? 1.55 : .55) * Math.pow(Math.max(0, 1 - (age - 结束) / 散逸时间), 2);
        }
    }

    public static void 生成(int id, 魔力弹道 path,魔力底色 色,int 来源) {
        var world = Minecraft.getInstance().level;
        if (world == null) return;
        活跃.put(id, new 光弹(path, world.getGameTime(), false,色,来源));
    }

    public static void 转向(int 编号, 魔力弹道 路径) {
        var 世界 = Minecraft.getInstance().level;
        if (世界 != null && 活跃.containsKey(编号))
            活跃.put(编号, new 光弹(路径, 世界.getGameTime(), true,活跃.get(编号).底色,-1));
    }

    public static void 衰减(int id, double 份量) {
        var 弹 = 活跃.get(id);
        if (弹 != null && 份量 > 0 && 份量 < 弹.截面.份量())
            弹.截面 = new 能量截面(份量, 弹.截面.单位半径());
    }

    public static void 命中(int id, double distance, double 份量,float 扩散半径) {
        衰减(id, 份量);
        var bolt = 活跃.get(id);
        if (bolt == null) return;
        bolt.命中 = true;
        bolt.扩散半径 = 扩散半径;
        bolt.落点 = distance;
        bolt.结束 = bolt.轨迹.到达(distance);
    }

    @SubscribeEvent
    public static void 清理(ClientTickEvent.Post event) {
        if (活跃.isEmpty() && !有光照) return;
        var world = Minecraft.getInstance().level;
        活跃.values().removeIf(b -> world == null || world.getGameTime() - b.开始 >= b.结束 + 散逸时间);
        if (有光照) 光子照明.更新(world, 活跃.values());
    }

    @SubscribeEvent
    public static void 卸载(LevelEvent.Unload event) {
        if (event.getLevel() != Minecraft.getInstance().level) return;
        活跃.clear();
        if (有光照) 光子照明.关闭();
    }

    static Collection<光弹> 当前光弹() { return 活跃.values(); }
}
