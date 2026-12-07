param(
  [string]$Circle = "Andhra Pradesh Circle"
)

$ErrorActionPreference = "Stop"
$repoRoot = Split-Path -Parent $PSScriptRoot
$tmpDir = Join-Path $env:TEMP "indiapost_mis_extract"
New-Item -ItemType Directory -Force -Path $tmpDir | Out-Null

$ua = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/126.0 Safari/537.36"

$reports = @(
  @{ id = "product_wise_ac"; title = "Product Wise A/C Report (Opened)"; page = "CBSTrans3.aspx"; mode = "ACO" },
  @{ id = "product_wise_ac_closed"; title = "Product Wise A/C Report (Closed)"; page = "CBSTrans3.aspx"; mode = "ACC" },
  @{ id = "product_wise_ac_net"; title = "Product Wise A/C Report (Net)"; page = "CBSTrans3.aspx"; mode = "NET" }
)

function Get-Hidden([string]$html) {
  $map = @{}
  foreach ($m in [regex]::Matches($html, '<input[^>]+type="hidden"[^>]*>', 'IgnoreCase')) {
    $tag = $m.Value
    $nm = [regex]::Match($tag, 'name="([^"]+)"').Groups[1].Value
    $vl = [regex]::Match($tag, 'value="([^"]*)"').Groups[1].Value
    if ($nm -and $nm -ne '__EVENTTARGET' -and $nm -ne '__EVENTARGUMENT') {
      $map[$nm] = [System.Net.WebUtility]::HtmlDecode($vl)
    }
  }
  return $map
}

function Parse-Table([string]$html, $rep, [string]$circle) {
  $updatedUpto = ""
  $mUpto = [regex]::Match($html, 'id="ContentPlaceHolder1_Label2"[^>]*>(.*?)</span>', 'Singleline')
  if ($mUpto.Success) {
    $updatedUpto = ($mUpto.Groups[1].Value -replace '<[^>]+>', '' -replace 'Data Updated upto:\s*', '').Trim()
  }
  $reportHeader = $rep.title
  $mHdr = [regex]::Match($html, 'id="ContentPlaceHolder1_Label1"[^>]*>(.*?)</span>', 'Singleline')
  if ($mHdr.Success) {
    $reportHeader = ($mHdr.Groups[1].Value -replace '<[^>]+>', '').Trim()
  }

  $tblMatch = [regex]::Match($html, '<table[^>]*(?:id="example"|id="example1"|class="table[^"]*")[^>]*>.*?</table>', 'Singleline')
  $headers = @()
  $rows = @()
  if ($tblMatch.Success) {
    $tHtml = $tblMatch.Value
    $thead = [regex]::Match($tHtml, '<thead>(.*?)</thead>', 'Singleline')
    if ($thead.Success) {
      foreach ($th in [regex]::Matches($thead.Groups[1].Value, '<th[^>]*>(.*?)</th>', 'Singleline')) {
        $txt = [System.Net.WebUtility]::HtmlDecode(($th.Groups[1].Value -replace '<[^>]+>', ' ')).Trim()
        if ($txt) { $headers += $txt }
      }
    }
    $bodyHtml = [regex]::Replace($tHtml, '<thead>.*?</thead>', '', 'Singleline')
    $bodyHtml = [regex]::Replace($bodyHtml, '<tfoot>.*?</tfoot>', '', 'Singleline')
    foreach ($tr in [regex]::Matches($bodyHtml, '<tr[^>]*>(.*?)</tr>', 'Singleline')) {
      $cells = @()
      foreach ($td in [regex]::Matches($tr.Groups[1].Value, '<td[^>]*>(.*?)</td>', 'Singleline')) {
        $cells += [System.Net.WebUtility]::HtmlDecode(($td.Groups[1].Value -replace '<[^>]+>', ' ')).Trim()
      }
      if ($cells.Count -gt 0 -and ($cells | Where-Object { $_ -ne '' }).Count -gt 0) {
        $rows += ,$cells
      }
    }
  }

  return @{
    reportId = $rep.id
    reportTitle = $rep.title
    circle = $circle
    region = "Select Region"
    mode = if ($rep.mode) { $rep.mode } else { "DEFAULT" }
    dataUpdatedUpto = $updatedUpto
    reportHeader = $reportHeader
    headers = $headers
    rows = $rows
    extractedAtIso = (Get-Date).ToUniversalTime().ToString("o")
  }
}

$dataDir = Join-Path $repoRoot "data"
$histDir = Join-Path $dataDir "history"
New-Item -ItemType Directory -Force -Path $histDir | Out-Null
$latestPath = Join-Path $dataDir "latest.json"

$existingById = @{}
if (Test-Path $latestPath) {
  try {
    $prev = [System.IO.File]::ReadAllText($latestPath) | ConvertFrom-Json
    foreach ($r in $prev.misReports) {
      $existingById[$r.reportId] = $r
    }
  } catch {}
}

$extracted = @()
foreach ($rep in $reports) {
  try {
    $url = "https://mis.cept.gov.in/CBS/$($rep.page)"
    $cookies = Join-Path $tmpDir "$($rep.id)_cookies.txt"
    $p1 = Join-Path $tmpDir "$($rep.id)_p1.html"
    $p2 = Join-Path $tmpDir "$($rep.id)_p2.html"
    $postFile = Join-Path $tmpDir "$($rep.id)_post.txt"
    Remove-Item $p1,$p2 -ErrorAction SilentlyContinue

    curl.exe -fsSL --retry 2 --retry-delay 2 --max-time 30 -A $ua -c $cookies $url -o $p1
    if ($LASTEXITCODE -ne 0 -or -not (Test-Path $p1)) {
      throw "GET failed (curl exit $LASTEXITCODE)"
    }
    $h1Html = [System.IO.File]::ReadAllText($p1)
    $hidden = Get-Hidden $h1Html

    $dateMatch = [regex]::Match($h1Html, 'Data Updated upto:\s*(\d{2})/(\d{2})/(\d{4})')
    $dateStr = if ($dateMatch.Success) {
      "$($dateMatch.Groups[1].Value)-$($dateMatch.Groups[2].Value)-$($dateMatch.Groups[3].Value)"
    } else {
      (Get-Date).AddDays(-1).ToString("dd-MM-yyyy")
    }

    $pairs = @()
    foreach ($k in $hidden.Keys) {
      $pairs += ([Uri]::EscapeDataString($k) + "=" + [Uri]::EscapeDataString($hidden[$k]))
    }
    $target = if ($rep.mode) { "ctl00`$ContentPlaceHolder1`$$($rep.mode)" } else { "ctl00`$ContentPlaceHolder1`$ctl00" }
    $pairs += ("__EVENTTARGET=" + [Uri]::EscapeDataString($target))
    $pairs += "__EVENTARGUMENT="
    $pairs += ("ctl00%24ContentPlaceHolder1%24CircleDropDown=" + [Uri]::EscapeDataString($Circle))
    $pairs += ("ctl00%24ContentPlaceHolder1%24RegionDropDown=" + [Uri]::EscapeDataString("Select Region"))
    $pairs += ("ctl00%24ContentPlaceHolder1%24DivisionDropDown=" + [Uri]::EscapeDataString("Select Division"))
    $pairs += ("ctl00%24ContentPlaceHolder1%24SubDivisionDropDown=" + [Uri]::EscapeDataString("Select SubDivision"))
    $pairs += ("ctl00%24ContentPlaceHolder1%24startDate=" + $dateStr)
    $pairs += ("ctl00%24ContentPlaceHolder1%24endDate=" + $dateStr)
    if ($rep.mode) {
      $pairs += ("ctl00%24ContentPlaceHolder1%24Group1=" + $rep.mode)
    }
    [System.IO.File]::WriteAllText($postFile, ($pairs -join "&"))

    curl.exe -fsSL --retry 1 --retry-delay 2 --max-time 60 -A $ua -b $cookies -c $cookies -X POST -H "Content-Type: application/x-www-form-urlencoded" --data-binary "@$postFile" $url -o $p2
    if ($LASTEXITCODE -ne 0 -or -not (Test-Path $p2)) {
      throw "POST failed (curl exit $LASTEXITCODE)"
    }
    $resHtml = [System.IO.File]::ReadAllText($p2)
    $parsed = Parse-Table $resHtml $rep $Circle
    $extracted += $parsed
    Write-Output "Extracted $($rep.title): $($parsed.rows.Count) rows (upto $($parsed.dataUpdatedUpto))"
  } catch {
    Write-Warning "Failed $($rep.title): $_"
    if ($existingById.ContainsKey($rep.id)) {
      $extracted += $existingById[$rep.id]
    }
  }
}

$bundle = @{
  generatedAtIso = (Get-Date).ToString("o")
  circle = $Circle
  misReports = $extracted
  tdIncentive = $null
  pliRpli = $null
}

$json = $bundle | ConvertTo-Json -Depth 8
[System.IO.File]::WriteAllText($latestPath, $json)
$todayFile = Join-Path $histDir ((Get-Date).ToString("yyyy-MM-dd") + ".json")
[System.IO.File]::WriteAllText($todayFile, $json)
Write-Output "Saved data/latest.json ($($extracted.Count) reports) and data/history/$((Get-Date).ToString('yyyy-MM-dd')).json"
