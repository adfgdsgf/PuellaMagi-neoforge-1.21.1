package com.v2t.puellamagi.core.registry;

import com.v2t.puellamagi.常量;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import java.util.function.Supplier;
import com.v2t.puellamagi.system.transformation.变身能力;
import com.v2t.puellamagi.system.skill.技能能力;
import com.v2t.puellamagi.system.contract.契约能力;
import com.v2t.puellamagi.system.destruction.残缺能力;
import com.v2t.puellamagi.system.settings.玩家设置能力;
import com.v2t.puellamagi.system.resource.资源池能力;

/** 附件按需创建，死亡和跨维度的差异化复制统一交给核心事件。 */
public final class ModCapabilities {
    public static final DeferredRegister<AttachmentType<?>> TYPES =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, 常量.MOD_ID);

    public static final Supplier<AttachmentType<变身能力>> 变身能力 =
            TYPES.register("transformation", () -> AttachmentType.serializable(变身能力::new).build());
    public static final Supplier<AttachmentType<技能能力>> 技能能力 =
            TYPES.register("skill", () -> AttachmentType.serializable(技能能力::new).build());
    public static final Supplier<AttachmentType<契约能力>> 契约能力 =
            TYPES.register("contract", () -> AttachmentType.serializable(契约能力::new).build());
    public static final Supplier<AttachmentType<残缺能力>> 残缺能力 =
            TYPES.register("destruction", () -> AttachmentType.serializable(残缺能力::new).build());
    public static final Supplier<AttachmentType<玩家设置能力>> 玩家设置能力 =
            TYPES.register("player_settings", () -> AttachmentType.serializable(玩家设置能力::new).build());
    public static final Supplier<AttachmentType<资源池能力>> 资源池能力 =
            TYPES.register("resource_pool", () -> AttachmentType.serializable(资源池能力::new).build());
}
