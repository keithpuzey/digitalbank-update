#!/usr/bin/env python3
"""Report BlazeMeter executions in a time window of days and/or hours, with duration, engines,
results summary and CSV data examples.

Examples:
  blazemeter_execution_report.py --workspace 1787337 --hours 6
  blazemeter_execution_report.py --workspace 1787337 --days 1 --hours 12
  blazemeter_execution_report.py --workspace 1787337 --today
  blazemeter_execution_report.py --workspace 1787337 --start 2026-11-16T08:00 --end 2026-11-16T18:00
"""

import argparse
import os
import sys
from datetime import datetime, timedelta, timezone
from pathlib import Path

from blazemeter_report import (
    PAGE_SIZE,
    BlazeMeter,
    ReportError,
    execution_row,
    load_credentials,
    masters_query,
    positive_int,
    render,
    render_html,
)

DEFAULT_DAYS = 5


def resolve_window(
    now: datetime,
    *,
    days: int | None = None,
    hours: int | None = None,
    today: bool = False,
    start: datetime | None = None,
    end: datetime | None = None,
) -> tuple[datetime, datetime, str]:
    """Return (start, end, description) in UTC for the requested reporting period."""
    end = end or now
    if start is not None:
        description = "Custom period"
    elif today:
        start = end.replace(hour=0, minute=0, second=0, microsecond=0)
        description = "Current UTC day"
    else:
        if days is None and hours is None:
            days = DEFAULT_DAYS
        days, hours = days or 0, hours or 0
        start = end - timedelta(days=days, hours=hours)
        parts = [f"{days} day(s)"] if days else []
        parts += [f"{hours} hour(s)"] if hours else []
        description = "Last " + " ".join(parts)
    if start >= end:
        raise ReportError("Window start must be before its end")
    return start, end, description


def build_report(
    client: BlazeMeter,
    workspace_id: int,
    start: datetime,
    end: datetime,
    *,
    description: str = "",
    include_headers: bool = True,
    sample_rows: int = 1,
    delimiter: str = ",",
    max_bytes: int = 5 * 1024 * 1024,
    include_summary: bool = True,
    progress=None,
) -> dict:
    log = progress or (lambda message: None)
    executions, errors = [], []
    assets_by_test, names_by_test, seen = {}, {}, set()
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
                log, include_summary=include_summary,
            )
        except ReportError as exc:
            errors.append(f"Execution {master.get('id', 'unknown')}: {exc}")
            log(f"  Skipped execution {master.get('id', 'unknown')}: {exc}")
            continue
        if row:
            executions.append(row)
    log(f"Done: scanned {scanned} executions, {len(executions)} in window, {len(errors)} error(s)")
    executions.sort(key=lambda row: row["created_utc"], reverse=True)
    return {
        "workspace_id": workspace_id,
        "window_description": description,
        "window_start_utc": start.isoformat(),
        "window_end_utc": end.isoformat(),
        "asset_scope": "Current test assets; association does not prove historical execution usage.",
        "csv_header_assumption": "First CSV record is treated as headers when previewing.",
        "execution_count": len(executions),
        "executions": executions,
        "errors": errors,
    }


def utc_datetime(value: str) -> datetime:
    """Parse an ISO 8601 date/time; values without a timezone are treated as UTC."""
    try:
        parsed = datetime.fromisoformat(value.replace("Z", "+00:00"))
    except ValueError:
        raise argparse.ArgumentTypeError(
            "expected ISO 8601, e.g. 2026-11-16 or 2026-11-16T08:30 or 2026-11-16T08:30+01:00"
        ) from None
    if parsed.tzinfo is None:
        parsed = parsed.replace(tzinfo=timezone.utc)
    return parsed.astimezone(timezone.utc)


def non_negative_int(value: str) -> int:
    result = int(value)
    if result < 0:
        raise argparse.ArgumentTypeError("cannot be negative")
    return result


def main() -> int:
    parser = argparse.ArgumentParser(
        description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter
    )
    parser.add_argument("--workspace", type=positive_int, required=True, help="Workspace ID")
    window = parser.add_argument_group(
        "time window",
        f"Combine --days and --hours (e.g. --days 1 --hours 6). Default: last {DEFAULT_DAYS} days.",
    )
    window.add_argument("--days", type=non_negative_int, help="Days to look back from the end")
    window.add_argument("--hours", type=non_negative_int, help="Hours to look back (added to --days)")
    window.add_argument("--today", action="store_true", help="From midnight UTC today until now")
    window.add_argument("--start", type=utc_datetime, help="Window start (ISO 8601; UTC if no offset)")
    window.add_argument("--end", type=utc_datetime, help="Window end (ISO 8601; default: now)")
    parser.add_argument("--format", choices=("json", "csv", "html"), default="json")
    parser.add_argument("--output", type=Path, help="Output file (default: stdout)")
    parser.add_argument("--html-output", type=Path, help="Also write an HTML report to this file")
    parser.add_argument(
        "--no-csv-preview", action="store_true",
        help="List CSV filenames only; do not download/parse them for header and first row",
    )
    parser.add_argument(
        "--no-summary", action="store_true",
        help="Skip fetching each execution's results summary (samples, errors, response times)",
    )
    parser.add_argument(
        "--sample-rows", type=non_negative_int, default=1,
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

    relative = args.days is not None or args.hours is not None
    if sum((relative, args.today, args.start is not None)) > 1:
        parser.error("use only one of --days/--hours, --today, or --start")
    if relative and not (args.days or args.hours):
        parser.error("--days/--hours must add up to more than zero")
    if len(args.delimiter) != 1 or args.delimiter in "\r\n":
        parser.error("--delimiter must be one character, excluding newlines")
    try:
        start, end, description = resolve_window(
            datetime.now(timezone.utc), days=args.days, hours=args.hours,
            today=args.today, start=args.start, end=args.end,
        )
    except ReportError as exc:
        parser.error(str(exc))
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
        log(f"Window: {description}")
        report = build_report(
            BlazeMeter(key, secret), args.workspace, start, end, description=description,
            include_headers=preview, sample_rows=args.sample_rows if preview else 0,
            delimiter=args.delimiter, max_bytes=args.max_csv_bytes,
            include_summary=not args.no_summary, progress=log,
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
