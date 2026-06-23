#!/usr/bin/env python3
"""
Error Code Manager — delete ALL data
======================================
Removes every error code, version, and product via the API.
DELETE requests require a Bearer token.

USAGE
-----
  python3 delete_all_data.py                         # asks for confirmation
  python3 delete_all_data.py --yes                   # no prompt
  python3 delete_all_data.py --base-url http://VM_IP:8080 --token your-secret --yes
  ECM_API_TOKEN=your-secret python3 delete_all_data.py --yes

Token resolution order:
  1. --token argument
  2. ECM_API_TOKEN environment variable
  3. Default dev token: ecm-dev-token
"""

import argparse
import json
import os
import sys
import urllib.request
import urllib.error

TIMEOUT = 30


def request(method, url, token=None):
    """
    Send an HTTP request (no body — used for GET and DELETE).
    DELETE requests automatically include the Authorization header.
    """
    req = urllib.request.Request(url, method=method)
    req.add_header("Accept", "application/json")

    if method.upper() in ("POST", "PUT", "DELETE", "PATCH") and token:
        req.add_header("Authorization", f"Bearer {token}")

    try:
        with urllib.request.urlopen(req, timeout=TIMEOUT) as r:
            raw    = r.read().decode("utf-8")
            status = r.status
    except urllib.error.HTTPError as e:
        status = e.code
        raw    = e.read().decode("utf-8")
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


def delete_collection(base, name, list_path, id_field, del_path_fmt, token):
    st, items = request("GET", f"{base}{list_path}")
    if st != 200 or not isinstance(items, list):
        print(f"  {name}: could not list (HTTP {st}) — skipping. body={items}")
        return 0, 0
    if not items:
        print(f"  {name}: nothing to delete.")
        return 0, 0

    deleted = failed = 0
    for it in items:
        ident = it.get(id_field) if isinstance(it, dict) else None
        if ident is None:
            continue
        dst, dbody = request("DELETE", f"{base}{del_path_fmt.format(id=ident)}", token=token)
        if dst in (200, 204, 404):
            deleted += 1
        elif dst == 401:
            print(f"    AUTH ERROR: 401 on DELETE {name} id={ident}. Check your token.")
            failed += 1
        else:
            failed += 1
            print(f"    FAIL: delete {name} id={ident} (HTTP {dst}) — {dbody}")

    print(f"  {name}: deleted {deleted}, failed {failed} (of {len(items)})")
    return deleted, failed


def main():
    ap = argparse.ArgumentParser(description="Delete ALL Error Code Manager data via the API.")
    ap.add_argument("--base-url",
                    default=os.environ.get("BASE_URL", "http://localhost:8080"))
    ap.add_argument("--token",
                    default=os.environ.get("ECM_API_TOKEN", "ecm-dev-token"),
                    help="Bearer token for DELETE requests (default: ECM_API_TOKEN env or ecm-dev-token)")
    ap.add_argument("--yes", action="store_true",
                    help="Skip the confirmation prompt.")
    args = ap.parse_args()

    base  = args.base_url.rstrip("/") + "/api"
    token = args.token
    masked = ('*' * max(0, len(token) - 4) + token[-4:]) if len(token) > 4 else '****'

    print("=" * 60)
    print(" Error Code Manager — DELETE ALL DATA")
    print(f" Target : {base}")
    print(f" Token  : {masked}")
    print("=" * 60)

    if not args.yes:
        ans = input("\nThis will permanently delete ALL error codes, versions, and "
                    "products.\nType 'DELETE' to confirm: ").strip()
        if ans != "DELETE":
            print("Aborted — nothing was deleted.")
            sys.exit(0)

    # Quick auth check before starting
    st, body = request("DELETE", f"{base}/products/000000000", token=token)
    if st == 401:
        print("\nAUTH ERROR: Server returned 401 Unauthorized.")
        print("  Make sure --token matches the server's app.security.api-token.")
        print("  Dev default: ecm-dev-token")
        sys.exit(1)
    # 404 is expected (product doesn't exist) — that means auth passed

    total_failed = 0

    print("\n[1/3] Error codes")
    _, f1 = delete_collection(base, "error codes", "/errorCodes",
                               "id", "/errorCodes/{id}", token)
    print("[2/3] Versions")
    _, f2 = delete_collection(base, "versions", "/versions",
                               "versionId", "/versions/{id}", token)
    print("[3/3] Products")
    _, f3 = delete_collection(base, "products", "/products",
                               "productId", "/products/{id}", token)
    total_failed = f1 + f2 + f3

    print("\nVerification:")
    for name, path in (("error codes", "/errorCodes"),
                       ("versions",    "/versions"),
                       ("products",    "/products")):
        st, items = request("GET", f"{base}{path}")
        n    = len(items) if isinstance(items, list) else "?"
        flag = "OK" if n == 0 else "REMAINING"
        print(f"  {name:12s}: {n} remaining  [{flag}]")

    print("\n" + "=" * 60)
    if total_failed == 0:
        print(" All data deleted.")
    else:
        print(f" Completed with {total_failed} failed deletion(s) — see above.")
    print(" Note: ID counters do NOT reset — new rows continue from the last used number.")
    print("=" * 60)
    sys.exit(0 if total_failed == 0 else 1)


if __name__ == "__main__":
    main()
