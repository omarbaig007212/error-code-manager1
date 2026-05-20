#!/usr/bin/env python3
"""
Error Code Manager — data loader
================================

Imports the four *EventsandAlerts*.json files into a RUNNING instance:
creates one product, one version per JSON file, then creates every error
code in that file and associates it with its version.

This is a dependency-free Python replacement for populate_json.sh
(no curl, no jq required).

REQUIREMENTS
------------
  * Python 3.7+ (standard library only)
  * The four JSON files must sit next to this script, OR pass --data-dir.
  * The app must already be running.

USAGE
-----
  python3 load_data.py
  python3 load_data.py --base-url http://VM_IP:8080 --product MetroNode
  python3 load_data.py --data-dir /path/to/json/files

Re-running it will create a NEW product (name + timestamp) so it won't
collide with the duplicate-name guard. Use --product to force a name.
"""

import argparse
import json
import os
import sys
import time
import urllib.request
import urllib.error

# version label -> JSON filename  (matches the original populate_json.sh mapping)
VERSION_FILES = {
    "7.0EventsAndAlerts": "7.0EventsandAlerts.json",
    "7.1EventsAndAlerts": "7.1EventsandAlerts.json",
    "8.0EventsAndAlerts": "8.0Events&Alerts.json",
    "9.0EventsAndAlerts": "9.0Events&Alerts.json",
}

# JSON field name (in the data files) -> API DTO field name
FIELD_MAP = {
    "ID":                "errorCodeId",
    "Condition ID":      "conditionId",
    "Component":         "component",
    "Severity":          "severity",
    "Call home":         "callhome",
    "Alert name":        "alertName",
    "Description":       "description",
    "RCA":               "rca",
    "Corrective action": "correctiveAction",
    "Event source":      "eventSource",
    "Alert type":        "alertType",
}

TIMEOUT = 30


def request(method, url, body=None):
    """Return (status, parsed_body). Never raises on 4xx/5xx."""
    data = json.dumps(body).encode("utf-8") if body is not None else None
    req = urllib.request.Request(url, data=data, method=method)
    req.add_header("Accept", "application/json")
    if data is not None:
        req.add_header("Content-Type", "application/json")
    try:
        with urllib.request.urlopen(req, timeout=TIMEOUT) as r:
            raw = r.read().decode("utf-8")
            status = r.status
    except urllib.error.HTTPError as e:
        status = e.code
        raw = e.read().decode("utf-8")
    except urllib.error.URLError as e:
        print(f"\nFATAL: could not reach {url}\n  reason: {e.reason}")
        sys.exit(2)
    parsed = None
    if raw:
        try:
            parsed = json.loads(raw)
        except json.JSONDecodeError:
            parsed = raw
    return status, parsed


def map_record(rec):
    """Translate one JSON record into an API payload, normalizing callhome."""
    payload = {}
    for json_key, api_key in FIELD_MAP.items():
        val = rec.get(json_key)
        if val is None:
            continue
        if api_key == "callhome":
            # original data uses True/False/"True" -> normalize to YES/NO
            payload[api_key] = "YES" if str(val).strip().lower() in ("true", "yes", "1") else "NO"
        else:
            payload[api_key] = str(val)
    return payload


def main():
    ap = argparse.ArgumentParser(description="Load Error Code Manager data from JSON files.")
    ap.add_argument("--base-url", default=os.environ.get("BASE_URL", "http://localhost:8080"),
                    help="App base URL (default: http://localhost:8080)")
    ap.add_argument("--product", default=None,
                    help="Product name (default: MetroNode_<timestamp>)")
    ap.add_argument("--data-dir", default=os.path.dirname(os.path.abspath(__file__)),
                    help="Directory containing the JSON files (default: this script's folder)")
    args = ap.parse_args()

    base = args.base_url.rstrip("/") + "/api"
    product_name = args.product or f"MetroNode_{int(time.time())}"

    print("=" * 60)
    print(" Error Code Manager — data loader")
    print(f" Target  : {base}")
    print(f" Product : {product_name}")
    print(f" Data dir: {args.data_dir}")
    print("=" * 60)

    # 1) create product
    st, body = request("POST", f"{base}/products", {"name": product_name})
    if st not in (200, 201) or not isinstance(body, dict) or body.get("productId") is None:
        print(f"ERROR: could not create product (HTTP {st}): {body}")
        sys.exit(1)
    product_id = body["productId"]
    print(f"\n[product] created '{product_name}' -> id {product_id}")

    grand_created = grand_failed = grand_skipped = 0

    # 2) per version / file
    for version_label, filename in VERSION_FILES.items():
        path = os.path.join(args.data_dir, filename)
        print("\n" + "-" * 60)
        print(f"  version : {version_label}")
        print(f"  file    : {filename}")

        if not os.path.isfile(path):
            print(f"  WARNING: '{path}' not found — skipping.")
            continue

        st, vbody = request("POST", f"{base}/versions",
                            {"versionNumber": version_label, "productId": product_id})
        if st not in (200, 201) or not isinstance(vbody, dict) or vbody.get("versionId") is None:
            print(f"  ERROR: could not create version (HTTP {st}): {vbody}")
            continue
        version_id = vbody["versionId"]
        print(f"  version id: {version_id}")

        with open(path, "r", encoding="utf-8") as fh:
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

            st, ebody = request("POST", f"{base}/errorCodes", payload)
            if st in (200, 201) and isinstance(ebody, dict) and ebody.get("id") is not None:
                created += 1
                internal_id = ebody["id"]
                ast, _ = request("POST", f"{base}/versions/{version_id}/errorCodes/{internal_id}")
                if ast not in (200, 201):
                    print(f"    WARN: created {payload['errorCodeId']} but association failed (HTTP {ast})")
            else:
                failed += 1
                msg = ebody.get("message") if isinstance(ebody, dict) else ebody
                print(f"    FAIL: {payload.get('errorCodeId')} (HTTP {st}) — {msg}")

        grand_created += created
        grand_failed += failed
        grand_skipped += skipped
        print(f"  done: created={created}  failed={failed}  skipped={skipped}")

    print("\n" + "=" * 60)
    print(" Import complete.")
    print(f"   Product id    : {product_id}")
    print(f"   Total created : {grand_created}")
    print(f"   Total failed  : {grand_failed}")
    print(f"   Total skipped : {grand_skipped}")
    print("=" * 60)
    sys.exit(0 if grand_failed == 0 else 1)


if __name__ == "__main__":
    main()
