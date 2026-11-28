import io
import json
import unittest
from contextlib import redirect_stderr, redirect_stdout
from datetime import datetime, timezone
from unittest.mock import Mock, patch

from blazemeter_execution_report import build_report, main, resolve_window
from blazemeter_report import ReportError, render


class ExecutionWindowTests(unittest.TestCase):
    now = datetime(2026, 11, 17, 8, 30, tzinfo=timezone.utc)

    def test_days_and_hours_combine(self):
        start, end, label = resolve_window(self.now, days=1, hours=6)
        self.assertEqual(datetime(2026, 11, 16, 2, 30, tzinfo=timezone.utc), start)
        self.assertEqual((self.now, "Last 1 day(s) 6 hour(s)"), (end, label))
        self.assertEqual(datetime(2026, 11, 17, 5, 30, tzinfo=timezone.utc),
                         resolve_window(self.now, hours=3)[0])

    def test_today_and_custom_period(self):
        self.assertEqual(datetime(2026, 11, 17, tzinfo=timezone.utc),
                         resolve_window(self.now, today=True)[0])
        start = datetime(2026, 11, 16, 8, tzinfo=timezone.utc)
        self.assertEqual(start, resolve_window(self.now, start=start)[0])
        with self.assertRaisesRegex(ReportError, "before"):
            resolve_window(self.now, start=self.now)

    def test_hour_window_filters_and_keeps_csv_example(self):
        client = Mock()
        client.items.return_value = [
            {"id": 1, "testId": 10, "name": "old", "created": "2026-11-17T05:29:59Z"},
            {"id": 2, "testId": 10, "name": "new", "created": 1794898800, "ended": 1794898930,
             "reportStatus": "fail", "sessionsId": ["r-v4-a", "r-v4-b", "r-eux-c"]},
        ]
        client.get.side_effect = [
            {"result": {"name": "Login"}},
            {"result": [{"name": "users.csv", "link": "https://example.com/u"}]},
            {"result": {"summary": [{"hits": 400, "failed": 6, "avg": 123.456, "tp90": 210,
                                     "duration": 120}]}},
        ]
        client.download_csv.return_value = "user,pass\nalice,secret\nbob,x\n"
        start, end, label = resolve_window(self.now, hours=3)
        report = build_report(client, 1, start, end, description=label)
        row = report["executions"][0]
        self.assertEqual([2], [r["execution_id"] for r in report["executions"]])
        self.assertEqual({"name": "users.csv", "headers": ["user", "pass"],
                          "samples": [["alice", "secret"]]}, row["csv_files"][0])
        self.assertEqual(("fail", 2, 2.0, 130), (row["pass_fail_status"], row["engines"],
                                                row["duration_minutes"], row["elapsed_seconds"]))
        self.assertEqual((400, 6, 1.5, 123.5), tuple(row["summary"][k] for k in (
            "samples", "errors", "error_rate_pct", "avg_response_ms")))
        client.get.assert_called_with("/masters/2/reports/default/summary")
        client.items.assert_called_once_with(
            "/masters", workspaceId=1, startTime=1794807000, endTime=1794990600
        )
        page = render(report, "html")
        self.assertIn("Error rate: 1.5%", page)
        self.assertIn('<tr class="failed">', page)

    def test_cli_rejects_conflicting_windows(self):
        client = Mock()
        client.items.return_value = []
        env = {"BLAZEMETER_API_KEY": "k", "BLAZEMETER_API_SECRET": "s",
               "BLAZEMETER_CREDENTIALS_FILE": ""}
        base = ["blazemeter_execution_report.py", "--workspace", "1", "--quiet"]
        with (
            patch.dict("os.environ", env),
            patch("blazemeter_execution_report.BlazeMeter", return_value=client),
            redirect_stderr(io.StringIO()),
        ):
            with patch("sys.argv", base + ["--today", "--hours", "2"]), \
                    self.assertRaises(SystemExit):
                main()
            with patch("sys.argv", base + ["--days", "0"]), self.assertRaises(SystemExit):
                main()
            out = io.StringIO()
            with patch("sys.argv", base + ["--days", "2", "--hours", "4"]), redirect_stdout(out):
                self.assertEqual(0, main())
        self.assertEqual("Last 2 day(s) 4 hour(s)", json.loads(out.getvalue())["window_description"])


if __name__ == "__main__":
    unittest.main()
