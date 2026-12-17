package com.v2t.puellamagi.system.ability.time.epitaph;

import com.v2t.puellamagi.api.death.I死亡抑制源;
import com.v2t.puellamagi.foundation.data.资源工具;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * 死亡抑制源 · 命运即将回滚
 *
 * <h3>要解决的事实缺口</h3>
 * <p>此前只做了「录制期受致命伤 → 进时删」的<b>触发</b>，没做「避免致命伤的<b>后果</b>」：
 * 玩家照样死、照样弹"重生 / 标题屏幕"。而设想是这一击应当<b>等于从未发生</b>。</p>
 *
 * <h3>判据不是「谁打的」，而是「后果会不会被抹除」</h3>
 * <p>本源不问伤害来自哪里，只问玩家当前阶段自己声明的一条属性：
 * {@link 预知状态管理.阶段#致命伤后果是否被回滚抹除()}。因为"死亡该不该发生"
 * 取决于<b>之后是否必然有一次回滚把血量硬置回去</b>：</p>
 * <ul>
 *   <li>录制中 / 等待回放：回滚必然到来（起点快照全量硬置血量）→ 抑制。</li>
 *   <li>复刻中 / 时间删除 / 待机：没有后续玩家回滚兜底，抑制只会让人永久停在 0 血 → 不抑制。</li>
 * </ul>
 * <p>阶段自带属性的好处是：新增阶段只需在枚举里声明，本类与拦截层一行不改。</p>
 *
 * <h3>与假死源互不依赖</h3>
 * <p>不读、不改假死标记。灵魂宝石系玩家若同时被假死接住，那是另一条源自己的事；
 * 两条源都主张"不该死"时取或即可，语义一致无需协调。</p>
 */
public final class 命运回滚死亡抑制源 implements I死亡抑制源 {

    public static final ResourceLocation ID = 资源工具.本mod("fate_rollback");

    public static final 命运回滚死亡抑制源 INSTANCE = new 命运回滚死亡抑制源();

    private 命运回滚死亡抑制源() {}

    @Override
    public ResourceLocation 获取ID() {
        return ID;
    }

    @Override
    public boolean 是否抑制死亡(ServerPlayer 玩家) {
        return 预知状态管理.致命伤后果是否会被回滚抹除(玩家.getUUID());
    }
}
