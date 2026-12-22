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

## Vertical metadata API

`GET /api/v1/verticals/{key}/meta` describes a vertical (item types, fields, workflow actions, related-item buttons and basket settings) and `GET /api/v1/verticals/{key}/{type}/options/{field}` lists the choices for a reference field. The Windows desktop client uses them to show every vertical without a page of its own for each one.

## Sign-in methods report

The back office has **Demo Reports > Sign-in Methods**. It shows, for the last 24 hours, 7, 30 or 90 days, how people signed in (username and password, OAuth 2, Keycloak SSO, each sign-in options page, mobile hand-off), with successful and failed counts and the channel (web, Android, iOS, API). The method is stored on each sign-in event in the audit log. The Windows desktop app is recorded as its own channel ("Windows app").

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

### Sample data and the profile menu
Sample data is loaded automatically the first time a user enters a demo, once per user per demo (tracked in `platform_user_demo`). Clearing your data does not trigger a reload. The profile (avatar) menu in each demo has **Load sample data** and **Clear my data**.

### DigiHealth scenarios
DigiHealth has three scenarios on one platform: **Patient** (book visits, request refills, collect medicines, lab results), **Doctor** (all patients' appointments, complete visits, approve or deny refills, issue prescriptions, manage availability) and **Pharmacist** (dispensing queue, stock of medicines, restock). Sign in from the demo page as any of them; one account can play every role and switch from the profile menu. The prescription flows patient request, doctor approval, pharmacist dispensing, patient collection.

## Catalogue pictures

Shop products, grocery products, phones and mobile plans show an illustration on the product cards, the detail page and in the basket. The pictures are original SVG drawings generated from the item name (`ProductArt`, served at `/bank/img/{vertical}/{entity}/{id}.svg`), so they need no image files or internet access. New items without a matching drawing get a neutral parcel picture in a colour chosen from the name.

## Display currency in the demos

The currency selector from the Digital Bank is also in the profile menu of every demo (avatar, top right). The choice is the same per-user preference the bank uses, so it follows the user across demos. All prices, totals and KPIs are shown in the chosen currency at the demo rates (editable in the admin rate table); amounts are stored in USD. Amounts typed into forms are read in the chosen currency and converted back to USD, and dollar amounts in validation messages are shown in the chosen currency too. The public demo websites and the REST API stay in USD.

## Single sign-on with Keycloak

The login page can show a **Sign in with Keycloak SSO** button (OAuth2 / OpenID Connect, authorization-code flow).
It is off by default (`io.digisic.sso.enabled=false`) and switched on by `deploy/docker-compose/docker-compose.yml`.

* Keycloak runs in the compose file on <http://localhost:8080> (admin console login `admin` / `CAdemo123!`).
  The `digitalbank` realm, the `digitalbank-web` client and two demo users are imported from
  `deploy/keycloak/digitalbank-realm.json` on first start.
* Demo users (password `Demo123!`): `sso.user@demo.io` (customer) and `sso.admin@demo.io` (given `ROLE_ADMIN` through the
  realm role `digitalbank-admin`).
* The first SSO sign-in creates a local Digital Bank user (matched by verified email) with the standard sample accounts.
* Signing out of the bank also ends the Keycloak session.
* To add SSO to another compose file: `docker compose -f docker-compose-mysql.yml -f docker-compose-keycloak.yml up -d`.
* Settings (`IO_DIGISIC_SSO_*`): `ENABLED`, `REALM_URL` (what the browser uses), `INTERNAL_REALM_URL` (what the bank container
  calls), `CLIENT_ID`, `CLIENT_SECRET`, `ADMIN_ROLE`.
* Because Keycloak uses host port 8080, the bank's plain-HTTP port is now 8081 (HTTPS stays on 8443).
* The imported client accepts any redirect URI and ships with a known secret and admin password: demo use only.
* The compose file pulls a prebuilt bank image; rebuild and use an image that contains this version.

### Keycloak behind Caddy (automatic certificates)

Give Keycloak its own host name and let the existing Caddy container issue its certificate:

    BANK_DOMAIN=bank.yourdomain.com KEYCLOAK_DOMAIN=sso.yourdomain.com \
      docker compose -f docker-compose-ssl.yml -f docker-compose-keycloak-ssl.yml up -d

Both names need DNS records pointing at the server and ports 80/443 open. Keycloak is then only reachable at
`https://sso.yourdomain.com` (admin console login `admin` / `CAdemo123!`), and the bank uses it for SSO.

### DigiShop basket coupons

Enter a coupon in the basket (DigiShop: WELCOME10, SPRING20, VIP30; DigiGrocer: FRESH10, WEEKLY5, GREEN15 are seeded) and the discount, shipping and total update
straight away, without placing an order. The coupon stays with the basket, can be removed, and is applied when the order is placed. In DigiGrocer the delivery fee is added once a slot is chosen at checkout.

The landing page has a search box above the demo tiles (press `/` to focus it, Enter opens the only match).

### DigiTravel scenarios

DigiTravel now has three sign-in scenarios (switchable from the avatar menu): **Flights**, **Trains** and **Holidays**
(the original destinations, hotels and packages).

* Flights and Trains list scheduled services between city pairs (about 100 fictional flights and 100 trains, in both directions).
  Pick **From**, **To** and cabin/class from the drop-downs, choose a service and book seats for your party.
* Flight bookings choose one way or return and a meal, and can be checked in. Train bookings choose single or return and a seat
  preference, and can get an e-ticket. Return fares cost two single fares. Either can be cancelled to free the seats.
* The reference box on the DigiTravel overview finds holiday, flight (`FL-`) and train (`TR-`) bookings.
* Existing installations: the new tables are created by migration V17, but the flights and trains are part of the demo data. Use
  **Reset demo data** for DigiTravel in the platform console to load them.

### DigiTravel booking flow (flights and trains)

Flights and Trains follow a step-by-step flow: choose from and to, pick a flight or train, choose cabin or class and extras
(food, airport or station parking, extra bags or bicycle spaces, seat preference), review a price summary (fare, extras, taxes and fees),
pay by card and get a confirmation. Start it from "Book a flight" / "Book a train" in the menu. The summary, the payment page and the
booking all use the same pricing (`TripPricing`). Demo card: 4111 1111 1111 1111 with any future expiry; only the last four digits are stored.
Migration `V18__travel_trip_options.sql` adds the new booking columns.

## Correlation mode (HAR and correlation demos)

Correlation mode is on by default. Every form carries a hidden `_csrf` field and a POST that does not send the matching value back is rejected with HTTP 403. This includes the sign-in forms (`/login` and each demo's branded login). A HAR recorded in a browser therefore contains dynamic values that a replay has to correlate, which makes Digital Bank a good source for BlazeMeter's HAR-to-correlated-JMeter feature.

- By default the token is the same for the whole session, so one extractor on the sign-in page correlates every form. On the sign-in options page (`/login-options`, section "Form token (CSRF)") a browser can switch to a new token on every page view, where each form needs its own extractor. The choice is kept in a `csrf-mode` cookie.
- The REST API is not affected. `POST /api/v1/auth` returns a bearer token (valid one hour, renewable with `/api/v1/auth/refresh`) that is sent in the `Authorization` header on later calls.
- A signed-in user can switch it off or on from the avatar menu ("Correlation mode (CSRF tokens)"). When it is off, no token is issued or checked for that user.
- To stop the sign-in forms requiring a token, set `io.digisic.correlation.login-csrf=false` (environment variable `IO_DIGISIC_CORRELATION_LOGIN_CSRF=false`).
- Existing scripts that post forms without the token will now get 403 until they correlate it or the user switches the mode off.

## Sign-in options

`/login-options` (also linked as "More sign-in options" on the normal sign-in page) lists extra ways to sign in for scripting and HAR/correlation demos. Each one signs in to the same Digital Bank account as the normal sign-in, which stays the default.

| Option | URL | What a script has to handle |
|---|---|---|
| OAuth 2 (built-in server) | `/login-options/oauth2` | Authorization Code with PKCE: one-time `state`, `nonce`, `code_challenge`, a single-use `code`, then `code_verifier` and tokens (see below) |
| Dynamic field names | `/login-options/dynamic` | New user name and password field names and a one-time `form_id` on every page view |
| Two-page sign-in | `/login-options/steps` | User name page, then a password page reached through a one-time `flow` id |
| Delayed sign-in | `/login-options/delayed` | A random 2 to 7 second pause before the answer |
| Security question | `/login-options/questions` | A randomly chosen question after the password (answers are listed on the options page) |
| Image code | `/login-options/captcha` | Five digits in a distorted image |
| Math question | `/login-options/math` | A new sum on every page view (`+`, `-`, `×`); the answer must be calculated and is sent with a one-time `cid` |
| I'm not a robot | `/login-options/robot` | Ticking the box makes the page `POST /login-options/robot/token` (needs at least 0.8 s on the page and one pointer or key event) and put the signed token in the hidden `robot_token`; the token works once and expires after 5 minutes |
| Slider puzzle | `/login-options/slider` | Drag the piece into the gap (position within 3 percent); the page `POST`s the position to `/login-options/slider/verify` and gets a signed `slider_token` |
| Tile puzzle | `/login-options/tiles` | Select every tile showing the named shape (new grid and `cid` on each view; the checked tile numbers are posted as `tile`) |
| Honeypot and timing | `/login-options/honeypot` | A hidden `website` field that must stay empty and a signed `ts` value; a submit within 3 seconds, or after 15 minutes, is refused |
| Form in an iframe | `/login-options/iframe` | The form lives in an iframe |
| Form in a new window | `/login-options/popup` | The form opens in a pop-up window |
| HTTP Basic | `/login-options/basic` | `/login-options/basic/secure` (web page) and `/login-options/basic/api` (JSON) answer 401 with `WWW-Authenticate: Basic` until a valid `Authorization` header is sent |

Each demo vertical's own sign-in page has a "More sign-in options" link that opens the same options with `?vertical=<key>` (for example `/login-options?vertical=travel`). Every option then lands the person in that demo instead of the bank home page. The options page opened without `vertical` (from the Digital Bank sign-in) lands on the bank home page as before. The Keycloak SSO button stays on the Digital Bank sign-in page only; the OAuth 2 button is on every sign-in page.

### OAuth 2 sign-in (built-in authorization server)

Digital Bank includes its own OAuth 2.0 / OpenID Connect authorization server, so the OAuth 2 sign-in needs no Keycloak and no setup. It is offered as a "Sign in with OAuth 2" button on the Digital Bank sign-in page and on every demo vertical's sign-in page (a vertical's button lands the person back in that demo).

**Flow (Authorization Code with PKCE, public client `digitalbank-oauth`):**
1. The client sends the browser to `/idp/authorize` with `response_type=code`, `client_id`, `redirect_uri`, `scope`, a random `state` and `nonce`, and a `code_challenge` (S256).
2. The person signs in on the Digital Bank identity page with any Digital Bank account and approves the consent screen.
3. The browser returns to the redirect URI with a single-use `code` (valid 2 minutes) and the same `state`.
4. The code is exchanged at `POST /idp/token` with `grant_type=authorization_code`, `code`, `client_id`, `redirect_uri` and the `code_verifier`. The server checks the verifier against the challenge and returns `access_token`, `id_token`, `refresh_token`, `expires_in` and `scope`. Tokens are RS256 JWTs; a refresh token is used once and replaced (`grant_type=refresh_token`).
5. The client checks `state` and the ID token `nonce`, and the person is signed in.

Two clients are built in, chosen on `/login-options/oauth2`:
- **Server-side** (`/login-options/oauth2/start`): the bank keeps the verifier and swaps the code itself. A HAR shows `state` and `code` in the redirects.
- **Browser client** (`/login-options/oauth2/spa-start`): JavaScript creates `state`, `nonce` and the PKCE pair, and calls `/idp/token` itself, so a HAR also contains the verifier and the token response. This is the better source for BlazeMeter AI correlation demos.

**Endpoints** (relative to `/bank/idp`): `/.well-known/openid-configuration`, `/authorize`, `/token`, `/userinfo` (Bearer access token), `/jwks`, and `/debug`, a redirect target that displays the returned `code` and `state` for trying the flow with curl or Postman. Allowed redirect URIs are the built-in callback pages and `/idp/debug`; add more with `io.digisic.idp.redirect-uris` (comma separated; environment `IO_DIGISIC_IDP_REDIRECT_URIS`).

Signing keys are generated when the application starts, so issued tokens, codes and refresh tokens stop working after a restart. The Keycloak SSO button is separate and unchanged.

### Mobile app sign-in (Android and iOS)

The Android and iOS apps can use the same sign-in methods as the web site. Each method ends in the normal bank bearer token, so everything after sign-in is unchanged. The apps ask the server what to offer with `GET /api/v1/auth/options` and hide any method the server does not provide.

| App button | What happens | Server endpoint that returns the bank token |
|---|---|---|
| Sign in with OAuth 2 | The app opens the built-in `/idp/authorize` in the system browser with PKCE, `state` and `nonce`, and gets `digitalbank://oauth/callback?code=...`. It swaps the code at `/idp/token` and sends the ID token on. | `POST /api/v1/auth/oauth2` (`id_token`, `nonce`) |
| Sign in with SSO | The same, against Keycloak with the public client `digitalbank-mobile` (only shown when `io.digisic.sso.enabled=true`). The bank checks the access token with Keycloak. | `POST /api/v1/auth/sso` (`access_token`) |
| More sign-in options | The web sign-in options open in a browser sheet (Android: an in-app web view). When one succeeds the server redirects to `digitalbank://signin?code=...`, a one-time code valid for 60 seconds. | `POST /api/v1/auth/handoff` (`code`) |

Keycloak: the realm file in `deploy/keycloak` now includes the public client `digitalbank-mobile` (redirect `digitalbank://oauth/callback`, PKCE S256). A Keycloak that is already running keeps its old realm, so add that client in its admin console (client authentication off, standard flow on, valid redirect URI `digitalbank://oauth/callback`, Proof Key for Code Exchange method S256), or recreate the realm from the file.

The web sign-in is entered through `/login-options?app=mobile`, so every sign-in page listed in the table above, including the math, robot, slider, tile and honeypot checks, is available in the apps through "More sign-in options" with no app change; the flag lasts for that browser session only and changes nothing for normal web users.

Already available: the simple form sign-in, form tokens (Correlation mode), bearer tokens from `POST /api/v1/auth`, and session cookie replay. TOTP and other multi-factor sign-in are not included.
