[CmdletBinding()]
param(
 [Parameter(Mandatory)][string]$JavaHome,
 [Parameter(Mandatory)][string]$PaperHome,
 [Parameter(Mandatory)][string]$Baseline,
 [Parameter(Mandatory)][string]$F04A,
 [Parameter(Mandatory)][string]$CraftEngine
)
$ErrorActionPreference='Stop'
$javac=Join-Path $JavaHome 'bin\javac.exe'; $java=Join-Path $JavaHome 'bin\java.exe'
$baseline= (Resolve-Path -LiteralPath $Baseline).Path
$f04a= (Resolve-Path -LiteralPath $F04A).Path
$paperHome=(Resolve-Path -LiteralPath $PaperHome).Path
$CraftEngine=(Resolve-Path -LiteralPath $CraftEngine).Path
function AssertHash($file,$expected){
 $actual=(Get-FileHash -Algorithm SHA256 -LiteralPath $file).Hash
 if($actual -cne $expected){throw "Hash mismatch: $file $actual"}
}
AssertHash $baseline '551C944E68471263CC1F96385E280BB84215882BF347270D51914CEE45C87310'
AssertHash $f04a 'F04A0C556B17B7BE84889870590EDD700D1B8DE1432EE4BB665F226BCE8438DD'
$paper=Join-Path $paperHome 'versions\26.3\paper-26.3.jar'
$bundle=Join-Path $paperHome 'paper.jar'
$asm="$paperHome\libraries\org\ow2\asm\asm\9.11.1\asm-9.11.1.jar;$paperHome\libraries\org\ow2\asm\asm-tree\9.11.1\asm-tree-9.11.1.jar"
AssertHash $bundle '2279E4E07120679C8847EEE24565B37494B8189B7FD9F33767A3757F2F041364'
AssertHash $paper '8F7A7E5BCF7C0554866B8786AA91255355F4E2F51C7B37DFB04C28A4B6488DE8'
AssertHash $CraftEngine 'DB19ED94236963FB367C2D134A6D5538AF2426943E3C3B54CFBEBC7CAA0D76C5'
AssertHash ($asm -split ';')[0] 'AE4E6E10D59D0A1500317764B21881AD883F8550E33C66E6142F7032C6FB566C'
AssertHash ($asm -split ';')[1] '2B15C3C1B288A9FAD3BB2CD6D988BA9521554914ED1F2A2029141FA3F483154A'
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip=[IO.Compression.ZipFile]::OpenRead($bundle)
try {
 $reader=[IO.StreamReader]::new($zip.GetEntry('META-INF/libraries.list').Open())
 try {$listed=$reader.ReadToEnd() -split "`n" } finally {$reader.Dispose()}
} finally {$zip.Dispose()}
$dependencies=@(foreach($line in $listed){if($line.Trim()){
 $parts=$line.Trim() -split "`t"; $lib=Join-Path "$paperHome\libraries" $parts[-1]
 AssertHash $lib ($parts[0].ToUpperInvariant()); $lib
}})
$paperCp="$paper;"+($dependencies -join ';')
$work=Join-Path ([IO.Path]::GetTempPath()) ('dbp-blast158-replay-'+[Guid]::NewGuid())
$null=New-Item -Path $work -ItemType Directory
function Run($exe,[string[]]$argv){
 & $exe @argv
 if($LASTEXITCODE -ne 0){throw "Command failed ($LASTEXITCODE): $exe"}
}
Push-Location -LiteralPath $work
try {
 Run $javac @('--release','25','-cp',"$baseline;$paperCp;$asm",'-d',$work,
         "$PSScriptRoot\SupportBlast157.java","$PSScriptRoot\PatchSupportBlast157.java")
 foreach($inputJar in @($baseline,$f04a)){
  if($inputJar -eq $baseline){$label='551C';$pin='E15511A6AF47D97738B5012354F81CF66563CA233FF9ECFF13426EAFA1E6B880'}
  else{$label='F04A';$pin='BEED06809261893A55AB11023A5FBB283D7CDEE32D823F5DC7758FA089692632'}
  $out=Join-Path $work "DogBackpacks-$label-SupportBlast158-STAGED-OFFLINE.jar"
  Run $java @('-Xverify:all','-cp',"$work;$asm",'PatchSupportBlast157',$baseline,$inputJar,$work,$out)
  AssertHash $out $pin
  Run $javac @('--release','25','-cp',"$out;$paperCp;$CraftEngine",'-d',$work,"$PSScriptRoot\SupportBlast157Checks.java")
  Run $java @('-Xverify:all',"-Djava.io.tmpdir=$work",'-cp',"$out;$work;$paperCp;$CraftEngine",
         'cn.bigblackdog.backpacks.integration.SupportBlast157Checks')
  Write-Output "BLAST158_PARITY label=$label sha256=$pin"
 }
} finally {Pop-Location}
Write-Output "No server started or modified; all writes in $work"
