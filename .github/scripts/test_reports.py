"""Regression checks for false-green reports and failure visibility."""
import tempfile
import unittest
import json
import os
import subprocess
import sys
from pathlib import Path

from report_tests import read_junit


class ReportTests(unittest.TestCase):
    def test_failure_error_and_skipped_cases_remain_distinct(self):
        with tempfile.TemporaryDirectory() as directory:
            file = Path(directory) / "junit.xml"
            file.write_text('<testsuites><testsuite><testcase name="ok"/>'
                            '<testcase name="bad"><failure message="expected 200"/></testcase>'
                            '<testcase name="broken"><error message="connection refused"/></testcase>'
                            '<testcase name="later"><skipped/></testcase></testsuite></testsuites>')
            totals, failures, problems = read_junit([str(file), str(file)])
            self.assertEqual(totals, dict(tests=4, passed=1, failed=1, errors=1, skipped=1))
            self.assertEqual(len(failures), 2)
            self.assertFalse(problems)

    def test_missing_results_cannot_look_like_a_pass(self):
        with tempfile.TemporaryDirectory() as directory:
            totals, _, problems = read_junit([str(Path(directory) / "*.xml")])
            self.assertEqual(totals["tests"], 0)
            self.assertTrue(problems)

    def test_all_skipped_is_not_a_pass(self):
        with tempfile.TemporaryDirectory() as directory:
            file = Path(directory) / "junit.xml"
            file.write_text('<testsuite><testcase name="later"><skipped/></testcase></testsuite>')
            self.assertTrue(read_junit([str(file)])[2])

    def test_malformed_report_is_visible(self):
        with tempfile.TemporaryDirectory() as directory:
            file = Path(directory) / "junit.xml"
            file.write_text('<testsuite>')
            self.assertTrue(read_junit([str(file)])[2])

    def test_pipeline_does_not_hide_a_failed_build_behind_passing_test_reports(self):
        with tempfile.TemporaryDirectory() as directory:
            report = Path(directory) / "all-reports" / "backend"
            report.mkdir(parents=True)
            (report / "summary.json").write_text(json.dumps({
                "job": "backend-tests", "title": "Backend", "status": "passed",
                "passed": 3, "tests": 3
            }))
            env = dict(os.environ, JOB_RESULTS=json.dumps({"backend-tests": {"result": "failure"}}))
            env.pop("GITHUB_STEP_SUMMARY", None)
            result = subprocess.run([sys.executable, str(Path(__file__).with_name("report_pipeline.py").resolve())],
                                    cwd=directory, env=env, capture_output=True, text=True)
            self.assertEqual(result.returncode, 1, result.stderr)
            self.assertIn("FAILED", (Path(directory) / "all-reports" / "index.html").read_text())


if __name__ == "__main__":
    unittest.main()
