Add-Type -AssemblyName System.Drawing
$bmp = New-Object System.Drawing.Bitmap 256,256
$g = [System.Drawing.Graphics]::FromImage($bmp)
$g.SmoothingMode = 'AntiAlias'
$g.Clear([System.Drawing.Color]::FromArgb(14,17,22))
$brush = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(76,194,255))
$g.FillEllipse($brush,48,48,160,160)
$cut = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(14,17,22))
$g.FillEllipse($cut,108,28,150,150)
$g.Dispose()

# Build a classic ICO (BMP DIB entries) so RC.EXE + bundler both accept it.
$out = 'C:\Users\bhavi\lunar-rs\src-tauri\icons\icon.ico'
$bw = New-Object System.IO.BinaryWriter([System.IO.File]::Create($out))
$bw.Write([uint16]0); $bw.Write([uint16]1); $bw.Write([uint16]1)          # reserved, type=icon, count
$bw.Write([byte]0); $bw.Write([byte]0); $bw.Write([uint16]0); $bw.Write([uint16]0)  # 0 => 256
$bw.Write([uint16]1); $bw.Write([uint16]32)                               # planes, bpp
$dataSize = 40 + 256*256*4 + 256*32                                        # header + XOR + AND mask
$bw.Write([uint32]$dataSize); $bw.Write([uint32]22)
$bw.Write([int]40); $bw.Write([int]256); $bw.Write([int]512)               # BITMAPINFOHEADER (2x height)
$bw.Write([uint16]1); $bw.Write([uint16]32); $bw.Write([uint32]0); $bw.Write([uint32]0)
for ($y = 255; $y -ge 0; $y--) {                                           # bottom-up BGRA
  for ($x = 0; $x -lt 256; $x++) {
    $c = $bmp.GetPixel($x,$y)
    $bw.Write([byte]$c.B); $bw.Write([byte]$c.G); $bw.Write([byte]$c.R); $bw.Write([byte]255)
  }
}
$bw.Write((New-Object byte[] (256*32)))                                    # AND mask (opaque)
$bw.Flush(); $bw.Close(); $bmp.Dispose()
Write-Host ("ico written: " + (Get-Item $out).Length + " bytes")