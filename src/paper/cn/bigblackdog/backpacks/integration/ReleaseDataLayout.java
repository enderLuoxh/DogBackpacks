package cn.bigblackdog.backpacks.integration;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.nio.file.attribute.*;
import java.security.SecureRandom;
import java.util.Set;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;
import static java.nio.file.StandardCopyOption.ATOMIC_MOVE;
import static java.nio.file.StandardOpenOption.CREATE_NEW;
import static java.nio.file.StandardOpenOption.WRITE;

/** Runtime gates access to canonical data; only the explicit stopped-server tool changes layout. */
public final class ReleaseDataLayout {
    private static final String KEY="armor-fusion.key", JOURNAL="support-drop63",
        MARKER="layout-v1", LEGACY_MIGRATION=".directory-migration-105.json",
        READY="ready-v1\n", MIGRATE="migrate-v1\n", INIT="initialize-v1\n", ROLLBACK="rollback-v1\n", OLD="rolled-back-v1\n";
    private ReleaseDataLayout(){}
    private static IOException bad(String reason){return new IOException("DogBackpacks data layout: "+reason);}
    private static boolean present(Path p) throws IOException {
        if(Files.exists(p,NOFOLLOW_LINKS))return true;
        if(Files.notExists(p,NOFOLLOW_LINKS))return false;
        throw bad("inaccessible path: "+p.getFileName());
    }
    private static void type(Path p,boolean directory) throws IOException {
        if(present(p)&&(Files.isSymbolicLink(p)||
              (directory?!Files.isDirectory(p,NOFOLLOW_LINKS):!Files.isRegularFile(p,NOFOLLOW_LINKS))||
              !p.toRealPath().equals(p.toAbsolutePath().normalize())))
            throw bad("unexpected link or type: "+p.getFileName());
    }
    private static Path root(Path p) throws IOException {
        p=p.toAbsolutePath().normalize();
        type(p,true);
        if(!present(p))throw bad("create the dedicated plugin root directory first");
        return p;
    }
    private static void key(Path p) throws IOException {
        type(p,false);
        if(!present(p)||Files.size(p)!=32)throw bad("original fusion key missing or wrong length; restore backup; never regenerate");
    }
    private static void dirs(Path p) throws IOException {
        type(p,true);
        if(present(p))return;
        var posix=Files.getFileStore(p.getParent()).supportsFileAttributeView("posix");
        if(posix)Files.createDirectory(p,PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")));
        else Files.createDirectory(p);
        type(p,true);
    }
    private static void tree(Path root) throws IOException {
        if(!present(root))return;
        try (var all=Files.walk(root)) {
            try {
                for(var it=all.iterator();it.hasNext();){
                    Path p=it.next();
                    type(p, Files.isDirectory(p,NOFOLLOW_LINKS));
                }
            } catch(java.io.UncheckedIOException denied){throw denied.getCause();}
        }
    }
    private static void marker(Path file,String text) throws IOException {
        Path stage=Files.createTempFile(file.getParent(),".layout-", ".pending");
        try{
            byte[] bytes=text.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
            try(var c=FileChannel.open(stage,WRITE)){
                var bb=ByteBuffer.wrap(bytes);while(bb.hasRemaining())c.write(bb);c.force(true);
            }
            Files.move(stage,file,ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        }finally{Files.deleteIfExists(stage);}
    }
    private static String state(Path p) throws IOException {
        type(p,false);
        if(!present(p))return "";
        if(Files.size(p)>32)throw bad("unrecognized marker");
        return Files.readString(p);
    }
    private static void safeRootEntries(Path root) throws IOException {
        type(root.resolve("config.yml"),false);
        type(root.resolve("data"),true);
        type(root.resolve(KEY),false);
        type(root.resolve(JOURNAL),true);
        type(root.resolve(LEGACY_MIGRATION),false);
    }
    public static Path runtime(Path pluginRoot) throws IOException {
        Path root=root(pluginRoot), data=root.resolve("data");
        safeRootEntries(root);
        if(!present(data)||!READY.equals(state(data.resolve(MARKER)))||
            present(root.resolve(KEY))||present(root.resolve(JOURNAL))||present(root.resolve(LEGACY_MIGRATION)))
            throw bad("migration or initialization required; stop server and run the release tool");
        key(data.resolve(KEY));
        type(data.resolve(JOURNAL),true);
        type(data.resolve("migrations"),true);
        return data;
    }
    static byte[] readRuntimeKey(Path pluginRoot) throws IOException {
        Path file=runtime(pluginRoot).resolve(KEY);
        byte[] out=new byte[32];
        try(var input=FileChannel.open(file,StandardOpenOption.READ,NOFOLLOW_LINKS)){
            var bytes=ByteBuffer.wrap(out);
            while(bytes.hasRemaining())if(input.read(bytes)<0)throw bad("short canonical fusion key; restore backup");
            if(input.read(ByteBuffer.allocate(1))!=-1)throw bad("long canonical fusion key; restore backup");
            return out;
        }catch(IOException denied){java.util.Arrays.fill(out,(byte)0);throw denied;}
    }
    private interface Change { void apply(Path p)throws IOException; }
    private static void exclusive(Path pluginRoot,Change action)throws IOException{
        Path root=root(pluginRoot), path=root.resolve(".layout-owner.lock");
        type(path,false);
        try(var lockFile=FileChannel.open(path,StandardOpenOption.CREATE,WRITE,NOFOLLOW_LINKS);
            var lock=lockFile.tryLock()){
            if(lock==null)throw bad("another offline migration is running");
            action.apply(root);
        }catch(java.nio.channels.OverlappingFileLockException concurrent){throw bad("another offline migration is running");}
    }
    static void execute(Path pluginRoot,boolean newInstall) throws IOException {
        exclusive(pluginRoot,root->executeLocked(root,newInstall));
    }
    private static void executeLocked(Path pluginRoot,boolean newInstall) throws IOException {
        Path root=root(pluginRoot),data=root.resolve("data");
        safeRootEntries(root);
        Path oldKey=root.resolve(KEY),newKey=data.resolve(KEY),oldJournal=root.resolve(JOURNAL),newJournal=data.resolve(JOURNAL),
            oldMigration=root.resolve(LEGACY_MIGRATION), newMigration=data.resolve("migrations").resolve("directory-migration-105.json"),
            flag=data.resolve(MARKER);
        if(present(data)){type(data.resolve("migrations"),true); type(newKey,false);type(newJournal,true);type(newMigration,false);}
        String existing=present(data)?state(flag):"";
        if(READY.equals(existing)){runtime(root);return;}
        if(OLD.equals(existing)&&!newInstall)existing="";
        if(!existing.isEmpty()&&!(newInstall?INIT:MIGRATE).equals(existing))throw bad("pending/unknown operation; use original command");
        if(newInstall){
            if(present(root.resolve("config.yml"))||present(oldKey)||present(oldJournal)||present(oldMigration)
                ||present(root.resolve("legacy-ground-pilot"))||present(newJournal)||present(newMigration)
                ||(existing.isEmpty()&&present(newKey)))throw bad("not an untouched install; restore or migrate existing state");
            dirs(data);
            if(existing.isEmpty())marker(flag,INIT);
            if(!present(newKey)){
                var raw=new byte[32];new SecureRandom().nextBytes(raw);
                var posix=Files.getFileStore(data).supportsFileAttributeView("posix");
                FileAttribute<?>[] attrs=posix?new FileAttribute<?>[]{PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------"))}:new FileAttribute<?>[0];
                Path pending=Files.createTempFile(data,".key-init-", ".pending",attrs);
                try {
                    try(var c=FileChannel.open(pending,WRITE)){
                        var bb=ByteBuffer.wrap(raw);while(bb.hasRemaining())c.write(bb);c.force(true);
                    }
                    if(present(newKey))throw bad("unexpected canonical key after initialization");
                    Files.move(pending,newKey,ATOMIC_MOVE);
                }finally{
                    java.util.Arrays.fill(raw,(byte)0);
                    Files.deleteIfExists(pending);
                }
            }
        }else{
            // Preflight all conflicts before moving the opaque key or any journal.
            if(present(oldKey)&&present(newKey)||present(oldJournal)&&present(newJournal)||present(oldMigration)&&present(newMigration))
                throw bad("old and new data both present; preserve both and inspect before retry");
            if(existing.isEmpty()&&(!present(oldKey)||present(newKey)||present(newJournal)||present(newMigration)))
                throw bad("original root key required and canonical targets must be unused");
            key(present(oldKey)?oldKey:newKey); tree(oldJournal); tree(newJournal);
            dirs(data);
            if(existing.isEmpty())marker(flag,MIGRATE);
            if(present(oldKey))Files.move(oldKey,newKey,ATOMIC_MOVE);
            if(present(oldJournal))Files.move(oldJournal,newJournal,ATOMIC_MOVE);
            if(present(oldMigration)){
                dirs(newMigration.getParent());
                Files.move(oldMigration,newMigration,ATOMIC_MOVE);
            }
        }
        key(newKey);
        marker(flag,READY);
        runtime(root);
    }
    static void rollback(Path pluginRoot)throws IOException{
        exclusive(pluginRoot,root->{
            safeRootEntries(root);
            var data=root.resolve("data");var flag=data.resolve(MARKER);
            String oldState=state(flag);
            var keyFrom=data.resolve(KEY);var keyTo=root.resolve(KEY);
            var journalFrom=data.resolve(JOURNAL);var journalTo=root.resolve(JOURNAL);
            var auditFrom=data.resolve("migrations/directory-migration-105.json");var auditTo=root.resolve(LEGACY_MIGRATION);
            type(data.resolve("migrations"),true);type(auditFrom,false);type(journalFrom,true);type(keyFrom,false);
            if(OLD.equals(oldState)){
                key(keyTo);
                if(present(keyFrom)||present(journalFrom)||present(auditFrom))throw bad("unexpected canonical data after rollback");
                return;
            }
            if(!READY.equals(oldState)&&!ROLLBACK.equals(oldState))throw bad("not a ready layout");
            if(present(keyFrom)&&present(keyTo)||present(journalFrom)&&present(journalTo)||present(auditFrom)&&present(auditTo))
                throw bad("old and canonical state both present; preserve both");
            key(present(keyFrom)?keyFrom:keyTo); tree(journalFrom); tree(journalTo);
            if(READY.equals(oldState)){
                runtime(root);
                marker(flag,ROLLBACK);
            }
            if(present(keyFrom))Files.move(keyFrom,keyTo,ATOMIC_MOVE);
            if(present(journalFrom))Files.move(journalFrom,journalTo,ATOMIC_MOVE);
            if(present(auditFrom))Files.move(auditFrom,auditTo,ATOMIC_MOVE);
            marker(flag,OLD);
        });
    }
    static void archivePilot(Path pluginRoot,Path archivePath)throws IOException{
        exclusive(pluginRoot,root->{
            runtime(root);
            Path archive=archivePath.toAbsolutePath().normalize();
            if(archive.equals(root)||archive.startsWith(root)||root.startsWith(archive))
                throw bad("archive must be outside the active plugin root and its ancestors");
            type(archive,true);
            if(!present(archive))throw bad("create the dedicated archive directory first");
            Path current=root.resolve("legacy-ground-pilot"), destination=archive.resolve("legacy-ground-pilot");
            type(current,true);type(destination,true);
            boolean src=present(current),dst=present(destination);
            if(src&&dst)throw bad("archive target already exists; no overwrite");
            if(!src) {
                if(dst)tree(destination);
                return;
            }
            tree(current);
            if(!Files.getFileStore(root).equals(Files.getFileStore(archive)))throw bad("pilot archive must be on the same filesystem");
            Files.move(current,destination,ATOMIC_MOVE);
        });
    }
    public static void main(String[] args) throws Exception{
        if(args.length==3&&"archive-pilot".equals(args[0])){
            archivePilot(Path.of(args[1]),Path.of(args[2]));
            System.out.println("DOGBACKPACKS_PILOT_ARCHIVE_OK");
            return;
        }
        if(args.length!=2||!Set.of("init","migrate","verify","rollback").contains(args[0]))
            throw bad("usage: java -cp <release.jar> " + ReleaseDataLayout.class.getName()+" init|migrate|verify|rollback <stopped plugin root>");
        Path p=Path.of(args[1]);
        if("verify".equals(args[0]))runtime(p); else if("rollback".equals(args[0]))rollback(p); else execute(p,"init".equals(args[0]));
        System.out.println("DOGBACKPACKS_DATA_LAYOUT_OK");
    }
}
