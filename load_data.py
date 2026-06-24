#!/usr/bin/env python3
"""
Error Code Manager — data loader
=================================
Creates two products and loads their respective JSON files:

  MetroNode  →  7.0, 7.1, 8.0, 9.0 EventsAndAlerts
  VPLEX      →  6.2 VPLEX

REQUIREMENTS
------------
  * Python 3.7+ (standard library only — nothing to install)
  * The app must already be running.
  * POST/DELETE requests require a Bearer token.

USAGE
-----
  python3 load_data.py
  python3 load_data.py --base-url http://VM_IP:8080 --token your-secret
  ECM_API_TOKEN=your-secret python3 load_data.py

Token resolution order:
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

# ── Product → version → filename mapping ────────────────────────────────────
PRODUCTS = {
    "MetroNode": {
        "7.0EventsAndAlerts": "7.0EventsandAlerts.json",
        "7.1EventsAndAlerts": "7.1EventsandAlerts.json",
        "8.0EventsAndAlerts": "8.0Events&Alerts.json",
        "9.0EventsAndAlerts": "9.0Events&Alerts.json",
        "9.1EventsAndAlerts": "9.1EventsAndAlerts.json",
        "9.2EventsAndAlerts": "9.2EventsAndAlerts.json"
    },
    "VPLEX": {
        "6.2EventsAndAlerts": "6.2VPLEX.json",
    },
}

# ── JSON key → API field name ────────────────────────────────────────────────
FIELD_MAP = {
    # Core identification
    "ID":                   "errorCodeId",
    "Condition ID":         "conditionId",
    "Event code":           "eventCode",
    # Classification
    "Component":            "component",
    "Severity":             "severity",
    "Call home":            "callhome",
    "Event source":         "eventSource",
    "Alert type":           "alertType",
    "Obsolete event":       "obsoleteEvent",
    "Default event":        "defaultEvent",
    # Timing / threshold
    "Resend timeout":       "resendTimeout",
    "Threshold count":      "thresholdCount",
    "Threshold interval":   "thresholdInterval",
    # Alert content
    "Alert name":           "alertName",
    "Description":          "description",
    "Internal description": "internalDescription",
    "Format string":        "formatString",
    "Arguments":            "arguments",
    # Resolution
    "RCA":                  "rca",
    "Internal RCA":         "internalRca",
    "Corrective action":    "correctiveAction",
    "Internal remedy":      "internalRemedy",
}

TIMEOUT = 30


# ── HTTP helper ──────────────────────────────────────────────────────────────

def request(method, url, body=None, token=None):
    data = json.dumps(body).encode("utf-8") if body is not None else None
    req  = urllib.request.Request(url, data=data, method=method)
    req.add_header("Accept", "application/json")
    if data:
        req.add_header("Content-Type", "application/json")
    if method.upper() in ("POST", "PUT", "DELETE", "PATCH") and token:
        req.add_header("Authorization", f"Bearer {token}")
    try:
        with urllib.request.urlopen(req, timeout=TIMEOUT) as r:
            raw, status = r.read().decode("utf-8"), r.status
    except urllib.error.HTTPError as e:
        status, raw = e.code, e.read().decode("utf-8")
    except urllib.error.URLError as e:
        print(f"\nFATAL: could not reach {url}\n  reason: {e.reason}")
        sys.exit(2)
    try:    parsed = json.loads(raw) if raw else None
    except: parsed = raw
    return status, parsed


# ── Field mapping ────────────────────────────────────────────────────────────

def map_record(rec):
    payload = {}
    for json_key, api_key in FIELD_MAP.items():
        val = rec.get(json_key)
        if val is None:
            continue
        if api_key == "callhome":
            payload[api_key] = "YES" if str(val).strip().lower() in ("true", "yes", "1") else "NO"
        else:
            s = str(val).strip()
            if s and s.lower() != "none":
                payload[api_key] = s
    return payload


# ── Auth check ───────────────────────────────────────────────────────────────

def check_auth(base, token):
    test_name = f"__auth_check_{int(time.time())}__"
    st, body  = request("POST", f"{base}/products", {"name": test_name}, token=token)
    if st == 401:
        print("\nAUTH ERROR: 401 Unauthorized.")
        print("  Make sure --token matches the server's app.security.api-token.")
        print("  Dev default: ecm-dev-token")
        sys.exit(1)
    if st in (200, 201) and isinstance(body, dict):
        pid = body.get("productId")
        if pid:
            request("DELETE", f"{base}/products/{pid}", token=token)


# ── Product helpers ──────────────────────────────────────────────────────────

def get_or_create_product(base, name, token):
    """Create a product; if it already exists, look it up and return its ID."""
    st, body = request("POST", f"{base}/products", {"name": name}, token=token)
    if st in (200, 201) and isinstance(body, dict) and body.get("productId"):
        pid = body["productId"]
        print(f"  created '{name}' → id {pid}")
        return pid
    if st == 409:
        _, all_prods = request("GET", f"{base}/products")
        existing = next(
            (p for p in (all_prods or [])
             if isinstance(p, dict) and p.get("name") == name),
            None
        )
        if existing:
            pid = existing["productId"]
            print(f"  '{name}' already exists → reusing id {pid}")
            return pid
    print(f"  ERROR: could not create '{name}' (HTTP {st}): {body}")
    return None


def load_version(base, product_id, version_label, filepath, token):
    """Create a version and load all records from the given JSON file."""
    # Create version
    st, vbody = request("POST", f"{base}/versions",
                        {"versionNumber": version_label, "productId": product_id},
                        token=token)
    if st not in (200, 201) or not isinstance(vbody, dict) or not vbody.get("versionId"):
        print(f"    ERROR: could not create version (HTTP {st}): {vbody}")
        return 0, 1, 0   # created, failed, skipped

    version_id = vbody["versionId"]
    print(f"    version id: {version_id}")

    # Read JSON
    with open(filepath, "r", encoding="utf-8") as fh:
        records = json.load(fh)
    if not isinstance(records, list):
        records = records.get("data") or records.get("errorCodes") or []

    created = failed = skipped = 0
    for rec in records:
        if not isinstance(rec, dict):
            continue
        payload = map_record(rec)
        if not payload.get("errorCodeId"):
            skipped += 1
            continue

        st, ebody = request("POST", f"{base}/errorCodes", payload, token=token)
        if st in (200, 201) and isinstance(ebody, dict) and ebody.get("id") is not None:
            created += 1
            ast, _   = request("POST",
                                f"{base}/versions/{version_id}/errorCodes/{ebody['id']}",
                                token=token)
            if ast not in (200, 201):
                print(f"      WARN: created {payload['errorCodeId']} but association failed (HTTP {ast})")
        else:
            failed += 1
            msg = ebody.get("message") if isinstance(ebody, dict) else ebody
            print(f"      FAIL: {payload.get('errorCodeId')} (HTTP {st}) — {msg}")

    print(f"    done: created={created}  failed={failed}  skipped={skipped}")
    return created, failed, skipped


# ── Main ─────────────────────────────────────────────────────────────────────

def main():
    ap = argparse.ArgumentParser(description="Load MetroNode + VPLEX data into Error Code Manager.")
    ap.add_argument("--base-url", default=os.environ.get("BASE_URL", "http://localhost:8080"))
    ap.add_argument("--token",
                    default=os.environ.get("ECM_API_TOKEN", "ecm-dev-token"),
                    help="Bearer token (default: ECM_API_TOKEN env or ecm-dev-token)")
    ap.add_argument("--data-dir",
                    default=os.path.dirname(os.path.abspath(__file__)),
                    help="Directory containing the JSON files (default: this script's folder)")
    args = ap.parse_args()

    base     = args.base_url.rstrip("/") + "/api"
    token    = args.token
    data_dir = args.data_dir
    masked   = ("*" * max(0, len(token) - 4) + token[-4:]) if len(token) > 4 else "****"

    print("=" * 60)
    print(" Error Code Manager — data loader")
    print(f" Target  : {base}")
    print(f" Token   : {masked}")
    print(f" Data dir: {data_dir}")
    print(f" Products: {', '.join(PRODUCTS.keys())}")
    print("=" * 60)

    print("\n[auth] Verifying token…")
    check_auth(base, token)
    print("[auth] Token accepted ✓")

    grand_created = grand_failed = grand_skipped = 0

    for product_name, version_files in PRODUCTS.items():
        print(f"\n{'='*60}")
        print(f" Product: {product_name}")
        print(f"{'='*60}")

        product_id = get_or_create_product(base, product_name, token)
        if product_id is None:
            print(f"  Skipping all versions for '{product_name}'.")
            continue

        for version_label, filename in version_files.items():
            filepath = os.path.join(data_dir, filename)
            print(f"\n  Version: {version_label}")
            print(f"  File   : {filename}")

            if not os.path.isfile(filepath):
                print(f"  WARNING: '{filepath}' not found — skipping.")
                continue

            c, f, s = load_version(base, product_id, version_label, filepath, token)
            grand_created += c
            grand_failed  += f
            grand_skipped += s

    print("\n" + "=" * 60)
    print(" Import complete.")
    print(f"   Total created : {grand_created}")
    print(f"   Total failed  : {grand_failed}")
    print(f"   Total skipped : {grand_skipped}")
    print("=" * 60)
    sys.exit(0 if grand_failed == 0 else 1)


if __name__ == "__main__":
    main()