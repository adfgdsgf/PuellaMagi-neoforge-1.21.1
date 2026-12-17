package com.v2t.puellamagi.foundation.rope;

import com.v2t.puellamagi.foundation.physics.受拉材料;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.Assert.*;

public class LateralContactTest {
    private static final Vec3 start = new Vec3(-3, 1, 0), end = new Vec3(3, 1, 0);
    private static final 线形 straight = new 线形(List.of(start, end));
    private static final 张力 spring = new 张力(.84, .72, new 受拉材料.截面(new 受拉材料(.8, 1), 1));
    private static final 张力.端 a = new 张力.端(start, Vec3.ZERO, 0);
    private static final 张力.端 b = new 张力.端(end, Vec3.ZERO, 0);
    private static final 绕线路径.障碍 empty = new 绕线路径.障碍() {
        public Optional<AABB> 首个(Vec3 a, Vec3 b) { return Optional.empty(); }
        public boolean 空闲(Vec3 point) { return true; }
    };

    private static AABB body(double x, double z) { return AABB.ofSize(new Vec3(x, 1, z), 1, 2, 1); }

    private static 受载路径 path(List<横向接触> hits, Map<Integer, AABB> boxes) {
        return 受载路径.求解(start, end, List.of(), hits, boxes::get, empty).orElseThrow();
    }

    private static 受载路径 single(double z, boolean reverse) {
        return path(List.of(new 横向接触(0, 1, reverse)), Map.of(1, body(0, z)));
    }

    private static 张力.结果 加载(受载路径 path, Vec3 velocity, double inverseMass, double rest) {
        var pressures = path.受力().stream().map(p -> p.侧压(velocity, inverseMass)).toList();
        return spring.求解(a, b, path.支点(), rest, pressures, 0);
    }

    @Test public void 高速横穿与双向接触() {
        for (int sign : new int[]{1, -1}) {
            var delta = new Vec3(0, 0, sign * 2);
            var before = body(0, sign).move(delta.reverse());
            var side = straight.方位(before);
            assertEquals(.25, side.间距() / delta.length(), 1e-6);
            var hit = single(sign, side.反向());
            assertTrue(hit.支点().size() > 1);
            assertEquals(1.5, hit.支点().stream().mapToDouble(v -> sign * v.z).max().orElseThrow(), 1e-6);
            for (var point : hit.支点()) assertEquals(.5, point.distanceTo(new Vec3(0,1,sign)), 1e-6);
            var push = 加载(hit, delta.scale(.1), 1, 6).侧向增速().getFirst();
            assertTrue(push.dot(delta) < 0);
            assertEquals(0, push.x, 0);
            assertEquals(0, push.y, 0);
        }
    }

    @Test public void 跳过绕开沿线平移和退出均不黏住() {
        var contact = List.of(new 横向接触(0, 1, false));
        for (var box : List.of(body(0,.4).move(0,3,0), body(5,.4), body(0,-.51), body(1,-.5)))
            assertTrue(path(contact, Map.of(1, box)).受力().isEmpty());
        var push = 加载(single(.4, false), new Vec3(1,0,0), 1, 6).侧向增速().getFirst();
        assertEquals(0, push.x, 0);
    }

    @Test public void 载荷加在原有地形支点之间且没有额外拉力() {
        var terrain = List.of(start, end);
        var hit = 受载路径.求解(new Vec3(-8,1,2), Vec3.ZERO, terrain,
                List.of(new 横向接触(1, 5, false)), id -> body(0,.5), empty).orElseThrow();
        var load = single(.5, false);
        assertEquals(start, hit.支点().getFirst());
        assertEquals(end, hit.支点().getLast());
        assertEquals(load.支点(), hit.支点().subList(1, hit.支点().size()-1));
        assertEquals(0, 加载(load, new Vec3(0,0,1), 1, 7).侧向增速().getFirst().length(), 0);
        assertEquals(0, 加载(load, Vec3.ZERO, 0, 6).侧向增速().getFirst().length(), 0);
        assertTrue(加载(load, Vec3.ZERO, 1, 6).侧向增速().getFirst().length()
                > 加载(load, Vec3.ZERO, .5, 6).侧向增速().getFirst().length());
    }

    @Test public void 同侧压线只沿外缘走且与输入次序无关() {
        var left = new 横向接触(0, 1, false);
        var right = new 横向接触(0, 2, false);
        var behind = new 横向接触(0, 3, false);
        var boxes = Map.of(1, body(-1.5, .4), 2, body(1.5, .4), 3, body(0,.1));
        var shape = path(List.of(left, right, behind), boxes);
        assertEquals(shape, path(List.of(behind, right, left), boxes));
        assertEquals(2, shape.受力().size());
        assertEquals(-1, shape.受力里程(3), 0);
        var force = 加载(shape, Vec3.ZERO, 1, 6).侧向增速();
        assertEquals(force.getFirst().z, force.getLast().z, 1e-8);
        assertTrue(force.getFirst().z < 0);
    }

    @Test public void 迟到的物体压在弯曲线上尚未穿越基线() {
        var one = new 横向接触(0, 1, false);
        var original = path(List.of(one), Map.of(1, body(-1, 1)));
        var incoming = body(1, 1.8);
        var side = original.跨段().getFirst().方位(incoming);
        assertTrue(side.反向());
        var second = new 横向接触(0, 2, side.反向());
        var boxes = Map.of(1, body(-1, 1), 2, body(1, .9));
        var bent = path(List.of(one, second), boxes);
        assertEquals(2, bent.受力().size());
        assertTrue(bent.支点().stream().allMatch(point -> point.z > 0));
        assertEquals(original, path(List.of(one, second), Map.of(1, body(-1,1), 2, incoming)));
        assertTrue(path(List.of(second), boxes).受力().isEmpty());
    }

    @Test public void 反向压线相互独立且会绕过锚点边角() {
        var obstacle = new AABB(-4, 0, .025, -2.7, 2, 1.025);
        var terrain = new 绕线路径.障碍() {
            public Optional<AABB> 首个(Vec3 a, Vec3 b) { return obstacle.clip(a, b).map(hit -> obstacle); }
            public boolean 空闲(Vec3 p) { return !obstacle.contains(p); }
        };
        var boxes = Map.of(1, body(-1,.1), 2, body(1,-.1));
        var held = 受载路径.求解(start, end, List.of(),
                List.of(new 横向接触(0,1,false), new 横向接触(0,2,true)), boxes::get, terrain).orElseThrow();
        assertEquals(2, held.受力().size());
        var points = held.跨段().getFirst().点();
        for (int i = 1; i < points.size(); i++) assertTrue(obstacle.clip(points.get(i-1), points.get(i)).isEmpty());
        var pushes = 加载(held, Vec3.ZERO, 1, 6).侧向增速();
        assertTrue(pushes.getFirst().z < 0 && pushes.getLast().z > 0);
        var snap = 加载(held, Vec3.ZERO, 1, .5);
        assertTrue(snap.断裂());
        assertTrue(snap.侧向增速().isEmpty());
    }

    @Test public void 反向错位挤压的波峰波谷跟随接触面移动() {
        var left = new 横向接触(0, 7, false);
        var right = new 横向接触(0, 3, true);
        for (double x : new double[]{-1.9, -1, -.65}) {
            double y = x + 2.35;
            var boxes = Map.of(7, body(x, .26), 3, body(y, -.12));
            var line = path(List.of(left, right), boxes);
            assertEquals(line, path(List.of(right, left), boxes));
            assertEquals(2, line.受力().size());
            var z = java.util.Comparator.comparingDouble((Vec3 v) -> v.z);
            assertEquals(0, new Vec3(x, 1, .76).distanceTo(line.支点().stream().max(z).orElseThrow()), 1e-9);
            assertEquals(0, new Vec3(y, 1, -.62).distanceTo(line.支点().stream().min(z).orElseThrow()), 1e-9);
            assertTrue(line.受力里程(7) < line.受力里程(3));
            assertTrue(line.受力().getFirst().方向().z > 0 && line.受力().getLast().方向().z < 0);
            assertEquals(path(List.of(left), boxes), path(List.of(left,right), Map.of(7, body(x, .26))));
        }
    }

    @Test public void 弯曲扫到静止物再单独释放() {
        var last = path(List.of(new 横向接触(0, 1, false)), Map.of(1, body(-1, .1)));
        var scan = new 接触跟踪(last, 4);
        var span = scan.跨段(0, new 横向接触.跨段(start, end));
        var boxes = Map.of(1, body(-1,1), 2, body(1,1.06), 3, body(0,3));
        span.采集(2, boxes.get(2), Vec3.ZERO);
        span.采集(3, boxes.get(3), Vec3.ZERO);
        span.采集(1, boxes.get(1), new Vec3(0,0,.9));
        assertEquals(2, scan.选取(16).size());
        var held = path(scan.选取(16), boxes);
        assertEquals(2, held.受力().size());
        var next = new 接触跟踪(held,4);
        var step = next.跨段(0, new 横向接触.跨段(start, end));
        step.采集(1, boxes.get(1), Vec3.ZERO);
        step.采集(2, body(1,2), new Vec3(0,0,.94));
        assertEquals(List.of(new 横向接触(0, 1, false)), next.选取(16));
    }

    @Test public void 斜向架线时三个交替接触可独立移动() {
        var axis = new Vec3(.6,0,.8);
        var normal = new Vec3(-.8,0,.6);
        var origin = new Vec3(104,2,-99);
        var a = origin.add(axis.scale(-3));
        var b = origin.add(axis.scale(3));
        var hits = List.of(new 横向接触(0, 4, true), new 横向接触(0, 5, false), new 横向接触(0, 2, false));
        var centers = Map.of(2, -1.9, 4, -.2, 5, 1.4);
        var shape = 受载路径.求解(a,b,List.of(), hits,
                id -> AABB.ofSize(origin.add(axis.scale(centers.get(id))), 1, 2, 1),empty).orElseThrow();
        assertEquals(List.of(2,4,5), shape.受力().stream().map(pt -> pt.接触().实体()).toList());
        for (var point : shape.受力()) {
            double sign = point.接触().反向() ? -1 : 1;
            assertTrue(point.方向().dot(normal) * sign > 0);
            var peak = origin.add(axis.scale(centers.get(point.接触().实体()))).add(normal.scale(.5 * sign));
            assertTrue(shape.支点().stream().anyMatch(v -> v.distanceTo(peak) < 1e-8));
        }
    }

    @Test public void 迎面夹住时不会在两者之间重复折返() {
        var hits = List.of(new 横向接触(0, 1, false), new 横向接触(0, 2, true));
        var held = path(hits, Map.of(1, body(-.05,-.35), 2, body(.05,.35)));
        double length = 绕线路径.长度(start,end,held.支点());
        assertTrue("length="+length+" points="+held.支点().size(), length < 6.5);
    }

    @Test public void 浅压和深压都由公切线平滑进入接触面() {
        for (double depth : new double[]{.04, .35, 1.2}) {
            var left = new Vec3(-1.37,1,depth-.5);
            var right = new Vec3(.72,1,.5-depth);
            var track = path(List.of(new 横向接触(0,1,false), new 横向接触(0,2,true)),
                    Map.of(1,body(left.x,left.z), 2,body(right.x,right.z)));
            var points = track.跨段().getFirst().点();
            assertTrue(points.size() >= 6);
            for (int i = 1; i + 1 < points.size(); i++) {
                var at = points.get(i);
                var in = at.subtract(points.get(i - 1)).normalize();
                var out = points.get(i + 1).subtract(at).normalize();
                assertTrue(in.dot(out) >= Math.cos(Math.toRadians(4)) - 1e-8);
                var center = at.x < 0 ? left : right;
                if (at.distanceTo(points.get(i-1)) > .1) assertEquals(0, at.subtract(center).dot(in), 1e-8);
                if (at.distanceTo(points.get(i+1)) > .1) assertEquals(0, at.subtract(center).dot(out), 1e-8);
            }
        }
    }

    @Test public void 惯性压线再回弹且更快的来物弯得更深() {
        assertTrue(压入峰值(.55) > 压入峰值(.22));
    }

    private double 压入峰值(double initial) {
        double z = -.5, peak = 0;
        Vec3 velocity = new Vec3(0, 0, initial);
        for (int tick = 0; tick < 80; tick++) {
            z += velocity.z;
            var hit = single(z, false);
            if (hit.受力().isEmpty()) break;
            peak = Math.max(peak, z + .5);
            velocity = velocity.add(加载(hit, velocity, 1, 6).侧向增速().getFirst());
            if (tick == 0) assertTrue(velocity.z > 0 && velocity.z < initial);
        }
        assertTrue(z <= -.5);
        assertTrue(velocity.z < 0 && velocity.z > -initial);
        return peak;
    }
}
