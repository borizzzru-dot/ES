param(
    [Parameter(Mandatory)]
    [string]$Ffmpeg,
    [string]$Voice = 'Microsoft Zira Desktop'
)

$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Speech
$assets = Join-Path $PSScriptRoot '../app/src/main/assets'
$output = Join-Path $assets 'speech'
$scratch = Join-Path $PSScriptRoot '../.local/speech'
[void][System.IO.Directory]::CreateDirectory($output)
[void][System.IO.Directory]::CreateDirectory($scratch)
$format = [System.Speech.AudioFormat.SpeechAudioFormatInfo]::new(
    16000, [System.Speech.AudioFormat.AudioBitsPerSample]::Sixteen,
    [System.Speech.AudioFormat.AudioChannel]::Mono)
$speaker = New-Object System.Speech.Synthesis.SpeechSynthesizer
$speaker.SelectVoice($Voice)
$speaker.Rate = -2
$counts = @{}
$packs = @{}
$index = [System.Collections.Generic.List[string]]::new()
$wave = Join-Path $scratch 'clip.wav'
$ogg = Join-Path $scratch 'clip.ogg'

function Add-Clip($text, $id, $pack) {
    $speaker.SetOutputToWaveFile($wave, $format)
    $speaker.Speak($text)
    $speaker.SetOutputToNull()
    & $Ffmpeg -nostdin -hide_banner -loglevel error -y -i $wave -c:a libopus -b:a 18k -vbr constrained -application voip $ogg
    if ($LASTEXITCODE -ne 0) { throw "ffmpeg failed for $id" }
    $bytes = [System.IO.File]::ReadAllBytes($ogg)
    $stream = $packs[$pack]
    $index.Add("$id|$pack|$($stream.Position)|$($bytes.Length)")
    $stream.Write($bytes, 0, $bytes.Length)
}

try {
    foreach ($line in (Get-Content -Encoding UTF8 -LiteralPath (Join-Path $assets 'course.txt'))) {
        if ($line.StartsWith('#') -or [string]::IsNullOrWhiteSpace($line)) { continue }
        $fields = $line.Split('|')
        $grade = $fields[0]
        $counts[$grade] = [int]$counts[$grade] + 1
        $id = "g${grade}_$($counts[$grade])"
        $part = if ($counts[$grade] -le 4) { 1 } else { 2 }
        $pack = "grade$grade-$part"
        if (!$packs.ContainsKey($pack)) {
            $packs[$pack] = [System.IO.File]::Create((Join-Path $output "$pack.pack"))
        }
        $wordNumber = 0
        foreach ($entry in $fields[3].Split(';')) {
            $wordNumber++
            Add-Clip ($entry.Trim().Split('~')[0]) "${id}_$wordNumber" $pack
        }
        Add-Clip ($fields[4]) "${id}_phrase" $pack
    }
    [System.IO.File]::WriteAllLines((Join-Path $output 'clips.txt'), $index)
}
finally {
    $speaker.Dispose()
    foreach ($stream in $packs.Values) { $stream.Dispose() }
}
