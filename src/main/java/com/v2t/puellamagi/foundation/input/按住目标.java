package com.v2t.puellamagi.foundation.input;

import java.util.function.Supplier;

/** 每次按住只拾取一次。空按和目标失效都保持空选，直到松开后才能重新拾取。 */
public final class 按住目标<T> {
    private boolean 按住;
    private T 目标;

    public T 按下(Supplier<T> pick) {
        if(!按住) {
            目标=pick.get();
            按住=true;
        }
        return 目标;
    }

    public boolean 按住中() { return 按住; }
    public T 当前() { return 目标; }

    public void 失效() { 目标=null; }

    public void 松开() {
        按住=false;
        目标=null;
    }
}
