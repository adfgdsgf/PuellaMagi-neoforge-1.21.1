package com.v2t.puellamagi.client.gui;

import com.v2t.puellamagi.PuellaMagi;
import com.v2t.puellamagi.api.settings.玩家设置项;
import com.v2t.puellamagi.core.config.配置目录;
import com.v2t.puellamagi.core.network.packets.c2s.玩家设置更新包;
import com.v2t.puellamagi.system.settings.玩家设置管理器;
import com.v2t.puellamagi.foundation.network.网络工具;
import net.minecraft.client.gui.screens.Screen;

import java.util.HashMap;
import java.util.Map;

/** 个人行为保存在玩家能力中，纯视觉参数只写本机 CLIENT 文件。 */
public final class 个人设置界面 extends 配置界面 {
    private final 配置目录 本机 = 配置目录.读取(false);
    private final Map<String,String> 初始 = 本机.快照();

    public 个人设置界面(Screen parent) {
        super(parent, 提示("title"));
        状态 = 提示("personal_hint");
    }

    @Override protected void init() {
        if (全部.isEmpty()) {
            for (var item : 玩家设置项.values()) {
                if (玩家设置管理器.是否可见(minecraft.player, item)) {
                    全部.add(new 配置草稿(item, 玩家设置管理器.获取选项(minecraft.player, item.获取key())));
                }
            }
            加入规格(本机, 初始);
        }
        super.init();
    }

    @Override protected void 提交(Map<String,String> changes) {
        var local = new HashMap<String,String>();
        var player = new HashMap<String,String>();
        changes.forEach((k,v) -> (初始.containsKey(k) ? local : player).put(k,v));
        try {
            if (!本机.提交(初始, local)) {
                状态 = 提示("conflict");
                return;
            }
        } catch (RuntimeException e) {
            PuellaMagi.LOGGER.error("保存本机配置失败", e);
            状态 = 提示("failed");
            return;
        }
        if (!player.isEmpty()) 网络工具.发送到服务端(new 玩家设置更新包(player));
        onClose();
    }
}
