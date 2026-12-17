package com.v2t.puellamagi.system.skill;

import com.v2t.puellamagi.api.I技能;
import com.v2t.puellamagi.system.skill.impl.测试技能;
import org.junit.Test;

import static org.junit.Assert.*;

public class PanelActionTest {
    private I技能 skill(I技能.按键类型 input, boolean modifier) {
        return new 测试技能() {
            @Override public 按键类型 获取按键类型() { return input; }
            @Override public boolean 支持修饰键() { return modifier; }
        };
    }

    @Test public void 开启与关闭按目标状态判定() {
        var toggle = skill(I技能.按键类型.切换, false);
        assertTrue(面板操作.开启.允许(toggle, false));
        assertFalse(面板操作.开启.允许(toggle, true));
        assertFalse(面板操作.关闭.允许(toggle, false));
        assertTrue(面板操作.关闭.允许(toggle, true));
        assertFalse(面板操作.修饰.允许(toggle, true));
    }

    @Test public void 可以调档而不从面板开火() {
        var burst = skill(I技能.按键类型.瞬发, true);
        assertTrue(面板操作.修饰.允许(burst, false));
        assertFalse(面板操作.开启.允许(burst, false));
        assertFalse(面板操作.关闭.允许(burst, true));
    }

    @Test public void 不为按住或被动技能伪造按键() {
        for (var kind : new I技能.按键类型[]{I技能.按键类型.引导, I技能.按键类型.蓄力切换, I技能.按键类型.被动}) {
            var skill = skill(kind, true);
            for (var action : 面板操作.values()) {
                assertFalse(action.允许(skill, true));
                assertFalse(action.允许(skill, false));
            }
        }
    }
}
