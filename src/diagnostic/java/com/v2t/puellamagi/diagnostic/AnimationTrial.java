package com.v2t.puellamagi.diagnostic;

import com.google.gson.Gson;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.AnimationState;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Items;
import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;

/** 只在离屏样本上请求姿态。静止、行走各自与同一时钟的自定义动作配对。 */
final class AnimationTrial {
    private record Sample(String type,String result,String detail) {}
    private interface SetPose { void apply(Mob mob,int time) throws ReflectiveOperationException; }
    private record Clip(String name,int duration,SetPose pose) {}
    private record Change(double action,double stride,double during,double interaction,int changedParts) {}
    private record Check(int samples,int visible,int leaks,int siblingsChanged,int restorationChanges) {}
    private record Result(String name,Change response,Check mask,Replay replay) {}
    private record Replay(int observations,int strideChanges,int visible,int leaks,int unrelatedChanges) {}
    private record Route(double[] intact,Map<Set<Integer>,double[]> losses) {
        static Route from(GaitTrial.Result test) {
            var tracks=new LinkedHashMap<Set<Integer>,double[]>();
            var full=test.trials().stream().filter(t->t.condition().equals("intact")).findFirst().orElseThrow();
            for (var trial:test.trials()) if (trial.condition().equals("single")) {
                var ids=new TreeSet<Integer>();
                for (var id:trial.removed().iterator().next().split("[+]"))
                    ids.add(Integer.parseInt(id.substring(0,id.indexOf('.'))));
                tracks.put(ids,trial.forward());
            }
            return new Route(full.forward(),tracks);
        }
    }
    private static final Gson JSON=new Gson();

    private static List<Clip> discover(Mob actor) throws ReflectiveOperationException {
        var clips=new ArrayList<Clip>();
        for (Class<?> type=actor.getClass();type!=null;type=type.getSuperclass()) {
            for (Field f:type.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers()) || !AnimationState.class.isAssignableFrom(f.getType())
                        || !f.trySetAccessible() || f.get(actor)==null) continue;
                clips.add(new Clip(f.getName(),80,(e,t)->((AnimationState)f.get(e)).start(e.tickCount-t)));
            }
        }
        Class<?> api;
        try { api=Class.forName("com.github.L_Ender.lionfishapi.server.animation.IAnimatedEntity"); }
        catch(ClassNotFoundException ignored) { return clips; }
        if (api.isInstance(actor)) {
            var list=api.getMethod("getAnimations");
            var animation=list.getReturnType().getComponentType();
            var set=api.getMethod("setAnimation",animation);
            var tick=api.getMethod("setAnimationTick",int.class);
            var duration=animation.getMethod("getDuration");
            var all=(Object[])list.invoke(actor);
            if (all!=null) for (var a:all) {
                if (a==null || (int)duration.invoke(a)<=0) continue;
                String name="clip-"+clips.size();
                for (var f:actor.getClass().getFields())
                    if (f.getType()==animation && f.get(actor)==a) name=f.getName();
                clips.add(new Clip(name,(int)duration.invoke(a),(e,t)->{set.invoke(e,a);tick.invoke(e,t);}));
            }
        }
        return clips;
    }

    private static Map<String,float[]> geometry(FrameCapture.Frame frame) {
        var coords=new HashMap<String,float[]>();
        for (var p:frame.parts()) coords.put(p.id(),p.coords());
        return coords;
    }

    // 回放同一时间上的行程，只交给原生步态更新器。动作时钟与行走幅度分离。
    private static void advance(Mob actor,Clip clip,int time,double distance) throws ReflectiveOperationException {
        actor.tickCount=64+time;
        actor.xo=actor.getX();
        actor.zo=actor.getZ()-distance;
        actor.calculateEntityAnimation(false);
        clip.pose.apply(actor,time);
    }

    private static Replay replay(Minecraft mc,Specimens.Case entry,FrameCapture capture,Clip clip,
                                 Route route) throws ReflectiveOperationException {
        if (route==null) return null;
        int n=0,changed=0,visible=0,leaks=0,other=0;
        for (var loss:route.losses.entrySet()) {
            var full=entry.create(mc.level);
            var injured=entry.create(mc.level);
            int steps=Math.min(clip.duration,route.intact.length);
            for (int i=0;i<steps;i++) {
                advance(full,clip,i,route.intact[i]);
                advance(injured,clip,i,loss.getValue()[i]);
                if (i%4!=0 && i+1!=steps) continue;
                var reference=geometry(capture.render(full,"reference",i));
                var actual=geometry(capture.render(injured,"replay",i));
                var filtered=geometry(capture.masked(injured,loss.getKey()));
                n++;
                if (!reference.keySet().equals(actual.keySet()) || actual.entrySet().stream()
                        .anyMatch(p->!Arrays.equals(reference.get(p.getKey()),p.getValue()))) changed++;
                var diff=checkMask(actual,filtered,loss.getKey());
                visible+=diff.visible;
                leaks+=diff.leaks;
                other+=diff.siblingsChanged;
            }
        }
        return new Replay(n,changed,visible,leaks,other);
    }

    private static Check checkMask(Map<String,float[]> normal,Map<String,float[]> masked,Set<Integer> group) {
        boolean seen=false,leak=false,other=false;
        for (var part:normal.entrySet()) {
            String id=part.getKey();
            if (group.contains(Integer.parseInt(id.substring(0,id.indexOf('.'))))) {
                seen=true;
                leak|=masked.containsKey(id);
            } else if (!Arrays.equals(masked.get(id),part.getValue())) other=true;
        }
        if (!normal.keySet().containsAll(masked.keySet())) other=true;
        return new Check(1,seen?1:0,leak?1:0,other?1:0,0);
    }

    private static Result measure(Minecraft mc,Specimens.Case entry,FrameCapture capture,Clip clip,
                                  Route route) throws ReflectiveOperationException {
        var groups=route==null ? Set.<Set<Integer>>of() : route.losses.keySet();
        var actors=new Mob[4];
        for (int i=0;i<4;i++) actors[i]=entry.create(mc.level);
        double action=0,stride=0,during=0,interaction=0;
        int changed=0,visible=0,leaks=0,others=0,restore=0,checks=0;
        for (int i=0;i<8;i++) {
            int time=(int)((clip.duration-1)*i/7.0);
            var poses=new ArrayList<Map<String,float[]>>();
            for (int k=0;k<actors.length;k++) {
                var e=actors[k];
                e.tickCount=64+time;
                if (k>=2) clip.pose.apply(e,time);
                if (k%2==1) e.walkAnimation.update(.6f,1);
                poses.add(geometry(capture.render(e,"pose",i)));
            }
            var idle=poses.get(0);
            var walk=poses.get(1);
            var stillAction=poses.get(2);
            var walkAction=poses.get(3);
            if (poses.stream().anyMatch(p->!p.keySet().equals(idle.keySet()))) changed++;
            for (var id:idle.keySet()) {
                var base=idle.get(id);
                if (poses.stream().anyMatch(p->!p.containsKey(id) || p.get(id).length!=base.length)) continue;
                for (int j=0;j<base.length;j++) {
                    double a=stillAction.get(id)[j]-base[j];
                    double b=walk.get(id)[j]-base[j];
                    double c=walkAction.get(id)[j]-stillAction.get(id)[j];
                    action+=a*a;
                    stride+=b*b;
                    during+=c*c;
                    interaction+=(b-c)*(b-c);
                }
            }
            for (var group:groups) {
                var masked=geometry(capture.masked(actors[3],group));
                checks++;
                var diff=checkMask(walkAction,masked,group);
                visible+=diff.visible;
                leaks+=diff.leaks;
                others+=diff.siblingsChanged;
            }
            if (!groups.isEmpty()) {
                var restored=geometry(capture.render(actors[3],"restore",i));
                if (!restored.keySet().equals(walkAction.keySet()) || walkAction.entrySet().stream()
                        .anyMatch(p->!Arrays.equals(p.getValue(),restored.get(p.getKey())))) restore++;
            }
        }
        return new Result(clip.name,new Change(action,stride,during,interaction,changed),
                new Check(checks,visible,leaks,others,restore),replay(mc,entry,capture,clip,route));
    }

    static void run(Minecraft mc,Path dir) throws Exception {
        var paths=JSON.fromJson(Files.readString(Path.of("travel.json")),GaitTrial.Result[].class);
        var candidates=new HashMap<String,Route>();
        for (var path:paths) {
            if (path.run()==2 && path.error()==null && path.trials().stream().allMatch(t->t.grounded() && !t.collided()))
                candidates.put(path.type(),Route.from(path));
        }
        var results=new TreeMap<String,List<Result>>();
        var errors=new TreeMap<String,String>();
        for (var sample:JSON.fromJson(Files.readString(dir.resolve("catalog.json")),Sample[].class)) {
            if (!sample.result.equals("sampled")) continue;
            var series=new ArrayList<Result>();
            results.put(sample.type,series);
            try {
                var type=BuiltInRegistries.ENTITY_TYPE.getOptional(ResourceLocation.parse(sample.type)).orElseThrow();
                var entry=new Specimens.Case(sample.detail,type,Items.AIR,false);
                var actor=entry.create(mc.level);
                var capture=new FrameCapture(mc,actor,sample.detail);
                actor.tickCount=64;
                var first=capture.render(actor,"idle",0);
                var original=JSON.fromJson(Files.readString(dir.resolve("run-1").resolve(sample.detail+".json")),
                        FrameCapture.Frame[].class)[0];
                var baseline=geometry(original);
                var current=geometry(first);
                if (!current.keySet().equals(baseline.keySet()) || current.entrySet().stream()
                        .anyMatch(p->!Arrays.equals(p.getValue(),baseline.get(p.getKey())))) {
                    errors.put(sample.type,"rest pose mismatch, no cross-run binding");
                }
                var route=errors.containsKey(sample.type)?null:candidates.get(sample.type);
                var clips=discover(actor);
                clips.addFirst(new Clip("control",80,(e,t)->{}));
                for (var clip:clips) {
                    try { series.add(measure(mc,entry,capture,clip,route)); }
                    catch(Exception ex) { errors.put(sample.type+"/"+clip.name,ex.toString()); }
                }
            } catch(Exception ex) { errors.put(sample.type,ex.toString()); }
        }
        Files.writeString(Path.of("animations.json"),JSON.toJson(Map.of("results",results,"errors",errors)));
        System.out.println("BODY_ANIMATIONS "+results.size()+" errors="+errors.size());
    }
}
