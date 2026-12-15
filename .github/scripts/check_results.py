"""Reject missing suites, regressions in baseline coverage and unexecuted tests."""
from pathlib import Path
import xml.etree.ElementTree as ET

minimum = {
    "core/model": 79,
    "core/designsystem": 41,
    "feature/ink": 30,
    "feature/canvas-objects": 37,
    "feature/ai": 19,
    "feature/extensions": 13,
    "app": 729,
}
special = {
    "com.ideanotes.pro.audit.uat.IdeaNotesProUatSuiteTest": 40,
    "com.ideanotes.pro.audit.e2e.IdeaNotesProEndToEndTest": 23,
    "com.ideanotes.pro.SaveCancellationRegressionTest": 8,
    "com.ideanotes.pro.audit.e2e.SaveReopenEndToEndTest": 2,
}
counts = dict.fromkeys(special, 0)
problems = []
total = 0
for module, floor in minimum.items():
    task = "test" if module == "core/model" else "testDebugUnitTest"
    results = Path(module) / "build/test-results" / task
    tests = failures = errors = skipped = 0
    for report in sorted(results.glob("TEST-*.xml")):
        suite = ET.parse(report).getroot()
        cases = suite.findall("testcase")
        n = len(cases)
        if n != int(suite.attrib["tests"]):
            problems.append(f"{report} declared {suite.attrib['tests']} tests but contains {n}")
        tests += n
        failures += int(suite.attrib["failures"])
        errors += int(suite.attrib["errors"])
        skipped += int(suite.attrib["skipped"])
        name = suite.attrib["name"]
        if module == "app" and name in counts:
            counts[name] += n
        for case in cases:
            for result in case:
                if result.tag in ("failure", "error", "skipped"):
                    print(name, case.get("name"), result.tag, result.get("type", ""))
                    problems.append(f"{name}.{case.get('name')} ({result.tag})")
    total += tests
    print(f"{module}: {tests} tests, {failures} failures, {errors} errors, {skipped} skipped")
    if tests < floor or failures or errors or skipped:
        problems.append(module)
for name, count in counts.items():
    print(f"{name}: {count} tests")
    if count < special[name]:
        problems.append(name)
print(f"Total: {total}")
if problems:
    raise SystemExit("Failed verification for " + ", ".join(problems))
