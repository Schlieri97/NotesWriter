param(
    [Parameter(Mandatory = $true)][ValidateSet('ocr', 'pdf')][string]$Mode,
    [Parameter(Mandatory = $true)][string]$InputFile,
    [string]$OutputPrefix,
    [int]$FirstPage = 1,
    [int]$PageCount = 1
)

$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
Add-Type -AssemblyName System.Runtime.WindowsRuntime
$operationAsTask = [System.WindowsRuntimeSystemExtensions].GetMethods() |
    Where-Object { $_.Name -eq 'AsTask' -and $_.IsGenericMethod -and $_.GetParameters().Length -eq 1 -and
        $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' } |
    Select-Object -First 1

function Wait-Operation($Operation, [type]$ResultType) {
    $task = $operationAsTask.MakeGenericMethod($ResultType).Invoke($null, @($Operation))
    $task.Wait()
    return $task.Result
}

function Read-Words($Stream) {
    $ocrType = [Windows.Media.Ocr.OcrEngine, Windows.Foundation, ContentType = WindowsRuntime]
    $decoderType = [Windows.Graphics.Imaging.BitmapDecoder, Windows.Foundation, ContentType = WindowsRuntime]
    $bitmapType = [Windows.Graphics.Imaging.SoftwareBitmap, Windows.Foundation, ContentType = WindowsRuntime]
    $resultType = [Windows.Media.Ocr.OcrResult, Windows.Foundation, ContentType = WindowsRuntime]
    $pixelFormat = [Windows.Graphics.Imaging.BitmapPixelFormat, Windows.Foundation, ContentType = WindowsRuntime]
    $alphaMode = [Windows.Graphics.Imaging.BitmapAlphaMode, Windows.Foundation, ContentType = WindowsRuntime]
    $engine = $ocrType::TryCreateFromUserProfileLanguages()
    if ($null -eq $engine) {
        $language = $ocrType::AvailableRecognizerLanguages | Select-Object -First 1
        if ($null -ne $language) { $engine = $ocrType::TryCreateFromLanguage($language) }
    }
    if ($null -eq $engine) { throw 'No Windows OCR language is installed.' }
    $decoder = Wait-Operation ($decoderType::CreateAsync($Stream)) $decoderType
    $bitmap = Wait-Operation ($decoder.GetSoftwareBitmapAsync($pixelFormat::Bgra8, $alphaMode::Ignore)) $bitmapType
    try {
        $result = Wait-Operation ($engine.RecognizeAsync($bitmap)) $resultType
        $lineNumber = 0
        foreach ($line in $result.Lines) {
            foreach ($word in $line.Words) {
                $rect = $word.BoundingRect
                $encoded = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($word.Text))
                '{0} {1} {2} {3} {4} {5}' -f $lineNumber, [int]$rect.X, [int]$rect.Y,
                    [int]$rect.Width, [int]$rect.Height, $encoded
            }
            $lineNumber++
        }
    } finally { $bitmap.Dispose() }
}

function Export-PdfPages($Stream) {
    $pdfType = [Windows.Data.Pdf.PdfDocument, Windows.Data.Pdf, ContentType = WindowsRuntime]
    $renderType = [Windows.Data.Pdf.PdfPageRenderOptions, Windows.Data.Pdf, ContentType = WindowsRuntime]
    $memoryStreamType = [Windows.Storage.Streams.InMemoryRandomAccessStream, Windows.Storage.Streams, ContentType = WindowsRuntime]
    $actionAsTask = [System.WindowsRuntimeSystemExtensions].GetMethods() |
        Where-Object { $_.Name -eq 'AsTask' -and !$_.IsGenericMethod -and $_.GetParameters().Length -eq 1 -and
            $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncAction' } |
        Select-Object -First 1
    $document = Wait-Operation ($pdfType::LoadFromStreamAsync($Stream)) $pdfType
    $lastPage = [Math]::Min([int]$document.PageCount, $FirstPage + $PageCount - 1)
    for ($number = $FirstPage; $number -le $lastPage; $number++) {
        $page = $document.GetPage($number - 1)
        $pageStream = $memoryStreamType::new()
        try {
            $options = $renderType::new()
            $options.DestinationHeight = 1740
            $width = [Math]::Round(1740 * $page.Size.Width / $page.Size.Height)
            if ($width -lt 600 -or $width -gt 3000) { throw 'Unsupported PDF page dimensions.' }
            $options.DestinationWidth = [uint32]$width
            $action = $page.RenderToStreamAsync($pageStream, $options)
            $task = $actionAsTask.Invoke($null, @($action))
            $task.Wait()
            $pageStream.Seek(0)
            $reader = [System.IO.WindowsRuntimeStreamExtensions]::AsStreamForRead($pageStream)
            try {
                $output = [IO.File]::Create("$OutputPrefix$number")
                try { $reader.CopyTo($output) } finally { $output.Dispose() }
            } finally { $reader.Dispose() }
        } finally {
            $pageStream.Dispose()
            $page.Dispose()
        }
    }
}

$inputStream = [IO.File]::OpenRead($InputFile)
try {
    $stream = [System.IO.WindowsRuntimeStreamExtensions]::AsRandomAccessStream($inputStream)
    if ($Mode -eq 'ocr') { Read-Words $stream }
    else { Export-PdfPages $stream }
} finally {
    $inputStream.Dispose()
}
