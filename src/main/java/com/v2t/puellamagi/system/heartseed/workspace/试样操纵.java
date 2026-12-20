package com.v2t.puellamagi.system.heartseed.workspace;

import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.system.heartseed.基础技能;
import com.v2t.puellamagi.system.heartseed.魔力技能;
import com.v2t.puellamagi.system.skill.技能管理器;
import com.v2t.puellamagi.常量;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.network.chat.Component;
import java.util.Optional;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.jetbrains.annotations.Nullable;

/** 试样不进入战斗魔力场，不收费或产生伤害。归属由发包连接确定。 */
@EventBusSubscriber(modid=常量.MOD_ID)
public final class 试样操纵 {
    private 试样操纵() {}
    public enum 动作 { 引出, 分合, 抓住, 松手, 上滚, 下滚, 召回, 收回, 描线, 撤回, 新建, 保存, 载入, 删除, 翻页, 还原, 暂停回形, 继续回形, 收放投影 }

    public static @Nullable 魔力试样 读取(Player 玩家) {
        return 玩家.getExistingData(模组附件.空间试样).orElse(null);
    }

    public static boolean 引导中(Player 玩家) {
        var 样=读取(玩家);
        return 样!=null && 样.引导中(玩家.level().getGameTime());
    }

    private static boolean 可用(ServerPlayer p) {
        if(!p.isAlive() || p.isSpectator()) return false;
        // 调试工坊使用基础魔力的授权，独立于临场原型的开放状态。
        var 可用技能=技能管理器.获取可用技能(p);
        return 基础技能.全部.stream().allMatch(技能->可用技能.contains(技能.获取ID()));
    }

    /** 旧造型试验仅由调试命令进入，不能与正在供能的魔力团争用输入。 */
    public static boolean 开幕(ServerPlayer p) {
        if(!可用(p) || 魔力技能.INSTANCE.是否开启(p)) return false;
        操作(p,动作.引出,魔力试样.部件.星核);
        return 读取(p)!=null;
    }

    public static void 操作(ServerPlayer p,动作 动,魔力试样.部件 件) {
        操作(p,动,件,0,Optional.empty());
    }

    private static void 刷新目录(ServerPlayer p,试样册 册) {
        var 页=册.查看();
        if (!页.equals(p.getExistingData(模组附件.空间目录).orElse(null))) p.setData(模组附件.空间目录,页);
    }

    /** 预览只改变追踪中的表现。只有松手的完整动作写一次历史，取消时回到服务端草稿。 */
    public static void 编辑(ServerPlayer p,long 会话,boolean 落定,Optional<光幕作品.编辑> 稿) {
        var 样=读取(p);
        if (样==null || 样.起始()!=会话 || 样.构图().光幕().isEmpty() || !可用(p)) return;
        long 现在=p.level().getGameTime();
        if (稿.isPresent() && (!稿.get().排布().有效() || !落定 && 现在-样.变动刻()<3)) return;
        var 册=p.getData(模组附件.空间作品);
        var 原稿=册.草稿().光幕();
        if(原稿.isEmpty()) return;
        // 替换的分布已由网络编解码校验。仅调布局时不重传或重复遍历落点。
        if(稿.isPresent() && !落定) {
            var 预览=稿.get().应用(原稿.get());
            var 过程=稿.get().替换().isEmpty()?册.回形():Optional.<回形过程>empty();
            p.setData(模组附件.空间试样,样.更新(试样构图.创作(预览),现在).带回形(过程));
            return;
        }
        if(稿.isPresent()) {
            册.落笔(稿.get(),现在);
            刷新目录(p,册);
        }
        p.setData(模组附件.空间试样,样.更新(册.草稿(),现在).带回形(册.回形()));
    }

    public static void 操作(ServerPlayer p,动作 动,魔力试样.部件 件,int 编号,Optional<空间笔迹> 笔) {
        var 旧=读取(p);
        if (动==动作.收回 || !可用(p)) {
            if (旧!=null) 收起(p);
            return;
        }
        if (旧==null && 动!=动作.引出 || 旧!=null && 动==动作.引出) return;
        var 册=p.getData(模组附件.空间作品);
        if(动==动作.收放投影) {
            if(旧.构图().光幕().isPresent()) p.setData(模组附件.空间试样,旧.收放(!旧.掌上()));
            return;
        }
        if(动==动作.暂停回形 || 动==动作.继续回形) {
            if(旧.回形().isEmpty()) return;
            册.暂停(动==动作.暂停回形,p.level().getGameTime());
            var 同步=旧.带回形(册.回形());
            if(同步!=旧) p.setData(模组附件.空间试样,同步);
            return;
        }
        if (动==动作.保存 || 动==动作.删除 || 动==动作.翻页) {
            switch (动) {
                case 保存 -> 册.保存();
                case 删除 -> 册.删除(编号);
                case 翻页 -> 册.翻页(编号);
            }
            刷新目录(p,册);
            return;
        }

        if (动==动作.引出 && 册.草稿().光幕().isEmpty()) {
            // 升级旧版的三个样品时保留原稿，可从撤回或原预设再次打开。
            册.落笔(试样构图.创作(光幕作品.初始),false);
        }
        if (旧!=null && 旧.构图().光幕().isPresent()) {
            switch(动) {
                case 召回,新建,还原,载入,撤回 -> {}
                default -> { return; }
            }
        }
        var 场=new 试样场地(p);
        long 刻=p.level().getGameTime();
        if (动==动作.描线 && (笔.isEmpty() || !笔.get().有效() || 旧.抓取中())) return;
        if (动==动作.描线 && 旧.构图().笔迹().size()>=空间笔迹.每稿笔数) {
            p.displayClientMessage(Component.translatable("mana_space.full"),true);
            return;
        }
        Optional<魔力试样> 新=switch (动) {
            case 引出 -> 场.引出(册.草稿(),刻);
            case 召回 -> 场.引出(册.草稿().光幕().map(稿->试样构图.创作(光幕作品.初始.加工(稿.雾())))
                    .orElse(册.草稿()),刻);
            case 新建 -> Optional.of(旧.更新(试样构图.创作(光幕作品.初始),刻));
            case 还原 -> 册.草稿().光幕().map(图->旧.更新(试样构图.创作(图.还原()),刻));
            case 载入 -> 册.查(编号).flatMap(图->场.摆放(旧.采用(图)));
            case 撤回 -> 册.上一步().flatMap(图->场.摆放(旧.采用(图)));
            case 描线 -> Optional.of(旧.采用(旧.构图().添加(笔.orElseThrow())));
            case 分合 -> 场.摆放(旧.分合(刻));
            case 抓住 -> Optional.of(旧.抓住(件,场.眼(),场.向()));
            case 松手 -> Optional.of(场.放下(旧));
            case 上滚,下滚 -> 场.调整(旧,件,动==动作.上滚?1:-1);
            default -> throw new IllegalStateException();
        };
        if (新.isEmpty()) {
            if (动!=动作.撤回 || 册.上一步().isPresent())
                p.displayClientMessage(Component.translatable("mana_space.tight"),true);
            return;
        }

        var 现=新.get();
        boolean 替换作品=动==动作.载入 || 动==动作.还原 || 动==动作.新建;
        if (动==动作.撤回 || 替换作品 || 旧!=null && !现.构图().equals(旧.构图()) && (动!=动作.召回 || 现.构图().光幕().isPresent()))
            册.落笔(现.构图(),动==动作.撤回,刻);
        if(动==动作.引出 || 动==动作.载入) {
            册.展开(刻);
            现=现.采用(册.草稿());
        }
        现=现.带回形(册.回形());
        if (!现.equals(旧)) p.setData(模组附件.空间试样,现);
        if (旧==null || 动==动作.撤回 || 替换作品 || !旧.构图().equals(现.构图())) 刷新目录(p,册);
    }

    private static void 收起(Player 人) {
        人.getExistingData(模组附件.空间作品).ifPresent(试样册::收束);
        人.removeData(模组附件.空间试样);
    }

    @SubscribeEvent public static void 离开(PlayerEvent.PlayerChangedDimensionEvent e) {
        if (e.getEntity().hasData(模组附件.空间试样)) 收起(e.getEntity());
    }

    @SubscribeEvent public static void 清理(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer 人) || !人.hasData(模组附件.空间试样)) return;
        var 样=人.getData(模组附件.空间试样);
        if (!人.isAlive() || 人.isSpectator() || 人.distanceToSqr(样.中心())>魔力试样.活动范围*魔力试样.活动范围
                || 人.tickCount%20==0 && !可用(人)) 收起(人);
        else if(样.回形().isPresent() && 样.回形().get().完成(人.level().getGameTime())) {
            人.getData(模组附件.空间作品).收束();
            人.setData(模组附件.空间试样,样.带回形(Optional.empty()));
        }
    }
}
