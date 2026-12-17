package com.v2t.puellamagi.system.heartseed;

import com.v2t.puellamagi.api.resource.资源极性;
import com.v2t.puellamagi.system.resource.impl.出力占用;
import com.v2t.puellamagi.system.resource.impl.魔力值;
import com.v2t.puellamagi.system.resource.impl.本相;
import com.v2t.puellamagi.system.resource.资源池能力;
import com.v2t.puellamagi.system.transformation.变身能力;
import org.junit.Test;

import static org.junit.Assert.*;

public class HeartHudTest {
    @Test public void 占满出力不动魔力余额且魔力使用有效上限() {
        var pool = new 资源池能力();
        pool.应用同步(魔力值.ID, 59.5f, 120, 80);
        pool.应用同步(出力占用.ID, 36, 100, 100);
        var before = 心之种读数.读取(开华阶段.蕾.ordinal(), pool);
        assertEquals(开华阶段.蕾, before.阶段());
        assertEquals(59.5f / 80, before.魔力().比例(), 0);
        assertEquals(64, before.出力().空余(), 0);
        pool.应用同步(出力占用.ID, 100, 100, 100);
        var after = 心之种读数.读取(开华阶段.蕾.ordinal(), pool);
        assertEquals(before.魔力(), after.魔力());
        assertEquals(0, after.出力().空余(), 0);
        assertEquals(1, after.出力().比例(), 0);
        assertEquals(资源极性.逆向, 出力占用.INSTANCE.获取极性());
        assertEquals(0, 出力占用.INSTANCE.获取初始比例(), 0);
    }

    @Test public void 未收到同步和越界值不产生非法条宽() {
        var empty = 心之种读数.读取(-1, new 资源池能力());
        assertEquals(开华阶段.种, empty.阶段());
        assertEquals(0, empty.出力().比例(), 0);
        assertEquals(0, new 心之种读数.刻度(Float.NaN, 10).比例(), 0);
        assertEquals(0, new 心之种读数.刻度(-1, 10).比例(), 0);
        assertEquals(1, new 心之种读数.刻度(11, 10).比例(), 0);
        assertEquals(开华阶段.种, 开华阶段.读取(开华阶段.数量()));
    }

    @Test public void 阶段跟随变身数据在解约时清除() {
        var original = new 变身能力();
        for (var stage : 开华阶段.values()) {
            original.设置当前阶段索引(stage.ordinal());
            original.解除(0, 0);
            var copy = new 变身能力();
            copy.从NBT读取(original.写入NBT());
            assertEquals(stage, 开华阶段.读取(copy.获取当前阶段索引()));
            copy.清空();
            assertEquals(开华阶段.种, 开华阶段.读取(copy.获取当前阶段索引()));
        }
    }

    @Test public void 裂纹只读取本相且不会在同步到达前闪现() {
        var pool = new 资源池能力();
        assertEquals(0, 心之种读数.读取(0, pool).损伤比例(), 0);
        pool.应用同步(本相.ID, 14, 20, 20);
        pool.应用同步(魔力值.ID, 0, 100, 100);
        pool.应用同步(出力占用.ID, 70, 70, 70);
        assertEquals(.3f, 心之种读数.读取(1, pool).损伤比例(), .00001);
        pool.应用同步(本相.ID, 20, 20, 20);
        assertEquals(0, 心之种读数.读取(1, pool).损伤比例(), 0);
    }
}
