param(
    [Parameter(Mandatory)]
    [string]$Ffmpeg,
    [string]$Voice = 'Microsoft Zira Desktop',
    [string]$RussianVoice = 'Microsoft Irina Desktop'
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

function Add-Clip($text, $id, $pack, $clipVoice) {
    $speaker.SelectVoice($clipVoice)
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
        $part = [Math]::Ceiling($counts[$grade] / 2)
        $pack = "grade$grade-$part"
        if (!$packs.ContainsKey($pack)) {
            $packs[$pack] = [System.IO.File]::Create((Join-Path $output "$pack.pack"))
        }
        $wordNumber = 0
        foreach ($entry in $fields[3].Split(';')) {
            $wordNumber++
            $pair = $entry.Trim().Split('~')
            Add-Clip $pair[0] "${id}_$wordNumber" $pack $Voice
            Add-Clip $pair[1] "${id}_${wordNumber}_ru" $pack $RussianVoice
        }
        Add-Clip $fields[4] "${id}_phrase" $pack $Voice
        Add-Clip $fields[5] "${id}_phrase_ru" $pack $RussianVoice
    }
    $packs['alphabet'] = [System.IO.File]::Create((Join-Path $output 'alphabet.pack'))
    $names = @('ay','bee','see','dee','ee','eff','gee','aitch','eye','jay','kay','ell','em','en','oh','pee','cue','are','ess','tee','you','vee','double you','ex','why','zee')
    for ($i = 0; $i -lt $names.Count; $i++) {
        $letter = [char]([int][char]'a' + $i)
        Add-Clip $names[$i] "letter_$letter" 'alphabet' $Voice
    }
    [System.IO.File]::WriteAllText((Join-Path $output 'clips.txt'), ($index -join "`n") + "`n")
}
finally {
    $speaker.Dispose()
    foreach ($stream in $packs.Values) { $stream.Dispose() }
}
