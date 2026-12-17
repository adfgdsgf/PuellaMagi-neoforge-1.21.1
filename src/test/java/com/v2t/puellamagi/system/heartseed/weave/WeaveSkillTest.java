package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.foundation.input.技能交互;
import com.v2t.puellamagi.foundation.operation.技巧;
import com.v2t.puellamagi.system.development.runtime.运用会话表;
import com.v2t.puellamagi.system.heartseed.织命能力;
import org.junit.Test;

import static org.junit.Assert.*;

public class WeaveSkillTest {
    @Test public void 同一个技能从种级即可在面板切换() {
        var skill = 丝线技能.INSTANCE;
        assertTrue(new 织命能力().获取派生技能().contains(skill));
        assertTrue(skill.支持面板开关());
        assertTrue(skill.支持开关状态());
        assertFalse(skill.需要按键追踪());
        assertEquals(技巧.组合("shorten"), skill.交互表().get(技能交互.上滚));
        assertEquals(技巧.组合("extend"), skill.交互表().get(技能交互.下滚));
        assertEquals(技巧.组合("pin"), skill.交互表().get(技能交互.使用));
        assertEquals(技巧.组合("unpin"), skill.交互表().get(技能交互.取消));
    }

    @Test public void 玩家之间不共享状态且只有准备动作能作为起手() {
        var skill = 丝线技能.INSTANCE;
        var table = new 运用会话表();
        var a = table.获取(skill);
        assertSame(a, table.获取(skill));
        assertNotSame(a, new 运用会话表().获取(skill));
        assertTrue(a.可作起手(技巧.组合("draw", "extend")));
        assertFalse(a.可作起手(技巧.组合("draw", "pin")));
        assertFalse(a.可作起手(技巧.组合("unpin")));
    }
}
