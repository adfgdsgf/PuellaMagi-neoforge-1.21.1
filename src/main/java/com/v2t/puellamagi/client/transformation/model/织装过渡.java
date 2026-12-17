package com.v2t.puellamagi.client.transformation.model;

import com.google.gson.JsonObject;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.*;

/** 旧骨架的截面沿新姿势的关节链变形。衣料、发束和饰件各有生长方向和显色时间。 */
public final class 织装过渡 {
    public record 区间(float start,float end) {
        public 区间 {
            if (!(start<end)) throw new IllegalArgumentException("Empty weave interval");
        }
        static 区间 read(JsonObject obj,String field) {
            var values=obj.getAsJsonArray(field);
            return new 区间(values.get(0).getAsFloat(),values.get(1).getAsFloat());
        }
        float progress(float time) {
            float u=Math.clamp((time-start)/(end-start),0f,1f);
            return u*u*(3-2*u);
        }
    }

    record 截面(float level,String joint,Vector3f center,float width,float depth) {
        Matrix4f bind(Map<String,Matrix4f> pose) {
            return new Matrix4f(Objects.requireNonNull(pose.get(joint),joint))
                    .translate(center).scale(width,1,depth);
        }
    }

    record 骨链(String bone,float axis,区间 fit,float until,List<截面> stops) {}
    record 织片(String joint,Vector3f pivot,区间 grow,区间 dye,float origin,float length,
              float spread,float ripple,float twist) {}

    public final 区间 wash,overlap;
    public final float finish;
    final List<骨链> guides=new ArrayList<>();
    final Map<String,织片> layers=new LinkedHashMap<>();

    public 织装过渡(JsonObject data) {
        wash=区间.read(data,"wash");
        overlap=区间.read(data,"overlap");
        for (var item:data.getAsJsonArray("guides")) {
            var g=item.getAsJsonObject();
            var stops=new ArrayList<截面>();
            float last=Float.NEGATIVE_INFINITY;
            for(var row:g.getAsJsonArray("sections")) {
                var a=row.getAsJsonObject();
                float level=a.get("level").getAsFloat();
                if (!(level>last)) throw new IllegalArgumentException("Unordered joint sections");
                last=level;
                stops.add(new 截面(level,a.get("joint").getAsString(),方块模型.vec(a,"center"),
                        a.get("width").getAsFloat(),a.get("depth").getAsFloat()));
            }
            if(stops.size()<2) throw new IllegalArgumentException("Missing joint section");
            guides.add(new 骨链(g.get("bone").getAsString(),g.get("axis").getAsFloat(),区间.read(g,"fit"),g.get("until").getAsFloat(),stops));
        }
        for (var item:data.getAsJsonArray("layers")) {
            var g=item.getAsJsonObject();
            var layer=new 织片(g.get("joint").getAsString(),方块模型.vec(g,"pivot"),区间.read(g,"grow"),
                    区间.read(g,"dye"),g.get("origin").getAsFloat(),g.get("length").getAsFloat(),
                    g.get("spread").getAsFloat(),g.get("ripple").getAsFloat(),g.get("twist").getAsFloat());
            if(layer.length==0 || layer.spread<0 || layer.spread>=1)
                throw new IllegalArgumentException("Invalid weaving direction");
            for (var key:g.getAsJsonArray("bones")) {
                if(layers.put(key.getAsString(),layer)!=null) throw new IllegalArgumentException("Repeated weaving layer "+key);
            }
        }
        finish=(float)layers.values().stream().mapToDouble(l->Math.max(l.grow.end,l.dye.end)).max().orElseThrow();
        if (!(wash.start<overlap.start && overlap.end<finish))
            throw new IllegalArgumentException("Invalid weave overlap");
    }

    /** 每帧只求一次关节矩阵。基础材质和扫光层使用完全相同的变形。 */
    public final class 帧 {
        public final Map<String,蒙皮> original=new HashMap<>(),costume=new HashMap<>();
        public 帧(float time,Map<String,Matrix4f> pose) {
            if (time<overlap.end) for(var guide:guides)
                original.put(guide.bone,new 骨链蒙皮(guide,pose,time));
            if (time>=overlap.start) {
                var groups=new HashMap<织片,蒙皮>();
                layers.forEach((bone,layer)->costume.put(bone,groups.computeIfAbsent(layer,
                        part->new 衣料蒙皮(part,pose,time))));
            }
        }
    }

    /** 原版手脚每面只有四个角。沿骨链的关节高度切分，保留原有 UV 和顶点顺序。 */
    private static List<角色骨架.面> split(角色骨架.面 face,List<截面> sections) {
        var p=face.points();
        int first=Math.abs(p[0].pos().y-p[1].pos().y)<1e-5f?0:1;
        var a=p[first]; var b=p[first+1]; var c=p[first+2]; var d=p[(first+3)%4];
        float dy=d.pos().y-a.pos().y;
        if (Math.abs(dy)<1e-5f) return List.of(face);
        var rows=new TreeSet<Float>();
        for(var station:sections) {
            float f=(station.level-a.pos().y)/dy;
            if (f>0 && f<1) rows.add(f);
        }
        if (rows.isEmpty()) return List.of(face);
        rows.add(1f);
        var pieces=new ArrayList<角色骨架.面>();
        var l=a; var r=b;
        for(float f:rows) {
            var nextL=between(a,d,f); var nextR=between(b,c,f);
            pieces.add(new 角色骨架.面(new 角色骨架.点[]{l,r,nextR,nextL},face.normal()));
            l=nextL; r=nextR;
        }
        return pieces;
    }

    private static 角色骨架.点 between(角色骨架.点 a,角色骨架.点 b,float f) {
        return new 角色骨架.点(new Vector3f(a.pos()).lerp(b.pos(),f),
                Mth.lerp(f,a.u(),b.u()),Mth.lerp(f,a.v(),b.v()));
    }

    private final Map<角色骨架.面,List<角色骨架.面>> panelCache=new WeakHashMap<>();
    public interface 蒙皮 {
        default List<角色骨架.面> panels(角色骨架.面 face) { return null; }
        boolean visible();
        int deform(Vector3f rest,Vector3f vertex,Vector3f scratch);
    }

    static int silk(float opacity,float rim,float wave) {
        float v=Math.clamp(rim+.16f*wave,0,1);
        int red=(int)(102+153*v),green=(int)(164+91*v);
        return ((int)(Math.clamp(opacity,0,1)*255)<<24)|(red<<16)|(green<<8)|255;
    }

    private final class 骨链蒙皮 implements 蒙皮 {
        private final 骨链 guide;
        private final Matrix4f[] sections;
        private final float fit,light;
        private final boolean active;
        private final Vector3f other=new Vector3f();
        骨链蒙皮(骨链 guide,Map<String,Matrix4f> pose,float time) {
            this.guide=guide;
            active=time<guide.until;
            sections=guide.stops.stream().map(s->s.bind(pose)).toArray(Matrix4f[]::new);
            fit=guide.fit.progress(time);
            light=wash.progress(time);
        }
        public boolean visible() { return active; }
        public List<角色骨架.面> panels(角色骨架.面 face) {
            var list=panelCache.get(face);
            if (list==null) {
                list=split(face,guide.stops);
                panelCache.put(face,list);
            }
            return list;
        }
        public int deform(Vector3f rest,Vector3f p,Vector3f a) {
            float shine=Math.clamp(2*light-1+Math.clamp(p.y/角色骨架.STAGE,0,1),0,1);
            int i=0;
            while (i+2<sections.length && rest.y>guide.stops.get(i+1).level) i++;
            float lo=guide.stops.get(i).level,hi=guide.stops.get(i+1).level;
            float u=Math.clamp((rest.y-lo)/(hi-lo),0,1);
            float x=rest.x-guide.axis;
            sections[i].transformPosition(x,0,rest.z,a);
            sections[i+1].transformPosition(x,0,rest.z,other);
            p.lerp(a.lerp(other,u),fit);
            float strand=.5f+.5f*Mth.sin(1.07f*p.y+.4f*p.x-8*fit);
            return silk(shine,4*shine*(1-shine)+.48f*strand,fit);
        }
    }

    private static final class 衣料蒙皮 implements 蒙皮 {
        final 织片 part;
        final Vector3f pivot;
        final float growth,dye;
        衣料蒙皮(织片 part,Map<String,Matrix4f> pose,float time) {
            this.part=part;
            pivot=pose.get(part.joint).transformPosition(new Vector3f(part.pivot));
            growth=part.grow.progress(time);
            dye=part.dye.progress(time);
        }
        public boolean visible() { return growth>0; }
        private float front(float phase,float along) {
            float u=Math.clamp((phase-along*part.spread)/(1-part.spread),0,1);
            return u*u*(3-2*u);
        }
        public int deform(Vector3f rest,Vector3f p,Vector3f scratch) {
            float along=Math.clamp((rest.y-part.origin)/part.length,0,1);
            float phase=along;
            if (part.ripple!=0)
                phase=Math.clamp(along+part.ripple*Mth.sin(rest.x*.52f+rest.z*.39f+along*4),0,1);
            float k=front(growth,phase);
            if (k<1) {
                float arch=4*k*(1-k);
                float angle=part.twist*arch*along;
                float x=p.x-pivot.x,z=p.z-pivot.z;
                float c=Mth.cos(angle),s=Mth.sin(angle);
                float flare=k*(1+.15f*arch);
                p.set(pivot.x+flare*(x*c-z*s),Mth.lerp(k,pivot.y,p.y),pivot.z+flare*(z*c+x*s));
            }
            float color=front(dye,phase);
            float strand=.5f+.5f*Mth.sin(.96f*p.y+.5f*p.x-6*dye);
            return silk(1-color,4*color*(1-color)+.48f*strand,1-k);
        }
    }
}
