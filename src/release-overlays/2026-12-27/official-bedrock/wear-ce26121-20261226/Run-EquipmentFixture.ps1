param([Parameter(Mandatory)][string]$Root)
$ErrorActionPreference='Stop'
$r='D:\project\PaperGeyserSurvival';$c='D:\project\CE-audit-b1357-261201';$vendor="$c\craft-engine-paper-plugin-26.12.1.jar"
if(!(Get-FileHash -LiteralPath $vendor).Hash.StartsWith('3E222F')){throw 'not exact official CE'}
$lib=(Get-ChildItem -LiteralPath "$r\libraries" -Recurse -File -Filter '*.jar'|? Name -Match '^(gson-|fastutil-|joml-|slf4j-api-|lz4-java-|snakeyaml)')| Group-Object {($_.Name -split '-\d')[0]} | % {($_.Group|Sort-Object Name -Descending|Select-Object -First 1).FullName}
$input="$Root\equipment-test-input.zip";$vanilla="$r\plugins\CraftEngine\cache\vanilla_resource_pack\26.3\client.jar";
$cp="$vendor;$($lib -join ';')"
Set-Location -LiteralPath $Root
& 'D:\Java\25\bin\java.exe' '-Djava.awt.headless=true' -Xverify:all -cp $cp "$Root\EquipmentRouteFixture.java" $input $vanilla $Root | Tee-Object -FilePath "$Root\ce-native-equipment-fixture.log"
exit $LASTEXITCODE
