package com.v2t.puellamagi.client.transformation;

import com.v2t.puellamagi.PuellaMagi;
import com.v2t.puellamagi.system.transformation.变身演出;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.nio.file.*;
import java.util.Properties;
import java.util.UUID;

/** 目录刷新只影响缓存。玩家明确保存时才替换偏好文件。 */
record 外观偏好(Path directory) {
    private Path file(UUID id) { return directory.resolve(id + ".properties"); }

    变身演出 read(UUID id) {
        Path path = file(id);
        if (!Files.isRegularFile(path)) return 变身演出.默认;
        try (var in = Files.newInputStream(path)) {
            var data = new Properties();
            data.load(in);
            var model = ResourceLocation.parse(data.getProperty("model"));
            return new 变身演出(model, 变身演出.动画.valueOf(data.getProperty("motion")));
        } catch (IOException | RuntimeException e) {
            PuellaMagi.LOGGER.warn("读取变身偏好失败", e);
            return 变身演出.无;
        }
    }

    boolean save(UUID id, 变身演出 style) {
        var data = new Properties();
        data.setProperty("model", style.model().toString());
        data.setProperty("motion", style.motion().name());
        Path target = file(id);
        try {
            Files.createDirectories(directory);
            Path temp = Files.createTempFile(directory, "appearance-", ".tmp");
            try {
                try (var out = Files.newOutputStream(temp)) { data.store(out, null); }
                replace(temp, target);
            } finally {
                Files.deleteIfExists(temp);
            }
            return true;
        } catch (IOException e) {
            PuellaMagi.LOGGER.warn("保存变身偏好失败", e);
            return false;
        }
    }

    private static void replace(Path temp, Path target) throws IOException {
        try {
            Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
