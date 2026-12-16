// 文件路径: src/main/java/com/v2t/puellamagi/system/soulgem/污浊度管理器.java

package com.v2t.puellamagi.system.soulgem;

import com.v2t.puellamagi.PuellaMagi;
import com.v2t.puellamagi.core.config.灵魂宝石配置;
import com.v2t.puellamagi.system.contract.契约管理器;
import com.v2t.puellamagi.system.resource.impl.污浊度资源;
import com.v2t.puellamagi.system.resource.资源管理器;
import com.v2t.puellamagi.system.series.impl.灵魂宝石系列;
import com.v2t.puellamagi.system.skill.技能管理器;
import com.v2t.puellamagi.system.soulgem.effect.距离效果处理器;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/**
 * 污浊度管理器 —— 灵魂宝石系列的<b>领域层</b>（业务规则），存储已下沉到通用资源体系
 *
 * <h2>本类现在是什么，不是什么</h2>
 * 污浊度本质上就是一种资源（"反向魔力"），故它的<b>存储</b>（当前值/上限/持久化/同步）
 * 已完全交给 {@link 资源管理器}，本类不再持有任何数据。留在这里的是
 * <b>灵魂宝石系列独有的玩法规则</b>，那些规则不属于通用底座：
 * <ul>
 *     <li>谁拥有污浊度（只有灵魂宝石系玩家）</li>
 *     <li>什么情况下涨、涨多少（空血假死惩罚）</li>
 *     <li>什么情况下降、降多少（睡眠恢复、自然恢复）</li>
 *     <li>什么情况下暂停恢复（持续技能中、距离效果）</li>
 * </ul>
 *
 * <p>换言之：<b>"这池数怎么存"是底座的事，"什么时候动它"是本类的事。</b>
 * 这条线保证了整合是"变干净"而不是"把业务塞进底座"。</p>
 *
 * <h2>为什么保留本类而不是让调用方直接用资源 API</h2>
 * 上面那些规则有真实内容，不是转发。若删掉本类，规则就会散落到各个调用点
 * （mixin、技能、事件），"睡醒恢复多少"这种事将无处安放。
 *
 * <p>但要注意：本类<b>不再提供</b>纯转发的存储访问器别名。读当前值/百分比请直接用
 * {@link 资源管理器}——多一个名字指同一件事，只会让后来者不知道该调哪个。
 * 这也是历史上本类出现"增加/增加污浊度/增加(带sync)"三套同义方法的根因。</p>
 *
 * <h2>极性</h2>
 * 污浊度是<b>逆向</b>资源（见 {@link 污浊度资源}）：数值越高越糟，
 * "消耗"是朝上限累积、"恢复"是朝 0 回落。故本类语义上的
 * "增加污浊度" = 资源层的消耗，"减少污浊度" = 资源层的恢复。
 */
public final class 污浊度管理器 {
    private 污浊度管理器() {}

    /** 污浊度资源ID（转发给资源层时使用）。 */
    private static final ResourceLocation 资源ID = 污浊度资源.ID;

    // 自然恢复暂不走配置，保持简单
    private static final float 自然恢复量 = 0.2f;
    private static final float 睡眠恢复量 = 30f;

    // ==================== 归属判断 ====================

    /**
     * 是否为灵魂宝石系玩家（只有他们拥有污浊度）。
     *
     * <p>仍保留本判断，因为它决定"该不该给这名玩家建立污浊度资源条目"。
     * 一旦条目建立，后续的读写就由资源层的"条目是否存在"天然门禁，
     * 不必每次操作都再查一遍系列。</p>
     */
    public static boolean 是否灵魂宝石系玩家(Player player) {
        return 契约管理器.获取契约(player)
                .map(contract -> 灵魂宝石系列.ID.equals(contract.获取系列ID()))
                .orElse(false);
    }

    /**
     * 确保该玩家的污浊度资源已就绪（灵魂宝石系玩家才建立）。
     *
     * <p>登录/契约建立时调用。这是"惰性拥有"的落地点：非灵魂宝石系玩家
     * 的资源池里压根没有污浊度条目，于是所有污浊度操作对他们自动无效——
     * 无需在每个方法里重复判断系列。</p>
     *
     * @return 是否已就绪
     */
    public static boolean 确保就绪(Player player) {
        if (!是否灵魂宝石系玩家(player)) {
            return false;
        }
        return 资源管理器.确保资源就绪(player, 资源ID);
    }

    // ==================== 变更（带业务语义）====================

    /**
     * 增加污浊度（资源层视角：逆向资源的"消耗"）。
     *
     * @param player 玩家
     * @param amount 增加量（正数）
     * @param reason 原因（仅用于日志，便于排查"污浊度为什么涨了"）
     * @return 是否成功
     */
    public static boolean 增加污浊度(ServerPlayer player, float amount, String reason) {
        if (player == null || amount <= 0f) {
            return false;
        }
        if (!资源管理器.尝试消耗(player, 资源ID, amount)) {
            return false;
        }
        资源管理器.同步(player);

        if (资源管理器.是否耗尽(player, 资源ID)) {
            // 逆向资源"耗尽" = 数值抵达上限 = 污浊度满 = 魔女化边缘
            PuellaMagi.LOGGER.warn("玩家 {} 污浊度已满！", player.getName().getString());
        } else {
            PuellaMagi.LOGGER.debug("玩家 {} 污浊度增加 {}（{}），当前 {}/{}",
                    player.getName().getString(), amount, reason,
                    资源管理器.获取当前值(player, 资源ID),
                    资源管理器.获取有效上限(player, 资源ID));
        }
        return true;
    }

    /**
     * 减少污浊度（资源层视角：逆向资源的"恢复"）。
     *
     * @param amount 减少量（正数）
     * @return 实际减少的量
     */
    public static float 减少污浊度(ServerPlayer player, float amount) {
        if (player == null || amount <= 0f) {
            return 0f;
        }
        float 实际 = 资源管理器.补充(player, 资源ID, amount);
        if (实际 > 0f) {
            资源管理器.同步(player);
        }
        return 实际;
    }

    /**
     * 强制设置污浊度到指定值（命令/调试用；跳过所有业务判断）。
     */
    public static void 设置(ServerPlayer player, float value) {
        if (player == null) {
            return;
        }
        资源管理器.强制设置(player, 资源ID, value);
        资源管理器.同步(player);
    }

    /**
     * 重置污浊度为 0（完全纯净）。
     */
    public static void 重置(ServerPlayer player) {
        if (player == null) {
            return;
        }
        资源管理器.强制设置(player, 资源ID, 0f);
        资源管理器.同步(player);
        PuellaMagi.LOGGER.debug("玩家 {} 污浊度已重置", player.getName().getString());
    }

    // ==================== 规则：恢复与惩罚 ====================

    /**
     * 自然恢复 Tick（每秒一次）。
     *
     * <p>不走资源层的通用自然恢复（{@code I资源类型.获取每秒恢复量} 返回 0），
     * 因为污浊度的恢复<b>有两个灵魂宝石系专属的暂停条件</b>：
     * 持续消耗类技能开启中、以及距离效果处于远距离。这两个条件是本系列的玩法规则，
     * 不该塞进通用底座（别的资源没有"离宝石太远就不回"这回事）。</p>
     */
    public static void 自然恢复Tick(ServerPlayer player) {
        if (player.tickCount % 20 != 0) return;

        if (!是否灵魂宝石系玩家(player)) return;

        // 持续消耗中：正在花钱就不该同时回钱
        if (技能管理器.是否有持续消耗中(player, 资源ID)) return;

        // 距离效果：离灵魂宝石太远时停止自净
        if (距离效果处理器.是否暂停污浊度恢复(player)) return;

        if (资源管理器.获取当前值(player, 资源ID) <= 0f) return;

        减少污浊度(player, 自然恢复量);
    }

    /**
     * 玩家睡醒：一次性大幅净化。
     */
    public static void 玩家睡醒(ServerPlayer player) {
        if (!是否灵魂宝石系玩家(player)) return;

        float 实际 = 减少污浊度(player, 睡眠恢复量);
        if (实际 > 0f) {
            PuellaMagi.LOGGER.debug("玩家 {} 睡觉恢复，污浊度减少 {}",
                    player.getName().getString(), 实际);
        }
    }

    /**
     * 空血假死时的污浊度惩罚。
     *
     * <p>这是"死亡代价"的实际落点——真正死亡（虚空/kill）不再额外加污浊度，
     * 因为空血假死时已经收过一次。</p>
     */
    public static void 空血假死惩罚(ServerPlayer player) {
        int 惩罚量 = 灵魂宝石配置.获取空血污浊度增加();
        增加污浊度(player, 惩罚量, "空血假死");
    }

    /**
     * 玩家死亡后处理。
     *
     * <p>当前无操作：死亡惩罚已在空血假死时结算（见 {@link #空血假死惩罚}）。
     * 保留此钩子是为了将来若要区分"假死后真死"与"直接真死"时有处可写。</p>
     */
    public static void 玩家死亡(Player player) {
        // 真正死亡不额外增加污浊度（已在空血假死时收取）
    }

    // ==================== 同步 ====================

    /**
     * 同步污浊度到客户端。
     *
     * <p>转发给资源层的统一同步（资源池是全量下发，一次覆盖玩家全部资源）。</p>
     */
    public static void 同步污浊度(ServerPlayer player) {
        资源管理器.同步(player);
    }
}
