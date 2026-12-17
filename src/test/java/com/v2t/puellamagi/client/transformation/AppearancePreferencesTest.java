package com.v2t.puellamagi.client.transformation;

import com.v2t.puellamagi.system.transformation.变身演出;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.nio.file.Files;
import java.util.UUID;

import static org.junit.Assert.*;

public class AppearancePreferencesTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    @Test public void 保存只替换当前玩家的偏好且不留下临时文件() throws Exception {
        var store = new 外观偏好(temp.getRoot().toPath());
        var player = UUID.randomUUID();
        var fast = new 变身演出(变身演出.外观.cuique.model, 变身演出.动画.fast);
        assertTrue(store.save(player, 变身演出.默认));
        assertTrue(store.save(player, fast));
        assertEquals(fast, store.read(player));
        assertEquals(变身演出.默认, store.read(UUID.randomUUID()));
        try (var files = Files.list(store.directory())) {
            assertEquals(1, files.count());
        }
    }
}
