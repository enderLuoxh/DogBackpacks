package cn.bigblackdog.backpacks.integration;

import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.*;
import java.util.Arrays;

public class LayoutChecks {
    static int checks;
    public static void main(String[] a)throws Exception{
        Path base=Path.of(a[0]).toAbsolutePath();
        Files.createDirectory(base);
        var fresh=folder(base,"fresh");
        fail(()->ReleaseDataLayout.runtime(fresh));
        ReleaseDataLayout.execute(fresh,true);
        check(Files.size(ReleaseDataLayout.runtime(fresh).resolve("armor-fusion.key"))==32);
        ReleaseDataLayout.execute(fresh,true);
        Files.delete(fresh.resolve("data").resolve("armor-fusion.key"));
        fail(()->ReleaseDataLayout.execute(fresh,true)); // never regenerate prior key

        var old=folder(base,"old");
        Path key=fixture(old);
        boolean posix=Files.getFileStore(old).supportsFileAttributeView("posix");
        if(posix)Files.setPosixFilePermissions(key,PosixFilePermissions.fromString("rw-------"));
        var keyAttrs=Files.readAttributes(key,BasicFileAttributes.class);
        var journal=folder(old,"support-drop63");
        Files.writeString(journal.resolve("test.wal"),"fixture");
        Files.writeString(old.resolve(".directory-migration-105.json"),"fixture audit");
        Files.writeString(old.resolve("config.yml"),"administrator: fixture");
        var pilot=folder(old,"legacy-ground-pilot");
        Files.writeString(pilot.resolve("ground-test-only.sqlite"),"local fixture left outside production");
        fail(()->ReleaseDataLayout.runtime(old));
        ReleaseDataLayout.execute(old,false);
        Path data=ReleaseDataLayout.runtime(old),moved=data.resolve("armor-fusion.key");
        check(!Files.exists(key)&&Files.exists(moved));
        check(Arrays.equals(Files.readAllBytes(moved),new byte[32])); // synthetic key only
        check(keyAttrs.fileKey()==null||keyAttrs.fileKey().equals(Files.readAttributes(moved,BasicFileAttributes.class).fileKey()));
        if(posix)check(Files.getPosixFilePermissions(moved).equals(PosixFilePermissions.fromString("rw-------")));
        check(Files.readString(data.resolve("support-drop63/test.wal")).equals("fixture"));
        check(Files.readString(data.resolve("migrations/directory-migration-105.json")).equals("fixture audit"));
        check(Files.readString(old.resolve("config.yml")).equals("administrator: fixture"));
        check(Files.exists(pilot.resolve("ground-test-only.sqlite")));
        ReleaseDataLayout.execute(old,false);

        var conflict=folder(base,"conflict");var c=fixture(conflict);var target=folder(conflict,"data");fixture(target);
        fail(()->ReleaseDataLayout.execute(conflict,false));check(Files.exists(c)&&Files.exists(target.resolve("armor-fusion.key")));
        var strict=folder(base,"strict");Files.writeString(strict.resolve("config.yml"),"existing config");
        fail(()->ReleaseDataLayout.execute(strict,true));fail(()->ReleaseDataLayout.execute(strict,false));
        var resumed=folder(base,"resume");
        Path canonical=folder(resumed,"data");fixture(canonical);
        Files.writeString(canonical.resolve("layout-v1"),"migrate-v1\n");
        Files.writeString(folder(resumed,"support-drop63").resolve("pending.wal"),"pending fixture");
        fail(()->ReleaseDataLayout.runtime(resumed));
        ReleaseDataLayout.execute(resumed,false);
        check(Files.exists(ReleaseDataLayout.runtime(resumed).resolve("support-drop63/pending.wal")));

        var noKey=folder(base,"badkey");Files.write(noKey.resolve("armor-fusion.key"),new byte[3]);
        fail(()->ReleaseDataLayout.execute(noKey,false));check(!Files.exists(noKey.resolve("data")));
        ReleaseDataLayout.rollback(old);
        check(Files.exists(old.resolve("armor-fusion.key"))&&Files.exists(old.resolve("support-drop63/test.wal")));
        check(Files.exists(old.resolve(".directory-migration-105.json")));
        fail(()->ReleaseDataLayout.runtime(old));
        ReleaseDataLayout.rollback(old);
        ReleaseDataLayout.execute(old,false);
        check(Files.exists(ReleaseDataLayout.runtime(old).resolve("support-drop63/test.wal")));
        var cfg=folder(base,"strictRuntime");
        var bytes=new byte[32];for(int i=0;i<32;i++)bytes[i]=(byte)(i*7+1);
        var synthetic=Files.write(cfg.resolve("armor-fusion.key"),bytes);
        var wal=folder(cfg,"support-drop63");Files.write(wal.resolve("sealed.wal"),new byte[]{1,2,10,0,11});
        var moveTo=folder(base,"pilot-archive");
        var legacy=folder(cfg,"legacy-ground-pilot");
        var oldSql=Files.write(legacy.resolve("fixture.sqlite"),new byte[]{22,0,112});
        var config=Files.writeString(cfg.resolve("config.yml"),"root:true");
        var nbt=new BackpackNbt(net.minecraft.resources.RegistryOps.create(net.minecraft.nbt.NbtOps.INSTANCE,net.minecraft.core.RegistryAccess.EMPTY));
        fail(()->ArmorFusion.persistent(nbt,cfg));check(Arrays.equals(Files.readAllBytes(synthetic),bytes));
        fail(()->ReleaseDataLayout.archivePilot(cfg,moveTo));check(Files.exists(oldSql));
        ReleaseDataLayout.execute(cfg,false);
        var armor=ArmorFusion.persistent(nbt,cfg);
        var k=ArmorFusion.class.getDeclaredField("key");k.setAccessible(true);
        check(Arrays.equals(((javax.crypto.spec.SecretKeySpec)k.get(armor)).getEncoded(),bytes));
        check(Arrays.equals(Files.readAllBytes(cfg.resolve("data/support-drop63/sealed.wal")),new byte[]{1,2,10,0,11}));
        check(Files.readString(config).equals("root:true"));
        fail(()->ReleaseDataLayout.archivePilot(cfg,cfg.resolve("data")));
        var conflictDir=folder(moveTo,"legacy-ground-pilot");
        Files.writeString(conflictDir.resolve("other"),"retain");
        fail(()->ReleaseDataLayout.archivePilot(cfg,moveTo));
        check(Files.exists(oldSql)&&Files.exists(conflictDir.resolve("other")));
        var validated=folder(base,"archive-target");ReleaseDataLayout.archivePilot(cfg,validated);
        check(!Files.exists(oldSql)&&Arrays.equals(Files.readAllBytes(validated.resolve("legacy-ground-pilot/fixture.sqlite")),new byte[]{22,0,112}));
        ReleaseDataLayout.archivePilot(cfg,validated);
        check(ReleaseDataLayout.runtime(cfg).equals(cfg.resolve("data")));
        Files.delete(cfg.resolve("data/armor-fusion.key"));
        fail(()->ArmorFusion.persistent(nbt,cfg));
        check(!Files.exists(cfg.resolve("data/armor-fusion.key"))&&!Files.exists(synthetic));

        var tmp=folder(base,"midrollback");var tmpd=folder(tmp,"data");fixture(tmp);Files.writeString(tmpd.resolve("layout-v1"),"rollback-v1\n");
        var pending=folder(tmpd,"support-drop63");Files.writeString(pending.resolve("pending.wal"),"checkpoint");
        // Explicit halted rollback after the key has gone back to the old path.
        fail(()->ReleaseDataLayout.runtime(tmp)); ReleaseDataLayout.rollback(tmp);
        check(Files.readString(tmp.resolve("support-drop63/pending.wal")).equals("checkpoint"));

        for(String n:new String[]{"ArmorFusion","OriginalGroundEvents56","DogBackpacksIntegrationPlugin"})
            Class.forName("cn.bigblackdog.backpacks.integration."+n,false,LayoutChecks.class.getClassLoader()).getDeclaredMethods();
        System.out.println("DOGBACKPACKS_RELEASE_LAYOUT_CHECKS_OK "+checks);
    }
    static Path folder(Path p,String name)throws Exception{return Files.createDirectory(p.resolve(name));}
    static Path fixture(Path p)throws Exception{return Files.write(p.resolve("armor-fusion.key"),new byte[32]);}
    interface IOAction{void run()throws Exception;}
    static void fail(IOAction a)throws Exception{try{a.run();throw new AssertionError("expected fail closed");}catch(IOException e){checks++;}}
    static void check(boolean b){if(!b)throw new AssertionError("layout check "+checks);checks++;}
}
