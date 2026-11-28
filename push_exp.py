#!/usr/bin/env python3
"""Push the Rosie Home wallpaper-blur experiment app to
DocBobert6/RosieHome-Scratch via the git database API.

Plain `git push` gets 401: the credential surrogate only covers
api.github.com, not github.com. Same pattern as push_rosie.py, trimmed
for a small single-commit repo: creates the repo if missing, uploads
blobs from the local git index, builds trees hierarchically, creates the
commit, and creates or updates refs/heads/main.

Usage:
    push_exp.py <commit-message>
"""
import base64
import json
import os
import subprocess
import sys
import time
import urllib.error
import urllib.request

sys.path.insert(0, "/opt/muse/skills/custom-connector-setup/bin")
from dynamic_credentials import add_surrogate_to_request  # noqa: E402

API = "https://api.github.com"
OWNER, REPO, BRANCH = "DocBobert6", "RosieHome-Scratch", "main"
SRC = "/home/hatch/workspace/rosie-home/scratch-exp"


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *args):
        raise RuntimeError("redirect refused")


def gh_call(method, path, body=None, timeout=300):
    req = urllib.request.Request(API + path, method=method)
    req.add_header("Accept", "application/vnd.github+json")
    req.add_header("X-GitHub-Api-Version", "2022-11-28")
    data = None
    if body is not None:
        data = json.dumps(body).encode()
        req.add_header("Content-Type", "application/json")
    add_surrogate_to_request(req, "custom.github", allowed_hosts=["api.github.com"])
    try:
        with urllib.request.build_opener(NoRedirect()).open(req, data=data, timeout=timeout) as r:
            payload = r.read()
            return r.status, (json.loads(payload.decode()) if payload else None)
    except urllib.error.HTTPError as e:
        detail = e.read().decode(errors="replace")[:600]
        raise RuntimeError(f"GitHub {method} {path} -> HTTP {e.code}: {detail}")


def call_retry(method, path, body=None, tries=5, timeout=300):
    last = None
    for i in range(tries):
        try:
            return gh_call(method, path, body, timeout=timeout)
        except RuntimeError as e:
            last = e
            print(f"  retry {i + 1}/{tries}: {str(e)[:160]}", flush=True)
            time.sleep(5 * (i + 1))
    raise last


def ensure_repo():
    try:
        status, _ = gh_call("GET", f"/repos/{OWNER}/{REPO}")
        print(f"repo exists (HTTP {status})", flush=True)
        return
    except RuntimeError as e:
        if "HTTP 404" not in str(e):
            raise
    print("creating repo DocBobert6/RosieHome-Scratch ...", flush=True)
    _, out = call_retry("POST", "/user/repos", {
        "name": REPO,
        "description": "Rosie Home wallpaper-blur pre-spike experiment app (Haze 2.1 over launcher-drawn vs system wallpaper, Pixel 10a). Test app only — no launcher production code.",
        "public": True,
        "has_issues": True,
        "has_wiki": False,
    })
    print("created:", out.get("html_url"), flush=True)


def manifest():
    out = subprocess.check_output(["git", "-C", SRC, "ls-files", "-s", "-z"])
    entries = []
    for rec in out.split(b"\0"):
        if not rec:
            continue
        meta, path = rec.split(b"\t", 1)
        mode, sha, _stage = meta.decode().split()
        entries.append((mode, sha, path.decode("utf-8", "surrogateescape")))
    return entries


def main():
    message = sys.argv[1] if len(sys.argv) > 1 else "Rosie Home blur experiment"
    ensure_repo()
    entries = manifest()
    print(f"manifest: {len(entries)} entries", flush=True)

    for mode, sha, rel in entries:
        if mode == "160000":
            continue
        content = subprocess.check_output(["git", "-C", SRC, "cat-file", "blob", sha])
        try:
            body = {"content": content.decode("utf-8"), "encoding": "utf-8"}
        except UnicodeDecodeError:
            body = {"content": base64.b64encode(content).decode(), "encoding": "base64"}
        _, out = call_retry("POST", f"/repos/{OWNER}/{REPO}/git/blobs", body,
                            tries=4, timeout=600)
        if out["sha"] != sha:
            raise RuntimeError(f"blob SHA mismatch for {rel}: got {out['sha']}, want {sha}")
        print(f"  blob {rel}", flush=True)

    # Trees, bottom-up.
    tree_nodes = {}
    def ensure_dir(d):
        return tree_nodes.setdefault(d, {})
    ensure_dir("")
    for mode, sha, rel in entries:
        parent, _, name = rel.rpartition("/")
        ensure_dir(parent)[name] = (mode, "blob", sha)
    for d in list(tree_nodes):
        parts = d.split("/") if d else []
        for i in range(len(parts)):
            ensure_dir("/".join(parts[:i]))
    tree_shas = {}
    for d in sorted(tree_nodes, key=lambda x: (len(x.split("/")) if x else 0), reverse=True):
        items = []
        for name in sorted(tree_nodes[d]):
            mode, typ, sha = tree_nodes[d][name]
            items.append({"path": name, "mode": mode, "type": typ, "sha": sha})
        for sub in sorted(tree_nodes):
            if sub and sub.rpartition("/")[0] == d:
                items.append({"path": sub.rpartition("/")[2], "mode": "040000",
                              "type": "tree", "sha": tree_shas[sub]})
        items.sort(key=lambda e: e["path"])
        _, t = call_retry("POST", f"/repos/{OWNER}/{REPO}/git/trees", {"tree": items})
        tree_shas[d] = t["sha"]
    print(f"trees done: {len(tree_shas)} dirs", flush=True)

    # Parent = remote tip if the branch exists, else a root commit.
    try:
        _, ref = call_retry("GET", f"/repos/{OWNER}/{REPO}/git/refs/heads/{BRANCH}")
        parents = [ref["object"]["sha"]]
        ref_exists = True
        print("remote tip:", parents[0], flush=True)
    except RuntimeError as e:
        if "HTTP 404" not in str(e) and "HTTP 422" not in str(e):
            raise
        parents, ref_exists = [], False
        print("branch does not exist yet — root commit", flush=True)

    _, c = call_retry("POST", f"/repos/{OWNER}/{REPO}/git/commits",
                      {"message": message, "tree": tree_shas[""], "parents": parents})
    print("commit:", c["sha"], flush=True)
    if ref_exists:
        call_retry("PATCH", f"/repos/{OWNER}/{REPO}/git/refs/heads/{BRANCH}",
                   {"sha": c["sha"]})
    else:
        call_retry("POST", f"/repos/{OWNER}/{REPO}/git/refs",
                   {"ref": f"refs/heads/{BRANCH}", "sha": c["sha"]})
    print("DONE", c["sha"], flush=True)


if __name__ == "__main__":
    main()
