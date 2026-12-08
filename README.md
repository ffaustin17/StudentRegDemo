# StudentRegDemo — automated testing lab

[![Testing pipeline](https://github.com/ffaustin17/StudentRegDemo/actions/workflows/workflow.yml/badge.svg?branch=master)](https://github.com/ffaustin17/StudentRegDemo/actions/workflows/workflow.yml)

Final lab for UCA CSCI 4325 Software Testing. This project demonstrates an automated pipeline for a React/TypeScript student-registration UI and a Java 25 Spring Boot API backed by an in-memory H2 database. It builds on [the instructor's starter](https://github.com/jbaarsch-uca/StudentRegDemo).

## What the pipeline checks

| Lab requirement | Implementation | Failure behavior |
|---|---|---|
| Backend unit tests | JUnit/Mockito, `backend/pom.xml` | Maven fails if any test fails |
| Frontend unit tests | Vitest + React Testing Library | Vitest fails on assertion or setup errors |
| Coverage and threshold | JaCoCo, **80% backend branch coverage** | `mvn verify` fails below 80%; threshold is not bypassed |
| API tests | RestAssured, separate `api-tests/` Maven module | Real HTTP CRUD, validation, enrollment, capacity, and missing-resource checks fail on unexpected responses |
| UI/end-to-end tests | Selenium + headless Chrome, `end2end-tests/` | Browser journeys check persistence after refresh and fail on errors/timeouts |
| Results beyond CLI logs | GitHub job summaries, named failures, coverage tables, downloadable linked HTML dashboard | Missing, malformed, or all-skipped results cannot be reported as passing |
| Reproducible build | Frontend TypeScript/Vite production build and backend JAR packaging | Build errors fail their jobs even when available tests passed |

## Pipeline and cadence

The configuration is `.github/workflows/workflow.yml`. Standard Ubuntu 24.04 GitHub-hosted runners execute it; no paid reporting service, cloud deployment, API key, or self-hosted runner is needed.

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
| Pull request targeting `master` | Full | Full | Full | Smoke: navigation and student CRUD |
| Push to `master`, including merges/direct pushes | Full | Full | Full | Full suite, including course enrollment/removal/update/deletion |
| Nightly, `23 8 * * *` | Full | Full | Full | Full |
| Manual, `full_suite=true` (default) | Full | Full | Full | Full |
| Manual, `full_suite=false` | Full | Full | Full | Smoke |

The nightly time is **08:23 UTC** (02:23 Central Standard Time or 03:23 Central Daylight Time). GitHub schedules can be delayed; this is not an exact-time service.

**Why these cadences:** unit tests and coverage provide fast feedback on every proposed change. The small API suite exercises the real server and database on every PR, catching wiring and HTTP-contract failures that mocks miss. PR smoke tests cover the most common browser path while keeping iteration time down. The longer course/enrollment journey runs after merges, nightly, and on demand. Nightly runs exercise browser/image/dependency integration even without a new commit. PR and `master` runs are intentionally separate: PRs validate proposed integration; post-merge runs validate the actual branch state with the full browser suite.

Backend/frontend jobs start independently. API tests wait for the backend gate, and browser tests wait for both unit jobs and the API job. Failed prerequisites skip expensive downstream tests. The final `Pipeline result` job runs even after failures, reports skipped jobs explicitly, and fails unless every required job succeeded and produced passing results.

New commits cancel an older run for the same PR/ref. Jobs have bounded timeouts. Reports are retained for seven days to limit storage. Public repositories using standard GitHub-hosted runners have free Actions compute; artifact/cache storage still has plan limits. This setup uses small reports, no larger runners, and no external paid services. See [GitHub billing](https://docs.github.com/en/actions/concepts/billing-and-usage).

**Schedule activation:** scheduled workflows run from the default branch. After merging, check the Actions tab and enable workflows if GitHub disabled them in the fork. GitHub can disable schedules on public repositories after 60 days without repository activity.

## Reading the results

1. Open **Actions → StudentRegDemo Testing Pipeline → a run**.
2. The job graph identifies the failing level. A skipped job means an earlier dependency failed; it does not mean its tests passed.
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
| `backend-application` | Verified executable JAR shared between jobs; retained for only one day |

CI builds the backend once in the unit/coverage job. API and Selenium jobs download that exact JAR and use `docker-compose.ci.yml` with `backend/Dockerfile.runtime`; they do not rebuild it or fetch Maven dependencies inside Docker. This both tests the same binary throughout the pipeline and avoids redundant downloads/rate limits. The ordinary Compose configuration still builds from source for local development. JaCoCo is a build plugin, not an application runtime dependency.

Reports and diagnostics upload with `if: always()`, so evidence survives test/coverage failures. Screenshots are captured after every browser test, including assertion failures. If Chrome cannot start, no screenshot is possible, but the JUnit setup error remains visible. If compilation/readiness fails before tests execute, the report says no results were produced and the final check stays red.

Frontend coverage is informational. The required quality gate is the backend's existing **80% BRANCH/COVEREDRATIO across the bundle**, configured in `backend/pom.xml`. Line coverage and branch coverage are different metrics. Changing `test` to `verify` activates the JaCoCo gate; a green unit-test count alone does not prove the threshold passed.

To enforce this in GitHub's merge UI, configure a repository ruleset/branch-protection rule on `master` requiring the **Pipeline result** status check. Workflow checks run automatically, but merge blocking requires that separate repository setting. Allow no bypass if strict enforcement is desired. Repository settings are left to the owner.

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

Open `backend/target/site/jacoco/index.html`. The API suite lives in a separate module, so backend coverage measures the unit/controller-slice suite without relying on HTTP tests to clear its threshold.

### Frontend units, coverage, and production build

```text
cd frontend
npm ci
npm run build
npm test -- --run --coverage --reporter=default --reporter=junit --outputFile=test-results/junit.xml
cd ..
```

`npm ci` installs the committed lockfile without updating it. `--run` runs Vitest once. The JUnit reporter creates a machine-readable report; V8 creates coverage pages. TypeScript uses `noEmit` so the build does not scatter generated JavaScript into `src/`.

### RestAssured API suite

First start the backend using Compose or native development and wait for HTTP readiness:

```text
python .github/scripts/wait_for_http.py http://localhost:8080/api/students
mvn --batch-mode --no-transfer-progress -f api-tests/pom.xml clean test
```

Override the target with `"-Dapi.baseUrl=http://localhost:18080"` on Maven's command line or set `API_BASE_URL`. Only use a disposable development/test instance. Tests create unique names and clean up their own course/student records; they never reset unrelated data.

The suite covers student create/read/update/delete, invalid/missing student fields, invalid course capacities, course update/delete, enrollment counts, full-course rejection, removal, and missing resources. These are real HTTP requests against the running application, not MockMvc requests.

### Selenium smoke and full suites

Start backend/frontend and wait for the API, UI, and proxy routes to be ready:

```text
python .github/scripts/wait_for_http.py http://localhost:8080/api/students http://localhost:5173/ http://localhost:5173/api/courses
mvn --batch-mode --no-transfer-progress -f end2end-tests/pom.xml clean test -Dgroups=smoke
mvn --batch-mode --no-transfer-progress -f end2end-tests/pom.xml clean test
```

Override the browser target with `"-Dui.baseUrl=http://localhost:15173"` or `UI_BASE_URL`. `CHROME_BINARY` can select a Chrome executable. Selenium Manager resolves a matching driver. The tests use a fresh headless Chrome session per test and explicit waits for DOM/application state, not fixed sleeps.

Alternatively, run the browser-test module entirely in Compose:

```text
docker compose --profile testing run --build --rm end2end-tests
```

Start and wait for the application first. The module's `target/` is mounted back to your host, preserving reports and screenshots. CI runs Chrome on the Ubuntu runner while the application runs in Compose.

The full suite has three journeys: screen navigation; student create/edit/refresh/delete; and course creation/enrollment/refresh/removal/edit/delete. The first two carry the JUnit `smoke` tag. UI assertions verify backend persistence after refresh, rather than accepting an optimistic local row removal.

### Generate the same summaries locally

After running tests, use:

```text
python .github/scripts/report_tests.py --job backend-tests --title "Backend unit tests" --junit "backend/target/surefire-reports/TEST-*.xml" --jacoco backend/target/site/jacoco/jacoco.xml --pom backend/pom.xml --out test-results/backend
python .github/scripts/report_tests.py --job frontend-tests --title "Frontend unit tests" --junit frontend/test-results/junit.xml --frontend-coverage frontend/coverage/coverage-summary.json --out test-results/frontend
python .github/scripts/report_tests.py --job api-tests --title "Live API tests" --junit "api-tests/target/surefire-reports/TEST-*.xml" --out test-results/api
python .github/scripts/report_tests.py --job e2e-tests --title "Selenium browser tests" --junit "end2end-tests/target/surefire-reports/TEST-*.xml" --screenshots end2end-tests/target/screenshots --out test-results/e2e
python -m unittest discover -s .github/scripts -p "test_*.py"
```

Open the generated `test-results/<level>/report.html`. The reporting scripts use Python's standard library; no package installation is required. Regression tests cover failed/error/skipped XML, missing and malformed reports, and a failed build with otherwise passing test reports.

## Implementation notes and study guide

- `on` controls cadence; jobs execute on separate machines; `needs` defines their order; `if: always()` preserves diagnostics and makes the final aggregation run after failures.
- `actions/setup-java@v5` / `setup-node@v5` are action versions. `java-version: '25'` / `node-version: '24'` select the installed language runtimes.
- Maven/npm caches speed dependency retrieval; they do not substitute for running tests. Lockfiles and POMs remain tracked; generated output and dependencies are ignored.
- Separate API/browser modules keep their runtime dependencies out of the backend and make each testing level independently runnable.
- The starter request DTOs lacked constraints despite controller `@Valid` annotations. Constraints now reject invalid requests with HTTP 400 before persistence. The course DELETE path variable now explicitly binds `{id}`. Live tests cover these behaviors.
- CORS accepts configured origins as a list, so host and Compose browser access both work. Native development on a nondefault frontend port must supply `app.cors.allowed-origins` accordingly.
- Tests are samples, not exhaustive proof of correctness. Backend 80% branch coverage remains a minimum; it does not replace API contracts or browser assertions.

## Troubleshooting

| Symptom | Check |
|---|---|
| Action version cannot be resolved | Use `setup-java@v5`, not `setup-java@25` |
| Tests pass but Maven fails | Check the JaCoCo branch threshold and report |
| A new Java test is absent | Confirm `.java` extension and a class filename ending in `Test` |
| Browser requests return 403 | Check the configured frontend origin, including its port |
| Frontend cannot reach backend | Check `VITE_API_TARGET`, Compose logs, and `/api/courses` through Vite |
| No screenshot | Inspect Chrome startup errors in Surefire reports; setup may have failed before a session existed |
| No nightly runs | Merge workflow onto `master`, enable Actions in the fork, and check inactivity restrictions |
| No green final result | Check skipped/failed jobs and missing report diagnostics; do not treat an absent suite as passed |

Reference: [GitHub workflow syntax](https://docs.github.com/en/actions/reference/workflows-and-actions/workflow-syntax), [Maven lifecycle](https://maven.apache.org/guides/introduction/introduction-to-the-lifecycle.html), [JaCoCo](https://www.jacoco.org/jacoco/trunk/doc/check-mojo.html), [RestAssured](https://rest-assured.io/docs/getting-started/), [Selenium waits](https://www.selenium.dev/documentation/webdriver/waits/), [Vitest](https://vitest.dev/guide/).
