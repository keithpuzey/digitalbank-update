# Digital Bank (Generation One)

Digital Bank is a sample application that was developed for exploratory purposes to examine development frameworks and techniques. The application is an example online digital banking application with integrations into other services.

## Getting Started

* Using either an Eclipse IDE or IntelliJ, import the source code as an Existing Maven Project. 

## Prerequisites

* Install a [Java SDK](https://adoptium.net/) 17 or later
  * The applications are built with Spring Boot 3.3 and compiled for Java 17. The Docker images run on JDK 21.
* Install [Apache Maven](https://maven.apache.org/install.html) 3.6.3 or later (or use each module's `mvnw` wrapper)
* Install [Eclipse IDE](https://www.eclipse.org/ide/), [Spring Tools Suite](https://spring.io/tools) or [IntelliJ](https://www.jetbrains.com/idea/)

## Executing Tests

* JUnit Tests - Execute "mvn clean test"
  * `bank` unit tests live under `bank/src/test/java`.
* Serenity BDD Acceptance Tests - Execute "mvn clean verify"
  * Serenity BDD tests use Cucumber Feature file definitions. 
    * UI Tests are executed using the Selenium Java framework.
    * API Test are executed using the Rest Assured Java framework.
  * Use '-Dcucumber.options="--tags {tag}"' maven command line option to filter test execution based on Feature or Scenario tags defined within the [feature files](bank/src/test/resources/features).

## BlazeMeter execution reports

[scripts/blazemeter_report.py](scripts/blazemeter_report.py) uses Python 3.10+
and the standard library only. Supply BlazeMeter API credentials in one of these ways:

* **JSON file (recommended):** pass `--credentials-file ~/.blazemeter/api-key.json`
  or set `BLAZEMETER_CREDENTIALS_FILE`. Use the JSON file downloaded when you
  generate an API key in BlazeMeter (`{"id": "...", "secret": "..."}`), and
  keep it private (`chmod 600`). The script warns if other users can read it.
* **Environment:** set `BLAZEMETER_API_KEY` and `BLAZEMETER_API_SECRET`. These
  are used only when no credentials file is given.

Do not put credentials in the script or commit them to the repository.

```sh
# Executions created in workspace 1787337 over the last five rolling UTC days,
# as JSON plus a standalone HTML report.
python3 scripts/blazemeter_report.py --workspace 1787337 --days 5 \
  --credentials-file ~/.blazemeter/api-key.json --output report.json \
  --html-output report.html

# HTML only, written to a file.
python3 scripts/blazemeter_report.py --workspace 1787337 --format html --output report.html

# CSV output with two sample data rows per associated CSV file.
python3 scripts/blazemeter_report.py --workspace 1787337 --days 5 \
  --sample-rows 2 --format csv --output report.csv

# Focused offline tests.
python3 -m unittest discover -s scripts -p 'test_blazemeter_report.py'
```

Output formats are `json` (default), `csv` and `html`; `--html-output PATH`
writes an HTML report in addition to the main output. The HTML report is a
single self-contained file showing each execution and, for each associated CSV
file, its header row and first data row as a small table.

The report includes test/execution IDs, their separate names, API-reported duration, elapsed
wall-clock time, raw status/pass-fail values, users, engines, report links and
CSV filenames. JSON includes reporting-window metadata. CSV uses one row per
execution, with associated files/headers/samples encoded as JSON in the
`csv_files` cell. Explicitly marked functional executions are excluded.
Executions without an end timestamp remain included with a null elapsed time.
Multi-test executions have no single `test_id`; they are reported with their
`collection_id`, and CSV files are not looked up for them. If the execution list
omits both IDs, the full execution record is read; executions that still have no
linked test (for example a deleted test or externally reported Taurus/CLI
results) are listed with a note instead of CSV files. A malformed execution
record is listed under `errors` (with its execution ID) and the rest of the
report is still produced.

Progress messages (executions scanned, tests and CSV files being read, files
written) are printed with timestamps to stderr so they never mix with report
output on stdout; use `--quiet` to hide them.

The script paginates workspace executions and filters their creation timestamps
locally for an exact rolling window; large workspace histories may take time.
Files are retrieved from `/api/v4/tests/{testId}/files` and cached per test ID,
not matched by name. These are **current test assets**, not proof that a
historical execution consumed them. `duration_seconds` is the API's duration
value; `elapsed_seconds` includes startup/teardown when present. Missing API
metrics remain null.

By default every associated CSV file is downloaded and parsed to show its header
and first data row (`--sample-rows N` changes the number of data rows). Use
`--no-csv-preview` to list filenames only without downloading file contents.
Previews may expose test data such as usernames or passwords, so share
reports accordingly.
The first record is assumed to contain column headings; headerless files will
have their first data row shown as headings. Files that are not valid
RFC 4180 CSV (for example a quoted value followed by more text, which JMeter
accepts unless "Allow quoted data" is enabled) are re-read with quotes treated as
literal characters, and the preview is marked "Non-standard quoting". Use `--delimiter ';'` for
semicolon-delimited files. Downloads default to a 5 MiB limit per CSV; adjust
with `--max-csv-bytes`. UTF-8 (including a BOM) or a charset declared by the
download response is supported. Download links must be HTTPS, and API
credentials are never sent to external storage hosts.

**Treat sample rows and generated reports as potentially sensitive.** Avoid
committing or sharing reports without reviewing them. Asset/preview failures
produce explicit `csv_error` values, diagnostics on stderr and a nonzero exit
code, rather than claiming the test has no CSVs. Preview failures preserve the
listed filenames and add a per-file `preview_error`; test-name lookup failures
produce a null name and a `test_error`. An empty `csv_files` array
means no `.csv` assets were listed (files inside archives are not inspected).

## Packaging

* To create a deployment package, execute "mvn clean package -DbuildNumber={###}"
* To create a new Docker image, package the module first and then execute "docker build -t {imageName}:{imageTag} ." from the module folder ([bank/Dockerfile](bank/Dockerfile), [credit/Dockerfile](credit/Dockerfile)).
  * The bank image is based on `tomcat:11.0.27-jdk21-temurin-jammy` and deploys `target/bank.war`.

## Deployment

Digital Bank can be deployed as a single standalone application service or be deployed and configured to integrate with Digital Credit.

* WAR Package Deployment
  * Apache Tomcat 10.1 or later (Jakarta EE 10). The Docker image uses Tomcat 11.
    * Tomcat 9.x and earlier are not supported because the application uses the `jakarta.*` namespace.
  * Copy the WAR file into an existing Tomcat instance under ${catalina.base}/webapps folder. 
  * (Optional) Copy the digitalbank.properites file into the ${catalina.base}/conf folder. 
    * Use to customize the configuration of the application.
    * The digitalbank.properties file is configured to be a "watched resource" in the deployment context. Any updates to the digitalbank.properties file will automatically trigger Tomcat to recycle the application to pick up the new changes.
  * Start the Tomcat service.
  * A digitalbank.log file will be created within ${catalina.base}/logs.
* [Docker Deployment](https://hub.docker.com/r/digisic/digitalbank)
  * Deploy Digital Bank as a standalone service.
* [Docker Compose Deployment](deploy/docker-compose)
  * Deploy Digital Bank as a full stack to enable all services.
  * Use 'docker compose -f [DOCKER_COMPOSE_FILE_NAME] up -d'.
    * [H2 In-Memory Database Deployment](deploy/docker-compose/docker-compose-h2.yml)
    * [MS SQL Server Database Deployment](deploy/docker-compose/docker-compose-mssql.yml)
    * [MySQL Database Deployment](deploy/docker-compose/docker-compose-mysql.yml)
    * [PostgreSQL Database Deployment](deploy/docker-compose/docker-compose-postgres.yml)
* [Kubernetes Deployment](deploy/k8s)

## Feature Toggles

Each signed-in user can switch opt-in UI features (such as **Highlight New Deposits**) on and off from the avatar menu. Choices are stored per user in the database and take effect immediately without reloading the page. See [bank/README.md](bank/README.md#feature-toggles) for details.

## Customer Features and Administration

The `bank` web app includes Send Money (P2P), Savings Goals, Budgets & Insights, Statements (print/PDF and CSV), Card Controls and Loans. There is also an admin back office for administrators (default `ksmith@demo.io` / `Demo123!`): dashboard, customer management, transaction monitor, loan reviews, audit log and feature flags. See [bank/README.md](bank/README.md#customer-features) for details.

The public landing page ([index.jsp](bank/src/main/resources/templates/index.jsp)) is served from Tomcat's ROOT webapp in the Docker image and links to the Demo Directory pages.

## Interfaces

* Web Interface @ https://{hostname}:{port}/bank
  * Sample user data is created when the application is started. User credentials for these users are as follows:
    * jsmith@demo.io/Demo123!
    * nsmith@demo.io/Demo123!
  * Administrator (web back office and API): ksmith@demo.io/Demo123!
* Swagger UI @ https://{hostname}:{port}/bank/swagger-ui.html
  * The API Admin user credentials are as follows:
    * admin@demo.io/Demo123!

## Built With

* [Sufee Admin Dashboard](https://github.com/rockmantic2018/sufee-admin-dashboard-master) - A HTML5 Dashboard Template
* [Spring Boot](https://spring.io/projects/spring-boot) - Application Framework
* [Thymeleaf](https://www.thymeleaf.org/) - Server-Side Java Template
* [Swagger](https://swagger.io/) - API Documentation
* [Apache Maven](https://maven.apache.org/) - Software Project Management
* [Apache Tomcat](http://tomcat.apache.org/) - Application Server / Servlet Engine
* [Apache Artemis](https://activemq.apache.org/components/artemis/) - Messaging Broker
* [H2 Database Engine](https://www.h2database.com/html/main.html) - In-Memory Database
* [MS SQL Server Database Engine](https://www.microsoft.com/en-us/sql-server/default.aspx) - Microsoft SQL Server
* [MySQL Database Engine](https://www.mysql.com/) - MySQL 
* [PostgreSQL Database Engine](https://www.postgresql.org/) - PostgreSQL
* [Serenity BDD](http://www.thucydides.info/#/) - Acceptance Testing Framework
* [JUnit 5](https://junit.org/junit5/) - Unit Testing Framework
* [CodeSV](http://codesv.io/) - Unit Testing with Mock Services
* [BlazeMeter](https://www.blazemeter.com/) - Functional / Performance API & UI Testing Services


## Authors

[Mark Asbury](https://github.com/asburymr)

See the additional list of [contributors](https://github.com/digisic/Digital-Bank/graphs/contributors) who participated in this project.

## License

This project is licensed under the MIT License - see the [LICENSE.md](LICENSE.md) file for details

### Vertical sign-in and silos
Each industry demo is its own silo:
- `/demo/{key}` is the demo's home page (what it covers, entities, sample journeys) with a **Sign in** button; `/v/{key}/login` is a sign-in page branded for that demo only.
- Opening any `/v/{key}/...` URL while signed out redirects to that demo's own sign-in page, and after sign-in you land back on the page you asked for (or `/v/{key}`).
- Inside a demo, the header, sidebar, page titles and sign-out show only that vertical (no Digital Bank branding). Sign-out returns to `/demo/{key}`.
- The Digital Bank demo (`financial`) keeps its original `/login` and banking UI. Admin users see extra "Administration" links in each demo.
