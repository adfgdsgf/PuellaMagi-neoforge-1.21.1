// 文件路径: src/main/java/com/v2t/puellamagi/core/event/模组事件.java

package com.v2t.puellamagi.core.event;

import com.v2t.puellamagi.system.heartseed.魔力技能;
import com.v2t.puellamagi.system.heartseed.meditation.灵思;
import com.v2t.puellamagi.魔法少女模组;
import com.v2t.puellamagi.system.interaction.impl.队友搜身来源;
import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.api.类型定义.魔法少女类型;
import com.v2t.puellamagi.core.network.模组网络;
import com.v2t.puellamagi.system.ability.能力注册表;
import com.v2t.puellamagi.system.ability.测试能力;
import com.v2t.puellamagi.system.ability.time.时间操控能力;
import com.v2t.puellamagi.system.ability.calamity.灾厄能力;
import com.v2t.puellamagi.system.interaction.搜身槽位注册表;
import com.v2t.puellamagi.system.interaction.搜身管理器;
import com.v2t.puellamagi.system.interaction.impl.原版槽位提供者;
import com.v2t.puellamagi.system.interaction.impl.假死搜身来源;
import com.v2t.puellamagi.system.interaction.impl.时停搜身来源;
import com.v2t.puellamagi.system.restriction.行动限制管理器;
import com.v2t.puellamagi.system.series.系列注册表;
import com.v2t.puellamagi.system.series.impl.灵魂宝石系列;
import com.v2t.puellamagi.system.series.impl.心之种系列;
import com.v2t.puellamagi.system.heartseed.织命能力;
import com.v2t.puellamagi.system.heartseed.weave.丝线技能;
import com.v2t.puellamagi.system.heartseed.weave.环绕技能;
import com.v2t.puellamagi.system.heartseed.基础技能;
import com.v2t.puellamagi.system.series.impl.测试系列;
import com.v2t.puellamagi.system.skill.技能注册表;
import com.v2t.puellamagi.system.transformation.持有本人有效灵魂宝石条件;
import com.v2t.puellamagi.system.skill.impl.测试技能;
import com.v2t.puellamagi.system.skill.impl.时间停止技能;
import com.v2t.puellamagi.system.skill.impl.预知技能;
import com.v2t.puellamagi.system.skill.impl.斩击解技能;
import com.v2t.puellamagi.system.skill.impl.时间删除技能;
import com.v2t.puellamagi.system.skill.impl.灾厄标记技能;
import com.v2t.puellamagi.system.skill.impl.力场护盾技能;
import com.v2t.puellamagi.system.skill.impl.适应技能;
import com.v2t.puellamagi.system.soulgem.damage.active.主动损坏注册表;
import com.v2t.puellamagi.system.ability.calamity.灾厄事件注册表;
import com.v2t.puellamagi.system.ability.calamity.event.spawn.天降铁砧灾厄;
import com.v2t.puellamagi.system.ability.calamity.event.spawn.落雷灾厄;
import com.v2t.puellamagi.system.transformation.魔法少女类型注册表;
import com.v2t.puellamagi.system.adaptation.适应内容初始化;
import com.v2t.puellamagi.foundation.data.资源工具;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

/**
 * 模组总线事件处理
 *
 * 职责：所有模组级初始化逻辑集中在此
 * - 网络注册
 * - 系统基础设施初始化（损坏、行动限制、搜身等）
 * - 内容注册（系列、能力、技能、类型）
 */
@EventBusSubscriber(modid = 常量.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public class 模组事件 {

    @SubscribeEvent
    public static void 注册区块加载(net.neoforged.neoforge.common.world.chunk.RegisterTicketControllersEvent event) {
        event.register(com.v2t.puellamagi.system.soulgem.location.灵魂宝石区块加载器.TICKETS);
        event.register(com.v2t.puellamagi.system.development.runtime.世界造物.区块票);
    }

    @SubscribeEvent
    public static void 注册网络(RegisterPayloadHandlersEvent event) {
        模组网络.register(event);
    }

    /**
     * 通用初始化
     */
    @SubscribeEvent
    public static void 通用初始化(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            // ==================== 基础设施初始化 ====================
            初始化基础设施();

            // ==================== 内容注册 ====================
            // 注册顺序很重要：系列 → 能力 → 技能 → 类型
            注册所有系列();
            注册所有能力();
            注册所有技能();
            注册所有魔法少女类型();

            魔法少女模组.LOGGER.info("Puella Magi 通用初始化完成");
        });
    }

    /**
     * 初始化基础设施
     */
    private static void 初始化基础设施() {

        //灵魂宝石损坏系统初始化
        主动损坏注册表.初始化();
        魔法少女模组.LOGGER.info("灵魂宝石损坏系统初始化完成");

        // 行动限制系统初始化
        行动限制管理器.初始化();
        魔法少女模组.LOGGER.info("行动限制系统初始化完成");

        // 死亡抑制系统：登记全部"血归零但不许死"的成因。
        // 成因可无限增加，落地手段永远只有 死亡抑制管理器 里的那三处（见其类注释）。
        初始化死亡抑制系统();

        // 搜身系统初始化
        初始化搜身系统();
        魔法少女模组.LOGGER.info("搜身系统初始化完成");

        // 冻结投射物拾取：登记全部"能让投射物停下、于是可被取走"的成因。
        // 与搜身来源同构——新增一种冻结能力只在此加一行，拾取执行处不必认识它。
        初始化冻结投射物拾取();
        魔法少女模组.LOGGER.info("冻结投射物拾取系统初始化完成");

        // 通用肢体破坏系统（重建）：默认对全部生物生效，无初始化登记项。
        魔法少女模组.LOGGER.info("通用肢体破坏系统初始化完成");

        // 灾厄系统：注册灾厄事件
        初始化灾厄系统();

        // 适应系统：注册内置现象内容
        适应内容初始化.注册内置();

        魔法少女模组.LOGGER.info("灾厄系统初始化完成");

        // 通用资源系统：登记全部资源类型定义（魔力值等）。
        // 必须早于任何"申请使用某资源"的逻辑，否则资源池建不出条目。
        com.v2t.puellamagi.system.resource.资源类型注册表.初始化();
        魔法少女模组.LOGGER.info("通用资源系统初始化完成");

        // 结界款式与内容：登记「有哪些结界」以及「每种里面长什么样」。
        // 内容会被区块生成器在<b>工作线程</b>上查询，故必须在任何区块生成
        // 之前注册完毕——而这里（FMLCommonSetup）远早于任何世界加载。
        // 漏掉这一步的症状是所有结界都回落成默认模板，且日志里只有一行错误。
        com.v2t.puellamagi.kekkai.content.结界模板注册表.注册内置();

        // 收束条件类型：读档时要按类型 ID 把判据还原回来。
        // 必须早于任何存档加载，否则那次读档会把全部判据当作"类型未注册"丢掉——
        // 而丢掉判据的结界永不收束，正是这套机制要消灭的状态。
        com.v2t.puellamagi.kekkai.content.收束条件注册表.注册内置();
    }

    /**
     * 初始化死亡抑制系统
     *
     * <p>只转发给 {@code 死亡抑制管理器.初始化()}——"有哪些成因"这份名单只该有一处，
     * 放在管理器里与它的落地手段相邻。这里若也列一遍，就会出现两份可能不一致的名单。</p>
     */
    private static void 初始化死亡抑制系统() {
        com.v2t.puellamagi.system.death.死亡抑制管理器.初始化();
    }

    /**
     * 初始化灾厄系统
     * 注册所有"主动型"灾厄事件（被动型灾厄由各自事件监听驱动，不在此注册）
     */
    private static void 初始化灾厄系统() {
        // 测试主力：天降铁砧（凭空生成下落物，时停中不可发生）
        灾厄事件注册表.注册(new 天降铁砧灾厄());

        // —— 凭空生成型（spawn）——
        // 落雷：原版闪电实体（纯表演），头顶露天时劈，伤害走统一公式，时停中不可发生
        灾厄事件注册表.注册(new 落雷灾厄());

        魔法少女模组.LOGGER.info("灾厄事件注册完成，共 {} 个", 灾厄事件注册表.获取数量());
    }

    /**
     * 初始化冻结投射物拾取系统
     *
     * <p>"凭什么能取走这发投射物"由各能力自己回答（{@code I冻结投射物源}），
     * "怎么把它收进背包"只有 {@code 冻结投射物拾取} 一处实现。故此处只登记成因，
     * 将来任何新的冻结类能力都不必去改拾取逻辑。</p>
     */
    private static void 初始化冻结投射物拾取() {
        // 时停：时停者可取走范围内已静止的投射物
        com.v2t.puellamagi.system.pickup.冻结投射物注册表.注册(
                com.v2t.puellamagi.system.ability.time.timestop.时停冻结源.INSTANCE);

        // 屏障悬停：顶住它的那面盾的主人可取走
        com.v2t.puellamagi.system.pickup.冻结投射物注册表.注册(
                com.v2t.puellamagi.system.ability.barrier.屏障悬停冻结源.INSTANCE);
    }

    /**
     * 初始化搜身系统
     */
    private static void 初始化搜身系统() {
        // 注册搜身来源
        搜身管理器.注册来源(假死搜身来源.INSTANCE);
        搜身管理器.注册来源(时停搜身来源.INSTANCE);
        搜身管理器.注册来源(队友搜身来源.INSTANCE);

        // 注册槽位提供者
        搜身槽位注册表.注册(原版槽位提供者.INSTANCE);

        // 未来：饰品mod适配
        // if (ModList.get().isLoaded("curios")) {
        //     搜身槽位注册表.注册(饰品槽位提供者.INSTANCE);
        // }
    }

    /**
     * 注册所有系列
     */
    private static void 注册所有系列() {
        魔法少女模组.LOGGER.debug("开始注册魔法少女系列...");

        系列注册表.注册(灵魂宝石系列.INSTANCE);
        系列注册表.注册(心之种系列.INSTANCE);
        系列注册表.注册(测试系列.INSTANCE);

        魔法少女模组.LOGGER.info("系列注册完成，共 {} 个", 系列注册表.获取系列数量());
    }

    /**
     * 注册所有能力
     */
    private static void 注册所有能力() {
        魔法少女模组.LOGGER.debug("开始注册能力...");

        能力注册表.注册(织命能力.ID, 织命能力::new);
        能力注册表.注册(资源工具.本mod("test"), 测试能力::new);
        能力注册表.注册(资源工具.本mod("time_control"), 时间操控能力::new);
        能力注册表.注册(资源工具.本mod("calamity"), 灾厄能力::new);

        魔法少女模组.LOGGER.info("能力注册完成，共 {} 个", 能力注册表.获取能力数量());
    }

    /**
     * 注册所有技能
     */
    private static void 注册所有技能() {
        魔法少女模组.LOGGER.debug("开始注册技能...");

        // 临场魔力与构思共用入口。作品和世界实例仍按原 ID 恢复。
        var 魔力原型 = 技能注册表.范围.仅留存;
        技能注册表.注册(魔力技能.INSTANCE.获取ID(), () -> 魔力技能.INSTANCE, 魔力原型);
        for(var 技能:com.v2t.puellamagi.system.heartseed.临场技能.values())
            技能注册表.注册(技能.获取ID(),()->技能,魔力原型);
        技能注册表.注册(灵思.INSTANCE.获取ID(), () -> 灵思.INSTANCE);
        基础技能.全部.forEach(skill -> 技能注册表.注册(skill.获取ID(), () -> skill));
        技能注册表.注册(丝线技能.INSTANCE.获取ID(), () -> 丝线技能.INSTANCE);
        技能注册表.注册(环绕技能.INSTANCE.获取ID(), () -> 环绕技能.INSTANCE);
        技能注册表.注册(资源工具.本mod("test_skill"), 测试技能::new);
        技能注册表.注册(资源工具.本mod("time_stop"), 时间停止技能::new);
        技能注册表.注册(资源工具.本mod("epitaph"), 预知技能::new);
        技能注册表.注册(资源工具.本mod("time_erasure"), 时间删除技能::new);
        技能注册表.注册(资源工具.本mod(斩击解技能.注册名), 斩击解技能::new);
        技能注册表.注册(资源工具.本mod("calamity_mark"), 灾厄标记技能::new);
        // 力场护盾：暂不挂任何能力（归属未定），仅注册进技能注册表；
        // 测试能力会解锁注册表中全部开放技能，故 test 环境可直接使用。
        技能注册表.注册(资源工具.本mod(力场护盾技能.注册名), 力场护盾技能::new);
        // 适应只注册为独立技能，不绑定任何能力；测试能力会自动读取技能注册表。
        技能注册表.注册(资源工具.本mod(适应技能.注册名), 适应技能::new);

        魔法少女模组.LOGGER.info("技能注册完成，共 {} 个", 技能注册表.获取技能数量());
    }

    /**
     * 注册所有魔法少女类型
     */
    private static void 注册所有魔法少女类型() {
        魔法少女模组.LOGGER.debug("开始注册魔法少女类型...");

        魔法少女类型注册表.注册(new 魔法少女类型(织命能力.ID, 心之种系列.ID, 织命能力.ID, null));

        // 测试类型（测试系列）
        魔法少女类型 测试类型 = new 魔法少女类型(资源工具.本mod("test"),
                资源工具.本mod("test_series"),
                资源工具.本mod("test"),
                null
        );
        魔法少女类型注册表.注册(测试类型);
        测试系列.INSTANCE.添加可用类型(测试类型.获取ID());

        // 时间操控者类型（灵魂宝石系）
        魔法少女类型 时间操控者 = new 魔法少女类型(
                资源工具.本mod("time_manipulator"),
                灵魂宝石系列.ID,
                资源工具.本mod("time_control"),
                null,
                持有本人有效灵魂宝石条件.INSTANCE
        );
        魔法少女类型注册表.注册(时间操控者);
        灵魂宝石系列.INSTANCE.添加可用类型(时间操控者.获取ID());

        魔法少女模组.LOGGER.info("魔法少女类型注册完成，共 {} 个", 魔法少女类型注册表.获取类型数量());
    }

}
