package com.v2t.puellamagi.api;

/** 调用方明确说明关闭原因；技能只声明策略，不负责判断外部事件。 */
public enum 技能关闭原因 {
    玩家主动, 退出游戏, 服务器停止, 死亡, 强制效果, 资源不足
}
