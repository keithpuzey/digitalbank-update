# BlazeMeter performance test report

- **Workspace:** Demo WorkSpace (`1787337`)
- **Project:** Demo Project (`2066897`)
- **Reporting window:** 2026-11-11 15:50:22 UTC to 2026-11-16 15:50:22 UTC
- **Generated:** 2026-11-16 15:50:22 UTC
- **Completed executions:** 8 — 3 passed, 4 failed, 1 aborted

| Started (UTC) | Test | CSV file | Execution | Status | Duration (reported) | Users | Engines | Load locations |
|---|---|---|---:|---|---:|---:|---:|---|
| 2026-11-14 11:32 | Dynatrace Load Test | Not exposed* | [83953092](https://a.blazemeter.com/app/#/masters/83953092) | Passed | 900 s | 100 | 1 | Cluster OPL |
| 2026-11-14 11:26 | Dynatrace Load Test | Not exposed* | [83953063](https://a.blazemeter.com/app/#/masters/83953063) | Passed | 900 s | 100 | 1 | Cluster OPL |
| 2026-11-14 10:53 | Dynatrace Load Test | Not exposed* | [83952941](https://a.blazemeter.com/app/#/masters/83952941) | Failed | 900 s | 100 | 1 | Cluster OPL |
| 2026-11-14 08:15 | Dynatrace Load Test | Not exposed* | [83952398](https://a.blazemeter.com/app/#/masters/83952398) | Passed | 900 s | 100 | 1 | Cluster OPL |
| 2026-11-14 08:06 | Dynatrace Load Test | Not exposed* | [83952370](https://a.blazemeter.com/app/#/masters/83952370) | Failed | 60 s | 100 | 1 | Cluster OPL |
| 2026-11-13 17:46 | Dynatrace Load Test | Not exposed* | [83947768](https://a.blazemeter.com/app/#/masters/83947768) | Failed | 60 s | 100 | 1 | Cluster OPL |
| 2026-11-13 16:53 | Geographic Load Test | Unconfirmed† | [83947346](https://a.blazemeter.com/app/#/masters/83947346) | Failed | 1,200 s | 1,000 | 7 | US East (Virginia, Google); EU West (London, Google); Australia (Sydney, Google); US West (N. California, AWS); Asia Pacific (Tokyo, AWS); West India (Mumbai, Azure); Middle East (Doha, Google) |
| 2026-11-13 16:42 | Geographic Load Test | Unconfirmed† | [83947261](https://a.blazemeter.com/app/#/masters/83947261) | Aborted | 1,200 s | Not reported | 7 | US East (Virginia, Google); EU West (London, Google); Australia (Sydney, Google); US West (N. California, AWS); Asia Pacific (Tokyo, AWS); West India (Mumbai, Azure); Middle East (Doha, Google) |

## Test data

- The execution records don’t include test definition IDs; table entries are based on matching test names, not confirmed run-to-definition links.
- *Dynatrace:* matching definition `16062085` uses `DBankLogin-Local.jmx` and has test data enabled, but the available metadata does not expose a CSV filename.
- †*Geographic:* definition `16046992` uses `DBankLogin.jmx` and has test data enabled. Another same-name definition, `16046958`, uses `script.yaml` and does not report an `enableTestData` setting, so the CSV used by these executions is unconfirmed.
- Associated file names, including CSVs, can be retrieved through `GET /api/v4/tests/{testId}/files`, for example [files for test 16062085](https://a.blazemeter.com/api/v4/tests/16062085/files). The endpoint requires authentication: an unauthenticated request returned HTTP 401. The currently exposed PAG tools do not provide this file-list operation, so the CSV names have not yet been retrieved.
- A file associated with the current test definition is not proof that it was consumed by a historical execution. Confirm usage against the run's retained script/configuration and artifacts; exact per-run values require retained data or logs.

## Notes

- Times are UTC. Duration, users, engines, and locations are the values returned by BlazeMeter's execution search.
- One additional execution, `83947762` (Dynatrace Load Test), was created within the window but had no end timestamp, zero engines, and no reported users. It is not included in the completed-execution count.
- Executions created before the window start were excluded.
