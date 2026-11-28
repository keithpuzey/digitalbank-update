import csv
import io
import json
import tempfile
import unittest
from contextlib import redirect_stderr, redirect_stdout
from datetime import datetime, timezone
from email.message import Message
from pathlib import Path
from unittest.mock import Mock, patch
from urllib.error import HTTPError

from blazemeter_report import BlazeMeter, ReportError, build_report, load_credentials, main, render


class ReportTests(unittest.TestCase):
    now = datetime(2026, 11, 16, 16, tzinfo=timezone.utc)

    def master(self, execution_id, test_id, created, **extra):
        return {
            "id": execution_id, "testId": test_id, "name": "Same name",
            "created": created, "ended": None, **extra,
        }

    def test_exact_window_ids_and_cached_assets(self):
        client = Mock()
        masters = [
            self.master(1, 10, "2026-11-11T15:59:59Z"),
            self.master(2, 10, "2026-11-11T16:00:00Z", duration=60),
            self.master(3, 10, "2026-11-15T16:00:00Z"),
            self.master(4, 20, "2026-11-16T16:00:00Z"),
            self.master(5, 20, "2026-11-16T16:00:01Z"),
            self.master(6, 20, "2026-11-15T16:00:00Z", isFunctional=True),
            self.master(7, 20, "2026-11-15T16:00:00Z", workspaceId=999),
        ]
        files = {
            "/tests/10/files": [{"name": "users.CSV", "link": "https://example.com/a"}],
            "/tests/20/files": [{"name": "other.csv"}, {"name": "script.jmx"}],
        }
        client.items.return_value = iter(masters)
        client.get.side_effect = lambda path: {
            "result": files[path] if path.endswith("/files") else {"name": "Actual test name"}
        }
        report = build_report(client, 1787337, 5, now=self.now)
        rows = report["executions"]
        self.assertEqual([4, 3, 2], [r["execution_id"] for r in rows])
        self.assertEqual([{"name": "other.csv"}], rows[0]["csv_files"])
        self.assertEqual([{"name": "users.CSV"}], rows[1]["csv_files"])
        self.assertEqual(1.0, rows[2]["duration_minutes"])
        self.assertIsNone(rows[2]["elapsed_seconds"])
        client.download_csv.assert_not_called()
        self.assertEqual("Actual test name", rows[0]["test_name"])
        self.assertEqual("Same name", rows[0]["execution_name"])
        self.assertEqual(4, client.get.call_count)
        client.items.assert_any_call(
            "/masters", workspaceId=1787337, startTime=1794326400, endTime=1794931200
        )

    def test_multi_test_and_malformed_executions_do_not_abort_report(self):
        client = Mock()
        client.items.return_value = [
            self.master(1, None, "2026-11-15T16:00:00Z", collectionId=55, name="Multi"),
            self.master(2, None, "2026-11-15T15:00:00Z", name="External"),
            self.master(3, 10, "not-a-date"),
            self.master(4, 10, "2026-11-15T14:00:00Z"),
            self.master(5, None, "2026-11-15T13:00:00Z"),
        ]
        details = {
            "/masters/2": {"id": 2}, "/masters/5": {"id": 5, "testId": 10},
            "/multi-tests/55": {"name": "Multi suite", "testsForExecutions": [
                {"testId": 10, "executions": [
                    {"concurrency": 5, "executor": "jmeter"},
                    {"concurrency": 1, "executor": "selenium", "executionSource": "endUserExperience"},
                ]},
                {"testId": 20},
            ]},
            "/multi-tests/55/files": [{"name": "shared.csv"}],
            "/tests/20/files": [{"name": "member.csv"}],
        }
        client.get.side_effect = lambda path: {
            "result": details.get(path) or ([] if path.endswith("/files") else {"name": "Single"})
        }
        report = build_report(client, 1787337, 5, now=self.now)
        rows = {r["execution_id"]: r for r in report["executions"]}
        self.assertEqual({1, 2, 4, 5}, set(rows))
        self.assertEqual((None, 55, "Multi suite"), (rows[1]["test_id"], rows[1]["collection_id"], rows[1]["test_name"]))
        self.assertEqual([{"name": "shared.csv"}], rows[1]["csv_files"])
        self.assertEqual([
            {"test_id": 10, "users": 5, "executor": "jmeter", "test_name": "Single",
             "test_error": None, "csv_files": [], "csv_error": None},
            {"test_id": 20, "users": None, "executor": None, "test_name": "Single",
             "test_error": None, "csv_files": [{"name": "member.csv"}], "csv_error": None},
        ], rows[1]["member_tests"])
        self.assertIsNone(rows[4]["member_tests"])
        self.assertEqual(("External", None), (rows[2]["test_name"], rows[2]["test_error"]))
        self.assertIn("No linked test", rows[2]["csv_error"])
        self.assertEqual((10, "Single", []), (rows[5]["test_id"], rows[5]["test_name"], rows[5]["csv_files"]))
        self.assertEqual(["Execution 3: Invalid created timestamp"], report["errors"])
        page = render(report, "html")
        self.assertIn("Multi-test 55", page)
        self.assertIn("Single <span class=\"muted\">(Test 10 · 5 users · jmeter)</span>", page)
        self.assertIn('<div class="group">Multi-test files</div><div class="file">shared.csv', page)
        self.assertIn('<div class="group">Single</div><div class="file">member.csv', page)
        self.assertIn("No test ID", page)
        self.assertIn("collection_id", render(report, "csv").splitlines()[0])

    def test_nonstandard_quotes_fall_back_to_literal_text(self):
        client = Mock()
        client.items.return_value = [self.master(1, 10, "2026-11-15T16:00:00Z")]
        client.get.side_effect = [
            {"result": {"name": "Landing"}},
            {"result": [{"name": "test_data_LandingPage.csv", "link": "https://example.com/f"}]},
        ]
        client.download_csv.return_value = 'id,payload\n1,"{""a"": 1}"x,next\n2,ok\n'
        report = build_report(client, 1787337, 5, now=self.now, include_headers=True, sample_rows=1)
        asset = report["executions"][0]["csv_files"][0]
        self.assertEqual(["id", "payload"], asset["headers"])
        self.assertEqual([["1", '"{""a"": 1}"x', "next"]], asset["samples"])
        self.assertIn("Non-standard quoting", asset["parse_note"])
        self.assertEqual([], report["errors"])

    def test_preview_handles_multiline_and_multiple_files(self):
        client = Mock()
        client.items.return_value = [
            self.master(2, 10, "2026-11-15T16:00:00Z", ended="2026-11-15T16:01:30Z"),
        ]
        client.get.side_effect = [
            {"result": {"name": "Actual test name"}},
            {"result": [
                {"name": "users.csv", "link": "https://example.com/users"},
                {"name": "empty.csv", "link": "https://example.com/empty"},
            ]},
        ]
        client.download_csv.side_effect = [
            'user,note\nalpha,"two\nlines"\nbeta,ignored\n', "",
        ]
        report = build_report(client, 1, 5, now=self.now, sample_rows=1)
        row = report["executions"][0]
        self.assertEqual(90, row["elapsed_seconds"])
        self.assertEqual({
            "name": "users.csv", "headers": ["user", "note"],
            "samples": [["alpha", "two\nlines"]],
        }, row["csv_files"][0])
        self.assertEqual([], row["csv_files"][1]["headers"])
        exported = list(csv.DictReader(io.StringIO(render(report, "csv"))))
        self.assertEqual(row["csv_files"], json.loads(exported[0]["csv_files"]))

    def test_asset_failure_is_not_reported_as_no_csv(self):
        client = Mock()
        client.items.return_value = [
            self.master(2, 10, "2026-11-15T16:00:00Z"),
        ]
        client.get.side_effect = [
            {"result": {"name": "Actual test name"}}, ReportError("HTTP 403"),
        ]
        report = build_report(client, 1, 5, now=self.now)
        self.assertIsNone(report["executions"][0]["csv_files"])
        self.assertIn("403", report["errors"][0])

    def test_preview_failure_preserves_filenames(self):
        client = Mock()
        client.items.return_value = [
            self.master(2, 10, int(self.now.timestamp())),
        ]
        client.get.side_effect = [
            {"result": {"name": "Actual test name"}},
            {"result": [{"name": "missing-link.csv"}]},
        ]
        report = build_report(client, 1, 5, now=self.now, include_headers=True)
        asset = report["executions"][0]["csv_files"][0]
        self.assertEqual("missing-link.csv", asset["name"])
        self.assertIn("download link", asset["preview_error"])
        self.assertEqual(1, len(report["errors"]))

    def test_pagination_uses_actual_page_size_and_fetches_all_pages(self):
        client = BlazeMeter("key", "secret")
        client.get = Mock(side_effect=[
            {"result": [{"id": 1}]}, {"result": [{"id": 2}]}, {"result": []},
        ])
        self.assertEqual([{"id": 1}, {"id": 2}], list(client.items("/masters", workspaceId=1)))
        self.assertEqual([0, 1, 2], [c.kwargs["skip"] for c in client.get.call_args_list])

    def test_repeated_api_page_fails_instead_of_looping(self):
        client = BlazeMeter("key", "secret")
        client.get = Mock(return_value={"result": [{"id": 1}]})
        with self.assertRaisesRegex(ReportError, "pagination did not advance"):
            list(client.items("/masters", workspaceId=1))

    def test_download_does_not_send_credentials_to_storage(self):
        client = BlazeMeter("key", "secret")
        response = Mock()
        response.__enter__ = Mock(return_value=response)
        response.__exit__ = Mock(return_value=False)
        response.read.return_value = b"user\nalpha\n"
        response.headers.get_content_charset.return_value = None
        client.opener = Mock()
        client.opener.open.return_value = response
        self.assertEqual("user\nalpha\n", client.download_csv("https://storage.example/file.csv", 100))
        request = client.opener.open.call_args.args[0]
        self.assertIsNone(request.get_header("Authorization"))
        with self.assertRaisesRegex(ReportError, "exceeds"):
            client.download_csv("https://storage.example/file.csv", 2)

    def test_redirect_strips_api_credentials_and_rejects_plain_http(self):
        client = BlazeMeter("key", "secret")
        headers = Message()
        headers["Location"] = "https://storage.example/file.csv"
        response = Mock()
        response.__enter__ = Mock(return_value=response)
        response.__exit__ = Mock(return_value=False)
        response.read.return_value = b"name\nalpha\n"
        response.headers.get_content_charset.return_value = None
        client.opener = Mock()
        client.opener.open.side_effect = [
            HTTPError("https://a.blazemeter.com/file", 302, "Found", headers, None),
            response,
        ]
        client.download_csv("https://a.blazemeter.com/file", 100)
        first, second = client.opener.open.call_args_list
        self.assertIsNotNone(first.args[0].get_header("Authorization"))
        self.assertIsNone(second.args[0].get_header("Authorization"))
        with self.assertRaisesRegex(ReportError, "HTTPS"):
            client.download_csv("http://storage.example/file.csv", 100)

    def test_cli_writes_partial_report_and_returns_failure(self):
        client = Mock()
        client.items.return_value = [
            self.master(2, 10, "2026-11-15T16:00:00Z"),
        ]
        client.get.side_effect = [
            {"result": {"name": "Actual test name"}}, ReportError("HTTP 403"),
        ]
        output, errors = io.StringIO(), io.StringIO()
        with (
            patch("sys.argv", ["blazemeter_report.py", "--workspace", "1787337"]),
            patch.dict("os.environ", {
                "BLAZEMETER_API_KEY": "key", "BLAZEMETER_API_SECRET": "secret",
                "BLAZEMETER_CREDENTIALS_FILE": "",
            }),
            patch("blazemeter_report.BlazeMeter", return_value=client),
            patch("blazemeter_report.datetime") as clock,
            redirect_stdout(output),
            redirect_stderr(errors),
        ):
            clock.now.return_value = self.now
            clock.fromisoformat.side_effect = datetime.fromisoformat
            self.assertEqual(1, main())
        self.assertEqual(1, json.loads(output.getvalue())["execution_count"])
        self.assertIn("HTTP 403", errors.getvalue())

    def test_html_shows_csv_header_and_first_row_escaped(self):
        report = {
            "workspace_id": 1, "window_start_utc": "s", "window_end_utc": "e",
            "asset_scope": "scope", "csv_header_assumption": "assume", "execution_count": 1,
            "errors": ["<bad>"],
            "executions": [{
                "test_id": 10, "test_name": "<script>x</script>", "test_error": None,
                "execution_name": "run", "execution_id": 7, "created_utc": "c", "ended_utc": None,
                "duration_minutes": 1.0, "users": 5, "engines": 1, "status": "ENDED",
                "pass_fail_status": "failed", "report_url": "https://a.blazemeter.com/app/#/masters/7",
                "csv_error": None,
                "csv_files": [
                    {"name": "users.csv", "headers": ["user", "pass"], "samples": [["a&b"]]},
                    {"name": "broken.csv", "preview_error": "HTTP 403"},
                ],
            }],
        }
        page = render(report, "html")
        self.assertIn("<th>user</th><th>pass</th>", page)
        self.assertIn("<tr><td>a&amp;b</td><td></td></tr>", page)
        self.assertIn("&lt;script&gt;x&lt;/script&gt;", page)
        self.assertNotIn("<script>", page)
        self.assertIn("HTTP 403", page)
        self.assertIn("&lt;bad&gt;", page)

    def test_cli_previews_csv_by_default_and_writes_html(self):
        client = Mock()
        client.items.return_value = []
        with tempfile.TemporaryDirectory() as folder:
            html_path = Path(folder, "report.html")
            argv = ["blazemeter_report.py", "--workspace", "1", "--quiet", "--html-output", str(html_path)]
            env = {"BLAZEMETER_API_KEY": "k", "BLAZEMETER_API_SECRET": "s",
                   "BLAZEMETER_CREDENTIALS_FILE": ""}
            for extra, expected in (([], (True, 1)), (["--no-csv-preview"], (False, 0))):
                with (
                    self.subTest(extra=extra),
                    patch("sys.argv", argv + extra),
                    patch.dict("os.environ", env),
                    patch("blazemeter_report.BlazeMeter", return_value=client),
                    patch("blazemeter_report.build_report", wraps=build_report) as builder,
                    redirect_stdout(io.StringIO()),
                ):
                    self.assertEqual(0, main())
                    kwargs = builder.call_args.kwargs
                    self.assertEqual(expected, (kwargs["include_headers"], kwargs["sample_rows"]))
            self.assertIn("No executions in this window.", html_path.read_text(encoding="utf-8"))

    def test_credentials_file_overrides_environment(self):
        client = Mock()
        client.items.return_value = []
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder, "bzm.json")
            path.write_text(json.dumps({"id": "file-id", "secret": "file-secret"}), encoding="utf-8")
            path.chmod(0o600)
            with (
                patch("sys.argv", ["blazemeter_report.py", "--workspace", "1", "--credentials-file", str(path)]),
                patch.dict("os.environ", {"BLAZEMETER_API_KEY": "env", "BLAZEMETER_API_SECRET": "env"}),
                patch("blazemeter_report.BlazeMeter", return_value=client) as factory,
                redirect_stdout(io.StringIO()),
                redirect_stderr(io.StringIO()) as errors,
            ):
                self.assertEqual(0, main())
        factory.assert_called_once_with("file-id", "file-secret")
        self.assertNotIn("WARNING", errors.getvalue())
        self.assertIn("Searching workspace 1", errors.getvalue())
        self.assertIn("Done: scanned 0 executions", errors.getvalue())

    def test_invalid_credentials_file_is_rejected(self):
        with tempfile.TemporaryDirectory() as folder:
            missing_secret = Path(folder, "bad.json")
            missing_secret.write_text('{"id": "only-id"}', encoding="utf-8")
            not_json = Path(folder, "broken.json")
            not_json.write_text("{", encoding="utf-8")
            for path, message in (
                (missing_secret, '"id" and "secret"'),
                (not_json, "not valid JSON"),
                (Path(folder, "absent.json"), "cannot read"),
            ):
                with self.subTest(path=path.name), self.assertRaisesRegex(ReportError, message):
                    load_credentials(path)


if __name__ == "__main__":
    unittest.main()
