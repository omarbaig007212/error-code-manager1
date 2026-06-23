#!/usr/bin/env python3
"""
Error Code Manager — end-to-end smoke test
============================================
Tests all CRUD operations, search, and now authentication behaviour.

USAGE
-----
  python3 api_smoke_test.py                              # localhost:8080, dev token
  python3 api_smoke_test.py http://1.2.3.4:8080
  python3 api_smoke_test.py http://1.2.3.4:8080 --token your-secret
  BASE_URL=http://host ECM_API_TOKEN=secret python3 api_smoke_test.py

EXIT CODE: 0 = all pass, 1 = some fail.

Token resolution order (same as the other scripts):
  1. --token argument
  2. ECM_API_TOKEN environment variable
  3. Default dev token: ecm-dev-token
"""

import argparse
import json
import os
import sys
import time
import urllib.request
import urllib.error
import urllib.parse

# ── Args ─────────────────────────────────────────────────────────────────────
ap = argparse.ArgumentParser(description="Smoke-test the Error Code Manager API.")
ap.add_argument("base_url", nargs="?",
                default=os.environ.get("BASE_URL", "http://localhost:8080"))
ap.add_argument("--token",
                default=os.environ.get("ECM_API_TOKEN", "ecm-dev-token"),
                help="Bearer token for POST/PUT/DELETE (default: ECM_API_TOKEN or ecm-dev-token)")
args = ap.parse_args()

BASE_URL = args.base_url.rstrip("/")
TOKEN    = args.token
SUFFIX   = str(int(time.time()))
SEV      = f"ZZCRIT_{SUFFIX}"    # unique per run — avoids matching real data
SRC      = f"ZZDIR_{SUFFIX}"     # unique per run — avoids matching real data
TIMEOUT  = 15

_TTY = sys.stdout.isatty()
def _c(code, s): return f"\033[{code}m{s}\033[0m" if _TTY else s
GREEN  = lambda s: _c("32", s)
RED    = lambda s: _c("31", s)
YELLOW = lambda s: _c("33", s)
BOLD   = lambda s: _c("1",  s)

PASSED, FAILED, FAILURES = 0, 0, []


def request(method, path, body=None, override_token=None):
    """
    Send an HTTP request.
    - GET:  no Authorization header (GET endpoints are open).
    - POST/PUT/DELETE: adds 'Authorization: Bearer <token>' automatically.
      Pass override_token="" to explicitly send NO header (for 401 tests).
      Pass override_token="wrong" to send a bad token.
    """
    url  = BASE_URL + path
    data = json.dumps(body).encode() if body is not None else None
    req  = urllib.request.Request(url, data=data, method=method)
    req.add_header("Accept", "application/json")
    if data:
        req.add_header("Content-Type", "application/json")

    if method.upper() in ("POST", "PUT", "DELETE", "PATCH"):
        tok = override_token if override_token is not None else TOKEN
        if tok:   # empty string → skip header (no token)
            req.add_header("Authorization", f"Bearer {tok}")

    try:
        with urllib.request.urlopen(req, timeout=TIMEOUT) as r:
            status, raw = r.status, r.read().decode()
    except urllib.error.HTTPError as e:
        status, raw = e.code, e.read().decode()
    except urllib.error.URLError as e:
        print(RED(f"\nFATAL: cannot reach {url} — {e.reason}"))
        sys.exit(2)

    try:    parsed = json.loads(raw) if raw else None
    except: parsed = raw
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
        if detail: print(f"        {YELLOW(detail)}")
    return ok


def section(title):
    print("\n" + BOLD("── " + title + " " + "─" * max(0, 60 - len(title))))


def contains_id(items, key, value):
    return isinstance(items, list) and any(
        isinstance(i, dict) and i.get(key) == value for i in items)


def usearch(q, mode=None, type_=None, field=None, limit=None):
    params = f"q={urllib.parse.quote(str(q))}"
    if mode:  params += f"&mode={mode}"
    if type_: params += f"&type={type_}"
    if field: params += f"&field={field}"
    if limit: params += f"&limit={limit}"
    return request("GET", f"/api/search?{params}")


def esearch(q, field=None):
    params = f"q={urllib.parse.quote(str(q))}"
    if field: params += f"&field={field}"
    return request("GET", f"/api/errorCodes/search?{params}")


def us_has_ec(body, ec_id):
    return isinstance(body, dict) and contains_id(body.get("errorCodes", []), "id", ec_id)


# ── 0. Health ─────────────────────────────────────────────────────────────────
section("Health check (informational)")
st, body = request("GET", "/actuator/health")
if st == 200:
    check("actuator/health → 200 UP",
          isinstance(body, dict) and body.get("status") == "UP", f"body={body}")
elif st == 404:
    check("actuator not installed — skipped (tip: add spring-boot-starter-actuator)", True)
    print(f"        {YELLOW('Add spring-boot-starter-actuator to pom.xml for health monitoring')}")
else:
    check(f"actuator returned unexpected {st}", False, f"body={body}")

# ── 1. Authentication ─────────────────────────────────────────────────────────
section("Authentication — Bearer token enforcement")
# GET is always open
st, _ = request("GET", "/api/products")
check("GET without token → 200 (GETs are always open)", st == 200, f"got {st}")

# POST with no token → 401
st, body = request("POST", "/api/products", {"name": "auth_test"}, override_token="")
check("POST with no token → 401",
      st == 401, f"got {st}: {str(body)[:100]}")

# POST with wrong token → 401
st, body = request("POST", "/api/products", {"name": "auth_test"},
                   override_token="completely-wrong-token-xyz")
check("POST with wrong token → 401",
      st == 401, f"got {st}: {str(body)[:100]}")

# POST with correct token → 201
st, body = request("POST", "/api/products", {"name": f"__authtest_{SUFFIX}__"})
check("POST with correct token → 201",
      st == 201, f"got {st}: {str(body)[:100]}")
if st == 201 and isinstance(body, dict):
    # Clean up immediately
    request("DELETE", f"/api/products/{body.get('productId')}")

# Verify 401 response body has the expected shape
st, body = request("POST", "/api/products", {"name": "auth_test"}, override_token="bad")
check("401 body contains 'Unauthorized'",
      isinstance(body, dict) and body.get("error") == "Unauthorized",
      f"body={body}")
check("401 body contains hint message",
      isinstance(body, dict) and "hint" in body,
      f"body={body}")

# ── 2. Products ───────────────────────────────────────────────────────────────
section("Products: CRUD + validation")
prod_name = f"ZZ_TestProduct_{SUFFIX}"
st, body  = request("POST", "/api/products", {"name": prod_name})
check("create product → 201", st == 201)
product_id = body.get("productId") if isinstance(body, dict) else None
check("create returns productId", product_id is not None)
st, body  = request("GET", f"/api/products/{product_id}")
check("get product → 200 name matches",
      st == 200 and isinstance(body, dict) and body.get("name") == prod_name)
st, _     = request("POST", "/api/products", {"name": prod_name})
check("duplicate name → 409", st == 409)
st, _     = request("POST", "/api/products", {"name": ""})
check("blank name → 400", st == 400)
request("PUT", f"/api/products/{product_id}", {"name": prod_name + "_upd"})
request("PUT", f"/api/products/{product_id}", {"name": prod_name})   # restore
st, _     = request("GET", "/api/products/99999999")
check("unknown product → 404", st == 404)
# PUT without token → 401
st, _ = request("PUT", f"/api/products/{product_id}", {"name": prod_name},
                override_token="")
check("PUT without token → 401", st == 401, f"got {st}")

# ── 3. Versions ───────────────────────────────────────────────────────────────
section("Versions: CRUD + validation")
st, body   = request("POST", "/api/versions",
                     {"versionNumber": f"ZZVer_{SUFFIX}", "productId": product_id})
check("create version → 201", st == 201)
version_id = body.get("versionId") if isinstance(body, dict) else None
check("create returns versionId", version_id is not None)
st, _      = request("POST", "/api/versions",
                     {"versionNumber": "9.9", "productId": 99999999})
check("version under unknown product → 404", st == 404)
st, _      = request("POST", "/api/versions",
                     {"versionNumber": "", "productId": product_id})
check("blank versionNumber → 400", st == 400)
st, body   = request("GET", f"/api/versions/product/{product_id}")
check("versions by product contains ours",
      st == 200 and contains_id(body, "versionId", version_id))

# ── 4. Error codes ────────────────────────────────────────────────────────────
section("Error codes: CRUD + validation")
ec_biz  = f"TST-{SUFFIX}"
ec_comp = f"ZZComp_{SUFFIX}"
payload = {
    "errorCodeId": ec_biz, "conditionId": f"ZZCond_{SUFFIX}",
    "component":   ec_comp, "severity": SEV, "callhome": "YES",
    "alertName":   "High MemoryUsage",
    "description": "Memory usage exceeds threshold",
    "rca":         "A memory leak has occurred",
    "correctiveAction": "Contact support immediately",
    "eventSource": SRC, "alertType": "Operational",
}
st, body = request("POST", "/api/errorCodes", payload)
check("create error code → 201", st == 201)
ec_id    = body.get("id") if isinstance(body, dict) else None
check("create returns id", ec_id is not None)
st, body = request("GET", f"/api/errorCodes/{ec_id}")
check("get by id → 200 fields match",
      st == 200 and isinstance(body, dict) and body.get("errorCodeId") == ec_biz)
upd = dict(payload); upd["description"] = "UPDATED: Memory usage critical"
st, _    = request("PUT", f"/api/errorCodes/{ec_id}", upd)
check("update → 200", st == 200)
st, body = request("GET", f"/api/errorCodes/{ec_id}")
check("update persisted",
      isinstance(body, dict) and body.get("description") == "UPDATED: Memory usage critical")
st, _    = request("POST", "/api/errorCodes", {**payload, "errorCodeId": ""})
check("blank errorCodeId → 400", st == 400)
st, _    = request("GET", "/api/errorCodes/99999999")
check("unknown error code → 404", st == 404)
# DELETE without token → 401
st, _    = request("DELETE", f"/api/errorCodes/{ec_id}", override_token="")
check("DELETE without token → 401", st == 401, f"got {st}")

# ── 5. Association ────────────────────────────────────────────────────────────
section("Associate / dissociate error code ↔ version")
request("POST", f"/api/versions/{version_id}/errorCodes/{ec_id}")
st, body = request("GET", f"/api/errorCodes/byVersionId/{version_id}")
check("associate + byVersionId works", st == 200 and contains_id(body, "id", ec_id))
request("DELETE", f"/api/versions/{version_id}/errorCodes/{ec_id}")
st, body = request("GET", f"/api/errorCodes/byVersionId/{version_id}")
check("dissociation removed link", not contains_id(body, "id", ec_id))
st, _    = request("GET", f"/api/errorCodes/{ec_id}")
check("error code survives dissociation", st == 200)

# ── 6. Delete bug fix ─────────────────────────────────────────────────────────
section("DELETE while attached to version  *** key fix ***")
request("POST", f"/api/versions/{version_id}/errorCodes/{ec_id}")
st, _    = request("DELETE", f"/api/errorCodes/{ec_id}")
check("delete attached code → 204", st == 204)
st, _    = request("GET", f"/api/errorCodes/{ec_id}")
check("code is ACTUALLY gone → 404", st == 404)
st, body = request("GET", f"/api/errorCodes/byVersionId/{version_id}")
check("join row gone", not contains_id(body, "id", ec_id))
# Re-create for search tests
st, body = request("POST", "/api/errorCodes", payload)
ec_id    = body.get("id") if isinstance(body, dict) else None
request("PUT", f"/api/errorCodes/{ec_id}", upd)

# ── 7. Field-scoped search (/api/errorCodes/search) ──────────────────────────
section("/api/errorCodes/search — field scoped")
def ec_check(desc, q, field=None, expect_status=200, expect_id=None, expect_empty=False):
    st, body = esearch(q, field)
    ok = (st == expect_status)
    if ok and expect_status == 200 and isinstance(body, dict):
        results = body.get("results", [])
        total   = body.get("totalResults", 0)
        if expect_id is not None: ok = ok and contains_id(results, "id", expect_id)
        if expect_empty:          ok = ok and total == 0
    check(desc, ok, f"status={st}" if not ok else "")

ec_check("universal finds in component",      ec_comp,    expect_id=ec_id)
ec_check("case-insensitive: unique sev lower-case", SEV.lower(), field="severity", expect_id=ec_id)
ec_check("scoped to unique eventSource",  SRC.lower()[:6], field="eventSource", expect_id=ec_id)
ec_check("partial 'Mem' in alertName",        "Mem",      field="alertName",   expect_id=ec_id)
ec_check("no results for missing term",       f"ZZNOTHERE_{SUFFIX}", expect_empty=True)
ec_check("blank q → 400",                    "",         expect_status=400)
ec_check("unknown field → 400",              "test",     field="noSuchField", expect_status=400)

# ── 8. Universal search (/api/search) ─────────────────────────────────────────
section("/api/search — all 6 modes")
def us_check(desc, q, mode=None, type_=None, field=None,
             expect_status=200, expect_ec_id=None, expect_empty=False):
    st, body = usearch(q, mode, type_, field)
    ok = (st == expect_status)
    if ok and expect_status == 200 and isinstance(body, dict):
        bd = body.get("breakdown", {})
        if expect_ec_id is not None: ok = ok and us_has_ec(body, expect_ec_id)
        if expect_empty: ok = ok and bd.get("total", 0) == 0
    check(desc, ok, f"status={st} body={str(body)[:200]}" if not ok else "")

us_check("CONTAINS: finds in component",     ec_comp,    expect_ec_id=ec_id)
us_check("CONTAINS: case-insensitive",       SEV.lower(), field="severity", expect_ec_id=ec_id)
us_check("STARTS_WITH: ec prefix",          ec_biz[:4], mode="STARTS_WITH",
         type_="errorCode", field="errorCodeId", expect_ec_id=ec_id)
us_check("ENDS_WITH: suffix match",         SUFFIX,     mode="ENDS_WITH",
         type_="errorCode", field="component",  expect_ec_id=ec_id)
us_check("EXACT: severity exact (unique)",  SEV, mode="EXACT",
         type_="errorCode", field="severity",   expect_ec_id=ec_id)
us_check("EXACT: partial of unique sev no match", SEV[:4], mode="EXACT",
         type_="errorCode", field="severity",   expect_empty=True)
us_check("WILDCARD: TST-* matches errorCodeId",
         f"{ec_biz[:4]}*", mode="WILDCARD",
         type_="errorCode", field="errorCodeId", expect_ec_id=ec_id)
us_check("WILDCARD: unique src with * wildcard",
         f"{SRC[:5]}*", mode="WILDCARD",
         type_="errorCode", field="eventSource", expect_ec_id=ec_id)
us_check("REGEX: (?i) matches unique sev case-insensitively",
         f"(?i){SEV}", mode="REGEX",
         type_="errorCode", field="severity",    expect_ec_id=ec_id)
us_check("REGEX: ^unique_src$ exact match",
         f"^{SRC}$", mode="REGEX",
         type_="errorCode", field="eventSource", expect_ec_id=ec_id)
us_check("REGEX: invalid pattern → 400",
         "(?i[bad", mode="REGEX",   expect_status=400)
us_check("blank q → 400",             "",          expect_status=400)
us_check("unknown mode → 400",        "test",
         mode="FAKEMODE",            expect_status=400)

# ── 9. Re-create after delete ─────────────────────────────────────────────────
section("Re-create after delete (IDs climb — expected)")
st, body2 = request("POST", "/api/errorCodes", payload)
new_ec_id = body2.get("id") if isinstance(body2, dict) else None
check("re-create → 201", st == 201)
check("new id > old id (auto-increment never reuses)",
      new_ec_id is not None and new_ec_id > ec_id,
      f"old={ec_id} new={new_ec_id}")
print(f"        (id climbed from {ec_id} → {new_ec_id} — correct DB behaviour)")
request("DELETE", f"/api/errorCodes/{new_ec_id}")

# ── 10. Cleanup ───────────────────────────────────────────────────────────────
section("Cleanup")
request("DELETE", f"/api/errorCodes/{ec_id}")
st, _ = request("DELETE", f"/api/versions/{version_id}")
check("delete version → 204", st == 204)
st, _ = request("DELETE", f"/api/products/{product_id}")
check("delete product → 204", st == 204)
st, _ = request("GET", f"/api/products/{product_id}")
check("product gone → 404", st == 404)
st, _ = request("DELETE", f"/api/products/{product_id}")
check("delete again → 404 (idempotent)", st == 404, f"got {st}")

# ── Summary ───────────────────────────────────────────────────────────────────
print("\n" + BOLD("=" * 64))
total = PASSED + FAILED
if FAILED == 0:
    print(BOLD(GREEN(f"ALL {total} CHECKS PASSED")))
else:
    print(BOLD(RED(f"{FAILED} of {total} CHECKS FAILED")))
    print("\nFailures:")
    for desc, detail in FAILURES:
        print(f"  {RED('•')} {desc}")
        if detail: print(f"      {detail}")
print(BOLD("=" * 64))
sys.exit(0 if FAILED == 0 else 1)
