param([string]$ProjectRoot = (Split-Path -Parent $PSScriptRoot))

$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [Text.Encoding]::UTF8
$root = (Get-Item -LiteralPath $ProjectRoot).FullName
$workspace = Join-Path ([IO.Path]::GetTempPath()) ('file-manager-check-' + [Guid]::NewGuid().ToString('N'))
$null = New-Item -Path $workspace -ItemType Directory
try {
    $compiled = Join-Path $workspace 'classes'
    $null = New-Item -Path $compiled -ItemType Directory
    foreach ($name in 'source', 'denied', 'destination') {
        $null = New-Item -Path (Join-Path $workspace $name) -ItemType Directory
    }
    [IO.File]::WriteAllText((Join-Path $workspace 'source/check-copy.txt'), 'FileManager copy check')

    $managerFile = Join-Path $root 'src/main/java/FileManager.java'
    $operationsFile = Join-Path $root 'src/main/java/FileOps.java'
    $manager = [IO.File]::ReadAllText($managerFile).Replace("`r`n", "`n")
    $operations = [IO.File]::ReadAllText($operationsFile).Replace("`r`n", "`n")
    $chooser = @(
        '        DirectoryChooser chooser = new DirectoryChooser();'
        '        chooser.setTitle(title);'
        '        File selected = chooser.showDialog(stage);'
        '        return selected == null ? null : selected.toPath();'
    ) -join "`n"
    $temporary = '        Path temporary = Files.createTempFile(target.getParent(), ".file-manager-", ".part");'
    $transfer = 'input.transferTo(output);'
    if (!$manager.Contains($chooser) -or !$operations.Contains($temporary) -or !$operations.Contains($transfer)) {
        throw 'Исходники отличаются от версии, для которой написана проверка.'
    }

    $manager = $manager.Replace($chooser, '        return CopyChecks.chooseDirectory();')
    $operations = $operations.Replace($temporary, "        CopyChecks.checkDestination(target);`n$temporary")
    $operations = $operations.Replace($transfer, 'CopyChecks.write(input, output, target);')
    $encoding = [Text.UTF8Encoding]::new($false)
    $managerCopy = Join-Path $workspace 'FileManager.java'
    $operationsCopy = Join-Path $workspace 'FileOps.java'
    [IO.File]::WriteAllText($managerCopy, $manager, $encoding)
    [IO.File]::WriteAllText($operationsCopy, $operations, $encoding)

    $libraries = Join-Path $root 'build/install/file-manager/lib'
    $classpath = ((Get-ChildItem -LiteralPath $libraries -File -Filter '*.jar').FullName) -join ';'
    $checkSource = Join-Path $PSScriptRoot 'CopyChecks.java'
    Write-Output "Windows $([Environment]::OSVersion.Version); JDK: $(javac -version)"
    Write-Output "FileManager.java SHA-256: $((Get-FileHash -LiteralPath $managerFile).Hash)"
    Write-Output "FileOps.java SHA-256: $((Get-FileHash -LiteralPath $operationsFile).Hash)"
    & javac -encoding UTF-8 --release 16 -cp $classpath -d $compiled $managerCopy $operationsCopy $checkSource
    if ($LASTEXITCODE) { throw 'Проверка не скомпилировалась.' }

    Push-Location -LiteralPath $workspace
    try {
        & java '-Dfile.encoding=UTF-8' -cp "$compiled;$classpath" CopyChecks $workspace
        if ($LASTEXITCODE) { throw 'Контрольный запуск завершился с ошибкой.' }
    } finally {
        Pop-Location
    }
} finally {
    $item = Get-Item -LiteralPath $workspace
    $parent = (Get-Item -LiteralPath ([IO.Path]::GetTempPath())).FullName.TrimEnd('\')
    if ($item.Parent.FullName.TrimEnd('\') -eq $parent -and
        $item.Name.StartsWith('file-manager-check-') -and
        !$item.Attributes.HasFlag([IO.FileAttributes]::ReparsePoint)) {
        Remove-Item -LiteralPath $item.FullName -Recurse -Force
    }
}
