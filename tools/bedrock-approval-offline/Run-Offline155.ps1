param(
 [Parameter(Mandatory=$true)][string]$Jdk,
 [Parameter(Mandatory=$true)][string]$AsmClasspath,
 [Parameter(Mandatory=$true)][string]$PaperRuntimeClasspath,
 [Parameter(Mandatory=$true)][string]$ExactGeyser,
 [Parameter(Mandatory=$true)][string]$ExactPaper,
 [Parameter(Mandatory=$true)][string]$ExactFusion,
 [Parameter(Mandatory=$true)][string]$DifferentOlderPaper,
 [Parameter(Mandatory=$true)][string]$CeExtension,
 [Parameter(Mandatory=$true)][string]$CeData,
 [Parameter(Mandatory=$true)][string]$CommonPack,
 [Parameter(Mandatory=$true)][string]$OutputDir
)
$ErrorActionPreference='Stop'
$java=Join-Path (Resolve-Path -LiteralPath $Jdk).Path 'bin/java'
$javac=Join-Path (Resolve-Path -LiteralPath $Jdk).Path 'bin/javac'
$version=& $javac -version
if($LASTEXITCODE -or $version -notmatch '^javac 25\.') {throw 'Expected JDK 25'}
if(Test-Path -LiteralPath $OutputDir){throw 'Use a new output directory'}
$root=(New-Item -ItemType Directory -Path $OutputDir).FullName
$targets=@($ExactGeyser,$ExactPaper,$ExactFusion,$DifferentOlderPaper,$CeExtension,$CeData,$CommonPack)|ForEach-Object{(Resolve-Path -LiteralPath $_).Path}
$g,$p,$f,$older,$ce,$data,$common=$targets
$src=Join-Path $PSScriptRoot 'src';$classes=Join-Path $root 'classes';$tools=Join-Path $root 'tools';$tests=Join-Path $root 'tests';$working=Join-Path $root 'offline-fixtures'
New-Item -ItemType Directory -Path $classes,$tools,$tests|Out-Null
$output=Join-Path $root 'Geyser-882E-ApprovedABI155-OFFLINE.jar'
$sep=[IO.Path]::PathSeparator
& $javac --release 25 -encoding UTF-8 -cp "$g$sep$PaperRuntimeClasspath" -d $classes (Join-Path $src 'ApprovedBedrock155.java')
if($LASTEXITCODE){throw 'Adapter compilation failed'}
& $javac --release 25 -encoding UTF-8 -cp $AsmClasspath -d $tools (Join-Path $src 'PatchApproval155.java')
if($LASTEXITCODE){throw 'Builder compilation failed'}
& $java -Xverify:all -cp "$tools$sep$AsmClasspath" PatchApproval155 $g $p $f $classes $output
if($LASTEXITCODE){throw 'Migration/binary proof failed'}
& $javac --release 25 -encoding UTF-8 -cp "$output$sep$PaperRuntimeClasspath" -d $tests (Join-Path $src 'ApprovedBedrock155Checks.java') (Join-Path $src 'CheckApproved155.java')
if($LASTEXITCODE){throw 'Test tooling compilation failed'}
& $java -Xverify:all -cp "$tests$sep$output$sep$PaperRuntimeClasspath" org.geysermc.geyser.session.ApprovedBedrock155Checks $output $p $f $older $ce $data $common $working
if($LASTEXITCODE){throw 'Fixture failures'}
# Generate these values only for detached fixtures from exact validated builder inputs.
# Do not generate or replace any production/operator approval automatically.
$gHash=(Get-FileHash -Algorithm SHA256 -LiteralPath $output).Hash
$pHash=(Get-FileHash -Algorithm SHA256 -LiteralPath $p).Hash
$fHash=(Get-FileHash -Algorithm SHA256 -LiteralPath $f).Hash
$ceHash='A71C63E0465365AB952E9F6710C4D105C69BA80EB67DF3FCC16E8877662E4939'
$dataHash='658FF5E82C4ED74758F72C3A063FA10FAB2B790227AC7EE44C8E069C901C1451'
$commonHash='027D585FCF679B20088F82B3DF7D219722ACB849681E9E9A41F147E3C100245B'
$rows=@("geyser\x09$output\x09$gHash","paper\x09$p\x09$pHash","fusion\x09$f\x09$fHash",
        "ceExtension\x09$ce\x09$ceHash","ceData\x09$data\x09$dataHash","common\x09$common\x09$commonHash")
$rows=@($rows|ForEach-Object{$_.Replace('\x09',[string][char]9)})
$manifest=Join-Path $working 'fixture-only-approval.tsv';$argFile=Join-Path $working 'checked-java.args'
[IO.File]::WriteAllLines($manifest,$rows,[Text.UTF8Encoding]::new($false))
& $java -Xverify:all -cp $tests CheckApproved155 --plan $manifest $argFile
if($LASTEXITCODE -or -not (Test-Path -LiteralPath $argFile)) {throw 'Trusted dry-run rejected valid fixture plan'}
if(@(Get-Content -LiteralPath $argFile).Count -ne 9){throw 'Expected exactly nine immutable options'}
& $java -Xverify:all "@$argFile" -cp "$tests$sep$output$sep$PaperRuntimeClasspath" org.geysermc.geyser.session.ApprovedBedrock155Checks --vm $output $p $f
if($LASTEXITCODE){throw 'Actual immutable argfile parse or CodeSource proof failed'}
function Expect-Rejection($File,[string[]]$Lines){
 $bad=Join-Path $working "$File.tsv"
 $badOutput=Join-Path $working "$File.args"
 [IO.File]::WriteAllLines($bad,$Lines,[Text.UTF8Encoding]::new($false))
 & $java -Xverify:all -cp $tests CheckApproved155 --plan $bad $badOutput
 if($LASTEXITCODE -eq 0 -or (Test-Path -LiteralPath $badOutput)){throw "Invalid approval plan was emitted: $File"}
}
$unapproved=Join-Path $working 'approved-geyser-note.jar'
$bad=($rows.Clone());$bad[0]=$bad[0].Replace($output,$unapproved);Expect-Rejection 'unapproved-archive' $bad
Expect-Rejection 'duplicate-role' ($rows+@($rows[1]))
$dup=($rows.Clone());$dup[1]="paper"+[char]9+$output+[char]9+$gHash;Expect-Rejection 'duplicate-path' $dup
$fixed=($rows.Clone());$fixed[5]=$fixed[5].Replace($commonHash,$dataHash);Expect-Rejection 'wrong-fixed-approval' $fixed
$badPath=($rows.Clone());$badPath[1]=$badPath[1].Replace($p,'relative.jar');Expect-Rejection 'relative-path' $badPath
Write-Output 'PRELAUNCH_NEGATIVES_DENIED checks=5'
Get-FileHash -Algorithm SHA256 -LiteralPath $output
exit 0
