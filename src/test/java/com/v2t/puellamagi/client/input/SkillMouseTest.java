package com.v2t.puellamagi.client.input;

import com.v2t.puellamagi.foundation.input.技能交互;
import org.junit.Test;

import static org.junit.Assert.*;
import static org.lwjgl.glfw.GLFW.*;

public class SkillMouseTest {
    @Test public void 只处理带修饰的鼠标按下() {
        for (int button : new int[]{GLFW_MOUSE_BUTTON_LEFT, GLFW_MOUSE_BUTTON_RIGHT, GLFW_MOUSE_BUTTON_MIDDLE}) {
            assertTrue(技能交互输入.解析(button, GLFW_PRESS, false).isEmpty());
            assertTrue(技能交互输入.解析(button, GLFW_RELEASE, true).isEmpty());
        }
        assertEquals(技能交互.中键, 技能交互输入.解析(GLFW_MOUSE_BUTTON_MIDDLE, GLFW_PRESS, true).orElseThrow());
        assertEquals(技能交互.使用, 技能交互输入.解析(GLFW_MOUSE_BUTTON_RIGHT, GLFW_PRESS, true).orElseThrow());
        assertEquals(技能交互.取消, 技能交互输入.解析(GLFW_MOUSE_BUTTON_LEFT, GLFW_PRESS, true).orElseThrow());
    }
}
