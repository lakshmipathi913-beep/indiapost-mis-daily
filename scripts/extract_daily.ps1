param(
  [string]$Circle = "Andhra Pradesh Circle"
)

$ErrorActionPreference = "Stop"
$repoRoot = Split-Path -Parent $PSScriptRoot
$tmpDir = Join-Path $env:TEMP "indiapost_mis_extract"
New-Item -ItemType Directory -Force -Path $tmpDir | Out-Null

$reports = @(
  @{ id = "product_wise_ac"; title = "Product Wise A/C Report"; page = "CBSTrans3.aspx"; mode = "ACO" },
  @{ id = "txn_summary"; title = "Transaction Summary Report"; page = "CBSReports.aspx"; mode = $null },
  @{ id = "dbt"; title = "DBT Report"; page = "CBSTrans1.aspx"; mode = $null },
  @{ id = "apy_pmsby_pmjjy"; title = "APY / PMSBY / PMJJY Report"; page = "CBSTrans10.aspx"; mode = $null },
  @{ id = "ekyc"; title = "e-KYC Report"; page = "CBSTrans21.aspx"; mode = $null }
)

function Get-Hidden([string]$html) {
  $map = @{}
  foreach ($m in [regex]::Matches($html, '<input[^>]+type="hidden"[^>]*>', 'IgnoreCase')) {
    $tag = $m.Value
    $nm = [regex]::Match($tag, 'name="([^"]+)"').Groups[1].Value
    $vl = [regex]::Match($tag, 'value="([^"]*)"').Groups[1].Value
    if ($nm) { $map[$nm] = [System.Net.WebUtility]::HtmlDecode($vl) }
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

$extracted = @()
foreach ($rep in $reports) {
  try {
    $url = "https://mis.cept.gov.in/CBS/$($rep.page)"
    $cookies = Join-Path $tmpDir "$($rep.id)_cookies.txt"
    $p1 = Join-Path $tmpDir "$($rep.id)_p1.html"
    $p2 = Join-Path $tmpDir "$($rep.id)_p2.html"
    $postFile = Join-Path $tmpDir "$($rep.id)_post.txt"

    curl.exe -sL --max-time 30 -c $cookies $url -o $p1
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

    curl.exe -sL --max-time 45 -b $cookies -c $cookies -X POST -H "Content-Type: application/x-www-form-urlencoded" --data-binary "@$postFile" $url -o $p2
    $resHtml = [System.IO.File]::ReadAllText($p2)
    $parsed = Parse-Table $resHtml $rep $Circle
    $extracted += $parsed
    Write-Output "Extracted $($rep.title): $($parsed.rows.Count) rows (upto $($parsed.dataUpdatedUpto))"
  } catch {
    Write-Warning "Failed $($rep.title): $_"
  }
}

$dataDir = Join-Path $repoRoot "data"
$histDir = Join-Path $dataDir "history"
New-Item -ItemType Directory -Force -Path $histDir | Out-Null

$bundle = @{
  generatedAtIso = (Get-Date).ToString("o")
  circle = $Circle
  misReports = $extracted
  tdIncentive = $null
  pliRpli = $null
}

$json = $bundle | ConvertTo-Json -Depth 8
[System.IO.File]::WriteAllText((Join-Path $dataDir "latest.json"), $json)
$todayFile = Join-Path $histDir ((Get-Date).ToString("yyyy-MM-dd") + ".json")
[System.IO.File]::WriteAllText($todayFile, $json)
Write-Output "Saved data/latest.json and data/history/$((Get-Date).ToString('yyyy-MM-dd')).json"
