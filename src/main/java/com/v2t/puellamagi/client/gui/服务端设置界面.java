package com.v2t.puellamagi.client.gui;

import com.v2t.puellamagi.core.config.配置目录;
import com.v2t.puellamagi.core.network.packets.c2s.配置请求包;
import com.v2t.puellamagi.core.network.packets.s2c.配置响应包;
import com.v2t.puellamagi.foundation.network.网络工具;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

import java.util.Map;
import java.util.UUID;

/** 本地规格仅提供元数据，显示值取自当前服务器，保存也只走服务器。 */
public final class 服务端设置界面 extends 配置界面 {
    private UUID 请求;
    private Map<String,String> 初始 = Map.of();

    public 服务端设置界面(Screen parent) {
        super(parent, 提示("server_title"));
    }

    @Override protected boolean 分类浏览() { return true; }

    @Override protected void init() {
        super.init();
        if (请求 == null) 提交(Map.of());
    }

    @Override protected void 提交(Map<String,String> changes) {
        请求 = UUID.randomUUID();
        等待 = true;
        状态 = 提示(changes.isEmpty() ? "loading" : "saving");
        刷新();
        网络工具.发送到服务端(new 配置请求包(请求, 初始, changes));
    }

    public static void 接收(配置响应包 data) {
        if (!(Minecraft.getInstance().screen instanceof 服务端设置界面 page)
                || !data.请求().equals(page.请求) || !page.等待) return;
        page.等待 = false;
        switch (data.状态()) {
            case 保存 -> {
                page.onClose();
                return;
            }
            case 读取 -> {
                page.初始 = data.值();
                page.加入规格(配置目录.读取(true), page.初始);
                page.状态 = 提示("server_hint");
            }
            case 拒绝 -> {
                page.全部.clear();
                page.状态 = 提示("denied");
            }
            case 冲突 -> page.状态 = 提示("conflict");
            case 失败 -> page.状态 = 提示("failed");
        }
        page.刷新();
    }
}
