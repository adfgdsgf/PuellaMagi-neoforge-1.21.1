package com.v2t.puellamagi.client.transformation.model;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.v2t.puellamagi.client.transformation.演出场景;
import com.v2t.puellamagi.client.transformation.演出镜头;
import com.v2t.puellamagi.system.transformation.变身演出;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.Assert.*;

public class CuiqueAssetsTest {
    private static final 变身演出.外观 STYLE=变身演出.外观.cuique;

    static JsonObject load(String name) throws Exception {
        try (var stream=CuiqueAssetsTest.class.getResourceAsStream("/assets/puellamagi/"+name+".json")) {
            assertNotNull(name,stream);
            return JsonParser.parseReader(new InputStreamReader(stream,StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    static 角色骨架 actor() throws Exception {
        var gait=玩家姿态.步态.parse(load(STYLE.resource(STYLE.name()+".animation")));
        return 方块模型.bake(load("geo/"+STYLE.name()+".geo"),STYLE.model,key->STYLE.name().equals(key)?gait:null);
    }

    static 骨骼动作.动作 clip(变身演出.外观 entry,String phase) throws Exception {
        String name=entry.scene+"_"+phase;
        return 骨骼动作.parse(load(entry.resource(name+".animation")).getAsJsonObject("animations").getAsJsonObject(name));
    }

    static 演出场景 scene() throws Exception {
        return scene(STYLE);
    }

    static 演出场景 scene(变身演出.外观 name) throws Exception {
        return new 演出场景(load(name.resource(name.scene)),clip(name,"before"),clip(name,"after"));
    }

    @Test public void 每个内置剧目能独立加载且音轨存在() throws Exception {
        var sounds=load("sounds");
        for (var entry:变身演出.外观.values()) {
            var scene=scene(entry);
            for (var motion : 变身演出.动画.values()) {
                String key = scene.soundtrack(motion);
                var file=sounds.getAsJsonObject(key).getAsJsonArray("sounds").get(0).getAsString();
                var path=net.minecraft.resources.ResourceLocation.parse(file).getPath();
                assertNotNull(getClass().getResource("/assets/puellamagi/sounds/"+path+".ogg"));
            }
        }
    }

    @Test public void 逐面贴图的上下表面按导出方向取样() {
        var file=JsonParser.parseString("""
                {"minecraft:geometry":[{"description":{"texture_width":16,"texture_height":16},
                  "bones":[{"name":"cap","cubes":[{"size":[4,2,6],"uv":{
                    "up":{"uv":[4,6],"uv_size":[-4,-6]},
                    "down":{"uv":[4,12],"uv_size":[-4,-6]}}}]}]}]}
                """).getAsJsonObject();
        var model=方块模型.bake(file,STYLE.model);
        for (var face:model.bones.getFirst().faces()) for (var p:face.points()) {
            assertEquals(4-p.pos().x,p.u()*16,.001);
            assertEquals(p.pos().y>0?p.pos().z:12-p.pos().z,p.v()*16,.001);
        }
    }

    @Test public void 模型高度骨架与动作绑定() throws Exception {
        var actor=actor();
        assertTrue(new 变身演出(STYLE.model,变身演出.动画.normal).可用());
        assertTrue(actor.gait.runInFlight());
        var bones=actor.bones.stream().collect(Collectors.toMap(角色骨架.骨::name,b->b));
        for (var clip:java.util.List.of(actor.gait.walk(),actor.gait.run(),actor.gait.ambient(),scene().after)) {
            assertTrue(bones.keySet().containsAll(clip.tracks().keySet()));
        }
        for (var side:java.util.List.of("Left","Right")) {
            assertEquals(side+"Hand",bones.get(side+"HandLocator").parent());
            assertEquals(side+"Foot",bones.get(side+"Shoe").parent());
        }
        var rest=actor.matrices(new 玩家姿态(actor.gait,0,玩家姿态.模式.idle),false,false);
        var bounds=new java.util.DoubleSummaryStatistics();
        for (var bone:actor.bones) for (var face:bone.faces()) for (var p:face.points()) {
            bounds.accept(rest.get(bone.name()).transformPosition(new Vector3f(p.pos())).y*角色骨架.UNIT);
        }
        assertEquals(0,bounds.getMin(),.002);
        // 两格对应设定身高基准，检验最终骨架而非仅检查资源字段。
        assertEquals(2.0*138/170,bounds.getMax(),.003);
    }

    @Test public void 提裙时双侧抬起且腰口固定() throws Exception {
        var actor=actor();
        var skirt=actor.bones.stream().filter(b->b.name().equals("Skirt")).findFirst().orElseThrow();
        var v=new Vector3f();
        var tmp=new Vector3f();
        for (int i=0;i<16;i++) {
            var pose=new 玩家姿态(actor.gait,i*actor.gait.walk().duration()*20/16,玩家姿态.模式.walk);
            var matrices=actor.matrices(pose,false,false);
            var matrix=matrices.get("Skirt");
            var cloth=skirt.cloth().solve(matrix,matrices,actor.scale());
            var torso=matrices.get("UpBody");
            float left=0,right=0;
            for (var face:skirt.faces()) for (var p:face.points()) {
                p.transform(matrix,torso,v,tmp);
                float y=v.y;
                cloth.apply(v,matrix,tmp);
                assertTrue(v.isFinite());
                if (p.weight()==1) assertEquals(y,v.y,.0001);
                if (p.pos().y<25) {
                    if (p.pos().x>0) left=Math.max(left,v.y-y);
                    else right=Math.max(right,v.y-y);
                }
            }
            assertTrue("hem lift at "+i+": "+left+" / "+right,Math.min(left,right) * 角色骨架.UNIT > .055f);
        }
    }

    @Test public void 悬浮全程前倾且双脚不触地不交替迈步() throws Exception {
        var actor = actor();
        var bones = actor.bones.stream().collect(Collectors.toMap(角色骨架.骨::name, b -> b));
        var clearance = new java.util.DoubleSummaryStatistics();
        var spacing = new java.util.DoubleSummaryStatistics();
        for (int i = 0; i <= 96; i++) {
            float age = actor.gait.run().duration() * 20 * i / 96;
            var pose = new 玩家姿态(actor.gait, age, 玩家姿态.模式.run);
            var matrices = actor.matrices(pose, false, false);
            var lean = matrices.get("UpBody").transformDirection(new Vector3f(0, 1, 0)).normalize();
            assertTrue(lean.z < -.57f);
            double lowest = Double.POSITIVE_INFINITY;
            for (var side : java.util.List.of("Left", "Right")) {
                String shoe = side + "Shoe";
                double sole = heightRange(bones.get(shoe), matrices.get(shoe)).getMin() * 角色骨架.UNIT;
                lowest = Math.min(lowest, sole);
            }
            clearance.accept(lowest);
            float left = matrices.get("LeftFoot").transformPosition(new Vector3f(bones.get("LeftFoot").pivot())).z;
            float right = matrices.get("RightFoot").transformPosition(new Vector3f(bones.get("RightFoot").pivot())).z;
            spacing.accept((right - left) * 角色骨架.UNIT);
        }
        assertTrue("clearance " + clearance, clearance.getMin() > .12);
        assertTrue(clearance.getMax() - clearance.getMin() < .045);
        assertTrue("spacing " + spacing, spacing.getMin() > 0 && spacing.getMax() - spacing.getMin() < .02);
    }

    @Test public void 第一人称使用独立方臂且没有第三人称指骨() throws Exception {
        var arms = 方块模型.bake(load("geo/" + STYLE.name() + "_arm.geo"), STYLE.model);
        var bones = arms.bones.stream().collect(Collectors.toMap(角色骨架.骨::name, b -> b));
        for (String side : java.util.List.of("Left", "Right")) {
            assertFalse(arms.bakeArm(side.equals("Left")).isEmpty());
            var arm = bones.get(side + "Arm");
            var forearm = bones.get(side + "Forearm");
            assertEquals(arm.name(), forearm.parent());
            assertEquals(forearm.name(), bones.get(side + "HandLocator").parent());
            assertFalse(bones.containsKey(side + "Index"));
            var width = new java.util.DoubleSummaryStatistics();
            var depth = new java.util.DoubleSummaryStatistics();
            for (var face : arm.faces()) for (var vertex : face.points()) {
                width.accept(vertex.pos().x);
                depth.accept(vertex.pos().z);
            }
            assertEquals(4, width.getMax() - width.getMin(), .001);
            assertEquals(4, depth.getMax() - depth.getMin(), .001);
            assertEquals(12, heightRange(arm, new Matrix4f()).getMax()
                    - heightRange(forearm, new Matrix4f()).getMin(), .001);
        }
    }

    private static java.util.DoubleSummaryStatistics heightRange(角色骨架.骨 bone,Matrix4f transform) {
        var range=new java.util.DoubleSummaryStatistics();
        var point=new Vector3f();
        for (var face:bone.faces()) for (var p:face.points())
            range.accept(transform.transformPosition(p.pos(),point).y);
        return range;
    }

    @Test public void 侧脸眼窝深度与正面眼尾落差符合三视图比例() throws Exception {
        var bones=actor().bones.stream().collect(Collectors.toMap(角色骨架.骨::name,b->b));
        var profile=new Matrix4f().rotateX((float)-Math.PI/2);
        var front=new Matrix4f();
        double nose=heightRange(bones.get("Head"),profile).getMin();
        for (String side:java.util.List.of("Left","Right")) {
            var iris=bones.get(side+"Iris");
            var depth=heightRange(iris,profile);
            var span=heightRange(iris,front);
            double recess=(depth.getMin()+depth.getMax())/2-nose;
            // 侧视图中鼻尖与虹膜中心相距约 20 像素，虹膜可见高度约 17 像素。
            // 取完整虹膜的高度，计入上睑遮住的部分。
            double height=span.getMax()-span.getMin();
            assertEquals(side,20.0/19,recess/height,.15);
            var lashes=bones.values().stream()
                    .filter(b->b.name().startsWith(side+"Lash") && (side+"Eyelid").equals(b.parent()))
                    .sorted(java.util.Comparator.comparingDouble(b->Math.abs(b.pivot().x)))
                    .map(b->heightRange(b,front)).toList();
            var peak=lashes.stream().max(java.util.Comparator.comparingDouble(
                    java.util.DoubleSummaryStatistics::getMax)).orElseThrow();
            var tip=lashes.getLast();
            // 主睑缘向外收尾，上缘降约两个像素，下缘近乎水平。
            assertEquals(side,2.0/19,(peak.getMax()-tip.getMax())/height,.03);
            assertEquals(side,peak.getMin(),tip.getMin(),height*.045);
        }
    }

    @Test public void 眨眼与垂眸只改变睑缘开度而不压扁虹膜() throws Exception {
        var actor=actor();
        var bones=actor.bones.stream().collect(Collectors.toMap(角色骨架.骨::name,b->b));
        var after=scene().after;
        for (String side:java.util.List.of("Left","Right")) {
            var upper=bones.get(side+"UpperLid");
            var lower=bones.get(side+"LowerLid");
            var lash=bones.get(side+"Eyelid");
            var iris=bones.get(side+"Iris");
            var pupil=bones.get(side+"Pupil");
            assertEquals(iris.name(),pupil.parent());
            assertEquals(side+"Sclera",iris.parent());
            for (var part:java.util.List.of(upper,lower,lash,iris,pupil,bones.get(side+"Sclera"))) {
                var range=heightRange(part,new Matrix4f());
                assertTrue(part.name(),range.getMax()>range.getMin());
            }
            var neutral=new Matrix4f();
            double full=heightRange(upper,neutral).getMin()-heightRange(lower,neutral).getMax();
            assertTrue(full>0);
            var poses=java.util.List.of(
                new 玩家姿态(actor.gait,0,玩家姿态.模式.idle),
                new 玩家姿态(actor.gait,0,玩家姿态.模式.walk),
                new 玩家姿态(actor.gait,0,玩家姿态.模式.idle,after,0));
            double previous=Double.POSITIVE_INFINITY;
            for (var pose:poses) {
                var matrices=actor.matrices(pose,false,false);
                var headInverse=new Matrix4f(matrices.get("Head")).invert();
                for (var part:java.util.List.of(iris,pupil)) {
                    var relative=new Matrix4f(headInverse).mul(matrices.get(part.name()));
                    assertTrue(relative.equals(neutral,.0001f));
                }
                double top=heightRange(upper,new Matrix4f(headInverse).mul(matrices.get(upper.name()))).getMin();
                double bottom=heightRange(lower,new Matrix4f(headInverse).mul(matrices.get(lower.name()))).getMax();
                var edge=new Matrix4f(headInverse).mul(matrices.get(lash.name())).transformPosition(new Vector3f(lash.pivot()));
                assertEquals(top,edge.y,.002);
                // 模型局部坐标按从内到外读取，每一段睫毛的端面中心应当衔接。
                Vector3f prior=null;
                for (var segment:actor.bones) {
                    if (!lash.name().equals(segment.parent()) || !segment.name().startsWith(side+"Lash")) continue;
                    var transform=new Matrix4f(headInverse).mul(matrices.get(segment.name()));
                    var face=segment.faces().getFirst().points();
                    var start=new Vector3f(face[0].pos()).lerp(face[3].pos(),.5f);
                    var end=new Vector3f(face[1].pos()).lerp(face[2].pos(),.5f);
                    transform.transformPosition(start);
                    transform.transformPosition(end);
                    boolean left=side.equals("Left");
                    if (prior!=null) assertEquals(segment.name(),prior.y,(left?start:end).y,.035);
                    prior=left?end:start;
                }
                assertNotNull(prior);
                double opening=(top-bottom)/full;
                assertTrue(opening<previous);
                if (pose==poses.getFirst()) assertEquals(1,opening,.002);
                else if (pose==poses.getLast()) assertEquals(0,opening,.002);
                else assertTrue(opening>.5 && opening<.8);
                previous=opening;
            }
        }
    }

    @Test public void 反向接触只作用于靠近膝盖的布料() {
        var cloth=new 衣料约束(16,10,2,1,java.util.List.of(
                new 衣料约束.接触球("knee",new Vector3f(0,7,-5),2,衣料约束.作用.support)));
        var matrix=new Matrix4f();
        var deformation=cloth.solve(matrix,Map.of("knee",matrix),1);
        var front=new Vector3f(0,7,-6);
        var back=new Vector3f(0,7,6);
        deformation.apply(front,matrix,new Vector3f());
        deformation.apply(back,matrix,new Vector3f());
        assertEquals(-7,front.z,.001);
        assertEquals(6,back.z,.001);
    }

    @Test public void 运镜和宝石双手特效使用同一时刻() throws Exception {
        var actor=actor();
        var scene=scene();
        assertEquals(变身演出.动画.normal.ticks,scene.after.duration()*20,.001);
        assertTrue(scene.sweep.at(0,1)<0);
        assertTrue(scene.sweep.at(scene.after.duration(),1)>角色骨架.STAGE);
        for (int i=0;i<=变身演出.动画.normal.ticks;i++) {
            float t=i/20f;
            for (var camera:java.util.List.of(scene.shots,scene.wide)) {
                assertTrue(camera.sample(t).height()>0);
            }
            var pose=new 玩家姿态(actor.gait,i,玩家姿态.模式.idle,scene.after,t);
            Map<String,Matrix4f> frame=actor.matrices(pose,false,false);
            for (var name:java.util.List.of("left","right","accent"))
                assertTrue(scene.sockets.get(name).locate(frame).isFinite());
        }
    }

    @Test public void 每个成衣部件都有起点且最终恢复原网格() throws Exception {
        var actor=actor();
        var scene=scene();
        var weave=scene.weave;
        assertNotNull(weave);
        var matrices=actor.matrices(new 玩家姿态(actor.gait,0,玩家姿态.模式.idle),false,false);
        var first=weave.new 帧(weave.overlap.start(),matrices);
        var last=weave.new 帧(weave.finish,matrices);
        assertFalse(first.original.isEmpty());
        assertTrue(last.original.isEmpty());
        var scratch=new Vector3f();
        for (var bone:actor.bones) {
            if (bone.faces().isEmpty()) continue;
            String name=bone.name();
            var layer=last.costume.get(name);
            assertNotNull(name,layer);
            assertFalse(name,first.costume.get(name).visible());
            assertTrue(name,layer.visible());
            for (var face:bone.faces()) for (var point:face.points()) {
                var original=matrices.get(name).transformPosition(new Vector3f(point.pos()));
                var vertex=new Vector3f(original);
                assertEquals(name,0,layer.deform(point.pos(),vertex,scratch)>>>24);
                assertTrue(name,original.equals(vertex,1e-5f));
            }
        }
    }

    @Test public void 袖口显色时跟拍手腕且特写只覆盖局部() throws Exception {
        var actor=actor();
        var scene=scene();
        var sleeve=scene.weave.layers.get("RightForearm");
        for(float u:new float[]{.18f,.5f,.83f}) {
            float t=sleeve.dye().start()+u*(sleeve.dye().end()-sleeve.dye().start());
            var matrices=actor.matrices(new 玩家姿态(actor.gait,20*t,玩家姿态.模式.idle,scene.after,t),false,false);
            var point=scene.sockets.get("cuffRight").locate(matrices);
            var camera=scene.aim(变身演出.动画.normal,actor,t);
            var target=new Vector3f(camera.x(),camera.y(),-camera.z());
            assertTrue(point.distance(target)<camera.height()*.3f);
            assertTrue(camera.height()<actor.stageHeight*.17f);
        }
    }

    @Test public void 两档演出中都有完整的衣装交接() throws Exception {
        var actor=actor();
        var scene=scene();
        for(var mode:变身演出.动画.values()) {
            int shared=0;
            for(int i=0;i<=mode.ticks;i++) {
                float t=scene.after.duration()*i/mode.ticks;
                var aim=scene.aim(mode,actor,t);
                assertTrue(aim.height()>0);
                if(t<scene.weave.wash.start() || t>=scene.weave.finish) continue;
                var frame=scene.weave.new 帧(t,actor.matrices(new 玩家姿态(actor.gait,t*20,玩家姿态.模式.idle,scene.after,t),false,false));
                boolean old=frame.original.values().stream().anyMatch(织装过渡.蒙皮::visible);
                boolean dressed=frame.costume.values().stream().anyMatch(织装过渡.蒙皮::visible);
                assertTrue(old || dressed);
                if(old && dressed) shared++;
            }
            assertTrue(shared>mode.ticks*.15f);
        }
    }

    @Test public void 翻腕特写不被全身姿势拉回() throws Exception {
        var scene=scene();
        var cuff=scene.effects.get("cuff.travel").keys();
        float start=cuff[1][0],end=cuff[cuff.length-1][0];
        float previous=scene.after.sample("RightHand","rotation",start).y;
        for(int i=1;i<=90;i++){
            float time=start+i*(end-start)/90;
            float angle=scene.after.sample("RightHand","rotation",time).y;
            assertTrue("reverse at "+time,angle<=previous+.001f);
            assertTrue("jump at "+time,previous-angle<1.8f);
            previous=angle;
        }
    }
}
