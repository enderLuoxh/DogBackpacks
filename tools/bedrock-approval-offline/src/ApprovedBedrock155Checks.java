package org.geysermc.geyser.session;

import java.io.*;
import java.lang.management.ManagementFactory;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;

final class ApprovedBedrock155Checks {
    static int checks;
    static Path ceInput,dataInput,commonInput;
    static void check(boolean value,String message){if(!value)throw new AssertionError(message);checks++;}
    static void reject(Throwing operation,String label)throws Exception {
        try{operation.run();}catch(IllegalArgumentException|IOException expected){check(true,label);return;}
        throw new AssertionError("Accepted "+label);
    }
    interface Throwing {void run()throws Exception;}
    // This unrelated fixture-only type is not loaded, consumed or referenced by the plugin.
    static final class UnrelatedLabel { static final String TAG="reviewed-note"; }

    static void actualCodeSources(Path g,Path p,Path f,ApprovedBedrock155.Context c)throws Exception {
        var compilerParent=ApprovedBedrock155Checks.class.getClassLoader();
        try(var paper=new URLClassLoader(new java.net.URL[]{p.toUri().toURL()},compilerParent);
            var fusion=new URLClassLoader(new java.net.URL[]{f.toUri().toURL()},compilerParent)){
            var livePaper=Class.forName(ApprovedBedrock155.PAPER_MAIN,false,paper);
            var liveFusion=Class.forName(ApprovedBedrock155.FUSION_MAIN,false,fusion);
            var ownedPaper=ApprovedBedrock155.source(livePaper);
            var ownedFusion=ApprovedBedrock155.source(liveFusion);
            check(Files.isSameFile(ApprovedBedrock155.source(BedrockRelease149.class),g),"actual Geyser guard class loaded from approved candidate");
            check(livePaper.getClassLoader()==paper&&ApprovedBedrock155.gate("paper",c.inputs(),ownedPaper,c.members()),
                "actual Paper entry class CodeSource is approved");
            check(liveFusion.getClassLoader()==fusion&&ApprovedBedrock155.gate("fusion",c.inputs(),ownedFusion,c.members()),
                "actual Fusion extension entry class CodeSource is approved");
        }
    }

    public static void main(String[] args)throws Exception {
        if(args.length==4&&args[0].equals("--vm")){
            var g=Path.of(args[1]);var p=Path.of(args[2]);var f=Path.of(args[3]);
            var immutable=ManagementFactory.getRuntimeMXBean().getInputArguments();
            for(var role:ApprovedBedrock155.ROLES)System.setProperty(ApprovedBedrock155.APPROVAL+role,"0".repeat(64));
            System.setProperty(BedrockRelease149.PREFIX+"paper","ignored-runtime-value");
            var c=ApprovedBedrock155.inspect(immutable,ApprovedBedrock155.coreSource());
            check(c!=null,"valid actual launcher parameters not replaced by dynamic JVM properties");
            check(ApprovedBedrock155.matchesFixedPaths(c.inputs()),"immutable CE and Common paths match the validated argfile");
            System.setProperty(MergedBedrockPack146.PATH,p.toString());
            check(!ApprovedBedrock155.matchesFixedPaths(c.inputs()),"runtime alias cannot substitute a different fixed path");
            actualCodeSources(g,p,f,c);
            System.out.println("BEDROCK_APPROVAL_VM_CODE_SOURCE checks="+checks);
            return;
        }
        var g=Path.of(args[0]);var p=Path.of(args[1]);var f=Path.of(args[2]);var oldPaper=Path.of(args[3]);
        var ce=Path.of(args[4]);var data=Path.of(args[5]);var common=Path.of(args[6]);
        var workspace=Files.createDirectory(Path.of(args[7]));
        ceInput=ce;dataInput=data;commonInput=common;
        var agreed=boot(g,p,f);
        var original=ApprovedBedrock155.inspect(agreed,g);
        check(original!=null,"approved repack with exact Geyser protocol implementations");
        check(original.members().values().stream().mapToInt(Map::size).sum()==33,"all named implementation witnesses");
        check(ApprovedBedrock155.gate("paper",original.inputs(),p,original.members()),"approved original Paper matches compatibility");
        check(ApprovedBedrock155.gate("fusion",original.inputs(),f,original.members()),"approved original Fusion matches compatibility");
        var alias=workspace.resolve("different-location-copy.jar");Files.copy(p,alias);
        check(!ApprovedBedrock155.gate("paper",original.inputs(),alias,original.members()),"declared path and loaded jar must match");
        var duplicate=new ArrayList<>(agreed);
        duplicate.add("-D"+ApprovedBedrock155.APPROVAL+"paper="+sha(p));
        reject(()->ApprovedBedrock155.inspect(duplicate,g),"duplicate launcher approval");
        var omitted=agreed.stream().filter(s->!s.startsWith("-D"+ApprovedBedrock155.APPROVAL+"paper=")).toList();
        System.setProperty(ApprovedBedrock155.APPROVAL+"paper",sha(p));
        reject(()->ApprovedBedrock155.inspect(omitted,g),"mutable property cannot provide missing operator approval");
        reject(()->ApprovedBedrock155.Inputs.read(ManagementFactory.getRuntimeMXBean().getInputArguments()),
            "process-local mutable value cannot add immutable startup argument");

        var reviewedPaper=derive(p,workspace.resolve("approved-paper-unrelated.jar"),null,true);
        var approvedPaperBoot=boot(g,reviewedPaper,f);
        var approvedPaper=ApprovedBedrock155.inspect(approvedPaperBoot,g);
        check(approvedPaper!=null&&ApprovedBedrock155.gate("paper",approvedPaper.inputs(),reviewedPaper,approvedPaper.members()),
            "operator-reviewed unrelated valid class/metadata delta needs only Paper approval; Geyser JAR unchanged");
        check(ApprovedBedrock155.gate("fusion",approvedPaper.inputs(),f,approvedPaper.members()),"same Fusion remains active");
        var oldPaperApproval=alter(approvedPaperBoot,ApprovedBedrock155.APPROVAL+"paper",sha(p));
        var stale=ApprovedBedrock155.inspect(oldPaperApproval,g);
        check(stale!=null&&!ApprovedBedrock155.gate("paper",stale.inputs(),reviewedPaper,stale.members()),
            "unapproved same delta denied with stale approval");

        var reviewedFusion=derive(f,workspace.resolve("approved-fusion-unrelated.jar"),null,true);
        var approvedFusionBoot=boot(g,p,reviewedFusion);
        var approvedFusion=ApprovedBedrock155.inspect(approvedFusionBoot,g);
        check(approvedFusion!=null&&ApprovedBedrock155.gate("fusion",approvedFusion.inputs(),reviewedFusion,approvedFusion.members()),
            "independently approved Fusion unrelated delta needs no rebuild of Paper or Geyser");
        check(ApprovedBedrock155.gate("paper",approvedFusion.inputs(),p,approvedFusion.members()),"same Paper remains active");
        var oldFusionApproval=alter(approvedFusionBoot,ApprovedBedrock155.APPROVAL+"fusion",sha(f));
        var staleFusion=ApprovedBedrock155.inspect(oldFusionApproval,g);
        check(staleFusion!=null&&!ApprovedBedrock155.gate("fusion",staleFusion.inputs(),reviewedFusion,staleFusion.members()),
            "unauthorized Fusion delta denied");

        var reviewedGeyser=derive(g,workspace.resolve("approved-geyser-note.jar"),null,false);
        var approvedGeyser=ApprovedBedrock155.inspect(boot(reviewedGeyser,p,f),reviewedGeyser);
        check(approvedGeyser!=null&&ApprovedBedrock155.gate("paper",approvedGeyser.inputs(),p,approvedGeyser.members())
             &&ApprovedBedrock155.gate("fusion",approvedGeyser.inputs(),f,approvedGeyser.members()),
            "Geyser-only approved metadata delta needs no edits to either peer");
        check(ApprovedBedrock155.inspect(agreed,reviewedGeyser)==null,"unauthorized Geyser metadata mutation denied");
        check(ApprovedBedrock155.inspect(alter(boot(reviewedGeyser,p,f),BedrockRelease149.PREFIX+"geyser",g.toString()),reviewedGeyser)==null,"even approved Geyser must be loaded from its declared file");

        var old=ApprovedBedrock155.inspect(boot(g,oldPaper,f),g);
        check(old!=null&&!ApprovedBedrock155.gate("paper",old.inputs(),oldPaper,old.members()),
            "operator-approved real older Paper still fails changed required implementation class");
        var incomplete=derive(f,workspace.resolve("missing-fusion-carrier.jar"),
            "cn/bigblackdog/backpacks/proof/NativeFused141$CurrentCarrier.class",false);
        var fBad=ApprovedBedrock155.inspect(boot(g,p,incomplete),g);
        check(fBad!=null&&!ApprovedBedrock155.gate("fusion",fBad.inputs(),incomplete,fBad.members()),
            "operator-approved archive still fails if required Fusion carrier class is missing");
        var noAck=derive(g,workspace.resolve("missing-geyser-ack.jar"),
            "org/geysermc/geyser/network/bedrock/UpstreamPacketHandler.class",false);
        check(ApprovedBedrock155.inspect(boot(noAck,p,f),noAck)==null,"approved Geyser missing ACK implementation still fails");

        System.setProperty(BedrockRelease149.PREFIX+"ceExtension",ce.toString());
        System.setProperty(BedrockRelease149.PREFIX+"ceData",data.toString());
        check(BedrockRelease149.exact("ceExtension","A71C63E0465365AB952E9F6710C4D105C69BA80EB67DF3FCC16E8877662E4939")
            &&BedrockRelease149.exact("ceData","658FF5E82C4ED74758F72C3A063FA10FAB2B790227AC7EE44C8E069C901C1451"),
            "real compatibility adapter routes CraftEngine extension/data to unchanged exact validation");
        check(BedrockRelease149.exactAt(common.toString(),"027D585FCF679B20088F82B3DF7D219722ACB849681E9E9A41F147E3C100245B"),
            "actual merged Common pack whole digest required");
        System.setProperty(BedrockRelease149.PREFIX+"ceData",common.toString());
        check(!BedrockRelease149.exact("ceData","658FF5E82C4ED74758F72C3A063FA10FAB2B790227AC7EE44C8E069C901C1451")
            &&!BedrockRelease149.exactAt(data.toString(),"027D585FCF679B20088F82B3DF7D219722ACB849681E9E9A41F147E3C100245B"),
            "interchanged CraftEngine data and pack cannot pass");
        check(!BedrockRelease149.passPins(),"default OFF stays OFF");
        System.setProperty(BedrockRelease149.FLAG,"true");
        System.setProperty(WearNative138.HIDE,"true");
        check(!BedrockRelease149.passPins(),"conflicting old cosmetic hide flag still fails closed");
        System.out.println("BEDROCK_APPROVAL_OFFLINE checks="+checks);
    }

    static List<String> alter(List<String> boot,String key,String value) {
        var prefix="-D"+key+"=";
        return boot.stream().map(s->s.startsWith(prefix)?prefix+value:s).toList();
    }
    static List<String> boot(Path g,Path p,Path f)throws Exception {
        return List.of("-D"+ApprovedBedrock155.APPROVAL+"geyser="+sha(g),
            "-D"+ApprovedBedrock155.APPROVAL+"paper="+sha(p),"-D"+ApprovedBedrock155.APPROVAL+"fusion="+sha(f),
            "-D"+BedrockRelease149.PREFIX+"geyser="+g,"-D"+BedrockRelease149.PREFIX+"paper="+p,"-D"+BedrockRelease149.PREFIX+"fusion="+f,
            "-D"+BedrockRelease149.PREFIX+"ceExtension="+ceInput,"-D"+BedrockRelease149.PREFIX+"ceData="+dataInput,
            "-D"+MergedBedrockPack146.PATH+"="+commonInput);
    }
    static Path derive(Path input,Path output,String remove,boolean addUnrelatedClass)throws Exception {
        try(var in=new ZipFile(input.toFile());var out=new ZipOutputStream(Files.newOutputStream(output,StandardOpenOption.CREATE_NEW))){
            boolean found=false;
            for(var e:in.stream().toList()){
                if(e.getName().equals(remove)){found=true;continue;}
                out.putNextEntry(new ZipEntry(e.getName()));try(var data=in.getInputStream(e)){data.transferTo(out);}out.closeEntry();
            }
            if(remove!=null&&!found)throw new AssertionError("Fixture remove member missing");
            out.putNextEntry(new ZipEntry("META-INF/reviewed-compile-note.txt"));
            out.write("reviewed unrelated text".getBytes(StandardCharsets.US_ASCII));out.closeEntry();
            if(addUnrelatedClass){
                var entry=UnrelatedLabel.class.getName().replace('.','/')+".class";
                out.putNextEntry(new ZipEntry(entry));try(var stream=UnrelatedLabel.class.getResourceAsStream("/"+entry)){stream.transferTo(out);}
                out.closeEntry();
            }
        }
        return output;
    }
    static String sha(Path path)throws Exception {
        var d=MessageDigest.getInstance("SHA-256");
        try(var in=Files.newInputStream(path)){
            var buffer=new byte[16384];
            for(int n;(n=in.read(buffer))>=0;)d.update(buffer,0,n);
        }
        return HexFormat.of().formatHex(d.digest());
    }
}
