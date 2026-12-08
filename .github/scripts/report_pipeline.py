"""Publish one dashboard and fail the final check if any required job did not succeed."""
import html
import json
import os
from pathlib import Path

from report_tests import STYLE


def main():
    root = Path("all-reports")
    root.mkdir(exist_ok=True)
    needs = json.loads(os.environ["JOB_RESULTS"])
    reports = {}
    for file in root.glob("**/summary.json"):
        data = json.loads(file.read_text(encoding="utf-8"))
        reports[data["job"]] = (data, file.with_name("report.html").relative_to(root).as_posix())
    lines = ["## Pipeline results", "", "| Job | Result | Tests passed / total |", "|---|---|---:|"]
    rows = []
    passed = True
    for job, info in needs.items():
        report, link = reports.get(job, ({}, None))
        result = info["result"]
        passed &= result == "success" and report.get("status") == "passed"
        count = f"{report['passed']} / {report['tests']}" if report else "No report (inspect setup steps)"
        title = report.get("title", job)
        lines.append(f"| {title} | {result} | {count} |")
        name = f"<a href='{html.escape(link, quote=True)}'>{html.escape(title)}</a>" if link else html.escape(title)
        rows.append(f"<tr><td>{name}</td><td>{html.escape(result)}</td><td>{html.escape(count)}</td></tr>")
    lines += ["", "**Overall: " + ("PASSED" if passed else "FAILED") + "**", "",
              "Download **pipeline-dashboard**, extract it, and open **index.html** for linked reports.",
              "Each job summary includes test totals, named failures, and available coverage metrics."]
    text = "\n".join(lines) + "\n"
    if os.getenv("GITHUB_STEP_SUMMARY"):
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a", encoding="utf-8") as stream:
            stream.write(text)
    (root / "index.html").write_text("<!doctype html><meta charset='utf-8'><title>StudentRegDemo test results</title><style>"
                                    + STYLE + "</style><h1>StudentRegDemo test results</h1><h2>"
                                    + ("PASSED" if passed else "FAILED")
                                    + "</h2><table><tr><th>Job report</th><th>Result</th><th>Tests passed / total</th></tr>"
                                    + "".join(rows) + "</table><p>Open a job report for coverage and named failures. "
                                    "Selenium screenshots, page HTML, browser logs, and container logs are included in its artifact folder.</p>", encoding="utf-8")
    return 0 if passed else 1


if __name__ == "__main__":
    raise SystemExit(main())
