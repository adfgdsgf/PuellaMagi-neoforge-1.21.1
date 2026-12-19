package com.v2t.puellamagi.system.heartseed.workspace;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;

/** 角色的草稿与不可变快照。书签是稳定编号，翻页不会令旧点击误删另一份预设。 */
public final class 试样册 {
    public record 稿(int 编号,试样构图 图) {
        static final Codec<稿> 编码=RecordCodecBuilder.create(i->i.group(
                Codec.INT.fieldOf("id").forGetter(稿::编号),
                试样构图.编码.fieldOf("work").forGetter(稿::图)).apply(i,稿::new));
    }

    /** 私有目录只同步当前页的轮廓和笔数，不给旁观者下发个人作品集。 */
    public record 缩影(int 编号,试样构图 轮廓,int 笔数) {
        static final Codec<缩影> 编码=RecordCodecBuilder.create(i->i.group(
                Codec.INT.fieldOf("id").forGetter(缩影::编号),
                试样构图.编码.fieldOf("shape").forGetter(缩影::轮廓),
                Codec.INT.fieldOf("strokes").forGetter(缩影::笔数)).apply(i,缩影::new));
        缩影(稿 稿件) {
            this(稿件.编号,稿件.图.光幕().isPresent()?稿件.图:
                    new 试样构图(稿件.图.已展开(),稿件.图.布局(),List.of()),稿件.图.笔迹().size());
        }
    }
    public record 目录(int 页码,int 总页,List<缩影> 列表,boolean 可撤回) {
        public static final int 每页=4;
        public static final 目录 空=new 目录(1,1,List.of(),false);
        public static final Codec<目录> 编码=RecordCodecBuilder.create(i->i.group(
                Codec.INT.fieldOf("page").forGetter(目录::页码),
                Codec.INT.fieldOf("pages").forGetter(目录::总页),
                Codec.list(缩影.编码,0,每页).fieldOf("items").forGetter(目录::列表),
                Codec.BOOL.fieldOf("undo").forGetter(目录::可撤回)).apply(i,目录::new));
    }

    public static final Codec<试样册> 编码=RecordCodecBuilder.create(i->i.group(
            试样构图.编码.fieldOf("draft").forGetter(a->a.草稿),
            Codec.INT.fieldOf("next").forGetter(a->a.下一号),
            稿.编码.listOf().fieldOf("works").forGetter(a->List.copyOf(a.预设.values()))).apply(i,试样册::new));

    private final SequencedMap<Integer,稿> 预设=new LinkedHashMap<>();
    private final Deque<试样构图> 历史=new ArrayDeque<>();
    private 试样构图 草稿;
    private int 下一号,页码=1;
    public 试样册() { this(试样构图.创作(光幕作品.初始),1,List.of()); }

    private 试样册(试样构图 草稿,int 下一号,List<稿> 初始) {
        this.草稿=草稿;
        this.下一号=下一号;
        for (var 页:初始) 预设.put(页.编号,页);
    }

    public 试样构图 草稿() { return 草稿; }
    public Optional<试样构图> 查(int 号) { return Optional.ofNullable(预设.get(号)).map(稿::图); }
    public Optional<试样构图> 上一步() { return Optional.ofNullable(历史.peek()); }

    public void 落笔(试样构图 新,boolean 撤回) {
        if (撤回) 历史.poll();
        else if (!新.equals(草稿)) {
            历史.push(草稿);
            if (历史.size()>32) 历史.removeLast();
        }
        草稿=新;
    }

    public void 保存() {
        if (预设.isEmpty() || !预设.lastEntry().getValue().图.equals(草稿)) {
            预设.put(下一号,new 稿(下一号,草稿));
            下一号++;
        }
        页码=1;
    }
    public void 删除(int 号) { 预设.remove(号); }
    public void 翻页(int 方向) { 页码+=Integer.signum(方向); }

    public 目录 查看() {
        int 总页=Math.max(1,Math.ceilDiv(预设.size(),目录.每页));
        页码=Math.clamp(页码,1,总页);
        var 列表=预设.reversed().values().stream().skip((long)(页码-1)*目录.每页)
                .limit(目录.每页).map(缩影::new).toList();
        return new 目录(页码,总页,列表,!历史.isEmpty());
    }
}
