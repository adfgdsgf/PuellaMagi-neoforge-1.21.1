package com.v2t.puellamagi.client.transformation;

import com.google.gson.*;
import com.mojang.blaze3d.platform.NativeImage;
import com.v2t.puellamagi.PuellaMagi;
import com.v2t.puellamagi.client.transformation.model.原版骨架;
import com.v2t.puellamagi.client.transformation.model.方块模型;
import com.v2t.puellamagi.client.transformation.model.玩家姿态;
import com.v2t.puellamagi.client.transformation.model.角色骨架;
import com.v2t.puellamagi.system.transformation.变身演出;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.ZipFile;

/** 网络只传目录 ID，客户端只打开本机发现的文件。外部模型按需烘焙。 */
public final class 外观目录 {
    private static final Path base = FMLPaths.CONFIGDIR.get().resolve("puellamagi");
    private static final Map<ResourceLocation,条目> entries = new LinkedHashMap<>();
    private static final Map<ResourceLocation,Optional<外观>> cache = new HashMap<>();
    private static final Map<Boolean,角色骨架> originals = new HashMap<>();
    private static final Set<ResourceLocation> dynamic = new HashSet<>();
    private static final Map<String,演出场景> scenes = new HashMap<>();
    private static boolean loaded;
    private record 条目(Component label, Component shortName, 来源 source) {
        条目(Component label, 来源 source) { this(label,label,source); }
    }
    record 外观(角色骨架 main, 角色骨架 arms) {
        角色骨架 手臂() { return arms==null ? main : arms; }
    }
    private interface 来源 { 外观 load(ResourceLocation id) throws IOException; }
    private interface 文件集 { InputStream open(String file) throws IOException; }

    public static Component 简称(ResourceLocation id) {
        ensure();
        var entry=entries.get(id);
        return entry==null ? 名称(id) : entry.shortName;
    }

    public static Component label(String name,Object... values) {
        return Component.translatable("gui.puellamagi.style."+name,values);
    }

    private static final 外观偏好 preferences = new 外观偏好(base.resolve("appearance"));

    public static 变身演出 读取(Player player) { return preferences.read(player.getUUID()); }
    public static boolean 保存(Player player, 变身演出 style) { return preferences.save(player.getUUID(), style); }

    public static 变身演出 当前(Player player) {
        var style=读取(player);
        if (!可用(style.model())) return 变身演出.无;
        return style;
    }

    public static List<ResourceLocation> 模型() { ensure(); return List.copyOf(entries.keySet()); }
    public static Component 名称(ResourceLocation id) {
        ensure();
        return entries.containsKey(id) ? entries.get(id).label : Component.literal(id.getPath());
    }
    public static boolean 可用(ResourceLocation id) { return 获取(id)!=null && 场景(id)!=null; }
    private static String 剧目(ResourceLocation model) {
        return 变身演出.外观.查找(model).orElse(变身演出.外观.portrait).scene;
    }
    public static Component 动画名称(变身演出 style) {
        return label(剧目(style.model())+"."+style.motion().name());
    }
    public static 演出场景 场景(ResourceLocation model) {
        ensure();
        return scenes.get(剧目(model));
    }
    public static 角色骨架 原版(boolean slim) { return originals.computeIfAbsent(slim,k->原版骨架.bake(k,null)); }
    public static 角色骨架 获取(ResourceLocation id) {
        var model=加载(id);
        return model==null ? null : model.main();
    }
    static 外观 加载(ResourceLocation id) {
        if (id==null || id.equals(变身演出.原貌)) return null;
        ensure();
        var entry=entries.get(id);
        if (entry==null) return null;
        return cache.computeIfAbsent(id,key->{
            try { return Optional.of(entry.source.load(key)); }
            catch (Exception e) {
                PuellaMagi.LOGGER.warn("变身模型无法加载 {}",key,e);
                return Optional.empty();
            }
        }).orElse(null);
    }

    /** 仅为缩略图打开的模型，绘制完成后即可释放原尺寸贴图。 */
    public static boolean 临时预览(ResourceLocation id,java.util.function.BooleanSupplier draw) {
        boolean temporary=!cache.containsKey(id);
        try { return draw.getAsBoolean(); }
        finally {
            if (temporary && dynamic.remove(id)) {
                cache.remove(id);
                Minecraft.getInstance().getTextureManager().release(id);
            }
        }
    }

    public static void 刷新() {
        dynamic.forEach(Minecraft.getInstance().getTextureManager()::release);
        dynamic.clear(); entries.clear(); originals.clear(); cache.clear();
        loaded=false; scenes.clear();
    }
    private static void ensure() {
        if (loaded) return;
        loaded=true;
        for (var entry : 变身演出.外观.values()) {
            if (!scenes.containsKey(entry.scene)) {
                try { scenes.put(entry.scene,new 演出场景(entry)); }
                catch (Exception e) { PuellaMagi.LOGGER.error("演出资源加载失败 {}",entry.scene,e); }
            }
            entries.put(entry.model,new 条目(label(entry.name()), id->{
                var manager=Minecraft.getInstance().getResourceManager();
                var texture=变身演出.id("textures/"+entry.resource(entry.name()+".png"));
                manager.getResourceOrThrow(texture);
                String path="geo/"+entry.name();
                try (var reader=manager.openAsReader(变身演出.id(path+".geo.json"))) {
                    var main=方块模型.bake(JsonParser.parseReader(reader).getAsJsonObject(),texture,玩家姿态.步态::load);
                    return 配对(main,name->manager.open(变身演出.id(name)),entry.separateArms?path+"_arm.geo.json":null);
                }
            }));
        }
        scan(base.resolve("skins"),"skin",".png");
        scan(base.resolve("geo"),"geo",".geo.json");
        if (ModList.get().isLoaded("yes_steve_model"))
            scan(FMLPaths.CONFIGDIR.get().resolve("yes_steve_model/custom"),"ysm",".zip");
        entries.put(变身演出.原貌,new 条目(label("original"),id->null));
    }

    private static void scan(Path dir,String type,String ext) {
        if (!Files.isDirectory(dir)) return;
        try (var paths=Files.list(dir)) {
            for (Path path:paths.sorted().toList()) {
                String file=path.getFileName().toString();
                boolean folder=type.equals("ysm") && Files.isDirectory(path);
                if (folder ? !Files.exists(path.resolve("ysm.json")) && !Files.exists(path.resolve("main.json"))
                        : !file.toLowerCase(Locale.ROOT).endsWith(ext)) continue;
                String title=folder ? file : file.substring(0,file.length()-ext.length());
                var id=变身演出.id(type+"/"+UUID.nameUUIDFromBytes(file.getBytes(StandardCharsets.UTF_8)));
                entries.put(id,new 条目(Component.literal(type.toUpperCase(Locale.ROOT)+" · "+title),Component.literal(title),key->{
                    if (folder) {
                        文件集 files=name->{
                            Path candidate=path.resolve(name).normalize();
                            if (!candidate.startsWith(path)) throw new IOException("Invalid model path");
                            return Files.newInputStream(candidate);
                        };
                        if (Files.exists(path.resolve("ysm.json"))) return ysm(key,files);
                        try (var list=Files.list(path)) {
                            var png=list.filter(p->p.getFileName().toString().endsWith(".png")).sorted().findFirst().orElseThrow();
                            return external(key,files,"main.json",png.getFileName().toString(),Files.isRegularFile(path.resolve("arm.json"))?"arm.json":null);
                        }
                    }
                    if (type.equals("ysm")) try (var zip=new ZipFile(path.toFile())) {
                        return ysm(key,name->zip.getInputStream(Objects.requireNonNull(zip.getEntry(name))));
                    }
                    return external(key,name->Files.newInputStream(dir.resolve(name)),type.equals("geo")?file:null,title+".png",null);
                }));
            }
        } catch (IOException e) { PuellaMagi.LOGGER.warn("变身目录读取失败 {}",dir,e); }
    }
    private static JsonObject read(文件集 files,String path) throws IOException {
        try (var in=files.open(path)) {
            byte[] data=in.readNBytes(16*1024*1024);
            if (in.read()!=-1) throw new IOException("Model too large");
            return JsonParser.parseString(new String(data,StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
    private static 外观 ysm(ResourceLocation id,文件集 files) throws IOException {
        var p=read(files,"ysm.json").getAsJsonObject("files").getAsJsonObject("player");
        var models=p.getAsJsonObject("model");
        return external(id,files,models.get("main").getAsString(),p.getAsJsonArray("texture").get(0).getAsString(),
                models.has("arm") && models.get("arm").isJsonPrimitive() ? models.get("arm").getAsString() : null);
    }
    private static 外观 external(ResourceLocation id,文件集 files,String geo,String png,String arm) throws IOException {
        var actor=geo==null ? 原版骨架.bake(png.endsWith(".slim.png"),id) : 方块模型.bake(read(files,geo),id,玩家姿态.步态::load);
        try (var stream=files.open(png)) {
            var bytes=stream.readNBytes(32*1024*1024);
            if (stream.read()!=-1 || bytes.length<24) throw new IOException("Invalid texture");
            var header=java.nio.ByteBuffer.wrap(bytes);
            int w=header.getInt(16),h=header.getInt(20);
            if (w<=0 || w>4096 || h<=0 || h>4096 || geo==null && w!=h) throw new IOException("Invalid dimensions");
            var image=NativeImage.read(new ByteArrayInputStream(bytes));
            Minecraft.getInstance().getTextureManager().register(id,new DynamicTexture(image));
            dynamic.add(id);
        }
        return 配对(actor,files,arm);
    }
    private static 外观 配对(角色骨架 main,文件集 files,String arm) {
        if (arm!=null) try {
            return new 外观(main,方块模型.bake(read(files,arm),main.texture));
        } catch (IOException | RuntimeException e) {
            PuellaMagi.LOGGER.warn("独立手臂加载失败，改用主体手臂 {}",arm,e);
        }
        return new 外观(main,null);
    }
}
