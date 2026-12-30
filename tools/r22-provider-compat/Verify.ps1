[CmdletBinding()]
param([Parameter(Mandatory)][string]$CandidateJar,
      [Parameter(Mandatory)][string]$WarzoneJar,
      [Parameter(Mandatory)][string]$ResidenceJar,
      [Parameter(Mandatory)][string]$FixtureDir,
      [Parameter(Mandatory)][string]$JavaPack,
      [Parameter(Mandatory)][string]$WorkDir,
      [string]$PaperHome='D:\project\PaperGeyserSurvival',
      [string]$JavaHome='D:\Java\25')
$ErrorActionPreference='Stop'
$PSNativeCommandUseErrorActionPreference=$true
$paths=@($CandidateJar,$WarzoneJar,$ResidenceJar,$FixtureDir,$JavaPack) | ForEach-Object {(Resolve-Path -LiteralPath $_).Path}
$CandidateJar,$WarzoneJar,$ResidenceJar,$FixtureDir,$JavaPack=$paths
Add-Type -AssemblyName System.IO.Compression.FileSystem
$z=[IO.Compression.ZipFile]::OpenRead((Join-Path $PaperHome 'paper.jar'))
try{$r=[IO.StreamReader]::new($z.GetEntry('META-INF/libraries.list').Open())
    try{$listed=$r.ReadToEnd() -split [char]10}finally{$r.Dispose()}
}finally{$z.Dispose()}
$deps=@(foreach($line in $listed){if($line.Trim()){
 $columns=$line.Trim() -split [char]9
 $lib=Join-Path (Join-Path $PaperHome 'libraries') $columns[-1]
 if((Get-FileHash -LiteralPath $lib -Algorithm SHA256).Hash -ne $columns[0].ToUpperInvariant()){throw "Different Paper dependency: $lib"}
 $lib
}})
$cp=(@($CandidateJar,$WarzoneJar,$ResidenceJar)+$deps) -join ';'
$classes=Join-Path $WorkDir 'tests'
$fixture=Join-Path $WorkDir 'paper-integrity/server'
$null=New-Item -ItemType Directory -Path $classes,$fixture -Force
$j=Join-Path $JavaHome 'bin'
& "$j/javac.exe" --release 25 -proc:none -encoding UTF-8 -cp $cp -d $classes "$PSScriptRoot/ProtectionBindingChecks.java" "$PSScriptRoot/PaperIntegrityChecks.java"
& "$j/java.exe" -Xverify:all -cp "$classes;$cp" cn.bigblackdog.backpacks.integration.ProtectionBindingChecks
Push-Location -LiteralPath $fixture
try{
 & "$j/java.exe" -Xverify:all -cp "$classes;$cp" cn.bigblackdog.backpacks.integration.PaperIntegrityChecks $FixtureDir $JavaPack
}finally{Pop-Location}