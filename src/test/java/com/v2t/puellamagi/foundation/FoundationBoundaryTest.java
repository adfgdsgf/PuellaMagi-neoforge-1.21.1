package com.v2t.puellamagi.foundation;

import org.junit.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.Assert.assertFalse;

public class FoundationBoundaryTest {
    @Test public void 公共模块独立于具体玩法且双端代码不引入客户端() throws IOException {
        var root = Path.of("src/main/java/com/v2t/puellamagi/foundation");
        try (var files = Files.walk(root)) {
            for (var path : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                for (var line : Files.readAllLines(path)) {
                    if (!line.stripLeading().startsWith("import ")) continue;
                    String source = path + " " + line;
                    assertFalse(source, line.contains("com.v2t.puellamagi.system."));
                    if (!path.startsWith(root.resolve("client"))) assertFalse(source, line.contains(".client."));
                }
            }
        }
    }
}
