param(
    [Parameter(Mandatory)][string]$JavaHome,
    [Parameter(Mandatory)][string]$GeyserBaseJar,
    [Parameter(Mandatory)][string]$GeyserRuntimeClasspath,
    [Parameter(Mandatory)][string]$AsmClasspath,
    [Parameter(Mandatory)][string]$PatchedPaperJar,
    [Parameter(Mandatory)][string]$PaperRuntimeClasspath,
    [Parameter(Mandatory)][string]$PaperCandidateJar,
    [Parameter(Mandatory)][string]$FusionCandidateJar,
    [Parameter(Mandatory)][string]$OldPaperJar,
    [Parameter(Mandatory)][string]$OldFusionJar,
    [Parameter(Mandatory)][string]$CeExtensionJar,
    [Parameter(Mandatory)][string]$CeData,
    [Parameter(Mandatory)][string]$CommonPack,
    [Parameter(Mandatory)][string]$Output
)
$ErrorActionPreference='Stop'
$repo=Split-Path -Parent $PSScriptRoot
$out=[IO.Path]::GetFullPath($Output)
if(Test-Path -LiteralPath $out){throw 'Use a fresh offline verification output directory'}
function Exact([string]$source,[string]$hash){
    $path=(Resolve-Path -LiteralPath $source).Path
    if((Get-FileHash -Algorithm SHA256 -LiteralPath $path).Hash -ne $hash){throw "Unexpected offline input: $source"}
    return $path
}
$base=Exact $GeyserBaseJar 'E8868D588B05ACDA489F94A64369FEF93D1C88C9A61BDA9DCE6E7AB90BBEB62D'
$paper=Exact $PaperCandidateJar 'F04A0C556B17B7BE84889870590EDD700D1B8DE1432EE4BB665F226BCE8438DD'
$paperRuntime=Exact $PatchedPaperJar '8F7A7E5BCF7C0554866B8786AA91255355F4E2F51C7B37DFB04C28A4B6488DE8'
$fusion=Exact $FusionCandidateJar 'F7BA139C1A0977D27070A377CD498DA08D1CE3221D68F5C425256A88759CFDE9'
$oldPaper=Exact $OldPaperJar '551C944E68471263CC1F96385E280BB84215882BF347270D51914CEE45C87310'
$oldFusion=Exact $OldFusionJar '632C5F5E61D80E3945650A28421E91BC5BCACFF3442D8B7E9278BFFB73163FBA'
$ce=Exact $CeExtensionJar 'A71C63E0465365AB952E9F6710C4D105C69BA80EB67DF3FCC16E8877662E4939'
$ceData=Exact $CeData '658FF5E82C4ED74758F72C3A063FA10FAB2B790227AC7EE44C8E069C901C1451'
$common=Exact $CommonPack '027D585FCF679B20088F82B3DF7D219722ACB849681E9E9A41F147E3C100245B'
$inputs=@($paper,$fusion,$ce,$ceData,$common,$oldPaper,$oldFusion)
$paperCp="$paper;$paperRuntime;$PaperRuntimeClasspath"
if("$base;$paperCp;$GeyserRuntimeClasspath;$AsmClasspath;$out;$repo;"+($inputs-join ';') -match '[^\x20-\x7E]'){
    throw 'Use ASCII paths so Windows Java argument files resolve every dependency'
}
New-Item -ItemType Directory -Path "$out/helper","$out/tool","$out/paper-tests","$out/bridge-tests","$out/paper-fixture","$out/bridge-fixture","$out/candidate" -Force | Out-Null
function Invoke-Checked([string]$program,[string[]]$argv){
    $file=Join-Path $out 'java-args.txt'
    [IO.File]::WriteAllLines($file,[string[]]($argv|ForEach-Object {'"'+$_.Replace('\','/')+'"'}),[Text.UTF8Encoding]::new($false))
    & (Join-Path $JavaHome "bin/$program.exe") "@$file"
    if($LASTEXITCODE){throw "$program failed ($LASTEXITCODE)"}
}
function RunJava([string]$classpath,[string[]]$argv){
    Invoke-Checked java (@('-Xverify:all',"-Djava.io.tmpdir=$out",'-cp',$classpath)+$argv)
}
$prefix="$repo/src/bedrock/release149"
$helperPath='org/geysermc/geyser/translator/inventory/DogBackpacksCreativeSwap153'
$gcp="$base;$GeyserRuntimeClasspath;$AsmClasspath"
Invoke-Checked javac @('--release','21','-proc:none','-encoding','UTF-8','-cp',$gcp,'-d',"$out/helper","$prefix/src/core/$helperPath.java")
Invoke-Checked javac @('--release','21','-proc:none','-encoding','UTF-8','-cp',$gcp,'-d',"$out/tool","$prefix/tools/java/SealCreativeSwap153.java")
RunJava "$out/tool;$gcp" @('SealCreativeSwap153',$base,"$out/helper/$helperPath.class","$out/candidate")
$candidate=Join-Path $out 'candidate/Geyser-E886-CreativeSwap153-OFFLINE.jar'
Invoke-Checked javac @('--release','25','-proc:none','-encoding','UTF-8','-cp',$paperCp,'-d',"$out/paper-tests","$repo/src/test/paper/public-beta/PaperEquipment153.java")
Push-Location "$out/paper-fixture"
try {
    RunJava "$out/paper-tests;$paperCp" @('cn.bigblackdog.backpacks.integration.PaperEquipment153','emitFixture')
} finally {Pop-Location}
$emitted="--paper=$out/paper-fixture/paper-generated-bags.bin"
Invoke-Checked javac @('--release','25','-proc:none','-encoding','UTF-8','-cp',$gcp,'-d',"$out/bridge-tests","$repo/src/test/bedrock/IncomingEquipment153.java","$repo/src/test/bedrock/CreativeSwap153PairChecks.java")
$plain=@()
Push-Location "$out/bridge-fixture"
try {
    foreach($mode in @('base','fixed')){
        $artifact=if($mode -eq 'base'){$base}else{$candidate}
        $active="$out/bridge-tests;$artifact;$GeyserRuntimeClasspath;$AsmClasspath"
        RunJava "$active;$fusion;$paperCp" (@('CreativeSwap153PairChecks')+$inputs)
        $creative=@('IncomingEquipment153','--creative',$emitted)
        if($mode -eq 'fixed'){$creative+='--fixed'}
        RunJava $active $creative
        RunJava $active @('IncomingEquipment153',$emitted)
        $answer=@(RunJava $active @('IncomingEquipment153','--unrelated') | Where-Object {"$_" -like 'B1352_CREATIVE_UNRELATED_VANILLA_PASS *'})
        if($answer.Count -ne 1){throw 'Expected unrelated vanilla marker'}
        $answer
        $plain+=$answer[0]
    }
    if($plain.Count -ne 2 -or $plain[0] -ne $plain[1]){throw 'Unrelated Creative output changed'}
} finally {Pop-Location}
Get-FileHash -Algorithm SHA256 -LiteralPath $candidate
