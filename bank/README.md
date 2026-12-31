# Digital Bank (Generation One)

Digital Bank is a sample application that was developed for exploratory purposes to examine development frameworks and techniques. The application is an example online digital banking application with integrations into other services.

## Getting Started

* Using either an Eclipse IDE or IntelliJ, import the source code as an Existing Maven Project. 

## Prerequisites

* Install a [Java SDK](https://adoptium.net/) 17 or later
  * The application is built with Spring Boot 3.3 and compiled for Java 17. The Docker image runs on JDK 21.
* Install [Apache Maven](https://maven.apache.org/install.html) 3.6.3 or later (or use the included `mvnw` wrapper)
* Install [Eclipse IDE](https://www.eclipse.org/ide/), [Spring Tools Suite](https://spring.io/tools) or [IntelliJ](https://www.jetbrains.com/idea/)

## Executing Tests

* JUnit Tests - Execute "mvn clean test"
  * Unit tests live under `src/test/java` (currently statement CSV export tests).
* Serenity BDD Acceptance Tests - Execute "mvn clean verify"
  * Serenity BDD tests use Cucumber Feature file definitions. 
    * UI Tests are executed using the Selenium Java framework.
    * API Test are executed using the Rest Assured Java framework.
  * Use '-Dcucumber.options="--tags {tag}"' maven command line option to filter test execution based on Feature or Scenario tags defined within the [feature files](src/test/resources/features).

## Packaging

* To create a deployment package, execute "mvn clean package -DbuildNumber={###}"
  * The WAR is written to `target/bank.war`.
* To create a new Docker image, run the package step first and then execute "docker build -t {imageName}:{imageTag} ."
  * The [Dockerfile](Dockerfile) is based on `tomcat:11.0.27-jdk21-temurin-jammy` and copies `target/bank.war` and its configuration into Tomcat.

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
* [Docker Compose Deployment](../deploy/docker-compose)
  * Deploy Digital Bank as a full stack to enable all services.
  * Use 'docker compose -f [DOCKER_COMPOSE_FILE_NAME] up -d'.
    * [H2 In-Memory Database Deployment](../deploy/docker-compose/docker-compose-h2.yml)
    * [MS SQL Server Database Deployment](../deploy/docker-compose/docker-compose-mssql.yml)
    * [MySQL Database Deployment](../deploy/docker-compose/docker-compose-mysql.yml)
    * [PostgreSQL Database Deployment](../deploy/docker-compose/docker-compose-postgres.yml)
* [Kubernetes Deployment](../deploy/k8s)

## Feature Toggles

Opt-in UI features are listed in the user (avatar) menu and can be switched on and off by each signed-in user.

* Toggle state is stored per user in the `user_feature_flag` table, so it persists across sessions and restarts and does not affect other users. The table is created automatically by Hibernate (`spring.jpa.hibernate.ddl-auto=update`). With the H2 in-memory database it is reset when the application restarts.
* Changes apply immediately without reloading the page. For example, turning on **Highlight New Deposits** shows a "NEW" badge on deposits made in the last 2 minutes, and turning it off removes the badges.
* To add a feature, add an entry to the `Feature` enum (key, menu label, Font Awesome icon and badge lifetime). It then appears in the menu automatically. Templates can check it with `@featureFlags.isEnabled('key')` or `@featureFlags.isRecent('key', date)`.
* Administrators can view and set flags per customer or for everyone under **Administration > Feature Flags**.

## Customer Features

All features below are in the web UI side menu. Their tables are created automatically by Hibernate. Money always moves through `AccountService`, so balances and transaction history stay consistent.

| Feature | URL | What it does |
|---|---|---|
| Send Money (P2P) | `/payments/send`, `/payments/history` | Pay another Digital Bank customer by email, with a review step. Limits are $2,500 per payment and $5,000 per day. The recipient gets a notification. |
| Savings Goals | `/goals` | Goals linked to a savings account. Contributions and withdrawals move real money between checking and savings. |
| Budgets & Insights | `/budgets` | Monthly budgets per category, spending by category, a 6-month spending vs income chart and top merchants. Transfers between your own accounts are excluded. |
| Bill Pay | `/billpay` | Saved payees and one-time, weekly, every-2-weeks or monthly payments from checking. Payments dated today are sent immediately; later ones are run by `BillPayScheduler` every hour (`io.digisic.bank.billpay.cron`, default `0 0 * * * *`) and at startup, which catches up missed payments. Monthly payments keep their day of the month (the 31st falls back to the last day of shorter months). A payment with insufficient funds is recorded as failed rather than overdrawing the account. Limit $25,000 per payment. |
| Disputes | `/disputes` | Dispute any debit (except transfers between your own accounts) from the last 120 days, from this page or the **Dispute** link next to a transaction on the checking/savings pages. Disputes can be withdrawn while under review. Admins refund or reject them under **Dispute Reviews**; a refund credits the amount back to the original account as a `RFD` transaction. |
| Recurring Charges | `/recurring` | Detects subscriptions and repeating bills in the last 12 months of debits: the same merchant (numbers and reference codes ignored) charged at least 3 times weekly, every 2 weeks, monthly or quarterly, with every amount within 30% of the median. Shows monthly/annual cost, next expected charge, price increases and charges that have stopped. |
| Notifications | header bell, `/notifications` | The bell shows the 8 latest notifications with an unread badge, colour-coded icons by type and relative times; clicking one marks it read and opens the related page, and **Mark all as read** works in place. `/notifications` lists everything grouped by day, with an Unread filter, mark read/unread, delete and **Clear read**. Sent for P2P money received, new accounts, loan decisions and payoff, scheduled Bill Pay payments (paid or failed), dispute decisions and reaching a savings goal. Create notifications with `NotificationService.notify(user, type, content, link)`; links must be in-app paths such as `/billpay`. |
| Statements | `/statements` | Monthly or custom-range statements, with a print / save-as-PDF view and a CSV download. CSV text cells are protected against spreadsheet formula injection. |
| Card Controls | `/cards` | One debit card per checking account. Freeze/unfreeze, online/international/ATM/contactless switches, daily limits, and report lost or stolen (reissues the card). |
| Loans | `/loans/apply`, `/loans` | Personal (`PLN`, added at startup), Auto (`AUT`) and Mortgage (`MRG`) loans. The instant decision is based on debt-to-income: up to 36% is approved, up to 45% or amounts over $250k go to review, and anything higher is declined. Approved loans become loan accounts (balance = amount owed), are paid into checking and show a repayment schedule. Interest does not accrue. |

### Display currencies

Use the currency picker in the top header (it replaces the US flag) to show amounts in USD, EUR, GBP, CAD, AUD, JPY, CHF, INR, MXN or CNY. The choice is saved per user in the `user_currency` table.

* Accounts and transactions are always held and processed in USD. Balances, transactions, totals, charts, limits and messages are shown in the selected currency.
* Amounts are also **entered** in the selected currency (deposit, withdraw, transfer, Send Money, opening deposits, goals, budgets, bill pay, card limits, loans, VISA transfer, credit application income). `DisplayCurrencyFilter` converts those form fields to USD, rounded to the cent, before the controllers see them, so business rules and limits still apply in USD. Because of that rounding, a converted amount can differ by one cent or penny from what was typed.
* After a validation error, amount fields show the value exactly as the user typed it.
* Statements and CSV exports always use USD.
* Rates are fixed demo values (units per 1 USD) in the `fx_rate` table, seeded on startup. Admins can edit them under **Administration > Exchange Rates**. Changes are audited as `ADMIN_FX_RATE`.
* Templates format money with the `@money` bean: `@money.fmt(amount)`, `@money.signed(amount)`, `@money.usd(amount)`, `@money.input(amount)` for pre-filling inputs and `@money.localize(message)` for messages containing `$` amounts. Page scripts use `window.dbMoney` (`format`, `formatLocal`, `convert`, `input`). Any new amount field must also be added to `DisplayCurrencyFilter`.

New features that store per-user data implement `UserDataCleanup`, so **Delete Data** and user deletion remove that data too.

**Create Data** (avatar menu, `/user/create-data`) adds an individual savings and checking account and then fills in any missing demo data for the signed-in user: a second checking account, savings goals, budgets with spending and subscription history, bill pay payees and schedules, and a sample dispute. For `jsmith@demo.io` / `nsmith@demo.io` it also recreates their shared joint accounts (Delete Data by `jsmith`, the joint owner, removes them for both). The `POST /api/v1/user/{id}/data/create` API still creates only the two individual accounts.

## Administration

Sign in as `ksmith@demo.io` / `Demo123!` (Keith Smith) to see the **Administration** menu. `/admin/**` requires `ROLE_ADMIN`; other users get HTTP 403.

* `ksmith@demo.io` is the default web administrator. It has `ROLE_USER`, `ROLE_ADMIN` and `ROLE_API`, so it can do everything `admin@demo.io` can do and can also sign in to the web UI. Its avatar is `static/images/avatar/marvin.png`. Users can have their own avatar via `UserProfile.avatar`, a path relative to `/images/`.
* `admin@demo.io` is API-only by design. It has no `ROLE_USER`, so web sign-in is refused and recorded as a failed sign-in. On startup any `ROLE_USER` left from earlier versions is removed.
* Admin is a role. Grant or revoke it for any user under **Customers > (customer) > Grant/Revoke admin**.
* Administrators land on the **Admin Dashboard** after signing in, and the **Administration** menu is shown at the top of the left panel. Customers still land on `/home`.

* **Admin Dashboard** (`/admin`): customers, deposit and loan totals, 24-hour activity, flagged transactions, sign-ins and a 14-day volume chart.
* **Customers** (`/admin/customers`): search, then view a customer's profile (SSN masked), accounts, transactions, flags and audit trail. Actions are lock/unlock, enable/disable, reset password (shows a one-time temporary password) and grant/revoke admin. Admins cannot change their own account, and the last admin cannot be removed.
* **Transaction Monitor** (`/admin/transactions`): filter all transactions. Amounts of $5,000 or more and overdraft activity are flagged.
* **Loan Reviews** (`/admin/loans`): approve or decline loan applications that need manual review. Approval pays out the loan.
* **Dispute Reviews** (`/admin/disputes`): refund or reject customer transaction disputes. Rejecting requires a note, which the customer sees.
* **Audit Log** (`/admin/audit`): sign-ins, failed sign-ins, admin actions, feature toggles and customer money and card actions, stored in the `audit_event` table. Each event records the client IP address and its location.
  * Each event also records its **channel**: Web, Android app, iOS app, API client, or System (scheduled jobs). It also records the client: browser and OS for web, the app version for mobile, or the User-Agent for other API clients. The log can be filtered by channel, including a combined "Mobile apps" option. The Admin Dashboard splits 24-hour sign-ins by channel.
  * Mobile apps identify themselves with the headers `X-Client-Platform: android` or `ios` and `X-Client-Version: <app version>`, sent on every API call including `/api/v1/auth`. Without these headers, `/api/v1` calls are classified by User-Agent: OkHttp/Dalvik → Android, CFNetwork/Darwin/Alamofire → iOS, anything else → API client.
  * Failed API sign-ins are audited too. Audit events are written in their own transaction, so they're kept even when the action they record fails.
  * The IP comes from the first `X-Forwarded-For` (or `X-Real-IP`) hop, so it is correct behind an ingress or proxy. If the app is reachable directly, clients can set that header themselves.
  * Loopback and private addresses are labelled `Localhost` or `Private network` without a lookup. Public addresses are looked up through [ip-api.com](https://ip-api.com) and cached in memory.
  * Settings: `io.digisic.audit.geo.enabled` (default `true`; set `false` to record the IP only), `io.digisic.audit.geo.url` (default `http://ip-api.com/json/{ip}?fields=status,city,regionName,country`) and `io.digisic.audit.geo.timeout-ms` (default `1500`). A failed or timed-out lookup is recorded as `Unknown`.
* **Demo Reports**: the earlier static report pages, now admin-only.

### Concurrent sessions

By default the same username can be signed in from any number of browsers or virtual users at once (`io.digisic.max.sessions=-1`, or `IO_DIGISIC_MAX_SESSIONS` in Docker Compose). This suits load tests that share one account. Set a positive number to cap sessions per user; logins beyond the cap are rejected. Locking or disabling a customer blocks new sign-ins but does not end sessions that are already active.

## Troubleshooting API 403 Responses in Docker

Enable temporary security diagnostics on the **bank** container by adding these JVM
options to its existing `CATALINA_OPTS` environment variable. Preserve any options
already present:

```text
-Dlogging.level.org.springframework.security=DEBUG -Dlogging.level.org.springframework.security.web.FilterChainProxy=TRACE -Dlogging.level.org.springframework.security.authorization=TRACE -Dlogging.level.org.springframework.web.cors.DefaultCorsProcessor=DEBUG -Dlogging.level.org.springframework.web.servlet.DispatcherServlet=DEBUG -Dspring.mvc.log-request-details=false
```

For Docker Compose, merge the following into the bank service's `environment`
section, retaining any existing `CATALINA_OPTS` options:

```yaml
environment:
  CATALINA_OPTS: >-
    -Dlogging.level.org.springframework.security=DEBUG
    -Dlogging.level.org.springframework.security.web.FilterChainProxy=TRACE
    -Dlogging.level.org.springframework.security.authorization=TRACE
    -Dlogging.level.org.springframework.web.cors.DefaultCorsProcessor=DEBUG
    -Dlogging.level.org.springframework.web.servlet.DispatcherServlet=DEBUG
    -Dspring.mvc.log-request-details=false
```

Recreate the bank service using your existing Compose file and service name:

```bash
docker compose -f <compose-file> up -d --no-deps --force-recreate <bank-service>
docker logs --since 5m --timestamps --follow <bank-container>
```

For `docker run`, add the same options with `-e CATALINA_OPTS='...'` when
recreating the container, preserving its existing ports, mounts, networks and other
environment variables. A restart alone does not apply changed container environment
variables. No image rebuild is needed. Container recreation interrupts service;
check database persistence first, especially when using an in-memory H2 database.

Reproduce once from each device and record the time, method, path and response
status. Check the following:

* The create-user URL is `/bank/api/v1/user?role=USER`, not
  `/bank/api/v1/api/v1/user?role=USER`. Security filters can reject an incorrect
  URL before Spring MVC reports that no endpoint matches it.
* Send `Authorization: Bearer <token>` on the POST. A browser login cookie is not
  sufficient for the stateless API. Authenticate through `POST /bank/api/v1/auth`
  using an API administrator account. Use HTTPS when sending credentials or tokens.
* API access requires `ROLE_API`; creating users additionally requires
  `ROLE_ADMIN`. The query parameter `role=USER` selects the new user's role and
  does not grant permissions to the caller.
* Look for anonymous authentication, authorization denied messages and the
  selected filter chain. An invalid or expired JWT is explicitly rejected with
  HTTP 400 by this application's JWT filter; missing authentication or insufficient
  permissions can result in HTTP 403. Tokens expire after one hour.
* For browser-based clients, compare `Origin` headers and any `OPTIONS` preflight
  requests. The API chain has no explicit CORS configuration; a preflight may be
  rejected before the POST is sent. A non-browser HTTP client does not enforce CORS.
* CSRF is disabled in both security chains, so a missing CSRF token is not the
  expected cause with this configuration.

The Docker image uses an external Tomcat. Its access logs are under
`/usr/local/tomcat/logs`; embedded-server `server.tomcat.accesslog.*` properties do
not configure this Tomcat. Inspect the available log files with:

```bash
docker exec <bank-container> ls -l /usr/local/tomcat/logs
```

If the failed request has no corresponding application or Tomcat access-log entry,
check reverse-proxy, load-balancer or WAF logs to establish whether it reached the
container. Compare the successful and failing requests' paths, authorization
presence, origins and redirects without recording token values.

### Targeted JWT Diagnostics

If the API request remains anonymous despite the client reporting a Bearer header,
the JWT filter also provides DEBUG diagnostics without logging header values,
tokens, credentials, bodies or user identifiers. This diagnostic code requires
rebuilding the bank WAR and Docker image and deploying the new image first; it is
not enabled by adding options to an older image.

Append this option to the bank service's existing `CATALINA_OPTS` and recreate it:

```text
-Dlogging.level.io.digisic.bank.security.JwtTokenFilter=DEBUG
```

Compare a failing request with a successful request from another client:

* `authorizationHeaderCount=0`: no Authorization header reached the filter.
* `authorizationHeaderCount=1, bearerPrefixRecognized=false`: the first header
  value did not start with the exact `Bearer ` prefix.
* A count greater than one: duplicate headers arrived; the token resolver uses
  the first header value. Remove duplicate or inherited client authentication.
* `tokenNonEmpty=false` with a recognized prefix: the header contains no token.
* `JWT authentication established: authenticated=true`: token validation and
  authentication succeeded; investigate later authorization decisions if denied.
* `JWT rejected: invalid or expired token`: validation rejected the token and the
  filter returned HTTP 400.

Use the log timestamp and request thread to correlate these messages with the
surrounding Spring Security request logs. If a header is missing, compare client
redirect handling and proxy header forwarding; its absence alone does not identify
which component dropped it. Do not configure access logs to print Authorization.

Remove the added JVM options and recreate the container after diagnosis. These
settings avoid intentionally logging request bodies or authorization headers, but
framework security logs can still contain user identifiers and request parameters.
Restrict log access and redact tokens, passwords and personal data before sharing.
Do not enable global security debug mode or full HTTP header/body logging.

## Interfaces

* Web Interface @ https://{hostname}:{port}/bank
  * Sample user data is created when the application is started. User credentials for these users are as follows:
    * jsmith@demo.io/Demo123!
    * nsmith@demo.io/Demo123!
  * Administrator (web back office and API): ksmith@demo.io/Demo123!
* Swagger UI @ https://{hostname}:{port}/bank/swagger-ui.html
  * The API Admin user credentials are as follows:
    * admin@demo.io/Demo123!

## Mobile / Customer REST API

Everything a customer can do on the web (except administration) is also available under `/bank/api/v1`, for the Android app and API demos. Administration stays web-only (and on the existing `ROLE_ADMIN` APIs).

* **Session:**
  * `POST /api/v1/auth` takes a JSON body `{"username","password"}`. Query parameters still work for older clients. It returns `{authToken, tokenType, expiresIn, expiresAt}`; tokens last 1 hour.
  * `POST /api/v1/auth/refresh` exchanges a valid token for a new one.
  * Public `POST /api/v1/register` takes the same body as the admin create-user API.
  * `POST /api/v1/user/data/create` and `/delete` are the API equivalents of Create Data and Delete Data for the signed-in user.
* **Roles:** customers need the `API` role. Mobile and web sign-ups get it automatically, as do the sample users.
* **Feature endpoints:**
  * `me/summary`
  * `currencies` and `user/currency`
  * Send Money: `p2p`, `p2p/limits`, `p2p/preview`
  * Bill Pay: `billpay/payees`, `billpay/payments`, `billpay/history`, `billpay/summary`
  * `goals`
  * `insights`, `budgets` and `recurring`
  * `account/{id}/statement`, as JSON or CSV
  * `cards`
  * Loans: `loans/products`, `loans/quote`, `loans/applications`, `loans/{id}/payments`
  * `notifications`
  * `disputes`
* **How the endpoints work:** each one calls the same service as the web page (`controller/mobile`), so the rules and limits are identical. Amounts are always USD; the display currency is only a preference.
* **Errors:** JSON `{status, error, message}`. 400 for validation and business rules, 403 for not allowed (including admin-only endpoints), 404 for not found or not yours, 409 for state conflicts.
* **Idempotency:** money-moving POSTs accept an `Idempotency-Key` header. Repeating a key within 24 hours returns the first result without moving money again. The keys are kept in memory, so they're lost on restart.
* **Account endpoints:** non-admin callers can only use accounts they own or co-own. `POST /account/{id}/transfer` only moves money between the caller's own accounts; use Send Money to pay someone else. Transactions are returned newest first, with optional `?page=&size=`.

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

## Multi-vertical demo platform

The same application now hosts fourteen demo verticals. Financial is the original digital bank (`/home`); the others live under `/v/{vertical}`:

| Key | Demo | Industry |
|-----|------|----------|
| financial | DigiBank | Financial services |
| retail | DigiShop | Retail (basket, coupons, reviews) |
| travel | DigiTravel | Travel (flights/hotels, seat inventory) |
| grocery | DigiGrocer | Retail - groceries (delivery slots) |
| health | DigiHealth | Healthcare (appointments, prescriptions, labs; patient billing with cost estimates, itemised statements and payment plans; Patient, Doctor, Pharmacist and Billing officer scenarios) |
| insurance | DigiCover | Insurance (quote, policy, claim) |
| telecom | DigiMobile | Telecom (plans, devices, top-ups, usage) |
| logistics | DigiShip | Logistics (shipments, tracking events) |
| gov | DigiGov | Public sector (applications, appointments) |
| utilities | DigiPower | Utilities (meter readings, bills, outages) |
| manufacturing | DigiForge | Manufacturing (parts, work orders through quality check, machine incidents) |
| streaming | DigiStream | Entertainment and streaming (plans, subscriptions, watchlist, ratings) |
| realestate | DigiHomes | Real estate (listings, viewings, offers, and a rental flow from application to lease and rent; Buyer or renter and Estate agent scenarios) |
| crm | DigiCRM | Customer relationship management (pipeline board, leads that convert to account + contact + deal, accounts, contacts, activities, cases; Sales rep and Sales manager scenarios) |
| events | DigiEvents | Live events and ticketing (shows, a flash-sale show with 40 tickets, per-order limit, ticket orders paid through the payment service, cancel and refund, check-in) |
| delivery | DigiDelivery | Food delivery (menu from local kitchens, basket, courier assigned by the dispatch service, order that moves on its own from placed to delivered with a moving courier position) |
| wallet | DigiWallet | Digital wallet (account application with an identity check, manual review and approval, wallets, top-ups and payments) |
| policy | DigiPolicy | Governance, risk and compliance: Policy & Control Hub (see below) |

### Vertical screen layouts

Each vertical has its own look, set in its `VerticalDef` with `.look(nav, skin, homeKind)`, and does not follow the Digital Bank layout (the bank itself is unchanged).

* **Navigation**: `top` (a bar across the top: DigiShop, DigiGrocer, DigiTravel, DigiMobile, DigiGov, DigiStream, DigiHomes) or `side` (a coloured side menu: DigiHealth, DigiCover, DigiShip, DigiPower, DigiForge, DigiCRM).
* **Skin**: colours, type and corner style per vertical (`vt-skin-*` in `css/vertical-layouts.css`).
* **Home screen**: `storefront`, `travel`, `health`, `crm`, `tracker` or the default `dashboard` (templates `vertical/home-*.html`).
* **List views**: set per entity with `.view(...)`: `board` (one column per status: pipeline, cases, claims, work orders), `tickets` (boarding-pass cards), `cards`, `agenda` (dated rows), or the default table / catalogue grid.
* **Desktop**: the separate Perforce Demos Windows app (tiles, a branded login per demo, then the demo; the bank has its own app) reads the same settings from `/api/v1/verticals/{key}/meta` (`nav`, `skin`, `homeKind`, `kpis`, per entity `view`) and the demo tiles and login pages from `GET /api/v1/verticals/public` (no sign-in) and draws the matching layout.
* **Database**: DigiCRM adds Flyway migration `V20__crm.sql`, so redeploy the server image to pick it up.

### Demo controls and external services

Administrators can make the demos behave like a test target from **Demo controls** (in the user menu of every demo, or `/bank/admin/demo-controls`):

* Per demo: on/off, added latency, error rate, a capacity limit (requests at once; above it callers get 503), **UI drift** (element ids change every time you save, so recorded scripts stop finding them; for self-healing demos) and **visual defects** (misaligned buttons, clipped titles, overlaps, low contrast; for visual validation demos).
* Presets in one click: All clean, Traffic surge, Slow back end, Slow flaky payments, Payment gateway down, UI drift, Visual defects.
* External services the demos call: payment gateway (DigiShop pay, DigiEvents, DigiDelivery, DigiWallet, DigiHealth statements and instalments, DigiHomes lease signing and rent), identity check (DigiWallet, DigiHomes rental applications), insurance eligibility (DigiHealth booking and cost estimates), courier dispatch (DigiDelivery). Each runs **Built-in** (a simulator in the server) or **External** (the call goes to an address you enter, for example a BlazeMeter Service Virtualization service). The page lists the most recent calls.
* Built-in behaviour is predictable: a payment whose cents are .13 is declined, an amount over 5000 is declined, a name containing FAIL fails the identity check, REVIEW goes to manual review, and a user name containing "uninsured" is not eligible for a health booking or cost estimate.
* The simulators are also open for recording proxies and scripts at `/bank/ext` (POST `/payments/authorize`, `/payments/refund`, `/identity/verify`, `/eligibility/check`, `/dispatch/assign`).
* Script access (administrator bearer token): `GET /api/v1/demo-controls`, `PUT /api/v1/demo-controls/demos/{key}`, `PUT /api/v1/demo-controls/services/{key}`, `POST /api/v1/demo-controls/presets/{name}`, `GET /api/v1/demo-controls/calls`. See `demo-scripts/controls.sh`.
* Database: Flyway migrations V21 (controls), V22 (events), V23 (delivery) and V24 (wallet), so redeploy the server image to pick them up.

### My demo (any signed-in user) and recurring payments

* **My demo** (user menu of every demo, or `/bank/my-demo`) lets a normal user set a demo up for their own login: added delay and errors, UI drift, visual defects per demo or for all demos, and their own address for each outside service (their own virtual service). Settings apply only to that user's requests and end after the minutes they choose (5 to 480). Personal service addresses must be `https://`, reachable from the internet, with no user name or password; private and local addresses are refused unless the server is started with `io.digisic.platform.user-services.allow-private=true`. Script access: `GET/DELETE /api/v1/my-demo`, `PUT /api/v1/my-demo/demos/{key|all}`, `PUT /api/v1/my-demo/services/{key}`, `GET /api/v1/my-demo/calls`.
* **Scenario flags** (My demo, "My scenario flags", or the API) play a named situation out for one user in one demo, decided on the server so the web pages, Android, iOS, Windows apps and scripts all see the same thing. A flag applies only to that user's requests and ends after the minutes chosen (5 to 480, default 60). Setting a demo's flags replaces what was on for it; an empty list switches them off.

| Demo | Flag | What the user sees |
|---|---|---|
| DigiShop | `payment-declined`, `out-of-stock` | card refused on Pay now; checkout stops, item sold out |
| DigiDelivery | `payment-declined`, `dish-unavailable`, `courier-late`, `dispatch-down` | card refused; a dish has run out; courier ETA 25 minutes longer; no courier available |
| DigiDelivery | `location-new-york`, `location-london`, `location-paris`, `location-sydney`, `location-singapore` | pretend to be in that city: orders are delivered there and the kitchen is placed 1.5 to 3 km away, whatever the device location (without a flag the device location is used, then the server default city) |
| DigiHealth | `not-eligible`, `insurer-down`, `slot-taken`, `payment-declined`, `coverage-lapsed` | insurer refuses cover; eligibility check unavailable; slot just taken; card refused on a bill; estimates fall back to self-pay |
| DigiHomes | `payment-declined`, `screening-fails`, `referencing-down` | card refused on lease or rent; application fails screening; referencing unavailable |
| DigiEvents | `payment-declined`, `sold-out` | card refused; show sold out at checkout |
| DigiWallet | `identity-review`, `identity-rejected`, `topup-fails`, `payment-declined` | application waits for review; application rejected; top-up fails; payment refused |

API (signed-in user's own token): `GET /api/v1/my-demo/flags` (all flags and whether each is on), `PUT /api/v1/my-demo/flags/{demo}` with `{"flags":["payment-declined"],"minutes":30}`, `DELETE /api/v1/my-demo/flags` (all off). `GET /api/v1/verticals/{demo}/meta` lists the flags that are on in `scenarioFlags`, so an app can show a banner. Flags are cleared by "Clear everything" on My demo.

**Look and accessibility flags** (demo `ui`, applies to every demo web page for that user): `PUT /api/v1/my-demo/flags/ui` with `{"flags":["dark-mode","large-text"],"minutes":30}`, or tick them under "Look and accessibility (all demos)" on **My demo**. Two quick set-ups are on the page: "Accessible set-up" and "Fails basic accessibility checks".

| Kind | Flags |
|---|---|
| Good variants | `high-contrast`, `large-text`, `dark-mode`, `reduced-motion`, `strong-focus`, `compact`, `rtl` |
| Deliberate defects, for test tools to find | `no-labels`, `no-alt`, `low-contrast`, `no-focus`, `small-targets`, `heading-order`, `no-lang`, `keyboard-trap` |

They rewrite only the HTML of the signed-in user's own `/v/...` pages (not the API, not other users, not sign-in pages). The Android, iOS and Windows Demos apps follow `dark-mode` and `high-contrast` (Android and iOS also `large-text`); the other flags change the web pages. `GET /api/v1/verticals/{demo}/meta` lists the user's active ones in `uiFlags`.
* **Recurring payments** (Bill Pay in Digital Bank): schedules repeat weekly, every two weeks or monthly and run from a scheduler (every hour and at start-up; change it with `io.digisic.bank.billpay.cron`). Sample data now includes a weekly gym payment, a two-weekly car loan, and a monthly tuition payment that fails with insufficient funds. The feature can be switched on or off per user (avatar menu, "Recurring payments", or **My demo**); when off, only one-time payments can be scheduled and repeating schedules are paused. **My demo** can make a user's schedules due now and run them; administrators can run everything due from **Demo controls** or `POST /api/v1/demo-controls/recurring/run`.
* Creating and using virtual services for the outside services, with all payloads: `demo-scripts/VIRTUAL-SERVICES.md` and `demo-scripts/virtual-services/openapi.yaml`.
* Database: Flyway migration V25 adds the personal-controls and visit tables, V26 the per-user scenario flags, V27 the DigiHomes rental tables (applications, leases, rent payments) V28 the DigiHealth billing tables (price list, cover, estimates, statements and lines, payment plans, instalments) and V29 the kitchen position on DigiDelivery orders. The server default delivery city can be set with io.digisic.platform.delivery.default-lat and default-lng (New York by default). Load data, delete data, demo reset and the migrations were run on H2 and PostgreSQL 16; MySQL and SQL Server use portable SQL but were not run.

Role scenarios (health: patient, doctor, pharmacist, billing; realestate: buyer, agent) can be used over the API with `?role=patient` on the create and action calls and on `/verticals/{key}/meta`.

### DigiPolicy: Policy & Control Hub (open website, no login)

A public knowledge-base website with its own look (not the DigiBank layout), built to give recordings and HAR captures many different, deep journeys with lots of cross-links. The home page tile opens `/bank/policy` directly: no sign-in, registration or demo menu.

* **Four levels of depth**: Domain (8) > Policy (21) > Control (34) > Procedure (24), plus knowledge articles (15) and frameworks (7). Around 500 distinct URLs once filters are counted.
* **Cross-references**: 70+ links between any two kinds of node (Depends on, Implements, See also, Evidence for, Escalates to). Every detail page shows *Related nodes* and *Referenced by*.
* **Industry lenses**: Enterprise, Finance, Healthcare, Retail, Public Sector and Technology. Open `/policy/lens/{code}` (ENT, FIN, HLT, RET, PUB, TEC), use the lens filter on any list, or search a lens name.
* **Search and filters**: `/policy/search?q=`, plus filters for domain, lifecycle, control type, risk, framework and article category.
* **Actions without an account**: acknowledge a policy, request an exception (then track it by reference), and rate an article. Entered names are free text, so use made-up names.
* Example journeys: Domain > Policy > Control > Procedure > related article; Industries > a lens > a policy > a cross-reference > a framework > its controls; Search "Healthcare" > policy > acknowledge; Policy > Request an exception > track it.
* Main URLs: `/policy`, `/policy/domains`, `/policy/policies`, `/policy/controls`, `/policy/procedures`, `/policy/knowledge`, `/policy/frameworks`, `/policy/industries`, `/policy/{domain|policy|control|procedure|article|framework}/{id}`.

* **REST API**: `/api/v1/verticals/{vertical}/{entity}` using the normal JWT from `/api/v1/auth`.
* **Schemas**: Flyway migrations in `src/main/resources/db/migration` (history table `platform_schema_history`) run on every start, then `SchemaVerifier` checks every vertical table and column against its definition. Set `io.digisic.platform.schema.fail-on-mismatch=false` to only warn. Works on H2, MySQL, PostgreSQL and SQL Server.
* **Adding a vertical**: add a migration `V{n}__name.sql`, a `VerticalModule` class in `io.digisic.bank.platform.verticals` (entities, actions, seed data) and it appears in the menus and API automatically.

### Landing page and direct links
* `/` is a public landing page describing every demo, with an **Open demo** button per card.
* `/demo/{key}` is a public, shareable page per demo (for example `/demo/retail`, `/demo/insurance`); `/demo/financial` is the bank.
* `/v/{key}` (and any page below it, such as `/v/retail/product`) is a direct link into the demo. If you are not signed in you are asked to sign in and then returned to that exact page.
* The signed-in bank home is still `/home`.

### Docker / Tomcat notes
* The server root (`http://host:8080/`) now redirects to the landing page at `/bank/`. The previous marketing page is still available at `/digitalbank.jsp`. Rebuild the image (`mvn package`, then `docker build`) to pick this up.
* Platform schema migrations are run by `PlatformMigrator` after Hibernate has updated the bank tables, not by Spring Boot's Flyway auto-configuration (`spring.flyway.enabled=false`). This is required for deployments that set `spring.jpa.defer-datasource-initialization=true`, where Boot's own Flyway wiring fails with "Circular depends-on relationship between 'flyway' and 'entityManagerFactory'".
