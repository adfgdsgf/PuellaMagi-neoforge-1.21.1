package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.system.heartseed.weave.环绕图;
import com.v2t.puellamagi.system.heartseed.weave.环绕方案;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** 只有抬笔才更新图稿。各方案独立保存撤销历史。 */
final class 布线草稿 {
    private final List<环绕图> 图稿;
    private final List<ArrayDeque<环绕图>> 历史 = new ArrayList<>();
    private final List<环绕图.定位> 当前笔 = new ArrayList<>();
    private int 选中;
    private int 选线 = -1;
    private double 上个周向;

    布线草稿(环绕方案 saved) {
        图稿 = new ArrayList<>(saved.图稿());
        选中 = saved.选中();
        for (var ignored : 图稿) 历史.add(new ArrayDeque<>());
    }

    int 编号() { return 选中; }
    环绕图 当前() { return 图稿.get(选中); }
    环绕方案 方案() { return new 环绕方案(选中,图稿); }
    void 切换(int slot) { 取消(); 选中 = slot; }
    void 取消() { 当前笔.clear(); 选线 = -1; }
    int 选线() { return 选线; }

    void 点选(List<Integer> hits) {
        当前笔.clear();
        选线 = hits.isEmpty() ? -1 : hits.get((hits.indexOf(选线) + 1) % hits.size());
    }

    void 删除选线() {
        if (选线 < 0) return;
        var strokes = new ArrayList<>(当前().各笔());
        strokes.remove(选线);
        提交(new 环绕图(strokes));
    }

    /** 先按未折回的周向补齐大幅移动，再投到圆周上，避免快速横划从背面抄近路。 */
    void 绕一圈(double start,double height) {
        取消();
        采样(start,height);
        采样(start+1,height);
        提交(预览());
    }

    void 沿圆采样(double u,double height) {
        采样(当前笔.isEmpty() ? u : 上个周向+环绕图.短弧(u-上个周向),height);
    }

    void 采样(double u, double height) {
        选线 = -1;
        if (!当前笔.isEmpty()) {
            double arc = u - 上个周向;
            double h = 当前笔.getLast().h();
            int steps = (int)Math.ceil(Math.abs(arc)*4);
            for (int i=1;i<steps;i++) {
                double t=(double)i/steps;
                落笔(环绕图.定位.取(上个周向+arc*t,h+(height-h)*t));
            }
        }
        落笔(环绕图.定位.取(u,height));
        上个周向 = u;
    }

    private void 落笔(环绕图.定位 next) {
        if (!当前笔.isEmpty()) {
            var prev = 当前笔.getLast();
            if (Math.hypot(prev.到(next),prev.h()-next.h()) < .004) return;
            // 同向共线的采样只保留首尾。跨过半周之前必须保留中间点以区分绕向。
            if (当前笔.size() >= 2) {
                var start = 当前笔.get(当前笔.size()-2);
                double sum = Math.hypot(start.到(prev),prev.h()-start.h()) + Math.hypot(prev.到(next),next.h()-prev.h());
                if (sum < .45 && sum - Math.hypot(start.到(next),next.h()-start.h()) < 1e-9) 当前笔.removeLast();
            }
        }
        当前笔.add(next);
    }

    环绕图 预览() {
        if (当前笔.size() < 2) return 当前();
        var strokes = new ArrayList<>(当前().各笔());
        strokes.add(new 环绕图.笔画(当前笔));
        return new 环绕图(strokes);
    }
    void 提交(环绕图 next) {
        取消();
        if (next.equals(当前())) return;
        var stack = 历史.get(选中);
        if (stack.size() >= 64) stack.removeFirst();
        stack.addLast(当前());
        图稿.set(选中,next);
    }
    void 撤销() {
        取消();
        var stack = 历史.get(选中);
        if (!stack.isEmpty()) 图稿.set(选中,stack.removeLast());
        else if (!当前().各笔().isEmpty()) 图稿.set(选中,new 环绕图(当前().各笔().subList(0,当前().各笔().size()-1)));
    }
}
