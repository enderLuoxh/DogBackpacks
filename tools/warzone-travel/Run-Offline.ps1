param(
 [Parameter(Mandatory=$true)][string]$Jdk,
 [Parameter(Mandatory=$true)][string]$DogWarzone,
 [Parameter(Mandatory=$true)][string]$PaperRuntimeClasspath,
 [Parameter(Mandatory=$true)][string]$AsmClasspath,
 [Parameter(Mandatory=$true)][string[]]$DogBackpacks,
 [Parameter(Mandatory=$true)][string]$OutputDir
)
$ErrorActionPreference='Stop'
if (Test-Path -LiteralPath $OutputDir) { throw "Output directory already exists" }
$Jdk=(Resolve-Path -LiteralPath $Jdk).Path
$DogWarzone=(Resolve-Path -LiteralPath $DogWarzone).Path
$java=Join-Path $Jdk 'bin\java.exe'
$javac=Join-Path $Jdk 'bin\javac.exe'
$version=& $javac -version
if($LASTEXITCODE -or $version -notmatch '^javac 25\.') { throw "Expected JDK 25" }
$DogBackpacks=@($DogBackpacks|ForEach-Object{(Resolve-Path -LiteralPath $_).Path})
$dirs=New-Item -ItemType Directory -Path $OutputDir
$root=$dirs.FullName
$classes=Join-Path $root 'classes'; $tools=Join-Path $root 'tools'
$tests=Join-Path $root 'tests'; $work=Join-Path $root 'fixture-only'
New-Item -ItemType Directory -Path $classes,$tools,$tests,$work|Out-Null
$src=Join-Path $PSScriptRoot 'src'
$artifact=Join-Path $root '[战域系统]DogWarzone-travel-offline.jar'
& $javac --release 25 -encoding UTF-8 -cp $PaperRuntimeClasspath -d $classes (Join-Path $src 'BackpackTravel.java')
if($LASTEXITCODE){throw "Adapter compilation failed"}
& $javac --release 25 -encoding UTF-8 -cp $AsmClasspath -d $tools (Join-Path $src 'PatchWarzoneTravel.java')
if($LASTEXITCODE){throw "Builder compilation failed"}
& $java -Xverify:all -cp "$tools;$AsmClasspath" PatchWarzoneTravel $DogWarzone $classes $artifact
if($LASTEXITCODE){throw "Exact patch verification failed"}
& $javac --release 25 -encoding UTF-8 -cp "$artifact;$($DogBackpacks[0]);$PaperRuntimeClasspath" -d $tests (Join-Path $src 'BackpackTravelChecks.java')
if($LASTEXITCODE){throw "Fixture compilation failed"}
Push-Location -LiteralPath $work
try {
 foreach($bag in $DogBackpacks) {
  & $java -Xverify:all -cp "$tests;$artifact;$bag;$PaperRuntimeClasspath" cn.dogserver.warzone.compat.BackpackTravelChecks
  if($LASTEXITCODE){throw "Projection test failed for $bag"}
 }
} finally {Pop-Location}
Get-FileHash -Algorithm SHA256 -LiteralPath $artifact
