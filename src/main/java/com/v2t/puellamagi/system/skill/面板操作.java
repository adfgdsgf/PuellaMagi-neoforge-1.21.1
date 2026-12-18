package com.v2t.puellamagi.system.skill;

import com.v2t.puellamagi.api.I技能;

/** 明确请求目标状态，双击或同步延迟时不反向切换。面板不产生按住/松开事件。 */
public enum 面板操作 {
    开启, 关闭, 修饰, 选择投入, 选择方案, 选用变体, 松开;

    public boolean 允许(I技能 skill, boolean active) {
        if (!skill.响应按键按下() || skill.需要按键追踪()) return false;
        return switch (this) {
            case 松开 -> active && skill instanceof com.v2t.puellamagi.api.实时开关;
            case 选用变体 -> skill instanceof com.v2t.puellamagi.api.可定制技能;
            case 选择方案 -> active && skill instanceof com.v2t.puellamagi.api.可选方案;
            case 开启, 关闭 -> skill.支持面板开关() && skill.支持开关状态() && active == (this == 关闭);
            case 修饰, 选择投入 -> skill.支持面板修饰() && skill.支持修饰键()
                    && (this == 修饰 || skill.获取投入上限() > 0);
        };
    }

    public boolean 允许(I技能 skill, boolean active, int target) {
        if (!允许(skill, active)) return false;
        return switch (this) {
            case 选择投入 -> target >= 1 && target <= skill.获取投入上限();
            case 选择方案 -> target >= 0 && target < ((com.v2t.puellamagi.api.可选方案)skill).方案上限();
            default -> target == 0;
        };
    }
}
