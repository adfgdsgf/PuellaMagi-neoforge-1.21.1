package com.v2t.puellamagi.client.heartseed.workspace;

import static com.v2t.puellamagi.client.heartseed.workspace.工坊操纵.手势;
import static org.lwjgl.glfw.GLFW.*;

/** 操作平面只提供坐标。起手按真正命中的对象分派，直到松手都不改派。 */
record 工坊起手(区域 位置,boolean 命中雾,boolean 中心) {
    enum 区域 { 空处,空间,模型,模型旁,幕顶,幕底 }

    手势 判断(int 键,boolean 保形,boolean 局部) {
        if(键==GLFW_MOUSE_BUTTON_MIDDLE) return 命中雾?手势.推拉:手势.看向;
        if(键==GLFW_MOUSE_BUTTON_RIGHT) {
            if(!命中雾) return 手势.看向;
            return 保形 && 位置==区域.空间?手势.解形:手势.切分;
        }
        if(位置==区域.幕顶) return 手势.移幕;
        if(位置==区域.幕底 || 位置==区域.模型旁) return 手势.转身;
        if(位置==区域.空间) {
            if(保形) return 命中雾?手势.定形:null;
            if(!局部) return 命中雾?手势.整形:null;
            if(!命中雾) return 手势.描绘;
        }
        if(命中雾) return 中心?手势.移动:手势.塑形;
        return 位置==区域.模型?手势.描绘:null;
    }
}
