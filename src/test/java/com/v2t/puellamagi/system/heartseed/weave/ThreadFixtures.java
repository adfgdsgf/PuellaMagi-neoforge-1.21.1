package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.foundation.rope.RopeFixtures;

final class ThreadFixtures {
    private ThreadFixtures() {}

    static 线材 线(int strands,int level) {
        var input = new 线材.注入(strands,level);
        return new 线材(input,RopeFixtures.rope(input.截面(.8,.5,.8,0),.025));
    }
}
