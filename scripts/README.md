# BlazeMeter reporting utilities

Two command-line tools that report the performance test executions run in a BlazeMeter workspace, using the BlazeMeter API v4.

| Script | Use it to |
|---|---|
| `blazemeter_report.py` | Report executions from the last _N_ days. |
| `blazemeter_execution_report.py` | Report executions in a flexible window (days and/or hours, today, or an explicit start/end) and include each run's results summary. |

Both scripts report, for every execution in the window:

- Test name and ID (or multi-test collection ID), execution ID and name, with a link to the BlazeMeter report
- Start and end time (UTC), duration (minutes), maximum users and engine count
- Result (`pass`, `fail`, `error`, `abort`, `unset`, `noData`)
- The CSV data files currently attached to the test, with a **data example**: the CSV header and first data row

`blazemeter_execution_report.py` also adds a **results summary**: samples, errors, error rate, and average, 90th-percentile, min and max response times.

## Requirements

- Python 3.10 or later; no third-party packages needed
- A BlazeMeter API key with read access to the workspace

## Credentials

Use one of the following:

1. **API key file** (recommended): the JSON file downloaded from BlazeMeter when you create an API key, with `"id"` and `"secret"`.
   ```bash
   chmod 600 ~/blazemeter-api-key.json
   python3 blazemeter_execution_report.py --workspace 1787337 --credentials-file ~/blazemeter-api-key.json
   ```
   You can also set `BLAZEMETER_CREDENTIALS_FILE` instead of passing `--credentials-file`.
2. **Environment variables**:
   ```bash
   export BLAZEMETER_API_KEY=<api key id>
   export BLAZEMETER_API_SECRET=<api key secret>
   ```

A credentials file takes priority over the environment variables. Never commit credentials to the repository.

## blazemeter_report.py

```bash
# Last 5 days (default), JSON to stdout
python3 blazemeter_report.py --workspace 1787337

# Last 7 days as an HTML report
python3 blazemeter_report.py --workspace 1787337 --days 7 --format html --output report.html
```

| Option | Description |
|---|---|
| `--workspace ID` | Workspace ID (required) |
| `--days N` | Rolling window in days, ending now (default: 5) |

The shared options listed below also apply.

## blazemeter_execution_report.py

```bash
# Last 6 hours
python3 blazemeter_execution_report.py --workspace 1787337 --hours 6

# Last 1 day and 12 hours, plus an HTML copy
python3 blazemeter_execution_report.py --workspace 1787337 --days 1 --hours 12 --html-output report.html

# Today, from midnight UTC until now
python3 blazemeter_execution_report.py --workspace 1787337 --today

# An exact period (ISO 8601; times without an offset are treated as UTC)
python3 blazemeter_execution_report.py --workspace 1787337 \
  --start 2026-11-16T08:00 --end 2026-11-16T18:00 --format csv --output runs.csv
```

| Option | Description |
|---|---|
| `--workspace ID` | Workspace ID (required) |
| `--days N` | Days to look back from the end of the window |
| `--hours N` | Hours to look back; added to `--days` |
| `--today` | From midnight UTC today until now |
| `--start DATETIME` | Start of the window (ISO 8601) |
| `--end DATETIME` | End of the window (default: now); works with any of the options above |
| `--no-summary` | Skip the results summary (one fewer API call per execution) |

Use only one of `--days`/`--hours`, `--today` or `--start`. With none of them, the window is the last 5 days.

## Shared options

| Option | Description |
|---|---|
| `--format json\|csv\|html` | Output format (default: `json`) |
| `--output FILE` | Write to a file instead of stdout |
| `--html-output FILE` | Also write an HTML report |
| `--no-csv-preview` | List CSV filenames only; don't download them for the data example |
| `--sample-rows N` | Data rows to include after the CSV header (default: 1) |
| `--delimiter C` | CSV delimiter (default: `,`) |
| `--max-csv-bytes N` | Maximum CSV size to download for a preview (default: 5 MB) |
| `--credentials-file FILE` | API key JSON file (see [Credentials](#credentials)) |
| `--quiet` | Hide progress messages on stderr |

## Output notes

- **Duration** comes from the results summary when available, otherwise from end time minus start time. It's shown in minutes (`duration_minutes`).
- **Engines** is the number of load-engine sessions; End User Experience browser sessions are not counted.
- **CSV files** are the test's _current_ assets, which may have changed since the execution ran. The first CSV record is treated as the header.
- **Multi-test executions** show the multi-test name and collection ID and list each member test (name, ID, configured users and script type). The CSV column groups the data examples by source: files attached to the multi-test itself, then each member test's files. Member test details are the multi-test's _current_ configuration.
- In JSON output, multi-test rows have a `member_tests` list (each with its own `csv_files`); it is `null` for single-test executions. In CSV output, the `csv_files`, `member_tests` and `summary` columns contain JSON.
- Progress messages go to stderr, so the report on stdout can be piped or redirected.
- If any execution, test, file or summary request fails, the report is still produced. The errors are listed in the report and printed to stderr, and the script exits with code `1`.

## Tests

```bash
cd scripts
python3 -m unittest test_blazemeter_report test_blazemeter_execution_report
```
