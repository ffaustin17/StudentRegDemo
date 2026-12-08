"""Turn JUnit XML and coverage into portable HTML, JSON, and a GitHub job summary."""
import argparse
import glob
import html
import json
import os
from pathlib import Path
import xml.etree.ElementTree as ET


def read_junit(patterns):
    files = sorted({name for pattern in patterns for name in glob.glob(pattern, recursive=True)})
    totals = dict(tests=0, passed=0, failed=0, errors=0, skipped=0)
    failures = []
    problems = []
    for name in files:
        try:
            root = ET.parse(name).getroot()
            for case in root.iter("testcase"):
                totals["tests"] += 1
                failure = case.find("failure")
                error = case.find("error")
                if failure is not None or error is not None:
                    node = failure if failure is not None else error
                    totals["failed" if failure is not None else "errors"] += 1
                    failures.append({"name": case.get("classname", "") + "." + case.get("name", ""),
                                     "message": node.get("message", ""),
                                     "trace": (node.text or "")[:6000]})
                elif case.find("skipped") is not None:
                    totals["skipped"] += 1
                else:
                    totals["passed"] += 1
        except (ET.ParseError, OSError) as exc:
            problems.append(f"Cannot read {name}: {exc}")
    if not files or not totals["tests"]:
        problems.append("No test results were produced. Inspect the setup/build/readiness steps.")
    if totals["tests"] and totals["skipped"] == totals["tests"]:
        problems.append("All tests were skipped; this is not a passing test run.")
    return totals, failures, problems


def read_coverage(jacoco=None, pom=None, frontend=None):
    coverage = []
    if jacoco:
        root = ET.parse(jacoco).getroot()
        threshold = None
        if pom:
            ns = {"m": "http://maven.apache.org/POM/4.0.0"}
            for limit in ET.parse(pom).getroot().findall(".//m:limit", ns):
                if limit.findtext("m:counter", namespaces=ns) == "BRANCH":
                    threshold = float(limit.findtext("m:minimum", namespaces=ns)) * 100
        for node in root.findall("counter"):
            total = int(node.get("missed")) + int(node.get("covered"))
            if node.get("type") in {"BRANCH", "LINE", "METHOD"}:
                coverage.append({"metric": node.get("type"), "covered": int(node.get("covered")),
                                 "total": total, "percent": 100 * int(node.get("covered")) / total if total else 100,
                                 "minimum": threshold if node.get("type") == "BRANCH" else None})
    if frontend:
        totals = json.loads(Path(frontend).read_text(encoding="utf-8"))["total"]
        for metric in ("lines", "branches", "functions", "statements"):
            item = totals[metric]
            coverage.append({"metric": metric, "covered": item["covered"], "total": item["total"],
                             "percent": item["pct"], "minimum": None})
    return coverage


STYLE = """body{font:16px system-ui;margin:40px auto;max-width:1100px;padding:0 20px;color:#172033}
table{border-collapse:collapse;width:100%;margin:20px 0}td,th{border:1px solid #ccc;padding:10px;text-align:left}
th{background:#eef2f7}.pass{color:#096b36}.fail{color:#b42318}pre{white-space:pre-wrap;background:#f5f6f8;padding:16px}
a{color:#174ea6}small{color:#555}"""


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--job", required=True)
    parser.add_argument("--title", required=True)
    parser.add_argument("--junit", action="append", required=True)
    parser.add_argument("--jacoco")
    parser.add_argument("--pom")
    parser.add_argument("--frontend-coverage")
    parser.add_argument("--screenshots")
    parser.add_argument("--out", required=True)
    args = parser.parse_args()
    totals, failures, problems = read_junit(args.junit)
    try:
        coverage = read_coverage(args.jacoco, args.pom, args.frontend_coverage)
    except (OSError, ET.ParseError, ValueError, KeyError) as exc:
        coverage = []
        problems.append(f"Coverage report unavailable: {exc}")
    gate_failed = any(c["minimum"] is not None and c["percent"] < c["minimum"] for c in coverage)
    passed = not (failures or problems or gate_failed)
    data = {"job": args.job, "title": args.title, "status": "passed" if passed else "failed",
            **totals, "coverage": coverage, "failures": failures, "problems": problems}
    out = Path(args.out)
    out.mkdir(parents=True, exist_ok=True)
    (out / "summary.json").write_text(json.dumps(data, indent=2), encoding="utf-8")
    lines = [f"## {args.title}", "", f"**Result: {data['status'].upper()}**", "",
             "| Tests | Passed | Failures | Errors | Skipped |", "|---:|---:|---:|---:|---:|",
             f"| {totals['tests']} | {totals['passed']} | {totals['failed']} | {totals['errors']} | {totals['skipped']} |"]
    if coverage:
        lines += ["", "| Coverage metric | Covered / total | Coverage | Required |",
                  "|---|---:|---:|---:|"]
        for c in coverage:
            required = f"{c['minimum']:.0f}%" if c["minimum"] is not None else "Informational"
            lines.append(f"| {c['metric']} | {c['covered']} / {c['total']} | {c['percent']:.2f}% | {required} |")
    for problem in problems:
        lines += ["", "**Problem:** " + html.escape(problem)]
    if failures:
        lines += ["", "### Failing tests"]
        for failure in failures[:20]:
            name = html.escape(failure["name"]).replace("|", "&#124;")
            message = html.escape(failure["message"][:500]).replace("|", "&#124;").replace("\n", " ")
            lines.append(f"- **{name}**: {message}")
    lines += ["", "Download this job's test-report artifact for the HTML report and full diagnostics."]
    markdown = "\n".join(lines) + "\n"
    (out / "report.md").write_text(markdown, encoding="utf-8")
    if os.getenv("GITHUB_STEP_SUMMARY"):
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a", encoding="utf-8") as stream:
            stream.write(markdown)
    esc = html.escape
    status = "pass" if passed else "fail"
    body = [f"<h1>{esc(args.title)}</h1><h2 class='{status}'>{data['status'].upper()}</h2>",
            "<table><tr><th>Tests</th><th>Passed</th><th>Failures</th><th>Errors</th><th>Skipped</th></tr>",
            "<tr>" + "".join(f"<td>{totals[k]}</td>" for k in ("tests", "passed", "failed", "errors", "skipped")) + "</tr></table>"]
    for c in coverage:
        required = f"; minimum {c['minimum']:.0f}%" if c["minimum"] is not None else " (informational)"
        body.append(f"<p><strong>{esc(c['metric'])}:</strong> {c['percent']:.2f}% ({c['covered']}/{c['total']}){required}</p>")
    if args.jacoco and Path(args.jacoco).exists():
        link = Path(os.path.relpath(Path(args.jacoco).with_name("index.html"), out)).as_posix()
        body.append(f"<p><a href='{esc(link, quote=True)}'>Explore JaCoCo coverage by package, class, and line</a></p>")
    if args.frontend_coverage and Path(args.frontend_coverage).exists():
        link = Path(os.path.relpath(Path(args.frontend_coverage).with_name("index.html"), out)).as_posix()
        body.append(f"<p><a href='{esc(link, quote=True)}'>Explore frontend coverage</a></p>")
    for problem in problems:
        body.append(f"<p class='fail'>{esc(problem)}</p>")
    for failure in failures:
        body.append(f"<details open><summary>{esc(failure['name'])}</summary><pre>{esc(failure['message'])}\n{esc(failure['trace'])}</pre></details>")
    if args.screenshots:
        for screenshot in sorted(Path(args.screenshots).glob("*.png")):
            link = Path(os.path.relpath(screenshot, out)).as_posix()
            body.append(f"<details><summary>Screenshot: {esc(screenshot.stem)}</summary>"
                        f"<a href='{esc(link, quote=True)}'><img alt='{esc(screenshot.stem, quote=True)}' "
                        f"style='max-width:100%' src='{esc(link, quote=True)}'></a></details>")
    (out / "report.html").write_text("<!doctype html><meta charset='utf-8'><title>" + esc(args.title)
                                    + "</title><style>" + STYLE + "</style>" + "\n".join(body), encoding="utf-8")
    print(f"{args.title}: {data['status']}; {totals['passed']}/{totals['tests']} tests passed")
    return 0 if passed else 1


if __name__ == "__main__":
    raise SystemExit(main())
