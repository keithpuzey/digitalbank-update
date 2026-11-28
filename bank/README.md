# Digital Bank (Generation One)

Digital Bank is a sample application that was developed for exploratory purposes to examine development frameworks and techniques. The application is an example online digital banking application with integrations into other services.

## Getting Started

* Using either an Eclipse IDE or IntelliJ, import the source code as an Existing Maven Project. 

## Prerequisites

* Install [Java SDK](https://openjdk.java.net/)
  * [Java SDK 8](https://www.oracle.com/technetwork/java/javase/downloads/jdk8-downloads-2133151.html) - Required only for JUnit tests using CodeSV mock services.
* Install [Apache Maven](https://maven.apache.org/install.html)
* Install [Eclipse IDE](https://www.eclipse.org/ide/), [Spring Tools Suite](https://spring.io/tools) or [IntelliJ](https://www.jetbrains.com/idea/)

## Executing Tests

* JUnit Tests - Execute "mvn clean test"
* Serenity BDD Acceptance Tests - Execute "mvn clean verify"
  * Serenity BDD tests use Cucumber Feature file definitions. 
    * UI Tests are executed using the Selenium Java framework.
    * API Test are executed using the Rest Assured Java framework.
  * Use '-Dcucumber.options="--tags {tag}"' maven command line option to filter test execution based on Feature or Scenario tags defined within the [feature files](src/test/resources/features).

## Packaging

* To create a deployment package, execute "mvn clean package -DbuildNumber={###}"
* To create a new Docker image, update the [Dockerfile](Dockerfile) with the latest build number and then execute "docker build -t {imageName}:{imageTag} ."

## Deployment

Digital Bank can be deployed as a single standalone application service or be deployed and configured to integrate with Digital Credit.

* [WAR Package Deployment](https://dl.bintray.com/digisic/digitalbank/)
  * Apache Tomcat version 8.5 or higher
    * Deployment does not work with Apache Tomcat 7.x
  * Copy the WAR file into an existing Tomcat instance under ${catalina.base}/webapps folder. 
  * (Optional) Copy the digitalbank.properites file into the ${catalina.base}/conf folder. 
    * Use to customize the configuration of the application.
    * The digitalbank.properties file is configured to be a "watched resource" in the deployment context. Any updates to the digitalbank.properties file will automatically trigger Tomcat to recycle the application to pick up the new changes.
  * Start the Tomcat service.
  * A digitalbank.log file will be created within ${catalina.base}/logs.
* [Docker Deployment](https://hub.docker.com/r/digisic/digitalbank)
  * Deploy Digital Bank as a standalone service.
* [Docker Compose Deployment](docker-compose)
  * Deploy Digital Bank as a full stack to enable all services.
  * Use 'docker-compose -f [DOCKER_COMPOSE_FILE_NAME]'.
    * [H2 In-Memory Database Deployment](docker-compose/docker-compose-h2.yml)
    * [MS SQL Server Database Deployment](docker-compose/docker-compose-mssql.yml)
    * [MySQL Database Deployment](docker-compose/docker-compose-mysql.yml)
    * [PostgreSQL Database Deployment](docker-compose/docker-compose-postgres.yml)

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
