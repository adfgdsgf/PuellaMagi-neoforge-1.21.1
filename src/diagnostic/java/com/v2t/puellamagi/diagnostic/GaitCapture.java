package com.v2t.puellamagi.diagnostic;

import com.google.gson.Gson;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.*;
import java.nio.file.*;
import java.util.*;

/** 同一实体同时钟的静息与步行对照。额外模组只按注册表命名空间枚举。 */
final class GaitCapture {
    private static final Gson JSON=new Gson();
    private record Sample(String type,String result,String detail) {}

    static void run(Minecraft client,Path dir,List<Specimens.Case> original) throws Exception {
        boolean extended=Boolean.getBoolean("puellamagi.motion");
        if (extended) dir=dir.resolveSibling("motion");
        Files.createDirectories(dir);
        var samples=new ArrayList<Sample>();
        var selected=new LinkedHashSet<EntityType<?>>();
        original.forEach(c->selected.add(c.type()));
        Specimens.validationCases().forEach(c->selected.add(c.type()));
        var extra=Arrays.asList(System.getProperty("puellamagi.samples","").split(","));
        var registry=BuiltInRegistries.ENTITY_TYPE;
        for (var key:registry.keySet()) if (extra.contains(key.getNamespace())) selected.add(registry.get(key));
        for (var type:selected) {
            String key=registry.getKey(type).toString();
            String label=key.replace(':','_').replace('/','_');
            try {
                var instance=type.create(client.level);
                if (!(instance instanceof Mob)) {
                    samples.add(new Sample(key,instance==null?"unavailable":"nonMob",""));
                    continue;
                }
                var test=new Specimens.Case(label,type,net.minecraft.world.item.Items.AIR,false);
                for (int pass=1;pass<=3;pass++) {
                    Mob actor=test.create(client.level);
                    var capture=new FrameCapture(client,actor,label);
                    var frames=new ArrayList<FrameCapture.Frame>();
                    for (String mode:List.of("idle","walk")) {
                        for (int tick=0;tick<(extended?128:32);tick++) {
                            actor.tickCount=64+13*(pass-1)+tick;
                            if (mode.equals("walk")) actor.walkAnimation.update(.3f*pass,1);
                            frames.add(capture.render(actor,mode,tick));
                        }
                    }
                    var folder=Files.createDirectories(dir.resolve("run-"+pass));
                    try (var writer=Files.newBufferedWriter(folder.resolve(label+".json"))) {
                        JSON.toJson(frames,writer);
                    }
                }
                samples.add(new Sample(key,"sampled",label));
                System.out.println("BODY_GAIT "+key);
            } catch (Exception ex) {
                samples.add(new Sample(key,"unsupported",ex.toString()));
                System.out.println("BODY_SKIP "+key+" "+ex);
                ex.printStackTrace();
            }
        }
        Files.writeString(dir.resolve("catalog.json"),JSON.toJson(samples));
    }
}
