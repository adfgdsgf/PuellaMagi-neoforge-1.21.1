package com.v2t.puellamagi.client.heartseed.workspace;

import com.v2t.puellamagi.core.network.packets.c2s.试样操纵包;
import com.v2t.puellamagi.foundation.network.网络工具;
import com.v2t.puellamagi.system.heartseed.workspace.空间笔迹;
import com.v2t.puellamagi.system.heartseed.workspace.试样操纵.动作;
import com.v2t.puellamagi.system.heartseed.workspace.魔力试样;
import com.v2t.puellamagi.system.heartseed.workspace.魔力试样.部件;
import org.lwjgl.glfw.GLFW;
import java.util.Optional;

/** 按下时确定操作归属，扫过面板、部件或其他窗口都不改变一次操作的含义。 */
final class 空间操纵 {
    final 空间预设面板 面板=new 空间预设面板();
    部件 指向;
    private 部件 握住;
    private 空间描线 当前笔;
    private 空间取景 视;
    private 魔力试样 样;
    private double 限;
    boolean 描线;

    boolean 操作中() { return 握住!=null || 当前笔!=null; }

    void 发送(动作 操作) { 发送(操作,0); }
    void 发送(动作 操作,int 编号) {
        var 件=握住!=null ? 握住 : 指向;
        网络工具.发送到服务端(new 试样操纵包(操作,件==null?部件.星核:件,编号,Optional.empty()));
    }

    void 清空() {
        指向=握住=null;
        视=null;
        样=null;
        当前笔=null;
        描线=false;
        面板.清空();
    }

    void 挂起() {
        if (握住!=null) 发送(动作.松手);
        握住=指向=null;
        当前笔=null;
        视=null;
        面板.挂起();
    }

    void 切换画笔() { 描线=!描线; }

    void 指向(魔力试样 样,空间取景 视,double 限,部件 件) {
        this.视=视;
        this.样=样;
        this.限=限;
        指向=面板.命中()?null:件;
        if (当前笔!=null) 当前笔.采样(样,视,限,指向);
    }

    Optional<空间笔迹> 预览() { return 当前笔==null?Optional.empty():当前笔.当前(); }

    void 滚动(int 方向) {
        if (当前笔!=null) return;
        if (面板.命中()) 面板.滚动(this,方向);
        else if (指向!=null || 握住!=null) 发送(方向>0?动作.上滚:动作.下滚);
    }

    private void 松开() {
        if (握住!=null) 发送(动作.松手);
        握住=null;
        var 线=预览();
        if (线.isPresent()) 网络工具.发送到服务端(new 试样操纵包(动作.描线,部件.星核,0,线));
        当前笔=null;
    }

    boolean 按键(int 键,int 状态) {
        if (键==GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            if (状态==GLFW.GLFW_RELEASE) 松开();
            else if (状态==GLFW.GLFW_PRESS && !操作中()) {
                if (面板.命中()) 面板.触发();
                else if (描线 && 视!=null) {
                    当前笔=new 空间描线(样,视,指向);
                    当前笔.采样(样,视,限,指向);
                } else if (指向!=null) {
                    握住=指向;
                    发送(动作.抓住);
                }
            }
            return true;
        }
        if (键!=GLFW.GLFW_MOUSE_BUTTON_RIGHT && 键!=GLFW.GLFW_MOUSE_BUTTON_MIDDLE) return false;
        if (状态==GLFW.GLFW_PRESS) {
            if (键==GLFW.GLFW_MOUSE_BUTTON_RIGHT && 描线) {
                当前笔=null;
                描线=false;
            } else {
                松开();
                发送(键==GLFW.GLFW_MOUSE_BUTTON_RIGHT?动作.分合:动作.召回);
            }
        }
        return true;
    }
}
