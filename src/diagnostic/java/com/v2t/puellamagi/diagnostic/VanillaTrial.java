package com.v2t.puellamagi.diagnostic;

import com.google.gson.Gson;
import com.v2t.puellamagi.mixin.diagnostic.MobProbeAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import com.v2t.puellamagi.diagnostic.Specimens.Case;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import java.util.*;
import java.nio.file.*;

/** 驱动离屏对照。不会向世界添加实体、改变玩家状态或发送战斗请求。 */
@EventBusSubscriber(modid="puellamagi",value=net.neoforged.api.distmarker.Dist.CLIENT)
public final class VanillaTrial {
    private static final List<Case> ALL=List.of(
            new Case("zombie",EntityType.ZOMBIE), new Case("slime",EntityType.SLIME),
            new Case("silverfish",EntityType.SILVERFISH), new Case("wither",EntityType.WITHER),
            new Case("dragon",EntityType.ENDER_DRAGON), new Case("horse",EntityType.HORSE),
            new Case("bow",EntityType.SKELETON,Items.BOW,false),
            new Case("sword",EntityType.SKELETON,Items.IRON_SWORD,false),
            new Case("left",EntityType.SKELETON,Items.BOW,true),
            new Case("unarmed",EntityType.SKELETON));
    private static final int N=32;
    private static int frame;
    private static final Gson json = new Gson();
    private static final Path dir=Path.of("evidence");

    private static void server(Level level,List<Case> cases,Path folder) {
        try {
            var rows=new ArrayList<Map<String,Object>>();
            var existing=new HashMap<EntityType<?>,Mob>();
            for (var entry:cases) {
                var e=existing.computeIfAbsent(entry.type(),key->entry.create(level));
                entry.equip(e);
                var selector=((MobProbeAccess)e).actionGoals();
                var ai=selector.getAvailableGoals().stream().map(it -> it.getGoal().getClass().getName()).sorted().toList();
                var routes=new TreeSet<String>();
                for (var g:selector.getAvailableGoals()) {
                    if (g.getGoal() instanceof MeleeAttackGoal) routes.add("melee");
                    if (g.getGoal() instanceof RangedBowAttackGoal<?>) routes.add("bow");
                    if (g.getGoal() instanceof RangedAttackGoal) routes.add("ranged");
                }
                var parts=e.getParts();
                rows.add(Map.of("scenario",entry.label(),"routes",routes,"navigation",e.getNavigation().getClass().getSimpleName(),
                        "movement",e.getMoveControl().getClass().getSimpleName(),"goals",ai,
                        "parts",parts==null?0:parts.length,"ranged",e instanceof RangedAttackMob,
                        "state",Specimens.State.observe(e),"item",e.getMainHandItem().toString(),"size",List.of(e.getBbWidth(),e.getBbHeight())));
            }
            Files.writeString(folder.resolve("server.json"),json.toJson(rows));
            System.out.println("BODY_SERVER "+rows.size());
        } catch(Exception e) { throw new IllegalStateException(e); }
    }

    private static void client(Minecraft m,Case test,Path folder,float speed,int offset) throws Exception {
        var control=test.create(m.level);
        var capture=new FrameCapture(m,control,test.label());
        var data=new ArrayList<FrameCapture.Frame>();
        var inputs=new ArrayList<>(List.of("idle","walk","look","attack"));
        if (control instanceof Slime) inputs.add("compress");
        if (control instanceof AbstractHorse) inputs.add("rear");
        if (control instanceof WitherBoss) inputs.addAll(List.of("axisA","axisB"));
        if (control instanceof EnderDragon) inputs.add("flap");
        var masked=new LinkedHashMap<Integer,FrameCapture.Frame>();
        for (String input:inputs) {
            var e=test.create(m.level);
            for (int i=0;i<N;i++) {
                double phase=Math.TAU*i/N;
                float wave=(float)Math.sin(phase);
                e.tickCount=i+64+offset;
                switch(input) {
                    case "walk" -> e.walkAnimation.update(speed,1);
                    case "look" -> {e.yHeadRotO=e.yHeadRot=45*wave;e.xRotO=20*wave;e.setXRot(20*wave);}
                    case "attack" -> {
                        e.setAggressive(true);
                        if (e.getMainHandItem().is(Items.BOW)) e.startUsingItem(net.minecraft.world.InteractionHand.MAIN_HAND);
                        else e.oAttackAnim=e.attackAnim=i/(float)N;
                    }
                    case "compress" -> {var s=(Slime)e;s.oSquish=s.squish=wave;}
                    case "rear" -> {
                        for (String field:List.of("standAnim","standAnimO")) {
                            var a=AbstractHorse.class.getDeclaredField(field);a.setAccessible(true);
                            a.setFloat(e,(float)(.5-.5*Math.cos(phase)));
                        }
                    }
                    case "axisA","axisB" -> {
                        var a=WitherBoss.class.getDeclaredField("yRotHeads");a.setAccessible(true);
                        ((float[])a.get(e))[input.equals("axisA")?0:1]=60*wave;
                    }
                    case "flap" -> {var d=(EnderDragon)e;d.oFlapTime=d.flapTime=i/(float)N;}
                }
                var sample=capture.render(e,input,i);
                data.add(sample);
                if (sample.hand()>0 && !masked.containsKey(sample.hand()))
                    masked.put(sample.hand(),capture.masked(e,sample.hand()));
            }
        }
        data.addAll(masked.values());
        Files.writeString(folder.resolve(test.label()+".json"),json.toJson(data));
        System.out.println("BODY_CLIENT "+test.label()+" frames="+data.size()+" parts="+data.getFirst().parts().size());
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        var m=Minecraft.getInstance();
        if (m.screen instanceof net.neoforged.neoforge.client.gui.LoadingErrorScreen scr && m.getOverlay()==null)
            for(var w:scr.children()) if(w instanceof net.minecraft.client.gui.components.Button btn
                && btn.getMessage().getString().equals(net.neoforged.fml.i18n.FMLTranslations.parseMessage("fml.button.continue.launch"))) {btn.onPress();break;}
        var server=m.getSingleplayerServer();
        if (m.player==null || m.level==null || server==null || ++frame!=30) return;
        try {
            if (Boolean.getBoolean("puellamagi.gait")) {
                if (Boolean.getBoolean("puellamagi.animations")) AnimationTrial.run(m,dir);
                else GaitCapture.run(m,dir,ALL);
                System.out.println("BODY_COMPLETE");
                return;
            }
            if (Boolean.getBoolean("puellamagi.parts")) {
                AttachmentTrial.run(m,dir.resolve("attachments"));
                System.out.println("BODY_COMPLETE");
                return;
            }
            boolean extra=Boolean.getBoolean("puellamagi.validation");
            var tests=extra?Specimens.validationCases():ALL;
            float[] speeds=extra?new float[]{.3f,.6f,.9f}:new float[]{.6f};
            for (int i=0;i<speeds.length;i++) {
                var folder=extra?dir.resolve("run-"+(i+1)):dir;
                Files.createDirectories(folder);
                server.submit(()->server(server.overworld(),tests,folder)).join();
                for (var entry:tests) {
                    Files.deleteIfExists(folder.resolve(entry.label()+".json"));
                    try { client(m,entry,folder,speeds[i],i*13); }
                    catch(Exception ex) {
                        System.out.println("BODY_MISSING "+entry.label()+" "+ex);
                        ex.printStackTrace();
                    }
                }
            }
            System.out.println("BODY_COMPLETE");
        } catch(Throwable e) {System.out.println("BODY_FAULT "+e);e.printStackTrace();}
        finally {m.stop();}
    }
}
