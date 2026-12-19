package com.v2t.puellamagi.foundation.input;

/** 技能已开启时可接收的世界交互。含义由技能定义，按键由客户端映射。 */
public enum 技能交互 {
    使用, 取消, 上滚, 下滚, 拖动, 中键,
    槽位点按, 槽位使用, 槽位取消, 槽位上滚, 槽位下滚, 松手,
    左键按下, 左键松开, 右键按下, 滚轮向前, 滚轮向后, 中键按下;

    public boolean 槽位组合() {
        return switch (this) {
            case 槽位点按, 槽位使用, 槽位取消, 槽位上滚, 槽位下滚 -> true;
            default -> false;
        };
    }
}
