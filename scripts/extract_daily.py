"""Daily zero-intervention extractor for India Post CEPT MIS and Apps Script portals."""

from __future__ import annotations

import json
import os
import re
from datetime import datetime, timezone, timedelta
from pathlib import Path

import requests
from bs4 import BeautifulSoup

IST = timezone(timedelta(hours=5, minutes=30))

CEPT_BASE = "https://mis.cept.gov.in/CBS/"
TD_EXEC = "https://script.google.com/macros/s/AKfycbyO9-CFCTrbzVA9XP_K3nUNO8YVUFUpZ0bSl6_Kmh650a0TYXHRb4VbCsogJdNNKeQm/exec"
PLI_EXEC = "https://script.google.com/macros/s/AKfycbxE-_Amx7604E-BVtka0tn-ApiwYUNsE0rUsbFKcwJky7XomPVoH8zrtNSpQ8UxzvkD4Q/exec"

REPORTS = [
    ("product_wise_ac", "Product Wise A/C Report", "CBSTrans3.aspx", "ACO"),
    ("txn_summary", "Transaction Summary Report", "CBSReports.aspx", None),
    ("dbt", "DBT Report", "CBSTrans1.aspx", None),
    ("apy_pmsby_pmjjy", "APY / PMSBY / PMJJY Report", "CBSTrans10.aspx", None),
    ("ekyc", "e-KYC Report", "CBSTrans21.aspx", None),
]


def extract_cept_report(
    session: requests.Session,
    report_id: str,
    title: str,
    page: str,
    mode: str | None,
    circle: str,
) -> dict:
    url = CEPT_BASE + page
    r1 = session.get(url, timeout=30)
    r1.raise_for_status()
    soup1 = BeautifulSoup(r1.text, "html.parser")

    hidden = {
        inp["name"]: inp.get("value", "")
        for inp in soup1.select("input[type=hidden]")
        if inp.get("name")
    }

    updated_text = (soup1.select_one("#ContentPlaceHolder1_Label2") or soup1).get_text(" ", strip=True)
    m = re.search(r"(\d{2})/(\d{2})/(\d{4})", updated_text)
    if m:
        date_str = f"{m.group(1)}-{m.group(2)}-{m.group(3)}"
    else:
        date_str = (datetime.now(IST) - timedelta(days=1)).strftime("%d-%m-%Y")

    form = dict(hidden)
    form["__EVENTTARGET"] = (
        f"ctl00$ContentPlaceHolder1${mode}" if mode else "ctl00$ContentPlaceHolder1$ctl00"
    )
    form["__EVENTARGUMENT"] = ""
    form["ctl00$ContentPlaceHolder1$CircleDropDown"] = circle
    form["ctl00$ContentPlaceHolder1$RegionDropDown"] = "Select Region"
    form["ctl00$ContentPlaceHolder1$DivisionDropDown"] = "Select Division"
    form["ctl00$ContentPlaceHolder1$SubDivisionDropDown"] = "Select SubDivision"
    form["ctl00$ContentPlaceHolder1$startDate"] = date_str
    form["ctl00$ContentPlaceHolder1$endDate"] = date_str
    if mode:
        form["ctl00$ContentPlaceHolder1$Group1"] = mode

    r2 = session.post(url, data=form, timeout=45)
    r2.raise_for_status()
    soup2 = BeautifulSoup(r2.text, "html.parser")

    updated_upto = ""
    lbl2 = soup2.select_one("#ContentPlaceHolder1_Label2")
    if lbl2:
        updated_upto = re.sub(r"Data Updated upto:\s*", "", lbl2.get_text(" ", strip=True), flags=re.I)

    lbl1 = soup2.select_one("#ContentPlaceHolder1_Label1")
    report_header = lbl1.get_text(" ", strip=True) if lbl1 else title

    table = (
        soup2.select_one("table#example")
        or soup2.select_one("table#example1")
        or soup2.select_one("div.table-responsive table")
        or soup2.select_one("table.table")
    )
    headers: list[str] = []
    rows: list[list[str]] = []
    if table:
        headers = [th.get_text(" ", strip=True) for th in table.select("thead th") if th.get_text(strip=True)]
        trs = table.select("tbody tr") or [
            tr
            for tr in table.select("tr")
            if not tr.find_parent(["thead", "tfoot"]) and tr.select("td")
        ]
        for tr in trs:
            cells = [td.get_text(" ", strip=True) for td in tr.select("td")]
            if cells and any(cells):
                rows.append(cells)

    return {
        "reportId": report_id,
        "reportTitle": title,
        "circle": circle,
        "region": "Select Region",
        "mode": mode or "DEFAULT",
        "dataUpdatedUpto": updated_upto,
        "reportHeader": report_header,
        "headers": headers,
        "rows": rows,
        "extractedAtIso": datetime.now(timezone.utc).isoformat(),
    }


def extract_apps_script_portals() -> tuple[dict | None, dict | None]:
    try:
        from playwright.sync_api import sync_playwright
    except Exception:
        return None, None

    td_data = None
    pli_data = None
    with sync_playwright() as p:
        browser = p.chromium.launch(headless=True)
        page = browser.new_page()

        # 1. TD Incentive Portal
        try:
            page.goto(TD_EXEC, wait_until="domcontentloaded", timeout=30000)
            page.wait_for_timeout(6000)
            for frame in page.frames:
                if frame.locator("#boTrack").count() > 0:
                    lbl = frame.locator("#boTickerLbl").inner_text() if frame.locator("#boTickerLbl").count() else ""
                    st = frame.locator("#status").inner_text() if frame.locator("#status").count() else ""
                    items = frame.locator("#boTrack .item").all_inner_texts()
                    td_data = {
                        "title": "TD Commission BPM Incentive",
                        "monthLabel": lbl.strip(),
                        "statusText": st.strip(),
                        "topBos": [
                            {"rank": idx + 1, "boName": txt.strip(), "soName": "", "accounts": 0, "incentiveAmount": 0.0}
                            for idx, txt in enumerate(items)
                        ],
                        "extractedAtIso": datetime.now(timezone.utc).isoformat(),
                    }
                    break
        except Exception as exc:
            print(f"TD portal warning: {exc}")

        # 2. PLI / RPLI Portal
        try:
            page.goto(PLI_EXEC, wait_until="domcontentloaded", timeout=30000)
            page.wait_for_timeout(6000)
            for frame in page.frames:
                if frame.locator("#metaBadge").count() > 0:
                    rng = frame.locator("#rangeBadge").inner_text() if frame.locator("#rangeBadge").count() else ""
                    meta = frame.locator("#metaBadge").inner_text()
                    due = frame.locator("#dueAlertHeadline").inner_text() if frame.locator("#dueAlertHeadline").count() else ""
                    top = frame.locator("#tickerTrack > *").all_inner_texts() if frame.locator("#tickerTrack").count() else []
                    so_opts = [
                        opt.get_attribute("value") or ""
                        for opt in frame.locator("#soSelect option").all()
                    ]
                    pli_data = {
                        "title": "BO-Wise PLI / RPLI Premium Viewer",
                        "availableRange": rng.strip(),
                        "metaStatus": meta.strip(),
                        "dueHeadline": due.strip(),
                        "topBos": [t.strip() for t in top[:10] if t.strip()],
                        "soList": [s for s in so_opts if s and s != "ALL"],
                        "extractedAtIso": datetime.now(timezone.utc).isoformat(),
                    }
                    break
        except Exception as exc:
            print(f"PLI portal warning: {exc}")

        browser.close()

    return td_data, pli_data


def main() -> None:
    circle = os.environ.get("INDIAPOST_CIRCLE", "Andhra Pradesh Circle")
    session = requests.Session()
    session.headers.update({"User-Agent": "IndiaPostMISDailyExtractor/1.0"})

    mis_reports = []
    for rid, title, page, mode in REPORTS:
        try:
            mis_reports.append(extract_cept_report(session, rid, title, page, mode, circle))
            print(f"Extracted {title}: {len(mis_reports[-1]['rows'])} rows")
        except Exception as exc:
            print(f"Failed {title}: {exc}")

    td_data, pli_data = extract_apps_script_portals()
    now_ist = datetime.now(IST)
    bundle = {
        "generatedAtIso": now_ist.isoformat(),
        "circle": circle,
        "misReports": mis_reports,
        "tdIncentive": td_data,
        "pliRpli": pli_data,
    }

    out_dir = Path(__file__).resolve().parent.parent / "data"
    hist_dir = out_dir / "history"
    hist_dir.mkdir(parents=True, exist_ok=True)

    payload = json.dumps(bundle, indent=2, ensure_ascii=False)
    (out_dir / "latest.json").write_text(payload, encoding="utf-8")
    (hist_dir / f"{now_ist.strftime('%Y-%m-%d')}.json").write_text(payload, encoding="utf-8")
    print(f"Saved data/latest.json ({len(payload)} bytes)")


if __name__ == "__main__":
    main()
