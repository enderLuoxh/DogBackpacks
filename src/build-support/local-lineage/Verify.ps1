# Requires the pinned r11 compiler input and r12 pair from this checkout.
# Offline, synthetic items only. No server restart, game data, or player inputs.
$ErrorActionPreference='Stop'
$env:PATH="D:\Java\25\bin;"+$env:PATH
$repo=(Resolve-Path "$PSScriptRoot\..\..\..").Path
$code=$PSScriptRoot
$q="$repo\artifacts\v159-settings-stand-qa-20261225"
$s='D:\project\PaperGeyserSurvival'
$t="$q\r11"
$h="$q\r13-check-$(Get-Date -Format yyyyMMddHHmmssfff)"
$rr="$q\r12\Paper-r12.jar"
$g12="$q\r12\Geyser-r12.jar"
$seal="$repo\src\bedrock\release149\tools\java\SealPaper150Pair.java"
$paper=(Get-Item "$s\versions\26.3\paper-26.3.jar").FullName
$z=[IO.Compression.ZipFile]::OpenRead("$s\paper.jar")
try {
    $rd=[IO.StreamReader]::new($z.GetEntry('META-INF/libraries.list').Open())
    $libs=$rd.ReadToEnd().Trim().Split("`n")|ForEach-Object{"$s\libraries\"+$_.Trim().Split("`t")[-1]}
    $rd.Dispose()
} finally { $z.Dispose() }
$cp="$rr;$paper;"+($libs -join ';')
New-Item -ItemType Directory "$h\classes","$h\tests","$h\journal","$h\regression"|Out-Null
Push-Location $repo
try {
$engine=Get-Content "$t\source\BackpackEngine.java" -Raw -Encoding utf8
$engine=$engine.Replace('        List<Integer> changed = new ArrayList<>();',@"
        MenuJournal journal;
        try {
            journal=MenuJournal.begin(codec,before.get(session.heldSlot),after.get(session.heldSlot));
        } catch(RuntimeException|LinkageError ex) {
            String reason=ex.getMessage();
            if(reason==null||!java.util.Set.of(MenuJournal.CONFLICT,MenuJournal.PENDING,MenuJournal.UNVERIFIED).contains(reason))reason=MenuJournal.IO;
            return failed(session,Refusal.INVALID_ITEM,reason);
        }
        List<Integer> changed = new ArrayList<>();
"@).Replace('            return new Result(false, Refusal.WRITE_FAILED,',@"
            if(!journal.finish(false))return failed(session,Refusal.INVALID_ITEM,MenuJournal.PENDING);
            return new Result(false, Refusal.WRITE_FAILED,
"@).Replace('        session.revision = nextRevision;',@"
        // Never undo or replay a verified physical transfer when journal finalization fails.
        if(!journal.finish(true))System.err.println("DogBackpacks: inventory verified, journal pending review");
        session.revision = nextRevision;
"@)
Set-Content "$h\BackpackEngine.java" $engine -Encoding utf8
$fix=Get-Content "$t\Fix.java" -Raw -Encoding utf8
$fix=$fix.Replace('if(d==null)', 'if(d!=null && java.util.Set.of(MenuJournal.CONFLICT,MenuJournal.UNVERIFIED,MenuJournal.PENDING,MenuJournal.IO).contains(d))return d; if(d==null)')
Set-Content "$h\Fix.java" $fix -Encoding utf8
$cmp="src\build-support\local-independent\menu\Compare.java"
javac -proc:none -encoding UTF-8 -cp $cp -d "$h\classes" "$code\MenuJournal.java" "$h\BackpackEngine.java" "$h\Fix.java" "$code\PackJournal.java" $cmp $seal
if($LASTEXITCODE){throw 'compile failed'}
} finally { Pop-Location }
Push-Location $h
try {
    java -cp "classes;$cp" PackJournal $rr $g12
    if($LASTEXITCODE){throw 'merge failed'}
    $p="$h\Paper-r13-offline.jar"
    if((Get-FileHash $p).Hash -ne '9CB9E7D0A7A20B2A37E8D6952790D47685808A2DB08F66CD276C9919581FD1FB' -or
        (Get-FileHash "$h\Geyser-r13-offline.jar").Hash -ne '29EABA6DE96DED7065FA19009B535C93959FEFF05F6698BE89CACF209585E456'){throw 'archive mismatch'}
    $trial=$cp.Replace($rr,$p)
    javac -proc:none -encoding UTF-8 -cp $trial -d tests "$code\Conservation.java" "$code\Harness.java" "$code\Bench.java" "$repo\src\test\paper\public-beta\TrimPaper150Checks.java"
    if($LASTEXITCODE){throw 'test compile failed'}
    java -cp "tests;$trial" Harness tests
    if($LASTEXITCODE){throw 'stand harness failed'}
    foreach($mode in 'baseline','prepare','restart','appearance'){
        $actual=if($mode -eq 'baseline'){$cp}else{$trial}
        java -Xverify:all -Xmx800m -cp "tests;$actual" cn.bigblackdog.backpacks.integration.Conservation $mode journal 2>&1 | Tee-Object "$mode.log"
        if($LASTEXITCODE){throw "failed $mode"}
    }
    java -Xverify:all -Xmx850m '-Ddogbackpacks.offline.journal=regression' -cp "tests;$trial" cn.bigblackdog.backpacks.integration.TrimPaper150Checks independent 2>&1 | Tee-Object regression.log
    if($LASTEXITCODE){throw 'regression failed'}
    "Verified $h"
} finally { Pop-Location }
