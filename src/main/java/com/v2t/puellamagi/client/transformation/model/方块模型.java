package com.v2t.puellamagi.client.transformation.model;

import com.google.gson.*;
import net.minecraft.resources.ResourceLocation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.*;

import static com.v2t.puellamagi.client.transformation.model.角色骨架.*;

/** Bedrock geometry 的逐面 UV 和箱式 UV，共用骨骼名映射。 */
public final class 方块模型 {
    private enum 方向 {
        north(2,6,4,0), south(7,3,1,5), east(3,2,0,1), west(6,7,5,4),
        // Bedrock 逐面 UV 的上下两面与侧面有不同的起始角。
        up(3,7,6,2), down(0,4,5,1);
        final int[] corners;
        方向(int... corners) { this.corners=corners; }
    }
    public static Vector3f vec(JsonObject obj,String key) {
        var a=obj.getAsJsonArray(key);
        return a==null ? new Vector3f() : new Vector3f(a.get(0).getAsFloat(),a.get(1).getAsFloat(),a.get(2).getAsFloat());
    }
    static String name(String s) {
        return switch(s.replace("_","").toLowerCase(Locale.ROOT)) {
            case "body","upbody","torso" -> "UpBody";
            case "allbody" -> "AllBody";
            case "head" -> "Head";
            case "leftarm","armleft" -> "LeftArm";
            case "rightarm","armright" -> "RightArm";
            case "leftleg","legleft" -> "LeftLeg";
            case "rightleg","legright" -> "RightLeg";
            default -> s;
        };
    }
    public static 角色骨架 bake(JsonObject file, ResourceLocation texture) {
        return bake(file,texture,key->null);
    }
    public static 角色骨架 bake(JsonObject file,ResourceLocation texture,java.util.function.Function<String,玩家姿态.步态> motions) {
        var geo=file.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
        var desc=geo.getAsJsonObject("description");
        float w=desc.get("texture_width").getAsFloat(), h=desc.get("texture_height").getAsFloat();
        Map<String,Vector3f> pivots=new HashMap<>();
        for (var entry:geo.getAsJsonArray("bones")) {
            var bone=entry.getAsJsonObject();
            pivots.put(name(bone.get("name").getAsString()),vec(bone,"pivot"));
        }
        Map<String,骨> pending=new LinkedHashMap<>();
        float top=0;
        int count=0;
        for (var element:geo.getAsJsonArray("bones")) {
            var b=element.getAsJsonObject();
            String key=name(b.get("name").getAsString());
            String parent=b.has("parent") ? name(b.get("parent").getAsString()) : null;
            var faces=new ArrayList<面>();
            if (b.has("cubes")) for (var cube:b.getAsJsonArray("cubes")) {
                if (++count>12000) throw new IllegalArgumentException("Too many cubes");
                add(cube.getAsJsonObject(),faces,w,h,count);
            }
            // 统一受光方向可使多个面片组成的手绘材质跨棱线连续，仍保留世界光照。
            if (b.has("puellamagi:normal")) {
                var normal=vec(b,"puellamagi:normal");
                if (!normal.isFinite() || normal.lengthSquared()<1e-8f)
                    throw new IllegalArgumentException("Invalid shading normal on "+key);
                normal.normalize();
                faces.replaceAll(face->new 面(face.points(),normal,face.cube()));
            }
            for (var face:faces) for (var v:face.points()) top=Math.max(top,v.pos().y);
            var grip=b.getAsJsonObject("puellamagi:grip");
            握姿 held=grip==null?null:new 握姿(switch(grip.get("hand").getAsString()) {
                case "left" -> true;
                case "right" -> false;
                default -> throw new IllegalArgumentException("Unknown hand on "+key);
            },vec(grip,"rotation").mul(-1,1,-1));
            var cloth=b.has("puellamagi:cloth")?衣料约束.parse(b.getAsJsonObject("puellamagi:cloth"),pivots):null;
            if (pending.put(key,new 骨(key,parent,pivots.get(key),vec(b,"rotation").mul(-1,1,-1),faces,held,cloth))!=null)
                throw new IllegalArgumentException("Duplicate bone "+key);
        }
        if (!(top>0 && w>0 && h>0) || pending.size()>1024) throw new IllegalArgumentException("Invalid geometry");
        var sorted=new ArrayList<骨>();
        while (!pending.isEmpty()) {
            int old=pending.size();
            var it=pending.values().iterator();
            while (it.hasNext()) {
                var bone=it.next();
                if (!pending.containsKey(bone.parent())) { sorted.add(bone); it.remove(); }
            }
            if (old==pending.size()) throw new IllegalArgumentException("Cyclic skeleton");
        }
        var anchors=new HashMap<String,绑定>();
        if (geo.has("puellamagi:bindings")) for (var binding:geo.getAsJsonArray("puellamagi:bindings")) {
            var rule=binding.getAsJsonObject();
            String source=rule.get("source").getAsString(),target=rule.get("target").getAsString();
            float low=rule.get("low").getAsFloat(),high=rule.get("high").getAsFloat();
            if (!(high>low) || sorted.stream().noneMatch(b->b.name().equals(target)))
                throw new IllegalArgumentException("Invalid bone binding");
            var subtree=new HashSet<String>();
            for (var bone:sorted) {
                if (!bone.name().equals(source) && !subtree.contains(bone.parent())) continue;
                subtree.add(bone.name());
                var anchor=new 绑定(target,low,high);
                anchors.put(bone.name(),anchor);
                for (var face:bone.faces()) {
                    var points=face.points();
                    for (int i=0;i<points.length;i++) {
                        var point=points[i];
                        points[i]=new 点(point.pos(),point.u(),point.v(),anchor.权重(point.pos().y));
                    }
                }
            }
        }
        var gait=geo.has("puellamagi:motion") ? motions.apply(geo.get("puellamagi:motion").getAsString()) : null;
        float stageHeight = geo.has("puellamagi:height") ? geo.get("puellamagi:height").getAsFloat()/UNIT : STAGE;
        if (!(stageHeight>0 && stageHeight<=STAGE*4)) throw new IllegalArgumentException("Invalid model height");
        return new 角色骨架(sorted,top,texture,anchors,gait,stageHeight);
    }

    private static void add(JsonObject cube,List<面> faces,float width,float height,int index) {
        var origin=vec(cube,"origin");
        var size=vec(cube,"size");
        var pivot=vec(cube,"pivot");
        var r=vec(cube,"rotation").mul((float)Math.PI/180);
        var rot=new Quaternionf().rotationZYX(-r.z,r.y,-r.x);
        var uv=cube.get("uv");
        float x=size.x,y=size.y,z=size.z;
        if (cube.has("inflate")) {
            float d=cube.get("inflate").getAsFloat();
            origin.sub(d,d,d); size.add(2*d,2*d,2*d);
        }
        for (var dir:方向.values()) {
            float u,v,du,dv;
            if (uv.isJsonObject()) {
                var field=uv.getAsJsonObject().getAsJsonObject(dir.name());
                if (field==null) continue;
                var a=field.getAsJsonArray("uv");
                var b=field.getAsJsonArray("uv_size");
                u=a.get(0).getAsFloat(); v=a.get(1).getAsFloat();
                du=b.get(0).getAsFloat(); dv=b.get(1).getAsFloat();
            } else {
                var a=uv.getAsJsonArray();
                u=a.get(0).getAsFloat(); v=a.get(1).getAsFloat();
                du=x; dv=y;
                switch(dir) {
                    case north -> { u+=z; v+=z; }
                    case south -> { u+=2*z+x; v+=z; }
                    case east -> { du=z; v+=z; }
                    case west -> { u+=z+x; du=z; v+=z; }
                    case up -> { u+=z; du=x; dv=z; }
                    case down -> { u+=z+x; du=x; dv=z; }
                }
            }
            var points=new 点[4];
            for (int i=0;i<4;i++) {
                int bits=dir.corners[i];
                var p=new Vector3f(bits>>2,(bits>>1)&1,bits&1).mul(size).add(origin).sub(pivot).rotate(rot).add(pivot);
                points[i]=new 点(p,(u+(i==1||i==2?du:0))/width,(v+(i>=2?dv:0))/height);
            }
            var normal=new Vector3f(points[1].pos()).sub(points[0].pos())
                    .cross(new Vector3f(points[3].pos()).sub(points[0].pos()));
            if (normal.lengthSquared()>0) faces.add(new 面(points,normal.normalize(),index));
        }
    }
}
