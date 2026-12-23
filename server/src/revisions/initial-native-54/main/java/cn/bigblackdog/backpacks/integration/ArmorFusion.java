package cn.bigblackdog.backpacks.integration;

import cn.bigblackdog.backpacks.menu.*;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;

/** Native chestplate with only one added CUSTOM_DATA field. The bag, not a second armor copy, is embedded. */
public final class ArmorFusion {
    public static final String MARKER="dogbackpacks:armor_fusion_v1";
    private static final int LIMIT=65536;
    private static final byte[] OFFLINE_KEY=keygen();
    private final BackpackNbt nbt;private final SecretKeySpec key;
    public record Parts(ItemStack armor,ItemStack bag){}
    /** Offline fixture constructor. In production inject the one instance from persistent(...). */
    public ArmorFusion(BackpackNbt nbt){this(nbt,OFFLINE_KEY);}
    ArmorFusion(BackpackNbt nbt,byte[] secret){this.nbt=Objects.requireNonNull(nbt);if(secret.length!=32)throw new IllegalArgumentException("fusion key size");this.key=new SecretKeySpec(secret.clone(),"HmacSHA256");}
    private static byte[] keygen(){var b=new byte[32];new SecureRandom().nextBytes(b);return b;}
    static ArmorFusion persistent(BackpackNbt nbt,Path folder) throws IOException{
        Files.createDirectories(folder);
        Path path=folder.resolve("armor-fusion.key");
        if(Files.notExists(path))try{
            var options=Set.of(StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE);
            var attrs=Files.getFileStore(folder).supportsFileAttributeView("posix")
                    ?new java.nio.file.attribute.FileAttribute<?>[]{java.nio.file.attribute.PosixFilePermissions.asFileAttribute(java.nio.file.attribute.PosixFilePermissions.fromString("rw-------"))}
                    :new java.nio.file.attribute.FileAttribute<?>[0];
            try(var dest=java.nio.channels.FileChannel.open(path,options,attrs)){
                var key=java.nio.ByteBuffer.wrap(keygen());while(key.hasRemaining())dest.write(key);dest.force(true);
            }
        }catch(FileAlreadyExistsException race){/* reload the already published key */}
        if(!Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS)||Files.size(path)!=32)throw new IOException("invalid armor fusion key; restore plugin backup");
        return new ArmorFusion(nbt,Files.readAllBytes(path));
    }
    static Item material(MenuRules.Tier t){return switch(t){
        case LEATHER->Items.LEATHER_CHESTPLATE;case COPPER->Items.COPPER_CHESTPLATE;case IRON->Items.IRON_CHESTPLATE;
        case GOLD->Items.GOLDEN_CHESTPLATE;case DIAMOND->Items.DIAMOND_CHESTPLATE;case NETHERITE->Items.NETHERITE_CHESTPLATE;};}
    static MenuRules.Tier tier(ItemStack s){
        for(var t:MenuRules.Tier.values())if(s!=null&&!s.isEmpty()&&s.is(material(t)))return t;return null;
    }
    private static CompoundTag data(ItemStack s){return s.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();}
    public static boolean isFused(ItemStack s){return s!=null&&!s.isEmpty()&&s.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).contains(MARKER);}
    private static void require(boolean yes){if(!yes)throw new IllegalArgumentException("invalid backpack armor");}
    private static void shell(ItemStack s){
        require(tier(s)!=null&&s.getCount()==1&&s.getMaxStackSize()==1&&!NmsMenuData.mightBeBackpack(s));
        var e=s.get(DataComponents.EQUIPPABLE);require(e!=null&&e.slot()==net.minecraft.world.entity.EquipmentSlot.CHEST);
        require(!s.has(DataComponents.CONTAINER)&&!s.has(DataComponents.BUNDLE_CONTENTS));
    }
    private byte[] encode(ItemStack bag)throws IOException{
        var tag=nbt.itemTag(bag);nbt.measure(tag,LIMIT);var bytes=new ByteArrayOutputStream();
        try(var d=new DataOutputStream(bytes)){NbtIo.writeAnyTag(tag,d);}
        if(bytes.size()>LIMIT)throw new IllegalArgumentException("payload budget");return bytes.toByteArray();
    }
    private ItemStack decode(byte[] bytes)throws IOException{
        require(bytes.length>0&&bytes.length<=LIMIT);
        try(var in=new DataInputStream(new ByteArrayInputStream(bytes))){
            var tag=NbtIo.readAnyTag(in,NbtAccounter.create(4*1024*1024));require(in.available()==0);return nbt.decodeItem(tag);
        }
    }
    private byte[] seal(ItemStack armor,boolean originalData,byte[] payload){
        try{var mac=Mac.getInstance("HmacSHA256");mac.init(key);mac.update((byte)1);mac.update((byte)(originalData?1:0));
            mac.update(BuiltInRegistries.ITEM.getKey(armor.getItem()).toString().getBytes(StandardCharsets.US_ASCII));mac.update((byte)0);
            return mac.doFinal(payload);
        }catch(GeneralSecurityException unavailable){throw new IllegalStateException("armor fusion authentication unavailable",unavailable);}
    }
    private static NmsMenuData.Bag verifiedBag(ItemStack root,MenuRules.Tier tier){
        require(root!=null&&!isFused(root));var b=NmsMenuData.read(root);
        require(b.profile().tier()==tier && b.slots().stream().noneMatch(ArmorFusion::isFused));
        return b;
    }
    private Parts parse(ItemStack carrier){
        try{
            shell(carrier);var out=carrier.copy();var outer=data(out);var tag=outer.getCompound(MARKER).orElseThrow();
            require(tag.size()==3);byte[] payload=tag.getByteArray("bag").orElseThrow(),sig=tag.getByteArray("seal").orElseThrow();
            boolean had=tag.getBoolean("had_data").orElseThrow();
            require(payload.length<=LIMIT&&sig.length==32&&MessageDigest.isEqual(sig,seal(carrier,had,payload)));
            var bag=decode(payload);verifiedBag(bag,tier(carrier));
            FusionLabel.remove(out,outer,tier(carrier));outer.remove(MARKER);if(!had&&outer.isEmpty())out.remove(DataComponents.CUSTOM_DATA);else out.set(DataComponents.CUSTOM_DATA,CustomData.of(outer));
            return new Parts(out,bag);
        }catch(IOException invalid){throw new IllegalArgumentException("unreadable armor payload",invalid);}
    }
    boolean needsLabel(ItemStack stack){return isFused(stack)&&!FusionLabel.present(data(stack));}
    ItemStack refreshLabel(ItemStack carrier){
        if(!needsLabel(carrier))return carrier;
        // Existing .31 payload and key are not rewritten. Validate before showing any managed label.
        parse(carrier);var out=carrier.copy();var outer=data(out);FusionLabel.add(out,outer,tier(carrier));
        out.set(DataComponents.CUSTOM_DATA,CustomData.of(outer));return out;
    }
    public ItemStack bag(ItemStack carrier){return parse(carrier).bag();}
    public ItemStack armor(ItemStack carrier){return parse(carrier).armor();}
    public Parts split(ItemStack carrier){return parse(carrier);}
    public ItemStack combine(ItemStack armor,ItemStack bag){
        try{shell(armor);require(!isFused(armor));verifiedBag(bag,tier(armor));
            var payload=encode(bag);boolean had=armor.has(DataComponents.CUSTOM_DATA);
            var tag=new CompoundTag();tag.putByteArray("bag",payload);tag.putBoolean("had_data",had);tag.putByteArray("seal",seal(armor,had,payload));
            var out=armor.copy();var data=data(armor);FusionLabel.add(out,data,tier(armor));data.put(MARKER,tag);out.set(DataComponents.CUSTOM_DATA,CustomData.of(data));return out;
        }catch(IOException invalid){throw new IllegalArgumentException("unwritable armor payload",invalid);}
    }
    public ItemStack replaceBag(ItemStack carrier,ItemStack expected,ItemStack update){
        var parts=split(carrier);require(ItemStack.matches(expected,parts.bag()));var a=NmsMenuData.read(parts.bag());var b=verifiedBag(update,tier(carrier));
        require(a.instance().equals(b.instance())&&a.owner().equals(b.owner()));return combine(parts.armor(),update);
    }
}
