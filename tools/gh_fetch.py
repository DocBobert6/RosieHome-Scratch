"""Fetch a GitHub API URL that 302s to a presigned blob: capture the redirect
Location WITHOUT following it with auth headers, then fetch the blob plain.
(The credential surrogate's Authorization header 401s on Azure — known trap,
EXP_BUILD_LOG.md. Also used for Actions job logs and artifact zips.)

Usage:
    from gh_fetch import gh_bytes, gh_json
    data = gh_bytes("/repos/<owner>/<repo>/actions/artifacts/<id>/zip")
"""
import sys
import urllib.error
import urllib.request

sys.path.insert(0, "/opt/muse/skills/custom-connector-setup/bin")
from dynamic_credentials import add_surrogate_to_request  # noqa: E402


class RedirectCaptured(Exception):
    def __init__(self, location):
        self.location = location


class CaptureRedirect(urllib.request.HTTPRedirectHandler):
    def http_error_302(self, req, fp, code, msg, headers):
        raise RedirectCaptured(headers.get("Location"))

    http_error_301 = http_error_302
    http_error_303 = http_error_302
    http_error_307 = http_error_302
    http_error_308 = http_error_302


def _authed_request(path):
    req = urllib.request.Request("https://api.github.com" + path, method="GET")
    req.add_header("Accept", "application/vnd.github+json")
    req.add_header("X-GitHub-Api-Version", "2022-11-28")
    add_surrogate_to_request(req, "custom.github", allowed_hosts=["api.github.com"])
    return req


def gh_bytes(path):
    """GET an api.github.com path; follow a 302 to a presigned blob WITHOUT auth."""
    opener = urllib.request.build_opener(CaptureRedirect())
    try:
        with opener.open(_authed_request(path), timeout=60) as r:
            return r.read()
    except RedirectCaptured as e:
        if not e.location:
            raise RuntimeError("redirect with no Location")
        with urllib.request.urlopen(e.location, timeout=300) as r2:
            return r2.read()


def gh_json(path):
    import json

    return json.loads(gh_bytes(path).decode())
