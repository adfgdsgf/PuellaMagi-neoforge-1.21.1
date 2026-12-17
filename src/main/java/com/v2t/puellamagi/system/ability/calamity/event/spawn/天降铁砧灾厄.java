// 文件路径: src/main/java/com/v2t/puellamagi/system/ability/calamity/event/spawn/天降铁砧灾厄.java

package com.v2t.puellamagi.system.ability.calamity.event.spawn;

import com.v2t.puellamagi.api.calamity.I灾厄事件;
import com.v2t.puellamagi.core.config.calamity.天降铁砧配置;
import com.v2t.puellamagi.system.ability.calamity.entity.导向坠物实体;
import com.v2t.puellamagi.system.ability.calamity.灾厄伤害计算;
import com.v2t.puellamagi.system.ability.calamity.灾厄锚点解析;
import com.v2t.puellamagi.foundation.math.数学工具;
import com.v2t.puellamagi.foundation.world.方块破坏工具;
import com.v2t.puellamagi.foundation.data.资源工具;
import net.minecraft.world.entity.Entity;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * 天降铁砧灾厄（测试专用 · 唯一允许的"魔法强行"）
 *
 * 在目标头顶凭空生成一个穿墙下落的铁砧砸向目标，反馈最直观，便于测试两层模型主链路。
 * 注意：这是"凭空生成下落物"，时停中世界冻结、时停者影响不了，故 时停中可发生 = false。
 *
 * 铁砧行为（纯因果，全在 {@link 导向坠物实体} 内）：穿墙追向目标 → 命中或穿过目标高度
 * 后失去穿墙 → 自然落地 → （若允许破坏）炸碗状坑 → 消失。本类只负责"生成 + 塞参数"。
 *
 * <h2>伤害 = 动态坠落基础 + 魔法附加（拟真）</h2>
 * 铁砧的"基础伤害"不再是固定值，而是<b>命中瞬间</b>由实体按真实飞行距离经
 * {@code 原版坠落伤害工具} 动态算（掉得越高越疼、封顶）。魔法附加部分（动态倍率×技能倍率×攻击力×易损）
 * 由本类在发作瞬间经 {@link 灾厄伤害计算#计算附加伤害} 算好塞入实体，命中时二者相加。
 * 故本类<b>不</b>重写 {@code 获取基础伤害}（保留默认 0，铁砧的基础走实体动态算，不走 计算最终伤害）。
 *
 * <h2>生成高度随贴近度（越近生成越高 → 掉得越久越狠）</h2>
 * 生成高度按贴近度在 [生成高度下限, 生成高度上限] 间线性插值：越贴脸生成越高，
 * 配合动态坠落伤害自然形成"越近越致命"。所有参数（高度上下限/下落加成/上限/破坏/触发/权重/
 * 每格伤害/伤害上限/技能倍率）全读 {@link 天降铁砧配置}，零硬编码。
 *
 * 破坏方块：最终是否破坏 = 全局总闸 AND 本灾厄开关，统一经
 * {@link 方块破坏工具#是否允许破坏(boolean)} 判定，不在此硬编码。
 */
public class 天降铁砧灾厄 implements I灾厄事件 {

    public static final ResourceLocation ID = 资源工具.本mod("falling_anvil");

    @Override
    public ResourceLocation 获取ID() {
        return ID;
    }

    // 注意：不重写 获取基础伤害()——铁砧基础伤害是命中时按真实飞行距离动态算的（实体内），
    // 不走 计算最终伤害 的固定基础项，故保留接口默认 0。

    @Override
    public float 获取攻击力倍率() {
        return 天降铁砧配置.获取技能倍率();
    }

    @Override
    public float 最低触发强度() {
        // 贴近时才会天降铁砧（具体门槛由配置决定）
        return 天降铁砧配置.获取最低触发强度();
    }

    @Override
    public boolean 是否可发生(LivingEntity 目标, ServerLevel level) {
        // 用生成高度上限校验世界边界（最高的情形都在界内即可），铁砧穿墙下落不要求头顶有空间
        BlockPos 生成位置 = 目标.blockPosition().above(天降铁砧配置.获取生成高度上限());
        return level.isInWorldBounds(生成位置);
    }

    @Override
    public boolean 是否启用() {
        return 天降铁砧配置.是否启用();
    }

    @Override
    public boolean 执行(LivingEntity 目标, ServerLevel level, float 强度) {
        // 贴近度：伤害与生成高度都基于它（线性原始量，越贴脸越大）。强度只管发作频率/卡池，不入伤害。
        float 贴近度 = 灾厄锚点解析.解析目标主贴近度(目标, level.getServer());

        // 生成高度按贴近度在[下限,上限]插值：越贴脸生成越高 → 掉得越久 → 真实飞行距离越大 → 砸得越狠
        int 生成高度 = Math.round(数学工具.插值(
                (float) 天降铁砧配置.获取生成高度下限(),
                (float) 天降铁砧配置.获取生成高度上限(),
                贴近度));

        BlockPos 生成位置 = 目标.blockPosition().above(生成高度);
        // 生成时即对准目标头顶正上方，减少初始偏移
        Vec3 起点 = new Vec3(目标.getX(), 生成位置.getY(), 目标.getZ());

        // 生成导向坠物（铁砧外观、落地无原版残留，工厂内部已处理）
        导向坠物实体 铁砧 = 导向坠物实体.生成(level, 起点, Blocks.ANVIL.defaultBlockState());

        // 向下初速挂钩强度：强度=0 保持零初速、由原版重力自然下落（与普通下落方块一致）；
        // 强度>0 才额外叠加向下初速，越近掉得越快、越难躲
        if (强度 > 0f) {
            double 下落初速 = 强度 * 天降铁砧配置.获取下落强度加成();
            铁砧.setDeltaMovement(0.0, -下落初速, 0.0);
            铁砧.hasImpulse = true;
        }

        // 目标导向：强度越高追得越紧（导向强度直接挂钩灾厄强度）
        铁砧.设置目标(目标.getUUID());
        铁砧.设置导向强度(强度);

        // 目标当前高度：穿到此高度仍未命中 → 判定落空、失去穿墙
        铁砧.设置目标高度(目标.getY());

        // 绝对下落上限：物理兜底，防穿墙掉进虚空无限下落（配置可调）
        铁砧.设置绝对下落上限(天降铁砧配置.获取绝对下落上限());

        // 是否破坏方块：全局总闸 AND 本灾厄开关，统一经方块破坏工具判定
        boolean 允许破坏 = 方块破坏工具.是否允许破坏(天降铁砧配置.是否破坏方块());
        铁砧.设置破坏方块(允许破坏);

        // 坠落伤害参数（每格/上限）：命中时实体按真实飞行距离 经 原版坠落伤害工具 动态算基础伤害
        铁砧.设置坠落伤害参数(天降铁砧配置.获取每格伤害(), 天降铁砧配置.获取坠落伤害上限());

        // 魔法附加伤害：发作瞬间算好（动态倍率×技能倍率×元灾厄能力者攻击力×易损），命中时与基础相加。
        // 攻击力取自"驱动本次发作的最强标记的来源使用者"（元灾厄能力者，非距离锚点）；
        // 动态倍率按贴近度缩放。基础坠落伤害不在此算（交实体命中时按真实距离算）。
        Entity 来源使用者 = 灾厄锚点解析.解析目标主来源使用者(目标, level.getServer());
        float 附加伤害 = 灾厄伤害计算.计算附加伤害(this, 目标, 来源使用者, 贴近度);
        铁砧.设置附加伤害(附加伤害);

        // 来源使用者UUID：命中施加伤害时盖章用，供易损放大在"仅使用者来源"档识别归属
        if (来源使用者 != null) {
            铁砧.设置来源使用者(来源使用者.getUUID());
        }

        return true;
    }

    @Override
    public boolean 时停中可发生() {
        // 凭空生成下落物，时停中世界冻结 → 不可发生
        return false;
    }
}
