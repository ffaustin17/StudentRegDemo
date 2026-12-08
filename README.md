# StudentRegDemo Automated Testing Lab

[![Testing pipeline](https://github.com/ffaustin17/StudentRegDemo/actions/workflows/workflow.yml/badge.svg?branch=master)](https://github.com/ffaustin17/StudentRegDemo/actions/workflows/workflow.yml)

Final lab for UCA CSCI 4325 Software Testing. This project demonstrates an automated pipeline for a React/TypeScript student-registration UI and a Java 25 Spring Boot API backed by an in-memory H2 database. It builds on [the instructor's starter](https://github.com/jbaarsch-uca/StudentRegDemo).

## What the pipeline checks

| Lab checks | Implemented with | Failure behavior |
|---|---|---|
| Backend unit tests | JUnit/Mockito, `backend/pom.xml` | Maven fails if any test fails |
| Frontend unit tests | Vitest + React Testing Library | Vitest fails on assertion or setup errors |
| Coverage and threshold | JaCoCo, **80% backend branch coverage** | `mvn verify` fails below 80% |
| API tests | RestAssured, separate `api-tests/` Maven module | Real HTTP CRUD, validation, enrollment, capacity, and missing-resource checks fail on unexpected responses |
| UI/end-to-end tests | Selenium + headless Chrome, `end2end-tests/` | Browser journeys check persistence after refresh and fail on errors/timeouts |
| Test result display | GitHub job summaries, named failures, coverage tables, downloadable linked HTML dashboard | Missing, malformed, or all-skipped results fail the reporting check |
| Reproducible build | Frontend TypeScript/Vite production build and backend JAR packaging | TypeScript or packaging errors fail their jobs |

## Tests added and expanded

The additions build on the backend JUnit/Mockito tests, frontend Vitest tests, and Selenium page-load checks supplied in the original StudentRegDemo repository.

| Category | Added coverage | Test file |
|---|---|---|
| Backend validation unit tests, 13 cases | Checks null students, missing or oversized names and majors, GPAs outside the allowed range, and valid boundary values | [StudentValidatorTest.java](backend/src/test/java/com/baarsch_bytes/studentRegDemo/validation/StudentValidatorTest.java) |
| Backend model unit tests, 3 cases | Checks an empty course collection, initialization of a null collection, preservation of existing courses, and adding the same course twice | [StudentModelTest.java](backend/src/test/java/com/baarsch_bytes/studentRegDemo/model/StudentModelTest.java) |
| API integration tests, 10 cases | Sends real HTTP requests for student and course CRUD, invalid input, enrollment counts, capacity limits, student removal, and missing resources | [RegistrationApiTest.java](api-tests/src/test/java/com/baarsch_bytes/api/RegistrationApiTest.java) |
| Browser/UI end-to-end tests, 3 journeys | Expands the original page-load checks into screen navigation, student CRUD, and a course enrollment/removal/update/delete journey, with page refreshes to check persistence | [RegistrationUiTest.java](end2end-tests/src/test/java/com/baarsch_bytes/end2end/RegistrationUiTest.java) |
| Reporting regression tests, 5 cases | Checks failure/error/skipped counts, missing or malformed reports, entirely skipped suites, and propagation of a failed job into the final pipeline result | [test_reports.py](.github/scripts/test_reports.py) |

The 16 added backend cases bring that suite from 16 to 32 tests. Frontend changes automate the existing 24 component and service tests, add a production build check and JUnit report output, and publish V8 coverage with JSON summaries in CI. The existing backend JaCoCo rule is enforced through the workflow's `mvn verify` command.

## Pipeline and cadence

The workflow is configured in `.github/workflows/workflow.yml` and runs on Ubuntu 24.04 GitHub-hosted runners.

On pull requests, Selenium runs a smoke test, which covers the essential navigation and student CRUD paths so common browser failures are caught quickly. The full suite also checks course enrollment, removal, updates, and deletion.

```mermaid
flowchart LR
    B[Backend unit tests and 80% coverage] --> A[Live API tests]
    B --> E[Selenium]
    F[Frontend unit tests and build] --> E
    A --> E
    B --> R[Pipeline result and dashboard]
    F --> R
    A --> R
    E --> R
```

| Trigger | Backend + coverage | Frontend + build | Live API | Selenium |
|---|---|---|---|---|
| Pull request targeting `master` | Full | Full | Full | Smoke tests: navigation and student CRUD |
| Push to `master`, including merges/direct pushes | Full | Full | Full | Full suite, including course enrollment/removal/update/deletion |
| Nightly, `23 8 * * *` | Full | Full | Full | Full |
| Manual, `full_suite=true` (default) | Full | Full | Full | Full |
| Manual, `full_suite=false` | Full | Full | Full | Smoke tests |

Nightly runs start automatically once each night at **08:23 UTC** (02:23 Central Standard Time or 03:23 Central Daylight Time), giving the full suite another pass even when no new commits have been pushed. GitHub may delay scheduled runs during busy periods.

**Why these cadences:** unit tests and coverage provide fast feedback on every proposed change. The API suite checks HTTP responses, server configuration, and database behavior on every PR. The shorter browser suite keeps PR feedback quick; the longer course and enrollment journey runs after merges, nightly, and on demand. PR runs check proposed changes, while post-merge runs check the merged branch using the full browser suite.

The backend and frontend jobs start independently. The API job waits for the backend job to complete successfully, and the Selenium job waits for the backend, frontend, and API jobs to complete successfully. If a job fails, GitHub skips the jobs that depend on it. The final `Pipeline result` job runs after the other jobs finish, including when tests fail; it combines their results and passes when every required job has completed successfully and produced passing test results.

New commits cancel older runs for the same pull request or branch. Jobs have timeouts; test reports are retained for seven days, and the shared application JAR is retained for one day. These choices reduce redundant work and storage use in order to stay within GitHub Actions free tier allowances.

Scheduled runs use the workflow on the default branch, `master`.

## Reading the results

1. Open **Actions → StudentRegDemo Testing Pipeline → a run**.
2. The job graph shows which testing levels passed, failed, or were skipped. Open a job to inspect its steps and any failed prerequisite jobs.
3. Each job's summary contains test totals, passed/failed/error/skipped counts, named failing tests and messages, and coverage where applicable.
4. The final **Pipeline result** summary combines job status and test counts.
5. Download **pipeline-dashboard**, **extract the entire ZIP**, and open `index.html`. Links open individual HTML reports and backend JaCoCo pages. Keep the directory structure intact so links work.

| Artifact | Contents |
|---|---|
| `backend-test-reports` | Surefire XML/text, JaCoCo HTML/XML/CSV, HTML/Markdown/JSON summary |
| `frontend-test-reports` | Vitest JUnit XML, V8 HTML/JSON coverage, summary |
| `api-test-reports` | RestAssured/JUnit results, summary, backend container logs |
| `e2e-test-reports` | Selenium/JUnit results, per-test PNG screenshots, page HTML and browser logs, summary, application container logs |
| `pipeline-dashboard` | All available job artifacts with one linked `index.html` |
| `backend-application` | Verified executable JAR shared between jobs; retained for one day |

CI builds the backend once in the unit and coverage job. The API and Selenium jobs download that JAR and use `docker-compose.ci.yml` with `backend/Dockerfile.runtime`, keeping the application binary consistent across testing levels and reducing dependency downloads. The ordinary Compose configuration builds from source for local development.

Reports and diagnostics upload with `if: always()`, preserving evidence when tests or coverage checks fail. Selenium captures a screenshot after every browser test. When Chrome fails to start, the JUnit report records the setup error; when compilation or application startup fails before tests execute, the summary identifies the missing results and the final check fails.

Frontend coverage is informational. The backend requires **80% BRANCH/COVEREDRATIO across the bundle**, configured in `backend/pom.xml`. Maven's `verify` phase runs the backend tests and checks this threshold. JaCoCo lists branch coverage separately from line coverage in its report.

To require a passing pipeline before merging, configure a repository rule on `master` that requires the **Pipeline result** status check.

## Run the application

Prerequisites: Git, Docker Desktop (Linux containers) with Compose v2. For tests run on your host, install **JDK 25**, Maven 3.9+, **Node.js 24**, npm, Python 3.10+, and Chrome. `mvn -version` should show Java 25.

```text
git clone https://github.com/ffaustin17/StudentRegDemo.git
cd StudentRegDemo
docker compose up -d --build backend frontend
python .github/scripts/wait_for_http.py http://localhost:8080/api/students http://localhost:5173/api/courses
```

Open [the UI](http://localhost:5173). The API exposes `/api/students` and `/api/courses` at `http://localhost:8080`. H2 is in memory: restarting the backend clears its data.

```text
docker compose logs -f backend frontend
docker compose down --volumes --remove-orphans
```

Vite forwards `/api` to the backend. Compose supplies `VITE_API_TARGET=http://backend:8080`; native development defaults to `http://localhost:8080`. `BACKEND_PORT` and `FRONTEND_PORT` environment variables can change the published Compose ports. The Compose CORS configuration follows the selected frontend port and permits the frontend service name for container browser tests.

For native development, run the following in separate terminals from the repository root:

```text
mvn -f backend/pom.xml spring-boot:run
```

```text
cd frontend
npm ci
npm run dev
```

## Run each test level

Commands below start at the repository root. In Command Prompt, `mvn`/`npm` resolve their `.cmd` launchers; in PowerShell you can explicitly use `mvn.cmd`/`npm.cmd` if execution policy blocks a wrapper.

### Backend units and coverage

```text
mvn --batch-mode --no-transfer-progress -f backend/pom.xml clean verify
```

Open `backend/target/site/jacoco/index.html`. Backend coverage measures the unit and controller-slice tests; the API suite runs in its own module.

### Frontend units, coverage, and production build

```text
cd frontend
npm ci
npm run build
npm test -- --run --coverage --reporter=default --reporter=junit --outputFile=test-results/junit.xml
cd ..
```

`npm ci` installs dependency versions from the committed lockfile. `--run` runs Vitest once. The JUnit reporter creates a machine-readable report, and V8 creates coverage pages. TypeScript uses `noEmit` for type checking; Vite writes production files to `dist/`.

### RestAssured API suite

First start the backend using Compose or native development and wait for HTTP readiness:

```text
python .github/scripts/wait_for_http.py http://localhost:8080/api/students
mvn --batch-mode --no-transfer-progress -f api-tests/pom.xml clean test
```

Override the target with `"-Dapi.baseUrl=http://localhost:18080"` on Maven's command line or set `API_BASE_URL`. Run the suite against a development or test instance; it creates uniquely named student and course records and cleans them up after each test.

The suite covers student create/read/update/delete, invalid/missing student fields, invalid course capacities, course update/delete, enrollment counts, full-course rejection, removal, and missing resources. Requests reach the running Spring Boot server and its H2 database.

### Selenium smoke tests and full suite

Start backend/frontend and wait for the API, UI, and proxy routes to be ready:

```text
python .github/scripts/wait_for_http.py http://localhost:8080/api/students http://localhost:5173/ http://localhost:5173/api/courses
mvn --batch-mode --no-transfer-progress -f end2end-tests/pom.xml clean test -Dgroups=smoke
mvn --batch-mode --no-transfer-progress -f end2end-tests/pom.xml clean test
```

Override the browser target with `"-Dui.baseUrl=http://localhost:15173"` or `UI_BASE_URL`. `CHROME_BINARY` can select a Chrome executable. Selenium Manager resolves a matching driver. Each test opens a fresh headless Chrome session and uses explicit waits for the expected DOM and application state.

Alternatively, run the browser-test module entirely in Compose:

```text
docker compose --profile testing run --build --rm end2end-tests
```

Start and wait for the application first. The module's `target/` is mounted back to your host, preserving reports and screenshots. CI runs Chrome on the Ubuntu runner while the application runs in Compose.

The full suite has three journeys: screen navigation; student create/edit/refresh/delete; and course creation/enrollment/refresh/removal/edit/delete. The first two carry the JUnit `smoke` tag. Each CRUD journey refreshes the page to check that the backend persisted the changes.

### Generate the same summaries locally

After running tests, use:

```text
python .github/scripts/report_tests.py --job backend-tests --title "Backend unit tests" --junit "backend/target/surefire-reports/TEST-*.xml" --jacoco backend/target/site/jacoco/jacoco.xml --pom backend/pom.xml --out test-results/backend
python .github/scripts/report_tests.py --job frontend-tests --title "Frontend unit tests" --junit frontend/test-results/junit.xml --frontend-coverage frontend/coverage/coverage-summary.json --out test-results/frontend
python .github/scripts/report_tests.py --job api-tests --title "Live API tests" --junit "api-tests/target/surefire-reports/TEST-*.xml" --out test-results/api
python .github/scripts/report_tests.py --job e2e-tests --title "Selenium browser tests" --junit "end2end-tests/target/surefire-reports/TEST-*.xml" --screenshots end2end-tests/target/screenshots --out test-results/e2e
python -m unittest discover -s .github/scripts -p "test_*.py"
```

Open the generated `test-results/<level>/report.html`. The reporting scripts use Python's standard library. Regression tests cover failed/error/skipped XML, missing and malformed reports, and a failed build with otherwise passing test reports.

## Implementation Notes

The workflow uses `on` to select its triggers, `needs` to order jobs, and `if: always()` to collect diagnostics and combine results after failures. Java 25 and Node.js 24 are selected explicitly to match local development and the Docker images; Maven and npm caches reuse downloaded dependencies to shorten later runs.

### Application and configuration changes

- **Request validation:** student and course request DTOs declare constraints for required fields, text lengths, GPA limits, instructor IDs, and course capacity. The controllers apply them through `@Valid`, returning HTTP 400 for invalid input before persistence.
- **CORS mapping:** `WebConfig` reads `app.cors.allowed-origins` as a list. Compose supplies the host and container frontend URLs, including the selected frontend port, so frontend requests from both setups are accepted. This addresses HTTP 403 responses caused by a frontend origin that differs from the configured hostname or port. Native development with a custom frontend port can set the same property.
- **Course deletion:** the controller explicitly binds the `{id}` in `DELETE /api/courses/{id}` to its course identifier, supporting deletion from the UI and API clients.
- **Frontend API routing:** Vite reads `VITE_API_TARGET`; Compose points it at the backend service, while native development uses the local backend address.
- **Build configuration:** TypeScript uses `noEmit` for type checking, and Vite produces the frontend build. The frontend Docker image uses Node.js 24 and `npm ci` to install the committed dependency versions. Backend test libraries are test-scoped, and JaCoCo runs as a Maven build plugin.
- **Shared application build:** `Dockerfile.runtime` and `docker-compose.ci.yml` package the verified backend JAR for the API and Selenium jobs. Docker ignore files keep image build contexts focused on their source or runtime files.
- **Test modules and generated files:** separate Maven modules allow API and browser tests to run independently. Root and module `.gitignore` files cover build output, installed dependencies, reports, and local settings; POMs and the npm lockfile remain tracked.

### Automation helpers in `.github/scripts`

This folder holds the Python helpers called explicitly by the workflow. Keeping readiness checks and report processing here makes the YAML easier to follow, lets jobs share the same reporting format, and supports running those helpers locally.

| Script | Purpose |
|---|---|
| `wait_for_http.py` | Requests the configured API, UI, or proxy URLs until they return HTTP 200 or the timeout expires, so tests start after the application responds |
| `report_tests.py` | Reads JUnit XML and JaCoCo or V8 coverage data; writes HTML, Markdown, and JSON reports plus the GitHub job summary, including test counts, failures, coverage, and screenshot links |
| `report_pipeline.py` | Combines GitHub job statuses and downloaded reports into the linked `index.html` dashboard and final job summary; calculates the overall pipeline result |
| `test_reports.py` | Runs regression tests for report parsing and final-result calculation; the backend job executes these before its Maven tests |

## Troubleshooting

| Symptom | Check |
|---|---|
| Docker cannot connect to its engine | Start Docker Desktop with Linux containers, then check `docker compose version` and `docker info` |
| A published port is already in use | Stop the service using that port, or set `BACKEND_PORT` and `FRONTEND_PORT`; update API and browser test URLs to match |
| Application readiness times out | Check `docker compose ps` and `docker compose logs backend frontend` for startup or configuration errors |
| Browser requests return HTTP 403 | Match the configured CORS origin to the frontend's scheme, hostname, and port |
| Frontend API requests fail | Check `VITE_API_TARGET`, the backend logs, and the frontend's `/api/courses` route |
| The coverage check fails | Open `backend/target/site/jacoco/index.html`, inspect uncovered branches, and add tests for the missing decision outcomes |
| Chrome cannot start a test session | Check the Surefire setup error, confirm Chrome is installed, and set `CHROME_BINARY` if its executable is in a custom location |
| Dashboard links fail to open | Extract the entire artifact ZIP and preserve its directory structure before opening `index.html` |
| A nightly run is missing | Check that the workflow is enabled on `master` and compare the schedule in UTC; GitHub may delay runs or disable schedules after 60 days of repository inactivity |
