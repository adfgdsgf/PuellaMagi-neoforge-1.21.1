package com.v2t.puellamagi.client.heartseed.workspace;

import com.v2t.puellamagi.core.network.packets.c2s.试样操纵包;
import com.v2t.puellamagi.foundation.network.网络工具;
import com.v2t.puellamagi.system.heartseed.workspace.试样操纵.动作;
import com.v2t.puellamagi.system.heartseed.workspace.魔力试样.部件;
import org.lwjgl.glfw.GLFW;

/** 抓取锁定在按下时的部件。滚轮握住时推拉，空手指向时调和。 */
final class 空间操纵 {
    部件 指向;
    部件 握住;

    void 发送(动作 操作) {
        var 件=握住!=null ? 握住 : 指向;
        网络工具.发送到服务端(new 试样操纵包(操作,件==null?部件.星核:件));
    }

    void 清空() { 指向=握住=null; }

    void 松开() {
        if (握住!=null) 发送(动作.松手);
        握住=null;
    }

    boolean 按键(int 键,int 状态) {
        if(键==GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            if (状态==GLFW.GLFW_RELEASE) 松开();
            else if (状态==GLFW.GLFW_PRESS && 指向!=null && 握住==null) {
                握住=指向;
                发送(动作.抓住);
            }
            return true;
        }
        if (键!=GLFW.GLFW_MOUSE_BUTTON_RIGHT && 键!=GLFW.GLFW_MOUSE_BUTTON_MIDDLE) return false;
        if (状态==GLFW.GLFW_PRESS) {
            松开();
            发送(键==GLFW.GLFW_MOUSE_BUTTON_RIGHT?动作.分合:动作.复原);
        }
        return true;
    }
}
