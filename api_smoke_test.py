#!/usr/bin/env python3
"""
Error Code Manager — end-to-end API smoke test
================================================

Runs a full create / read / update / delete cycle against a RUNNING instance
of the app and verifies every step behaves as expected. It pays special
attention to the bug we fixed: deleting an error code that is attached to a
version must actually remove the row AND clear the join-table link.

REQUIREMENTS
------------
  * Python 3.7+ (standard library only — nothing to install)
  * The app must already be running and reachable.

USAGE
-----
  python3 api_smoke_test.py                         # tests http://localhost:8080
  python3 api_smoke_test.py http://1.2.3.4:8080     # tests a remote host
  BASE_URL=http://localhost:8080 python3 api_smoke_test.py

The script is self-cleaning and re-runnable: every object it creates uses a
unique timestamp suffix and is deleted at the end.

EXIT CODE: 0 if all checks pass, 1 if any fail (handy for CI).
"""

import json
import os
import sys
import time
import urllib.request
import urllib.error

# --------------------------------------------------------------------------- #
# Config
# --------------------------------------------------------------------------- #
BASE_URL = (sys.argv[1] if len(sys.argv) > 1 else os.environ.get("BASE_URL", "http://localhost:8080")).rstrip("/")
SUFFIX = str(int(time.time()))           # unique per run -> avoids name clashes
TIMEOUT = 15

# ANSI colors (auto-disabled if output is not a TTY)
_TTY = sys.stdout.isatty()
def _c(code, s): return f"\033[{code}m{s}\033[0m" if _TTY else s
GREEN  = lambda s: _c("32", s)
RED    = lambda s: _c("31", s)
YELLOW = lambda s: _c("33", s)
BOLD   = lambda s: _c("1", s)

# --------------------------------------------------------------------------- #
# Tiny test harness
# --------------------------------------------------------------------------- #
PASSED = 0
FAILED = 0
FAILURES = []

def request(method, path, body=None):
    """Return (status_code, parsed_body). Never raises on 4xx/5xx."""
    url = BASE_URL + path
    data = json.dumps(body).encode("utf-8") if body is not None else None
    req = urllib.request.Request(url, data=data, method=method)
    req.add_header("Accept", "application/json")
    if data is not None:
        req.add_header("Content-Type", "application/json")
    try:
        with urllib.request.urlopen(req, timeout=TIMEOUT) as r:
            status = r.status
            raw = r.read().decode("utf-8")
    except urllib.error.HTTPError as e:
        status = e.code
        raw = e.read().decode("utf-8")
    except urllib.error.URLError as e:
        print(RED(f"\nFATAL: could not reach {url}\n  reason: {e.reason}"))
        print("Is the app running and reachable at this address?")
        sys.exit(2)
    parsed = None
    if raw:
        try:
            parsed = json.loads(raw)
        except json.JSONDecodeError:
            parsed = raw
    return status, parsed

def check(desc, ok, detail=""):
    global PASSED, FAILED
    if ok:
        PASSED += 1
        print(f"  {GREEN('PASS')}  {desc}")
    else:
        FAILED += 1
        FAILURES.append((desc, detail))
        print(f"  {RED('FAIL')}  {desc}")
        if detail:
            print(f"        {YELLOW(detail)}")
    return ok

def section(title):
    print("\n" + BOLD("── " + title + " " + "─" * max(0, 60 - len(title))))

def contains_id(items, key, value):
    """True if a list of dicts contains one where item[key] == value."""
    if not isinstance(items, list):
        return False
    return any(isinstance(it, dict) and it.get(key) == value for it in items)


# --------------------------------------------------------------------------- #
# The test flow
# --------------------------------------------------------------------------- #
print(BOLD(f"\nError Code Manager API test  →  {BASE_URL}"))
print(f"(run id: {SUFFIX})")

# ---- 0. Health -------------------------------------------------------------
section("Health check")
st, body = request("GET", "/actuator/health")
check("GET /actuator/health returns 200", st == 200, f"got {st}")
check("health status is UP", isinstance(body, dict) and body.get("status") == "UP",
      f"body={body}")

# ---- 1. Products -----------------------------------------------------------
section("Products: create / read / update / validation")
prod_name = f"ZZ_TestProduct_{SUFFIX}"

st, body = request("POST", "/api/products", {"name": prod_name})
ok = check("create product -> 201", st == 201, f"got {st}: {body}")
product_id = body.get("productId") if isinstance(body, dict) else None
check("create product returns a productId", product_id is not None, f"body={body}")

st, body = request("GET", f"/api/products/{product_id}")
check("get product by id -> 200", st == 200, f"got {st}")
check("returned product name matches", isinstance(body, dict) and body.get("name") == prod_name,
      f"body={body}")

# duplicate name should be rejected (409 from the duplicate-name guard)
st, body = request("POST", "/api/products", {"name": prod_name})
check("duplicate product name -> 409 Conflict", st == 409, f"got {st}: {body}")

# blank name should fail validation (400)
st, body = request("POST", "/api/products", {"name": ""})
check("blank product name -> 400 Bad Request", st == 400, f"got {st}: {body}")

# update
new_name = prod_name + "_upd"
st, body = request("PUT", f"/api/products/{product_id}", {"name": new_name})
check("update product -> 200", st == 200, f"got {st}")
st, body = request("GET", f"/api/products/{product_id}")
check("update persisted (name changed)", isinstance(body, dict) and body.get("name") == new_name,
      f"body={body}")

# get unknown product
st, body = request("GET", "/api/products/99999999")
check("get unknown product -> 404", st == 404, f"got {st}")

# ---- 2. Versions -----------------------------------------------------------
section("Versions: create / read / validation")
st, body = request("POST", "/api/versions", {"versionNumber": "1.0", "productId": product_id})
ok = check("create version -> 201", st == 201, f"got {st}: {body}")
version_id = body.get("versionId") if isinstance(body, dict) else None
check("create version returns a versionId", version_id is not None, f"body={body}")

st, body = request("GET", f"/api/versions/{version_id}")
check("get version by id -> 200", st == 200, f"got {st}")

# version under a non-existent product -> 404
st, body = request("POST", "/api/versions", {"versionNumber": "9.9", "productId": 99999999})
check("version under unknown product -> 404", st == 404, f"got {st}: {body}")

# blank version number -> 400
st, body = request("POST", "/api/versions", {"versionNumber": "", "productId": product_id})
check("blank version number -> 400", st == 400, f"got {st}: {body}")

st, body = request("GET", f"/api/versions/product/{product_id}")
check("list versions by product -> 200", st == 200, f"got {st}")
check("product's version list contains our version",
      contains_id(body, "versionId", version_id), f"body={body}")

# ---- 3. Error codes --------------------------------------------------------
section("Error codes: create / read / update / validation")
ec_business_id = f"TST-{SUFFIX}"
ec_component   = f"ZZComp_{SUFFIX}"
ec_condition   = f"ZZCond_{SUFFIX}"
payload = {
    "errorCodeId": ec_business_id,
    "conditionId": ec_condition,
    "component":   ec_component,
    "severity":    "CRITICAL",
    "callhome":    "Call home",
    "alertName":   "Test alert",
    "description": "original description",
    "rca":         "test rca",
    "correctiveAction": "do the thing",
    "eventSource": "TEST",
    "alertType":   "Operational",
}
st, body = request("POST", "/api/errorCodes", payload)
ok = check("create error code -> 201", st == 201, f"got {st}: {body}")
ec_id = body.get("id") if isinstance(body, dict) else None
check("create error code returns an id", ec_id is not None, f"body={body}")

st, body = request("GET", f"/api/errorCodes/{ec_id}")
check("get error code by id -> 200", st == 200, f"got {st}")
check("returned fields match what we sent",
      isinstance(body, dict) and body.get("errorCodeId") == ec_business_id
      and body.get("component") == ec_component,
      f"body={body}")

st, body = request("GET", f"/api/errorCodes/byComponent?component={ec_component}")
check("find by component -> 200 and contains it", st == 200 and contains_id(body, "id", ec_id),
      f"got {st}: {body}")

st, body = request("GET", f"/api/errorCodes/byConditionId?conditionId={ec_condition}")
check("find by conditionId -> 200 and contains it", st == 200 and contains_id(body, "id", ec_id),
      f"got {st}: {body}")

# update and confirm it persisted
upd = dict(payload)
upd["description"] = "UPDATED description"
st, body = request("PUT", f"/api/errorCodes/{ec_id}", upd)
check("update error code -> 200", st == 200, f"got {st}")
st, body = request("GET", f"/api/errorCodes/{ec_id}")
check("update persisted (description changed)",
      isinstance(body, dict) and body.get("description") == "UPDATED description",
      f"body={body}")

# blank errorCodeId -> 400 (it's @NotBlank)
st, body = request("POST", "/api/errorCodes", {**payload, "errorCodeId": ""})
check("blank errorCodeId -> 400", st == 400, f"got {st}: {body}")

st, body = request("GET", "/api/errorCodes/99999999")
check("get unknown error code -> 404", st == 404, f"got {st}")

# ---- 4. Association (the join table) ---------------------------------------
section("Associate / dissociate error code <-> version")
st, body = request("POST", f"/api/versions/{version_id}/errorCodes/{ec_id}")
check("associate error code with version -> 200", st == 200, f"got {st}: {body}")

st, body = request("GET", f"/api/errorCodes/byVersionId/{version_id}")
check("byVersionId -> 200 and contains the error code (join row + serialization OK)",
      st == 200 and contains_id(body, "id", ec_id), f"got {st}: {body}")

# dissociate: the link is removed but the error code itself must survive
st, body = request("DELETE", f"/api/versions/{version_id}/errorCodes/{ec_id}")
check("dissociate error code from version -> 200", st == 200, f"got {st}: {body}")
st, body = request("GET", f"/api/errorCodes/byVersionId/{version_id}")
check("after dissociation, version no longer lists the error code",
      st == 200 and not contains_id(body, "id", ec_id), f"got {st}: {body}")
st, body = request("GET", f"/api/errorCodes/{ec_id}")
check("dissociation did NOT delete the error code itself (still 200)", st == 200, f"got {st}")

# ---- 5. THE DELETE BUG -----------------------------------------------------
section("DELETE while attached to a version  (the original bug)")
# Re-attach so the error code is in the join table when we delete it.
st, _ = request("POST", f"/api/versions/{version_id}/errorCodes/{ec_id}")
check("re-attach error code to version -> 200", st == 200, f"got {st}")

# This is the case that previously failed silently (FK constraint -> row never removed).
st, body = request("DELETE", f"/api/errorCodes/{ec_id}")
check("DELETE attached error code -> 204", st == 204, f"got {st}: {body}")

st, body = request("GET", f"/api/errorCodes/{ec_id}")
check("error code is ACTUALLY gone afterwards -> 404  *** key fix ***", st == 404,
      f"got {st}: {body}")

st, body = request("GET", f"/api/errorCodes/byVersionId/{version_id}")
check("join row is gone (version no longer lists it)",
      st == 200 and not contains_id(body, "id", ec_id), f"got {st}: {body}")

st, body = request("DELETE", f"/api/errorCodes/{ec_id}")
check("deleting it again -> 404 (idempotent not-found)", st == 404, f"got {st}")

# ---- 6. ID behavior after delete ------------------------------------------
section("Re-create after delete (IDs do not reset — expected)")
st, body = request("POST", "/api/errorCodes", payload)
new_ec_id = body.get("id") if isinstance(body, dict) else None
check("re-create with same errorCodeId -> 201", st == 201, f"got {st}: {body}")
check("re-created row gets a NEW id (auto-increment never reuses)",
      new_ec_id is not None and new_ec_id != ec_id,
      f"old id={ec_id}, new id={new_ec_id}")
print(f"        (note: id climbed from {ec_id} to {new_ec_id} — this is correct DB behavior)")
# clean it up
request("DELETE", f"/api/errorCodes/{new_ec_id}")

# ---- 7. Cleanup ------------------------------------------------------------
section("Cleanup")
st, _ = request("DELETE", f"/api/versions/{version_id}")
check("delete version -> 204", st == 204, f"got {st}")
st, _ = request("GET", f"/api/versions/{version_id}")
check("version gone -> 404", st == 404, f"got {st}")

st, _ = request("DELETE", f"/api/products/{product_id}")
check("delete product -> 204", st == 204, f"got {st}")
st, _ = request("GET", f"/api/products/{product_id}")
check("product gone -> 404", st == 404, f"got {st}")

st, _ = request("DELETE", f"/api/products/{product_id}")
check("delete product again -> 404 (idempotent not-found)", st == 404, f"got {st}")

# --------------------------------------------------------------------------- #
# Summary
# --------------------------------------------------------------------------- #
print("\n" + BOLD("=" * 64))
total = PASSED + FAILED
if FAILED == 0:
    print(BOLD(GREEN(f"ALL {total} CHECKS PASSED")))
else:
    print(BOLD(RED(f"{FAILED} of {total} CHECKS FAILED")))
    print("\nFailures:")
    for desc, detail in FAILURES:
        print(f"  {RED('•')} {desc}")
        if detail:
            print(f"      {detail}")
print(BOLD("=" * 64))

sys.exit(0 if FAILED == 0 else 1)
