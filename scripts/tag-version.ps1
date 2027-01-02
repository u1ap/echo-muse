[CmdletBinding(SupportsShouldProcess = $true)]
param(
    [Parameter(Position = 0)]
    [string]$Tag,

    [string]$Commit = 'HEAD',

    [string[]]$Note = @(),

    [switch]$Push,

    [switch]$NoFetch
)

$ErrorActionPreference = 'Stop'
$repoRoot = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '..')).Path

function Invoke-Git {
    param([Parameter(Mandatory = $true)][string[]]$Args)
    $output = & git -C $repoRoot @Args 2>&1
    if ($LASTEXITCODE -ne 0) {
        throw ("git " + ($Args -join ' ') + " failed:`n" + ($output -join "`n"))
    }
    return @($output)
}

function ConvertTo-VersionTuple {
    param([Parameter(Mandatory = $true)][string]$VersionTag)
    if ($VersionTag -notmatch '^v(\d+)\.(\d+)\.(\d+)$') {
        throw "Invalid tag format '$VersionTag'. Specify a SemVer tag such as v0.2.0."
    }
    $major = [int]$Matches[1]
    $minor = [int]$Matches[2]
    $patch = [int]$Matches[3]
    foreach ($part in @($major, $minor, $patch)) {
        if ($part -lt 0 -or $part -gt 99) {
            throw "Each SemVer segment must be between 0 and 99 so versionCode stays monotonic: $VersionTag"
        }
    }
    if (($major * 10000 + $minor * 100 + $patch) -lt 1) {
        throw "Version must be at least v0.0.1: $VersionTag"
    }
    return @($major, $minor, $patch)
}

function Compare-VersionTuple {
    param([int[]]$Left, [int[]]$Right)
    for ($i = 0; $i -lt 3; $i++) {
        if ($Left[$i] -ne $Right[$i]) {
            return $Left[$i].CompareTo($Right[$i])
        }
    }
    return 0
}

$dirty = @(Invoke-Git @('status', '--porcelain'))
if ($dirty.Count -gt 0) {
    throw ("Working tree is not clean. Commit or revert changes before tagging:`n" + ($dirty -join "`n"))
}

if (-not $NoFetch) {
    Invoke-Git @('fetch', 'origin', 'main', '--tags') | Out-Null
}

$targetSha = (Invoke-Git @('rev-parse', '--verify', "$Commit^{commit}") | Select-Object -First 1).Trim()

& git -C $repoRoot merge-base --is-ancestor $targetSha origin/main 2>$null
if ($LASTEXITCODE -ne 0) {
    throw "Target commit $targetSha is not on origin/main. Merge the changes into main before creating a version tag."
}

$gradleContent = (Invoke-Git @('show', "${targetSha}:app/build.gradle.kts")) -join "`n"
$versionMatches = [regex]::Matches($gradleContent, '(?m)^val\s+appVersion\s*=\s*"([^"]+)"\s*$')
if ($versionMatches.Count -ne 1) {
    throw "Could not uniquely locate 'val appVersion = `"X.Y.Z`"' in ${targetSha}:app/build.gradle.kts."
}
$appVersion = $versionMatches[0].Groups[1].Value
$expectedTag = "v$appVersion"
$targetTuple = ConvertTo-VersionTuple -VersionTag $expectedTag

if ($Tag) {
    $requestedTuple = ConvertTo-VersionTuple -VersionTag $Tag.Trim()
    if ((Compare-VersionTuple -Left $requestedTuple -Right $targetTuple) -ne 0) {
        throw "Requested tag '$Tag' does not match appVersion '$appVersion' ($expectedTag) in ${targetSha}:app/build.gradle.kts."
    }
}
$resolvedTag = $expectedTag

& git -C $repoRoot rev-parse -q --verify "refs/tags/$resolvedTag" *> $null
if ($LASTEXITCODE -eq 0) {
    throw "Tag '$resolvedTag' already exists locally."
}

if (-not $NoFetch) {
    $remoteTag = @(Invoke-Git @('ls-remote', '--tags', 'origin', "refs/tags/$resolvedTag"))
    if ($remoteTag.Count -gt 0) {
        throw "Tag '$resolvedTag' already exists on origin."
    }
}

$existingTags = @(Invoke-Git @('tag', '-l', 'v*')) | Where-Object { $_ -match '^v\d+\.\d+\.\d+$' }
$highestTag = $null
$highestTuple = $null
foreach ($existing in $existingTags) {
    if ($existing -notmatch '^v(\d+)\.(\d+)\.(\d+)$') { continue }
    $tuple = @([int]$Matches[1], [int]$Matches[2], [int]$Matches[3])
    if ($null -eq $highestTuple -or (Compare-VersionTuple -Left $tuple -Right $highestTuple) -gt 0) {
        $highestTag = $existing
        $highestTuple = $tuple
    }
}
if ($null -ne $highestTuple -and (Compare-VersionTuple -Left $targetTuple -Right $highestTuple) -le 0) {
    throw "New tag '$resolvedTag' must be greater than existing latest tag '$highestTag'."
}

$noteUrls = New-Object System.Collections.Generic.List[string]
foreach ($item in $Note) {
    if ([string]::IsNullOrWhiteSpace($item)) { continue }
    $value = $item.Trim()
    if ($value -match '^[a-z0-9]+(?:-[a-z0-9]+)*$') {
        $url = "https://echo-muse.dev/notes/$value"
    } elseif ($value -match '^https://echo-muse\.dev/(?:en/)?notes/([a-z0-9]+(?:-[a-z0-9]+)*)$') {
        $url = "https://echo-muse.dev/notes/$($Matches[1])"
    } else {
        throw "Invalid -Note value '$value'. Specify a note ID (e.g. custom-wake-word) or https://echo-muse.dev/notes/<id>."
    }
    if (-not $noteUrls.Contains($url)) {
        $noteUrls.Add($url)
    }
}

$messageLines = New-Object System.Collections.Generic.List[string]
$messageLines.Add("Echo Muse $resolvedTag")
if ($noteUrls.Count -gt 0) {
    $messageLines.Add("")
    $messageLines.Add("Dev Notes:")
    foreach ($url in $noteUrls) {
        $messageLines.Add("- $url")
    }
}
$tagMessage = ($messageLines -join "`n") + "`n"

if ($PSCmdlet.ShouldProcess("$targetSha", "Create annotated tag $resolvedTag")) {
    $tempFile = Join-Path ([System.IO.Path]::GetTempPath()) ("echo-muse-tag-" + [System.Guid]::NewGuid().ToString('N') + ".txt")
    try {
        [System.IO.File]::WriteAllText($tempFile, $tagMessage, [System.Text.UTF8Encoding]::new($false))
        Invoke-Git @('tag', '-a', $resolvedTag, $targetSha, '-F', $tempFile) | Out-Null
        Write-Host "Created annotated tag $resolvedTag at $targetSha"
    } finally {
        if (Test-Path -LiteralPath $tempFile) {
            Remove-Item -LiteralPath $tempFile -Force
        }
    }
}

if ($Push) {
    if ($PSCmdlet.ShouldProcess("origin", "Push tag $resolvedTag")) {
        Invoke-Git @('-c', 'push.followTags=false', 'push', 'origin', "refs/tags/$resolvedTag") | Out-Null
        Write-Host "Pushed tag $resolvedTag to origin"
    }
}
