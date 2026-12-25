param(
 [Parameter(Mandatory)][string]$JavaHome,
 [Parameter(Mandatory)][string]$LauncherMeta,
 [Parameter(Mandatory)][string]$Output
)
$ErrorActionPreference='Stop'
$p=Split-Path -Parent $PSScriptRoot
$j=Join-Path $JavaHome 'bin'
$m=(Resolve-Path -LiteralPath $LauncherMeta).ProviderPath
$Output=[IO.Path]::GetFullPath($Output)
if(Test-Path -LiteralPath $Output){throw 'Choose a fresh output directory outside all launched profiles'}
$test=(Get-ChildItem -LiteralPath "$p\src\client-view\src\test" -Filter '*.java' -Recurse).FullName
$sources=Get-ChildItem -LiteralPath "$p\src\client-view\src\main\java" -Filter '*.java' -Recurse | Select-Object -ExpandProperty FullName
New-Item -ItemType Directory -Path "$Output\fixture" -Force|Out-Null
$builds=@{}
foreach($v in @('26.3','26.4')){
    $classes=New-Item -ItemType Directory -Path "$Output\$v\classes" -Force
    $tests=New-Item -ItemType Directory -Path "$Output\$v\tests" -Force
    $base="$m\versions\$v-0.20.1\$v-0.20.1"; $mc="$base.jar"
    $version=Get-Content -LiteralPath "$base.json" -Raw|ConvertFrom-Json
    $libs=($version.libraries|ForEach-Object {
        $part=$_.downloads.artifact.path
        if(!$part){$coord=$_.name.Split(':');$part=$coord[0].Replace('.','/')+'/'+$coord[1]+'/'+$coord[2]+'/'+$coord[1]+'-'+$coord[2]+'.jar'}
        $path=Join-Path "$m\libraries" $part
        if(Test-Path -LiteralPath $path){$path}
    })-join ';'
    & "$j\javac.exe" --release 25 -proc:none -encoding UTF-8 -cp "$mc;$libs" -d $classes.FullName @sources
    if($LASTEXITCODE){throw "client source $v"}
    & "$j\javac.exe" --release 25 -proc:none -encoding UTF-8 -cp "$($classes.FullName);$mc;$libs" -d $tests.FullName $test
    if($LASTEXITCODE){throw "test source $v"}
    Push-Location "$Output\fixture"
    try{
        & "$j\java.exe" "-Djava.io.tmpdir=$Output" -Xverify:all -cp "$($tests.FullName);$($classes.FullName);$mc;$libs" cn.bigblackdog.backpacks.view.OwnWornViewChecks
        if($LASTEXITCODE){throw "test runtime $v"}
    }finally{Pop-Location}
    $builds[$v]=$classes.FullName
}
$lhs=$builds['26.3'];$rhs=$builds['26.4']
$lhsPrefix=$lhs.Length+1
$all=Get-ChildItem -LiteralPath $lhs -File -Recurse
foreach($class in $all){
    $other=Join-Path $rhs ($class.FullName.Substring($lhsPrefix))
    if((Get-FileHash -LiteralPath $class.FullName).Hash -ne (Get-FileHash -LiteralPath $other).Hash){
        throw 'Compiled bridge differs between game versions; do not distribute a unified archive'
    }
}
$archive="$Output\DogBackpacks-Java-View-1.0.0-26.3-26.4.jar"
& "$j\jar.exe" --create --date '2026-01-01T00:00:00Z' --file $archive -C $lhs . -C "$p\src\client-view\src\main\resources" .
if($LASTEXITCODE){throw 'archive'}
Get-FileHash -LiteralPath $archive