#!/usr/bin/env python3
"""Report workspace executions and current CSV assets using BlazeMeter API v4."""

import argparse
import base64
import csv
import io
import json
import os
import sys
from datetime import datetime, timedelta, timezone
from html import escape
from itertools import islice
from pathlib import Path
from urllib.error import HTTPError, URLError
from urllib.parse import urlencode, urljoin, urlsplit
from urllib.request import HTTPRedirectHandler, Request, build_opener


API_ROOT = "https://a.blazemeter.com/api/v4"
PAGE_SIZE = 100


class ReportError(Exception):
    """A request or response could not be used to build the report."""


class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None


class BlazeMeter:
    def __init__(self, key: str, secret: str, timeout: float = 30) -> None:
        token = base64.b64encode(f"{key}:{secret}".encode()).decode("ascii")
        self.authorization = f"Basic {token}"
        self.timeout = timeout
        self.opener = build_opener(NoRedirect())

    def get(self, path: str, **params: object) -> dict:
        url = f"{API_ROOT}{path}"
        if params:
            url += "?" + urlencode(params)
        request = Request(url, headers={
            "Authorization": self.authorization,
            "Accept": "application/json",
        })
        try:
            with self.opener.open(request, timeout=self.timeout) as response:
                data = json.load(response)
        except HTTPError as exc:
            raise ReportError(f"GET {path}: HTTP {exc.code}") from exc
        except URLError as exc:
            raise ReportError(f"GET {path}: {exc.reason}") from exc
        except OSError as exc:
            raise ReportError(f"GET {path}: network or read failure") from exc
        except (ValueError, UnicodeError) as exc:
            raise ReportError(f"GET {path}: invalid JSON response") from exc
        if not isinstance(data, dict) or "result" not in data:
            raise ReportError(f"GET {path}: missing result in API response")
        if data.get("error"):
            raise ReportError(f"GET {path}: API reported an error")
        return data

    def items(self, path: str, **params: object):
        skip = 0
        previous_page = None
        while True:
            data = self.get(path, **params, limit=PAGE_SIZE, skip=skip)
            rows = data["result"]
            if not isinstance(rows, list) or not all(isinstance(r, dict) for r in rows):
                raise ReportError(f"GET {path}: expected a list of objects")
            if rows and rows == previous_page:
                raise ReportError(f"GET {path}: pagination did not advance")
            yield from rows
            if not rows:
                break
            skip += len(rows)
            metadata = data.get("metadata") or {}
            if not isinstance(metadata, dict):
                raise ReportError(f"GET {path}: invalid pagination metadata")
            total = data.get("total", metadata.get("total"))
            if total is not None and skip >= int(total):
                break
            previous_page = rows

    def download_csv(self, link: str, max_bytes: int) -> str:
        url = urljoin(API_ROOT + "/", link)
        for _ in range(6):
            try:
                parts = urlsplit(url)
                port = parts.port
            except ValueError as exc:
                raise ReportError("CSV download: invalid URL") from exc
            if parts.scheme != "https" or not parts.hostname or parts.username or parts.password:
                raise ReportError("CSV download requires an HTTPS URL without embedded credentials")
            headers = {"Accept": "text/csv, text/plain, */*"}
            if parts.hostname == "a.blazemeter.com" and port in (None, 443):
                headers["Authorization"] = self.authorization
            try:
                with self.opener.open(
                    Request(url, headers=headers), timeout=self.timeout
                ) as response:
                    content = response.read(max_bytes + 1)
                    if len(content) > max_bytes:
                        raise ReportError(
                            f"CSV exceeds {max_bytes} bytes; increase --max-csv-bytes"
                        )
                    encoding = response.headers.get_content_charset() or "utf-8-sig"
                    try:
                        return content.decode(encoding).lstrip("\ufeff")
                    except (LookupError, UnicodeError) as exc:
                        raise ReportError("CSV has an unsupported or invalid text encoding") from exc
            except HTTPError as exc:
                location = exc.headers.get("Location")
                if exc.code in (301, 302, 303, 307, 308) and location:
                    url = urljoin(url, location)
                    continue
                raise ReportError(f"CSV download: HTTP {exc.code}") from exc
            except URLError as exc:
                # Signed download URLs can contain secrets, so do not print the URL.
                raise ReportError("CSV download: network request failed") from exc
            except OSError as exc:
                raise ReportError("CSV download: network or read failure") from exc
        raise ReportError("CSV download: too many redirects")


def timestamp(value: object, field: str) -> datetime:
    try:
        if isinstance(value, (int, float)):
            return datetime.fromtimestamp(value, timezone.utc)
        parsed = datetime.fromisoformat(str(value).replace("Z", "+00:00"))
        if parsed.tzinfo is None:
            raise ValueError("timezone missing")
        return parsed.astimezone(timezone.utc)
    except (ValueError, OverflowError, OSError) as exc:
        raise ReportError(f"Invalid {field} timestamp") from exc


def identifier(value: object, field: str) -> int:
    try:
        result = int(str(value))
    except ValueError as exc:
        raise ReportError(f"Missing or invalid {field}") from exc
    if result <= 0:
        raise ReportError(f"Missing or invalid {field}")
    return result


def read_rows(text: str, delimiter: str, limit: int, quoting: int) -> list[list[str]]:
    reader = csv.reader(
        io.StringIO(text, newline=""), delimiter=delimiter, strict=True, quoting=quoting
    )
    return list(islice(reader, limit))


def csv_assets(
    client: BlazeMeter,
    test_id: int,
    include_headers: bool,
    sample_rows: int,
    delimiter: str,
    max_bytes: int,
    log=None,
    kind: str = "tests",
) -> list[dict]:
    log = log or (lambda message: None)
    label = "Multi-test" if kind == "multi-tests" else "Test"
    assets = []
    log(f"  Listing files for {label.lower()} {test_id}")
    files = client.get(f"/{kind}/{test_id}/files")["result"]
    if not isinstance(files, list) or not all(isinstance(file, dict) for file in files):
        raise ReportError(f"{label} {test_id}: expected an asset list")
    for file in files:
        name = file.get("name")
        if not isinstance(name, str):
            raise ReportError(f"{label} {test_id}: asset has no filename")
        if not name.lower().endswith(".csv"):
            continue
        asset = {"name": name}
        if include_headers or sample_rows:
            try:
                # File URLs stay in memory and are never included in the report.
                link = file.get("link") or file.get("url")
                if not isinstance(link, str):
                    raise ReportError("No download link returned")
                log(f"  Reading CSV {name}")
                text = client.download_csv(link, max_bytes)
                limit = 1 + sample_rows
                try:
                    rows = read_rows(text, delimiter, limit, csv.QUOTE_MINIMAL)
                except csv.Error:
                    # JMeter only honours quotes when "Allow quoted data" is enabled,
                    # so fall back to treating quotes as literal characters.
                    rows = read_rows(text, delimiter, limit, csv.QUOTE_NONE)
                    asset["parse_note"] = "Non-standard quoting; quotes shown as literal text"
                asset["headers"] = rows[0] if rows else []
                if sample_rows:
                    asset["samples"] = rows[1:]
            except ReportError as exc:
                asset["preview_error"] = str(exc)
            except csv.Error as exc:
                asset["preview_error"] = f"Invalid CSV: {exc}"
        assets.append(asset)
    return assets


def masters_query(workspace_id: int, start: datetime, end: datetime) -> dict:
    """Server-side filter so older workspace history is not paged through."""
    padding = timedelta(days=1)
    return {
        "workspaceId": workspace_id,
        "startTime": int((start - padding).timestamp()),
        "endTime": int((end + padding).timestamp()),
    }


def build_report(
    client: BlazeMeter,
    workspace_id: int,
    days: int,
    *,
    now: datetime | None = None,
    include_headers: bool = False,
    sample_rows: int = 0,
    delimiter: str = ",",
    max_bytes: int = 5 * 1024 * 1024,
    progress=None,
) -> dict:
    log = progress or (lambda message: None)
    end = now or datetime.now(timezone.utc)
    start = end - timedelta(days=days)
    executions = []
    assets_by_test = {}
    names_by_test = {}
    errors = []
    seen = set()
    scanned = 0
    log(f"Searching workspace {workspace_id} for executions from "
        f"{start:%Y-%m-%d %H:%M} to {end:%Y-%m-%d %H:%M} UTC")
    # The API date filter narrows the scan; exact window filtering stays local because
    # the API can include whole days outside the window.
    for master in client.items("/masters", **masters_query(workspace_id, start, end)):
        scanned += 1
        if scanned % PAGE_SIZE == 0:
            log(f"Scanned {scanned} executions, {len(executions)} in window so far")
        try:
            row = execution_row(
                client, master, workspace_id, start, end, seen, names_by_test,
                assets_by_test, errors, include_headers, sample_rows, delimiter, max_bytes,
                log,
            )
        except ReportError as exc:
            # One malformed execution should not discard the rest of the report.
            errors.append(f"Execution {master.get('id', 'unknown')}: {exc}")
            log(f"  Skipped execution {master.get('id', 'unknown')}: {exc}")
            continue
        if row:
            executions.append(row)
    log(f"Done: scanned {scanned} executions, {len(executions)} in window, {len(errors)} error(s)")
    executions.sort(key=lambda row: row["created_utc"], reverse=True)
    return {
        "workspace_id": workspace_id,
        "window_start_utc": start.isoformat(),
        "window_end_utc": end.isoformat(),
        "asset_scope": "Current test assets; association does not prove historical execution usage.",
        "csv_header_assumption": "First CSV record is treated as headers when previewing.",
        "execution_count": len(executions),
        "executions": executions,
        "errors": errors,
    }


def optional_identifier(value: object, field: str) -> int | None:
    return None if value in (None, "", 0, "0") else identifier(value, field)


def execution_row(
    client, master, workspace_id, start, end, seen, names_by_test, assets_by_test,
    errors, include_headers, sample_rows, delimiter, max_bytes, log=lambda message: None,
    include_summary=False,
) -> dict | None:
    if master.get("workspaceId") is not None and identifier(
        master["workspaceId"], "workspace ID"
    ) != workspace_id:
        return None
    execution_id = identifier(master.get("id"), "execution ID")
    if execution_id in seen:
        return None
    seen.add(execution_id)
    created = timestamp(master.get("created"), "created")
    if not start <= created <= end:
        return None
    if master.get("isFunctional") is True:
        return None
    test_id = optional_identifier(master.get("testId"), "test ID")
    collection_id = optional_identifier(
        master.get("collectionId") or master.get("testCollectionId"), "collection ID"
    )
    log(f"Found execution {execution_id} ({master.get('name') or 'unnamed'}), "
        f"created {created:%Y-%m-%d %H:%M} UTC")
    if test_id is None and collection_id is None:
        # The list endpoint can omit IDs that the full execution record contains.
        log(f"  Reading full record for execution {execution_id}")
        try:
            detail = client.get(f"/masters/{execution_id}")["result"]
        except ReportError as exc:
            errors.append(f"Execution {execution_id}: {exc}")
            detail = None
        if isinstance(detail, dict):
            test_id = optional_identifier(detail.get("testId"), "test ID")
            collection_id = optional_identifier(
                detail.get("collectionId") or detail.get("testCollectionId"), "collection ID"
            )
    def load_assets(key, owner_id, kind):
        label = "Multi-test" if kind == "multi-tests" else "Test"
        if key not in assets_by_test:
            try:
                found = csv_assets(
                    client, owner_id, include_headers, sample_rows, delimiter, max_bytes, log,
                    kind=kind,
                )
                preview_errors = [
                    f"{label} {owner_id}, CSV {asset['name']}: {asset['preview_error']}"
                    for asset in found if "preview_error" in asset
                ]
                errors.extend(preview_errors)
                assets_by_test[key] = (found, "; ".join(preview_errors) or None)
            except ReportError as exc:
                message = f"{label} {owner_id}: {exc}"
                errors.append(message)
                assets_by_test[key] = (None, message)
        return assets_by_test[key]

    def load_test(tid):
        if tid not in names_by_test:
            try:
                log(f"  Fetching details for test {tid}")
                test = client.get(f"/tests/{tid}")["result"]
                if not isinstance(test, dict) or not isinstance(test.get("name"), str):
                    raise ReportError(f"Test {tid}: missing test name")
                names_by_test[tid] = (test["name"], None)
            except ReportError as exc:
                message = f"Test {tid}: {exc}"
                errors.append(message)
                names_by_test[tid] = (None, message)
        return names_by_test[tid] + load_assets(tid, tid, "tests")

    def load_multi_test(cid):
        key = ("multi-test", cid)
        if key not in names_by_test:
            try:
                log(f"  Fetching details for multi-test {cid}")
                data = client.get(f"/multi-tests/{cid}")["result"]
                if not isinstance(data, dict):
                    raise ReportError("missing multi-test details")
                names_by_test[key] = (data.get("name"), None, multi_test_members(data))
            except ReportError as exc:
                message = f"Multi-test {cid}: {exc}"
                errors.append(message)
                names_by_test[key] = (None, message, [])
        name, error, members = names_by_test[key]
        details = []
        for member in members:
            member_name, member_error, member_assets, member_asset_error = load_test(
                member["test_id"]
            )
            details.append({
                **member, "test_name": member_name, "test_error": member_error,
                "csv_files": member_assets, "csv_error": member_asset_error,
            })
        return (name, error, details) + load_assets(key, cid, "multi-tests")

    assets, asset_error, test_name, test_error, member_tests = None, None, None, None, None
    if test_id is None:
        if collection_id is not None:
            test_name, test_error, member_tests, assets, asset_error = load_multi_test(
                collection_id
            )
            test_name = test_name or master.get("name")
        else:
            # e.g. a deleted test or results reported externally (Taurus/CLI).
            test_name = master.get("name")
            asset_error = "No linked test (deleted test or externally reported results)"
            log(f"  Execution {execution_id} has no linked test")
    else:
        test_name, test_error, assets, asset_error = load_test(test_id)
    ended_value = master.get("ended")
    ended = timestamp(ended_value, "ended") if ended_value else None
    elapsed = (ended - created).total_seconds() if ended else None
    summary = None
    if include_summary:
        try:
            log(f"  Reading results summary for execution {execution_id}")
            summary = results_summary(client, execution_id)
        except ReportError as exc:
            errors.append(f"Execution {execution_id}: results summary: {exc}")
    duration = master.get("duration")
    if duration is None:
        duration = (summary or {}).get("duration_seconds")
    if duration is None and elapsed is not None:
        duration = int(elapsed)
    return {
        "test_id": test_id,
        "collection_id": collection_id,
        "test_name": test_name,
        "test_error": test_error,
        "execution_name": master.get("name"),
        "execution_id": execution_id,
        "created_utc": created.isoformat(),
        "ended_utc": ended.isoformat() if ended else None,
        "duration_minutes": round(duration / 60, 1) if isinstance(duration, (int, float)) else None,
        "elapsed_seconds": elapsed,
        "status": master.get("status"),
        "pass_fail_status": master.get("reportStatus") or master.get("passFailStatus"),
        "users": master.get("maxUsers"),
        "engines": engine_count(master),
        "report_url": f"https://a.blazemeter.com/app/#/masters/{execution_id}",
        "csv_files": assets,
        "csv_error": asset_error,
        "member_tests": member_tests,
        "summary": summary,
    }


def multi_test_members(data: dict) -> list[dict]:
    """Member tests of a multi-test with their configured load (EUX browsers excluded)."""
    members, seen = [], set()
    entries = data.get("testsForExecutions")
    if not isinstance(entries, list) or not entries:
        entries = [{"testId": t.get("id")} for t in data.get("tests") or [] if isinstance(t, dict)]
    for entry in entries:
        if not isinstance(entry, dict):
            continue
        try:
            tid = identifier(entry.get("testId"), "test ID")
        except ReportError:
            continue
        if tid in seen:
            continue
        seen.add(tid)
        load = [
            e for e in entry.get("executions") or []
            if isinstance(e, dict) and e.get("executionSource") != "endUserExperience"
        ]
        users = [e["concurrency"] for e in load if isinstance(e.get("concurrency"), int)]
        executors = sorted({e["executor"] for e in load if isinstance(e.get("executor"), str)})
        members.append({
            "test_id": tid,
            "users": sum(users) if users else None,
            "executor": ", ".join(executors) or None,
        })
    return members


def engine_count(master: dict) -> int | None:
    if master.get("serversCount") is not None:
        return master["serversCount"]
    sessions = master.get("sessionsId") or master.get("sessions")
    if not isinstance(sessions, list):
        return None
    # Each load engine is a session; "r-eux-" sessions are End User Experience browsers.
    return sum(1 for s in sessions if not str(s).startswith("r-eux-"))


def results_summary(client: BlazeMeter, execution_id: int) -> dict | None:
    result = client.get(f"/masters/{execution_id}/reports/default/summary")["result"]
    rows = result.get("summary") if isinstance(result, dict) else None
    if not isinstance(rows, list) or not rows or not isinstance(rows[0], dict):
        return None
    data = rows[0]
    samples, failed = data.get("hits"), data.get("failed")
    rate = None
    if isinstance(samples, (int, float)) and isinstance(failed, (int, float)) and samples:
        rate = round(100 * failed / samples, 2)
    avg = data.get("avg")
    return {
        "samples": samples,
        "errors": failed,
        "error_rate_pct": rate,
        "avg_response_ms": round(avg, 1) if isinstance(avg, (int, float)) else avg,
        "p90_response_ms": data.get("tp90"),
        "min_response_ms": data.get("min"),
        "max_response_ms": data.get("max"),
        "duration_seconds": data.get("duration"),
    }


HTML_STYLE = """
body{font-family:-apple-system,Segoe UI,Helvetica,Arial,sans-serif;margin:24px;color:#1f2328}
h1{font-size:22px;margin:0 0 4px}.meta{color:#59636e;margin:0 0 16px}
table{border-collapse:collapse;width:100%;font-size:13px}
th,td{border:1px solid #d1d9e0;padding:6px 8px;text-align:left;vertical-align:top}
th{background:#f6f8fa}tr.passed td.result{color:#1a7f37;font-weight:600}
tr.failed td.result{color:#cf222e;font-weight:600}
table.csv{margin:4px 0 8px;font-size:12px;width:auto}table.csv th{background:#eef6ff}
.file{font-family:ui-monospace,Menlo,monospace;font-weight:600}
.muted{color:#59636e}.error{color:#cf222e}ul{margin:0;padding-left:18px}
.wrap{overflow-x:auto}.nowrap{white-space:nowrap}
.group{font-weight:600;margin-top:6px;border-bottom:1px solid #d1d9e0}
ul.members{margin:4px 0 0;font-size:12px}
.summary{color:#1f2328;font-weight:400;font-size:12px;margin-top:4px;white-space:nowrap}
"""


def short_time(value: str | None) -> str:
    if not value:
        return '<span class="muted">—</span>'
    try:
        text = datetime.fromisoformat(value).strftime("%Y-%m-%d %H:%M:%S")
    except ValueError:
        text = value
    return f'<span class="nowrap">{escape(text)}</span>'


def html_csv_preview(asset: dict) -> str:
    parts = [f'<div class="file">{escape(asset["name"])}</div>']
    if "preview_error" in asset:
        parts.append(f'<div class="error">{escape(asset["preview_error"])}</div>')
    elif "headers" in asset:
        headers = asset["headers"]
        if not headers:
            parts.append('<div class="muted">Empty file</div>')
        else:
            samples = asset.get("samples") or []
            first = samples[0] if samples else None
            head = "".join(f"<th>{escape(cell)}</th>" for cell in headers)
            if first is None:
                body = f'<tr><td colspan="{len(headers)}" class="muted">No data rows</td></tr>'
            else:
                # Pad short rows so the first data row aligns with the header.
                cells = list(first) + [""] * (len(headers) - len(first))
                body = "<tr>" + "".join(f"<td>{escape(cell)}</td>" for cell in cells) + "</tr>"
            parts.append(f'<table class="csv"><thead><tr>{head}</tr></thead><tbody>{body}</tbody></table>')
        if "parse_note" in asset:
            parts.append(f'<div class="muted">{escape(asset["parse_note"])}</div>')
    return "".join(parts)


def html_summary(summary: dict | None) -> str:
    if not summary:
        return ""
    labels = (
        ("samples", "Samples", ""), ("errors", "Errors", ""), ("error_rate_pct", "Error rate", "%"),
        ("avg_response_ms", "Avg", " ms"), ("p90_response_ms", "90%", " ms"),
    )
    lines = [
        f"{label}: {escape(str(summary[key]))}{unit}"
        for key, label, unit in labels if summary.get(key) is not None
    ]
    return f'<div class="summary">{"<br>".join(lines)}</div>' if lines else ""


def html_csv_files(assets: list | None, error: str | None) -> str:
    if assets is None:
        return f'<span class="error">{escape(error or "Unavailable")}</span>'
    if not assets:
        return '<span class="muted">No CSV files</span>'
    return "".join(html_csv_preview(asset) for asset in assets)


def html_member_tests(members: list | None) -> str:
    if members is None:
        return ""
    if not members:
        return '<div class="muted">No member tests found</div>'
    items = []
    for member in members:
        name = escape(member["test_name"]) if member.get("test_name") else (
            f'<span class="error">{escape(member.get("test_error") or "Unknown")}</span>')
        details = [f"Test {member['test_id']}"]
        if member.get("users") is not None:
            details.append(f"{member['users']} users")
        if member.get("executor"):
            details.append(escape(member["executor"]))
        items.append(f'<li>{name} <span class="muted">({" · ".join(details)})</span></li>')
    return f'<ul class="members">{"".join(items)}</ul>'


def html_multi_test_files(row: dict) -> str:
    parts = []
    if row["csv_files"] is None or row["csv_files"]:
        parts.append('<div class="group">Multi-test files</div>'
                     + html_csv_files(row["csv_files"], row["csv_error"]))
    for member in row["member_tests"]:
        if member["csv_files"] is not None and not member["csv_files"]:
            continue
        title = escape(member.get("test_name") or f"Test {member['test_id']}")
        parts.append(f'<div class="group">{title}</div>'
                     + html_csv_files(member["csv_files"], member["csv_error"]))
    return "".join(parts) or '<span class="muted">No CSV files</span>'


def render_html(report: dict) -> str:
    def cell(value: object) -> str:
        return '<span class="muted">—</span>' if value in (None, "") else escape(str(value))

    rows = []
    for row in report["executions"]:
        result = row["pass_fail_status"] or row["status"]
        state = str(result or "").lower()
        css = "passed" if state in ("passed", "pass", "success") else "failed" if state in (
            "failed", "fail", "error", "aborted", "abort") else ""
        members = row.get("member_tests")
        if members is not None:
            files = html_multi_test_files(row)
        elif row["csv_files"] is None and row["test_id"] is None:
            files = f'<span class="muted">{escape(row["csv_error"] or "")}</span>'
        else:
            files = html_csv_files(row["csv_files"], row["csv_error"])
        name = cell(row["test_name"]) if row["test_name"] else (
            f'<span class="error">{escape(row["test_error"] or "Unknown")}</span>')
        if row["test_id"]:
            reference = f"Test {row['test_id']}"
        elif row.get("collection_id"):
            reference = f"Multi-test {row.get('collection_id')}"
        else:
            reference = "No test ID"
        rows.append(
            f'<tr class="{css}"><td>{name}<div class="muted">{reference}</div>'
            f"{html_member_tests(members)}</td>"
            f'<td><a href="{escape(row["report_url"])}">{row["execution_id"]}</a>'
            f'<div class="muted">{cell(row["execution_name"])}</div></td>'
            f'<td>{short_time(row["created_utc"])}</td><td>{short_time(row["ended_utc"])}</td>'
            f'<td>{cell(row["duration_minutes"])}</td><td>{cell(row["users"])}</td>'
            f'<td>{cell(row["engines"])}</td><td class="result">{cell(result)}'
            f'{html_summary(row.get("summary"))}</td>'
            f"<td>{files}</td></tr>"
        )
    if not rows:
        rows.append('<tr><td colspan="9" class="muted">No executions in this window.</td></tr>')
    errors = ""
    if report["errors"]:
        items = "".join(f"<li>{escape(error)}</li>" for error in report["errors"])
        errors = f'<h2>Errors</h2><ul class="error">{items}</ul>'
    return (
        '<!DOCTYPE html>\n<html lang="en"><head><meta charset="utf-8">'
        f'<title>BlazeMeter executions – workspace {report["workspace_id"]}</title>'
        f"<style>{HTML_STYLE}</style></head><body>"
        f'<h1>BlazeMeter executions – workspace {report["workspace_id"]}</h1>'
        f'<p class="meta">{escape(report["window_start_utc"])} to {escape(report["window_end_utc"])} (UTC) · '
        f'{report["execution_count"]} execution(s)</p>'
        '<div class="wrap"><table><thead><tr><th>Test</th><th>Execution</th><th>Started (UTC)</th>'
        "<th>Ended (UTC)</th><th>Duration (min)</th><th>Users</th><th>Engines</th>"
        "<th>Result</th><th>CSV files (header + first row)</th></tr></thead>"
        f'<tbody>{"".join(rows)}</tbody></table></div>'
        f'<p class="meta">{escape(report["asset_scope"])} {escape(report["csv_header_assumption"])}</p>'
        f"{errors}</body></html>\n"
    )


def render(report: dict, output_format: str) -> str:
    if output_format == "html":
        return render_html(report)
    if output_format == "json":
        return json.dumps(report, indent=2, ensure_ascii=True) + "\n"
    stream = io.StringIO(newline="")
    fields = [
        "workspace_id", "test_id", "collection_id", "test_name", "test_error", "execution_name",
        "execution_id", "created_utc",
        "ended_utc", "duration_minutes", "elapsed_seconds", "status",
        "pass_fail_status", "users", "engines", "summary", "member_tests", "csv_files", "csv_error",
        "report_url",
        "asset_scope",
    ]
    writer = csv.DictWriter(stream, fieldnames=fields)
    writer.writeheader()
    for row in report["executions"]:
        values = {key: value for key, value in row.items() if key in fields}
        values["workspace_id"] = report["workspace_id"]
        values["asset_scope"] = report["asset_scope"]
        values["summary"] = json.dumps(row.get("summary"), ensure_ascii=True)
        values["member_tests"] = json.dumps(row.get("member_tests"), ensure_ascii=True)
        # Preserve headers/samples for multiple CSV files in a single quoted cell.
        values["csv_files"] = json.dumps(row["csv_files"], ensure_ascii=True)
        writer.writerow(values)
    return stream.getvalue()


def positive_int(value: str) -> int:
    result = int(value)
    if result <= 0:
        raise argparse.ArgumentTypeError("must be greater than zero")
    return result


def load_credentials(path: Path) -> tuple[str, str]:
    """Read BlazeMeter's downloaded API key JSON: {"id": "...", "secret": "..."}."""
    path = path.expanduser()
    try:
        data = json.loads(path.read_text(encoding="utf-8-sig"))
    except OSError as exc:
        raise ReportError(f"cannot read credentials file {path}: {exc.strerror}") from None
    except json.JSONDecodeError as exc:
        raise ReportError(f"credentials file {path} is not valid JSON: {exc.msg}") from None
    if not isinstance(data, dict):
        raise ReportError(f"credentials file {path} must contain a JSON object")
    key = data.get("id") or data.get("api_key_id")
    secret = data.get("secret") or data.get("api_key_secret")
    if not isinstance(key, str) or not isinstance(secret, str) or not key or not secret:
        raise ReportError(f'credentials file {path} must contain non-empty "id" and "secret" strings')
    if os.name == "posix" and path.stat().st_mode & 0o077:
        print(f"WARNING: {path} is readable by other users; consider chmod 600", file=sys.stderr)
    return key, secret


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--workspace", type=positive_int, required=True, help="Workspace ID")
    parser.add_argument("--days", type=positive_int, default=5, help="Rolling UTC days (default: 5)")
    parser.add_argument("--format", choices=("json", "csv", "html"), default="json")
    parser.add_argument("--output", type=Path, help="Output file (default: stdout)")
    parser.add_argument("--html-output", type=Path, help="Also write an HTML report to this file")
    parser.add_argument(
        "--no-csv-preview", action="store_true",
        help="List CSV filenames only; do not download/parse them for header and first row",
    )
    parser.add_argument("--csv-headers", action="store_true", help=argparse.SUPPRESS)
    parser.add_argument(
        "--sample-rows", type=int, default=1,
        help="Data rows to include after the header (default: 1)",
    )
    parser.add_argument("--delimiter", default=",", help="CSV delimiter (default: comma)")
    parser.add_argument("--max-csv-bytes", type=positive_int, default=5 * 1024 * 1024)
    parser.add_argument(
        "--credentials-file", type=Path,
        default=os.environ.get("BLAZEMETER_CREDENTIALS_FILE") or None,
        help='API key JSON file with "id" and "secret" (default: $BLAZEMETER_CREDENTIALS_FILE, '
             "else BLAZEMETER_API_KEY/BLAZEMETER_API_SECRET environment variables)",
    )
    parser.add_argument("--quiet", action="store_true", help="Hide progress messages on stderr")
    args = parser.parse_args()
    if args.sample_rows < 0:
        parser.error("--sample-rows cannot be negative")
    if len(args.delimiter) != 1 or args.delimiter in "\r\n":
        parser.error("--delimiter must be one character, excluding newlines")
    if args.credentials_file:
        try:
            key, secret = load_credentials(Path(args.credentials_file))
        except ReportError as exc:
            parser.error(str(exc))
    else:
        key = os.environ.get("BLAZEMETER_API_KEY")
        secret = os.environ.get("BLAZEMETER_API_SECRET")
        if not key or not secret:
            parser.error(
                "Pass --credentials-file, or set BLAZEMETER_API_KEY and BLAZEMETER_API_SECRET"
            )
    preview = not args.no_csv_preview

    def progress(message: str) -> None:
        print(f"[{datetime.now():%H:%M:%S}] {message}", file=sys.stderr, flush=True)

    log = (lambda message: None) if args.quiet else progress
    try:
        report = build_report(
            BlazeMeter(key, secret), args.workspace, args.days,
            include_headers=preview, sample_rows=args.sample_rows if preview else 0,
            delimiter=args.delimiter, max_bytes=args.max_csv_bytes, progress=log,
        )
        content = render(report, args.format)
        if args.output:
            args.output.write_text(content, encoding="utf-8")
            log(f"Wrote {args.format.upper()} report to {args.output}")
        else:
            sys.stdout.write(content)
        if args.html_output:
            args.html_output.write_text(render_html(report), encoding="utf-8")
            log(f"Wrote HTML report to {args.html_output}")
        for error in report["errors"]:
            print(f"ERROR: {error}", file=sys.stderr)
        return 1 if report["errors"] else 0
    except (ReportError, OSError) as exc:
        print(f"ERROR: {exc}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    sys.exit(main())
