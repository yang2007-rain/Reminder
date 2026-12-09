Add-Type -AssemblyName System.Drawing
$ErrorActionPreference = 'Stop'

# 与 res/drawable/ic_launcher_foreground.xml 对应的几何定义（108 单位画布）
function Draw-Mark {
    param([System.Drawing.Graphics]$g, [double]$s)

    $ink = [System.Drawing.Color]::FromArgb(255, 26, 26, 28)
    $pen = [System.Drawing.Pen]::new($ink, [single](6.5 * $s))

    # 竖笔
    $g.DrawLine($pen, [single](40 * $s), [single](34.75 * $s), [single](40 * $s), [single](70 * $s))

    # 上半圆碗
    $path = [System.Drawing.Drawing2D.GraphicsPath]::new()
    $path.AddLine([single](40 * $s), [single](38 * $s), [single](56 * $s), [single](38 * $s))
    $path.AddArc([single](48 * $s), [single](38 * $s), [single](16 * $s), [single](16 * $s), [single]-90, [single]180)
    $path.AddLine([single](56 * $s), [single](54 * $s), [single](40 * $s), [single](54 * $s))
    $g.DrawPath($pen, $path)

    # 斜腿
    $g.DrawLine($pen, [single](57 * $s), [single](54 * $s), [single](66 * $s), [single](66.5 * $s))

    # 红色提醒点
    $dot = [System.Drawing.SolidBrush]::new([System.Drawing.Color]::FromArgb(255, 184, 67, 44))
    $g.FillEllipse($dot, [single]((70.5 - 2.2) * $s), [single]((43 - 2.2) * $s), [single](4.4 * $s), [single](4.4 * $s))

    $pen.Dispose(); $path.Dispose(); $dot.Dispose()
}

# 传统图标：把白色圆角底板 + 字标一起烘进位图
function Draw-Plate {
    param([System.Drawing.Graphics]$g, [int]$size)
    $r = 26 * ($size / 108.0)
    $brush = [System.Drawing.SolidBrush]::new([System.Drawing.Color]::FromArgb(255, 251, 251, 250))
    $path = [System.Drawing.Drawing2D.GraphicsPath]::new()
    $path.AddArc([single]0, [single]0, [single](2 * $r), [single](2 * $r), [single]180, [single]90)
    $path.AddArc([single]($size - 2 * $r), [single]0, [single](2 * $r), [single](2 * $r), [single]270, [single]90)
    $path.AddArc([single]($size - 2 * $r), [single]($size - 2 * $r), [single](2 * $r), [single](2 * $r), [single]0, [single]90)
    $path.AddArc([single]0, [single]($size - 2 * $r), [single](2 * $r), [single](2 * $r), [single]90, [single]90)
    $path.CloseFigure()
    $g.FillPath($brush, $path)
    $brush.Dispose(); $path.Dispose()
}

function New-Icon {
    param([int]$size, [string]$outPath)

    $bmp = [System.Drawing.Bitmap]::new($size, $size)
    $g = [System.Drawing.Graphics]::FromImage($bmp)
    $g.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::AntiAlias
    $g.Clear([System.Drawing.Color]::Transparent)
    Draw-Plate -g $g -size $size
    Draw-Mark -g $g -s ($size / 108.0)
    $g.Dispose()
    $bmp.Save($outPath, [System.Drawing.Imaging.ImageFormat]::Png)
    $bmp.Dispose()
}

$sizes = [ordered]@{ 'mdpi' = 48; 'hdpi' = 72; 'xhdpi' = 96; 'xxhdpi' = 144; 'xxxhdpi' = 192 }
foreach ($k in $sizes.Keys) {
    $dir = "D:\Reminder\app\src\main\res\mipmap-$k"
    New-Icon -size $sizes[$k] -outPath "$dir\ic_launcher.png"
    New-Icon -size $sizes[$k] -outPath "$dir\ic_launcher_round.png"
}
New-Icon -size 512 -outPath 'D:\Reminder\icon-512.png'
'icons regenerated'


