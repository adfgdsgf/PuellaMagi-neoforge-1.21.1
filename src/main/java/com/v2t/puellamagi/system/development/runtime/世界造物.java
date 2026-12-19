package com.v2t.puellamagi.system.development.runtime;

import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.foundation.data.资源工具;
import com.v2t.puellamagi.foundation.operation.运用会话;
import com.v2t.puellamagi.foundation.world.区块维持;
import com.v2t.puellamagi.system.development.可开发技能;
import com.v2t.puellamagi.system.heartseed.魔力底色;
import com.v2t.puellamagi.system.skill.技能注册表;
import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.魔法少女模组;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.world.chunk.TicketController;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import java.util.*;

/** 世界拥有结构，玩家仅持有操纵会话。一个结构在任何时刻只有一个运行实例或一份待恢复记录。 */
@EventBusSubscriber(modid=常量.MOD_ID)
public final class 世界造物 extends SavedData {
    public static final TicketController 区块票=区块维持.控制器(资源工具.本mod("constructs"));
    private record 归属(UUID 主人, ResourceLocation 来源) {}
    private final Map<归属,实例> 全部=new LinkedHashMap<>();

    public static 世界造物 获取(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new Factory<>(世界造物::new,世界造物::读取), 常量.MOD_ID+"_constructs");
    }

    public boolean 可接手(ServerPlayer p, ResourceLocation id) {
        var 物=全部.get(new 归属(p.getUUID(),id));
        return 物==null || 物.执行者==p;
    }

    public void 登记(ServerPlayer p, 可开发技能 技能, 运用会话<ServerPlayer,?> 会话) {
        var 键=new 归属(p.getUUID(),技能.获取ID());
        var 物=全部.computeIfAbsent(键,k->new 实例(k,p.serverLevel().dimension(),UUID.randomUUID()));
        if (物.执行者==p && 物.会话==会话) return;
        if (物.存档!=null || 物.会话!=null && 物.会话.使用中()) return;
        物.绑定(p,技能,会话);
        setDirty();
    }

    public void 交存(ServerPlayer p) {
        for (var 物:全部.values()) if (物.执行者==p) 物.交存();
        setDirty();
    }

    public List<String> 来源(ServerPlayer p) {
        var 结果=new ArrayList<String>();
        结果.add("all");
        for (var 键:全部.keySet()) if (键.主人.equals(p.getUUID())) 结果.add(键.来源.getPath());
        return 结果;
    }

    public int 撤回(ServerPlayer p, String 来源) {
        int 数量=0;
        for (var 物:List.copyOf(全部.values())) {
            if (!物.键.主人.equals(p.getUUID()) || !(来源.equals("all") || 来源.equals(物.键.来源.getPath()))) continue;
            物.撤回(p.server);
            全部.remove(物.键);
            数量++;
        }
        if (数量>0) setDirty();
        return 数量;
    }

    @SubscribeEvent public static void 运行(ServerTickEvent.Pre e) {
        var 表=获取(e.getServer());
        if (表.全部.isEmpty()) return;
        表.setDirty();
        var it=表.全部.values().iterator();
        while (it.hasNext()) {
            var 物=it.next();
            if (!物.推进(e.getServer())) {
                物.撤回(e.getServer());
                it.remove();
            }
        }
    }

    private static final class 实例 {
        final 归属 键;
        final UUID 编号;
        ResourceKey<Level> 维度;
        final 区块维持.范围 加载;
        final Set<ChunkPos> 范围=new HashSet<>();
        final 造物观察 观察;
        魔力底色 色=魔力底色.默认;
        可开发技能 定义;
        ServerPlayer 执行者;
        运用会话<ServerPlayer,?> 会话;
        byte[] 存档;
        long 重试;
        boolean 损坏;

        实例(归属 键,ResourceKey<Level> 维度,UUID 编号) {
            this.键=键;
            this.维度=维度;
            this.编号=编号;
            加载=new 区块维持.范围(区块票,编号);
            观察=new 造物观察(编号);
        }

        void 绑定(ServerPlayer 人,可开发技能 技能,运用会话<ServerPlayer,?> 新) {
            定义=技能;
            执行者=人;
            会话=新;
            存档=null;
            新.断供时(this::交存);
        }

        void 取位置() {
            if (会话==null) return;
            范围.clear();
            if (!会话.已形成()) return;
            色=魔力底色.读取(执行者);
            会话.位置(v->范围.add(new ChunkPos(BlockPos.containing(v))));
        }

        void 交存() {
            if (会话==null) return;
            取位置();
            if (会话.已形成()) 存档=会话.保存();
            观察.清空();
            会话=null;
            执行者=null;
        }

        void 离场() {
            if (会话==null) return;
            var 旧=会话;
            var 人=执行者;
            交存();
            旧.结束(人);
        }

        void 撤回(MinecraftServer server) {
            if (会话!=null) 会话.结束(执行者);
            观察.清空();
            var 世界=server.getLevel(维度);
            if (世界!=null) 加载.设置(世界,Set.of());
        }

        boolean 推进(MinecraftServer server) {
            var 个人=server.getPlayerList().getPlayer(键.主人);
            if (个人!=null && (个人.isRemoved() || !个人.isAlive() || 个人.isSpectator())) 个人=null;
            if (会话!=null && !会话.使用中()) return false;
            取位置();
            if (执行者!=null && !执行者.isFakePlayer() && 执行者!=个人) 离场();
            // 贴身结构在宿主重生后随宿主恢复。已布设的结构始终留在原维度。
            if (范围.isEmpty() && 个人!=null && 维度!=个人.level().dimension()) {
                离场();
                var 旧=server.getLevel(维度);
                if (旧!=null) 加载.设置(旧,Set.of());
                维度=个人.level().dimension();
            }
            if (个人!=null && 个人.level().dimension()!=维度) 个人=null;
            if (执行者!=null && 执行者.isFakePlayer() && 个人!=null) 离场();
            if (会话==null && 存档==null) return false;
            var 世界=server.getLevel(维度);
            if (世界==null || 损坏) return true;
            加载.设置(世界,范围);
            if (会话==null) {
                if (个人==null && 范围.isEmpty() || 世界.getGameTime()<重试) return true;
                if (范围.stream().anyMatch(c->!世界.hasChunk(c.x,c.z))) return true;
                if (!恢复(世界,个人)) {
                    重试=世界.getGameTime()+net.minecraft.SharedConstants.TICKS_PER_SECOND;
                    return true;
                }
            }
            if (执行者.isFakePlayer()) 会话.tick(执行者);
            if (执行者!=null) 观察.同步(执行者,范围,定义);
            return true;
        }

        private boolean 恢复(ServerLevel 世界, ServerPlayer 个人) {
            if (!(技能注册表.获取实例(键.来源).orElse(null) instanceof 可开发技能 技能)) return false;
            var 人=个人!=null ? 个人 : new 环境载体(世界,键.主人,范围.iterator().next(),色);
            var 新=技能.创建会话();
            try {
                if (!新.恢复(人,存档)) return false;
                if (个人!=null) 人.getData(模组附件.技能运用).接手(键.来源,新);
                绑定(人,技能,新);
                return true;
            } catch (RuntimeException ex) {
                新.结束(人);
                损坏=true;
                加载.设置(世界,Set.of());
                魔法少女模组.LOGGER.error("无法还原造物 {}，保留存档以便修复",编号,ex);
                return false;
            }
        }

        CompoundTag 写入() {
            取位置();
            var t=new CompoundTag();
            t.putUUID("owner",键.主人);
            t.putUUID("id",编号);
            t.putString("skill",键.来源.toString());
            t.putString("dimension",维度.location().toString());
            t.putInt("tint",色.值());
            t.putLongArray("chunks",范围.stream().mapToLong(ChunkPos::toLong).toArray());
            t.putByteArray("state",会话==null?存档:会话.保存());
            return t;
        }
    }

    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider registries) {
        var 列表=new ListTag();
        for (var 物:全部.values()) if (物.存档!=null || 物.会话!=null && 物.会话.已形成()) 列表.add(物.写入());
        tag.put("constructs",列表);
        return tag;
    }

    private static 世界造物 读取(CompoundTag tag,HolderLookup.Provider registries) {
        var 表=new 世界造物();
        for (var 元素:tag.getList("constructs",Tag.TAG_COMPOUND)) {
            var t=(CompoundTag)元素;
            var 键=new 归属(t.getUUID("owner"),ResourceLocation.parse(t.getString("skill")));
            var 维度=ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,ResourceLocation.parse(t.getString("dimension")));
            var 物=new 实例(键,维度,t.getUUID("id"));
            物.色=new 魔力底色(t.getInt("tint"));
            for (long 块:t.getLongArray("chunks")) 物.范围.add(new ChunkPos(块));
            物.存档=t.getByteArray("state");
            表.全部.put(键,物);
        }
        return 表;
    }
}
