package com.v2t.puellamagi.client.heartseed.workspace;

import com.v2t.puellamagi.foundation.geometry.幕位;
import com.v2t.puellamagi.system.heartseed.workspace.光幕作品;
import com.v2t.puellamagi.system.heartseed.workspace.魔力分布.参照;

enum 工坊幕 {
    塑造(124,116,参照.空间,1), 对象(76,116,参照.自身,.25);
    final int 半宽,半高;
    final 参照 区域;
    final double 比;
    工坊幕(int 宽,int 高,参照 区域,double 比) { this.半宽=宽; this.半高=高; this.区域=区域; this.比=比; }
    幕位 位置(光幕作品 图) { return this==塑造?图.塑造():图.对象(); }
    光幕作品 摆放(光幕作品 图,幕位 位) {
        return new 光幕作品(图.雾(),this==塑造?位:图.塑造(),this==对象?位:图.对象(),图.转角());
    }
}
