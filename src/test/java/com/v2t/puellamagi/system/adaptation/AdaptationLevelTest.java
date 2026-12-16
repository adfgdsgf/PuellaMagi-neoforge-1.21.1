package com.v2t.puellamagi.system.adaptation;

import com.v2t.puellamagi.api.adaptation.I适应路线;
import com.v2t.puellamagi.api.adaptation.适应快照;
import com.v2t.puellamagi.api.adaptation.I适应证据;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import org.junit.Test;
import java.util.Optional;
import static org.junit.Assert.*;

public class AdaptationLevelTest {
    @Test
    public void 方向等级表达解锁门槛且不携带固定上限() {
        I适应路线 路线 = new I适应路线() {
            public ResourceLocation 获取ID() { return ResourceLocation.fromNamespaceAndPath("test", "direction"); }
            public int 方向等级() { return 4; }
            public boolean 仍有可适应内容(Player 玩家, 适应快照 状态, I适应证据 证据) { return true; }
            public Optional<com.v2t.puellamagi.api.adaptation.适应推进结果> 处理遭遇(Player 玩家, 适应快照 状态, I适应证据 证据) { return Optional.empty(); }
            public Optional<com.v2t.puellamagi.api.adaptation.适应推进结果> 持续解析(Player 玩家, 适应快照 状态) { return Optional.empty(); }
        };
        assertEquals(4, 路线.方向等级());
        assertEquals(4, 路线.解锁所需轮数());
    }
}
