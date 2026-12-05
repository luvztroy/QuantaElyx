#!/usr/bin/env python3
"""Live-reload client for the Quanta! Elyx plugin.

Talks to the development server built into exteraGram, not to any plugin
code: the server runs on the phone at 127.0.0.1:42690, so reach it from a
development machine with `adb forward tcp:42690 tcp:42690` first. No
plugin-side change is needed to support it; on reload Elyx unloads the
plugin, clears its modules, and loads the project again, and Quanta! already
cleans up in on_plugin_unload (const.closed, engine teardown, resources).

Prerequisites, each run once: build an .eaf with build_quanta.sh, install it
through exteraGram, enable it at least once, and turn on developer mode in
exteraGram's plugin settings.

Protocol (plugins.exteragram.app/docs/elyx/development and /docs/dev-server):
consecutive UTF-8 JSON objects over one TCP connection, "@" is the action,
"#" is a client request id echoed in the response, and Elyx payloads travel
as base64-encoded zlib-compressed JSON in "data". Actions used here:
elyx_ping, get_elyx_plugins, elyx_compare_folder, elyx_changes. A change
record is {"#": event, "path": rel, "is_directory": bool, "content": base64}
with events created, modified, deleted, moved; moved adds "dest_path".
The elyx_changes shape is documented; the elyx_compare_folder request shape
is not spelled out in the docs, so this client sends
{"plugin_id": id, "files": {relPath: sha256Hex}} and treats any response it
cannot parse as a signal to fall back to a full sync, which only uses the
documented elyx_changes call. Run `selftest` to verify the client against a
local mock server without a phone.

Usage, from the repo root:
  python3 elyx_dev_client.py forward
  python3 elyx_dev_client.py ping
  python3 elyx_dev_client.py plugins
  python3 elyx_dev_client.py compare
  python3 elyx_dev_client.py sync [--full] [--dry-run]
  python3 elyx_dev_client.py watch [--interval 2] [--once] [--full]
  python3 elyx_dev_client.py selftest

Sync scope mirrors the packaged .eaf exactly: metainfo.yml, refmap.yml,
main.py, core/, quanta/, tweaks/, widgets/, assets/ except *.dex. Dex files
are delivered through QuantaDex, not live reload, and Java changes need a
full rebuild; neither is synced.
"""

import argparse
import base64
import hashlib
import json
import os
import shutil
import socket
import subprocess
import sys
import threading
import time
import zlib
from pathlib import Path

DEFAULT_HOST = "127.0.0.1"
DEFAULT_PORT = 42690
DEFAULT_TIMEOUT = 30
DEFAULT_INTERVAL = 2
EXCLUDE_DIRS = {".git", ".arena", ".github", ".elyx", ".idea", ".vscode",
                "__pycache__", "builds", "java_src", "java_classes", "java_dex"}
EXCLUDE_FILES = {"elyx_dev_client.py", "Quanta.elyx", ".gitignore", ".DS_Store"}
EXCLUDE_SUFFIXES = {".pyc", ".pyo", ".dex"}
ROOT_FILES = {"metainfo.yml", "refmap.yml", "main.py"}


def fail(message):
    print(f"elyx_dev_client: {message}", file=sys.stderr)
    raise SystemExit(1)


def readPluginId(root):
    try:
        for line in (root / "metainfo.yml").read_text().splitlines():
            if line.startswith("id:"):
                return line.split(":", 1)[1].strip().strip("\"'")
    except OSError:
        pass
    return "quanta"


def collectFiles(root):
    found = {}
    for dirpath, dirnames, filenames in os.walk(root):
        dirnames[:] = [d for d in dirnames if d not in EXCLUDE_DIRS]
        for name in filenames:
            if name in EXCLUDE_FILES or Path(name).suffix in EXCLUDE_SUFFIXES:
                continue
            path = Path(dirpath) / name
            rel = path.relative_to(root).as_posix()
            if "/" not in rel and rel not in ROOT_FILES:
                continue
            found[rel] = path
    return found


def hashFile(path):
    digest = hashlib.sha256()
    with open(path, "rb") as handle:
        for chunk in iter(lambda: handle.read(65536), b""):
            digest.update(chunk)
    return digest.hexdigest()


def snapshotFiles(root):
    return {rel: hashFile(path) for rel, path in sorted(collectFiles(root).items())}


def encodePayload(payload):
    raw = json.dumps(payload, separators=(",", ":")).encode()
    return base64.b64encode(zlib.compress(raw, 9)).decode()


def decodePayload(data):
    try:
        return json.loads(zlib.decompress(base64.b64decode(data)))
    except Exception:
        return None


def truncForLog(value):
    if isinstance(value, dict):
        return {k: truncForLog(v) for k, v in value.items()}
    if isinstance(value, list):
        return [truncForLog(v) for v in value]
    if isinstance(value, str) and len(value) > 60:
        return value[:60] + f"...<{len(value)} chars>"
    return value


class DevConnection:
    def __init__(self, host, port, timeout, verbose):
        self.host = host
        self.port = port
        self.timeout = timeout
        self.verbose = verbose
        self.sock = None
        self.buffer = b""
        self.counter = 0

    def __enter__(self):
        try:
            self.sock = socket.create_connection((self.host, self.port), self.timeout)
            self.sock.settimeout(self.timeout)
        except OSError as ex:
            fail(f"cannot connect to {self.host}:{self.port}: {ex} "
                 "(is exteraGram running with developer mode on, and is "
                 "`adb forward tcp:42690 tcp:42690` active?)")
        return self

    def __exit__(self, *exc):
        if self.sock is not None:
            self.sock.close()
        return False

    def sendJson(self, obj):
        if self.verbose:
            print(">>", json.dumps(truncForLog(obj)))
        self.sock.sendall(json.dumps(obj, separators=(",", ":")).encode() + b"\n")

    def recvJson(self):
        decoder = json.JSONDecoder()
        while True:
            try:
                text = self.buffer.decode("utf-8").lstrip()
                obj, end = decoder.raw_decode(text)
                self.buffer = text[end:].encode("utf-8")
                if self.verbose:
                    print("<<", json.dumps(truncForLog(obj)))
                return obj
            except UnicodeDecodeError:
                pass
            except json.JSONDecodeError:
                pass
            chunk = self.sock.recv(65536)
            if not chunk:
                fail("server closed the connection while waiting for a reply")
            self.buffer += chunk

    def request(self, action, payload=None, elyx=False):
        self.counter += 1
        obj = {"@": action, "#": f"req-{self.counter}"}
        if payload is not None:
            obj["data"] = encodePayload(payload)
        self.sendJson(obj)
        resp = self.recvJson()
        if resp.get("#") != obj["#"]:
            fail(f"server replied with mismatched request id: {resp}")
        if isinstance(resp.get("data"), str):
            decoded = decodePayload(resp["data"])
            if decoded is not None:
                resp["decodedData"] = decoded
        return resp


def buildChanges(root, oldSnap, newSnap):
    changes = []
    deleted = [p for p in oldSnap if p not in newSnap]
    created = [p for p in newSnap if p not in oldSnap]
    moved = []
    for oldPath in list(deleted):
        for newPath in list(created):
            if oldSnap[oldPath] == newSnap[newPath]:
                moved.append((oldPath, newPath))
                deleted.remove(oldPath)
                created.remove(newPath)
                break
    for oldPath, newPath in moved:
        changes.append({"#": "moved", "path": oldPath, "dest_path": newPath,
                        "is_directory": False})
    for rel in created:
        changes.append({"#": "created", "path": rel, "is_directory": False,
                        "content": base64.b64encode((root / rel).read_bytes()).decode()})
    for rel in [p for p in newSnap if p in oldSnap and newSnap[p] != oldSnap[p]]:
        changes.append({"#": "modified", "path": rel, "is_directory": False,
                        "content": base64.b64encode((root / rel).read_bytes()).decode()})
    for rel in deleted:
        changes.append({"#": "deleted", "path": rel, "is_directory": False})
    return changes


def parseCompareResponse(resp, localSnap):
    data = resp.get("decodedData")
    if not isinstance(data, dict):
        return None
    serverFiles = data.get("files")
    if isinstance(serverFiles, dict):
        created = [p for p in localSnap if p not in serverFiles]
        modified = [p for p in localSnap if p in serverFiles
                    and serverFiles[p] != localSnap[p]]
        deleted = [p for p in serverFiles if p not in localSnap]
        return created, modified, deleted
    diff = data.get("differences") or data.get("diff")
    if isinstance(diff, list):
        created, modified, deleted = [], [], []
        for entry in diff:
            path = entry.get("path") if isinstance(entry, dict) else entry
            status = entry.get("status") if isinstance(entry, dict) else "modified"
            if not isinstance(path, str):
                continue
            if status in ("missing", "created", "new"):
                created.append(path)
            elif status in ("extra", "deleted", "removed"):
                deleted.append(path)
            else:
                modified.append(path)
        return created, modified, deleted
    lists = {k: data[k] for k in ("created", "modified", "deleted", "missing", "extra")
             if isinstance(data.get(k), list)}
    if lists:
        created = lists.get("created", []) + lists.get("missing", [])
        modified = lists.get("modified", [])
        deleted = lists.get("deleted", []) + lists.get("extra", [])
        return created, modified, deleted
    return None


def changesFromDiff(root, created, modified, deleted):
    changes = []
    for rel in created:
        changes.append({"#": "created", "path": rel, "is_directory": False,
                        "content": base64.b64encode((root / rel).read_bytes()).decode()})
    for rel in modified:
        changes.append({"#": "modified", "path": rel, "is_directory": False,
                        "content": base64.b64encode((root / rel).read_bytes()).decode()})
    for rel in deleted:
        changes.append({"#": "deleted", "path": rel, "is_directory": False})
    return changes


def reportChanges(resp):
    data = resp.get("decodedData") if isinstance(resp.get("decodedData"), dict) else resp
    success = data.get("success")
    errors = data.get("errors") or []
    print(json.dumps(truncForLog(resp), indent=2))
    if success is False or errors:
        fail(f"server reported reload failure: {errors}")
    if success is not True:
        print("note: response carries no success flag; check the plugin reloaded")


def doSync(conn, root, pluginId, full, dryRun):
    snap = snapshotFiles(root)
    if full:
        changes = changesFromDiff(root, [], sorted(snap), [])
        print(f"full sync: sending all {len(snap)} files")
    else:
        resp = conn.request("elyx_compare_folder",
                            {"plugin_id": pluginId, "files": snap}, elyx=True)
        parsed = parseCompareResponse(resp, snap)
        if parsed is None:
            print("compare reply did not parse; falling back to full sync")
            print(json.dumps(truncForLog(resp), indent=2))
            changes = changesFromDiff(root, [], sorted(snap), [])
        else:
            created, modified, deleted = parsed
            print(f"compare: {len(created)} created, {len(modified)} modified, "
                  f"{len(deleted)} deleted")
            changes = changesFromDiff(root, created, modified, deleted)
    if not changes:
        print("in sync: nothing to send")
        return snap
    for change in changes:
        print(f"  {change['#']}: {change['path']}"
              f"{' -> ' + change['dest_path'] if 'dest_path' in change else ''}")
    if dryRun:
        print("dry run: nothing sent")
        return snap
    resp = conn.request("elyx_changes",
                        {"plugin_id": pluginId, "changes": changes}, elyx=True)
    reportChanges(resp)
    print(f"synced {len(changes)} change(s); plugin reloaded")
    return snap


def cmdPing(args):
    with DevConnection(args.host, args.port, args.timeout, args.verbose) as conn:
        print(json.dumps(conn.request("ping"), indent=2))
        print(json.dumps(conn.request("elyx_ping", elyx=True), indent=2))
        print("dev server reachable; elyx_ping answered")


def cmdPlugins(args):
    with DevConnection(args.host, args.port, args.timeout, args.verbose) as conn:
        print(json.dumps(conn.request("get_elyx_plugins", elyx=True), indent=2))


def cmdCompare(args):
    snap = snapshotFiles(args.root)
    with DevConnection(args.host, args.port, args.timeout, args.verbose) as conn:
        resp = conn.request("elyx_compare_folder",
                            {"plugin_id": args.pluginId, "files": snap}, elyx=True)
        print(json.dumps(truncForLog(resp), indent=2))
        parsed = parseCompareResponse(resp, snap)
        if parsed is None:
            print("note: compare reply did not match a known shape; "
                  "`sync` falls back to a full sync in that case")
        else:
            created, modified, deleted = parsed
            print(f"created: {created}\nmodified: {modified}\ndeleted: {deleted}")


def cmdSync(args):
    with DevConnection(args.host, args.port, args.timeout, args.verbose) as conn:
        conn.request("elyx_ping", elyx=True)
        doSync(conn, args.root, args.pluginId, args.full, args.dryRun)


def cmdWatch(args):
    lastSnap = None
    while True:
        try:
            with DevConnection(args.host, args.port, args.timeout, args.verbose) as conn:
                conn.request("elyx_ping", elyx=True)
                if lastSnap is None:
                    lastSnap = doSync(conn, args.root, args.pluginId,
                                      args.full, args.dryRun)
                    print(f"watching {args.root} every {args.interval}s "
                          "(Ctrl-C to stop)")
                while True:
                    time.sleep(args.interval)
                    snap = snapshotFiles(args.root)
                    if snap == lastSnap:
                        if args.once:
                            print("no changes")
                            return
                        continue
                    time.sleep(0.5)
                    snap = snapshotFiles(args.root)
                    changes = buildChanges(args.root, lastSnap, snap)
                    if not changes:
                        lastSnap = snap
                        continue
                    for change in changes:
                        print(f"  {change['#']}: {change['path']}"
                              f"{' -> ' + change['dest_path'] if 'dest_path' in change else ''}")
                    if args.dryRun:
                        print("dry run: nothing sent")
                    else:
                        resp = conn.request("elyx_changes", {
                            "plugin_id": args.pluginId, "changes": changes}, elyx=True)
                        reportChanges(resp)
                        print(f"synced {len(changes)} change(s); plugin reloaded")
                    lastSnap = snap
                    if args.once:
                        return
        except (OSError, ConnectionError) as ex:
            print(f"connection lost ({ex}); retrying in 5s")
            lastSnap = None
            time.sleep(5)


def cmdForward(args):
    adb = shutil.which("adb")
    if adb is None:
        fail("adb not found on PATH; install Android platform-tools, connect "
             "the phone over USB with USB debugging on, then rerun this command")
    for cmd in (["adb", "devices"],
                ["adb", "forward", "--remove", "tcp:42690"],
                ["adb", "forward", "tcp:42690", "tcp:42690"]):
        result = subprocess.run(cmd, capture_output=True, text=True)
        print(f"$ {' '.join(cmd)}\n{result.stdout}{result.stderr}", end="")
        if result.returncode != 0 and cmd[-1] != "tcp:42690":
            fail(f"adb command failed: {' '.join(cmd)}")
    print("forward active: phone 127.0.0.1:42690 is reachable at 127.0.0.1:42690")


def cmdSelftest(args):
    import tempfile
    seen = {}
    server = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
    server.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    server.bind((DEFAULT_HOST, 0))
    server.listen(1)
    port = server.getsockname()[1]

    def serve():
        client, _ = server.accept()
        buf = b""
        decoder = json.JSONDecoder()
        while True:
            try:
                text = buf.decode("utf-8").lstrip()
                req, end = decoder.raw_decode(text)
                buf = text[end:].encode("utf-8")
            except (UnicodeDecodeError, json.JSONDecodeError):
                chunk = client.recv(65536)
                if not chunk:
                    return
                buf += chunk
                continue
            seen[req["@"]] = req
            if req["@"] == "ping":
                resp = {"#": req["#"], "pong": True}
            elif req["@"] == "elyx_ping":
                resp = {"#": req["#"], "pong": True}
            elif req["@"] == "get_elyx_plugins":
                resp = {"#": req["#"], "data": encodePayload(
                    {"plugins": [{"id": "quanta"}]})}
            elif req["@"] == "elyx_compare_folder":
                payload = decodePayload(req["data"])
                assert payload["plugin_id"] == "quanta", payload
                assert set(payload["files"]) == {
                    "metainfo.yml", "main.py", "core/const.py"}, payload
                resp = {"#": req["#"], "data": encodePayload({"files": {}})}
            elif req["@"] == "elyx_changes":
                payload = decodePayload(req["data"])
                assert payload["plugin_id"] == "quanta", payload
                assert payload["changes"], payload
                seen["changesPayload"] = payload
                resp = {"#": req["#"], "data": encodePayload(
                    {"success": True, "errors": []})}
            else:
                resp = {"#": req["#"], "error": "unknown action"}
            client.sendall(json.dumps(resp, separators=(",", ":")).encode())
        client.close()

    thread = threading.Thread(target=serve, daemon=True)
    thread.start()
    with tempfile.TemporaryDirectory() as tmp:
        root = Path(tmp)
        (root / "metainfo.yml").write_text('id: quanta\n')
        (root / "main.py").write_text("x = 1\n")
        (root / "core").mkdir()
        (root / "core" / "const.py").write_text('__build__ = "1358"\n')
        with DevConnection(DEFAULT_HOST, port, 10, False) as conn:
            assert conn.request("ping")["pong"] is True
            assert conn.request("elyx_ping", elyx=True)["pong"] is True
            plugins = conn.request("get_elyx_plugins", elyx=True)
            assert plugins["decodedData"]["plugins"][0]["id"] == "quanta"
            snap = snapshotFiles(root)
            assert set(snap) == {"metainfo.yml", "main.py", "core/const.py"}, snap
            resp = conn.request("elyx_compare_folder",
                                {"plugin_id": "quanta", "files": snap}, elyx=True)
            assert parseCompareResponse(resp, snap) == (
                ["core/const.py", "main.py", "metainfo.yml"], [], [])
            (root / "main.py").write_text("x = 2\n")
            (root / "core" / "const.py").rename(root / "core" / "renamed.py")
            newSnap = snapshotFiles(root)
            changes = buildChanges(root, snap, newSnap)
            byPath = {(c.get("path"), c.get("dest_path")): c["#"] for c in changes}
            assert byPath[("core/const.py", "core/renamed.py")] == "moved", changes
            assert byPath[("main.py", None)] == "modified", changes
            assert ("metainfo.yml", None) not in byPath, changes
            resp = conn.request("elyx_changes", {
                "plugin_id": "quanta", "changes": changes}, elyx=True)
            assert resp["decodedData"]["success"] is True
            moved = [c for c in seen["changesPayload"]["changes"] if c["#"] == "moved"]
            assert moved[0]["dest_path"] == "core/renamed.py", moved
            content = [c for c in seen["changesPayload"]["changes"]
                       if c["#"] == "modified"][0]["content"]
            assert base64.b64decode(content) == b"x = 2\n"
    server.close()
    print("selftest: ping, elyx_ping, get_elyx_plugins, compare, changes, "
          "moved detection, base64 round-trip — all PASS")


def parseArgs(argv):
    common = argparse.ArgumentParser(add_help=False)
    common.add_argument("--host", default=DEFAULT_HOST,
                        help="dev server host (default 127.0.0.1 after adb forward)")
    common.add_argument("--port", type=int, default=DEFAULT_PORT)
    common.add_argument("--root", type=Path, default=Path(__file__).resolve().parent,
                        help="project root (default: directory of this script)")
    common.add_argument("--plugin-id", dest="pluginId", default=None,
                        help="plugin id (default: read from metainfo.yml)")
    common.add_argument("--timeout", type=int, default=DEFAULT_TIMEOUT,
                        help="socket timeout in seconds")
    common.add_argument("--verbose", action="store_true",
                        help="print requests and replies (contents truncated)")
    parser = argparse.ArgumentParser(
        prog="elyx_dev_client.py",
        description="Live-reload the Quanta! Elyx plugin on a connected phone.")
    sub = parser.add_subparsers(dest="command", required=True)
    sub.add_parser("forward", parents=[common],
                   help="set up adb forward tcp:42690 tcp:42690")
    sub.add_parser("ping", parents=[common],
                   help="check core ping and elyx_ping")
    sub.add_parser("plugins", parents=[common],
                   help="list loaded Elyx plugins")
    sub.add_parser("compare", parents=[common],
                   help="compare local hashes with installed files")
    sync = sub.add_parser("sync", parents=[common],
                          help="send changed files once and reload")
    sync.add_argument("--full", action="store_true",
                      help="send every file instead of comparing first")
    sync.add_argument("--dry-run", dest="dryRun", action="store_true",
                      help="print the change list without sending")
    watch = sub.add_parser("watch", parents=[common],
                           help="sync once, then send edits as they happen")
    watch.add_argument("--interval", type=float, default=DEFAULT_INTERVAL,
                       help="poll interval in seconds (default 2)")
    watch.add_argument("--once", action="store_true",
                       help="one poll cycle after the initial sync, then exit")
    watch.add_argument("--full", action="store_true",
                       help="send every file on the initial sync")
    watch.add_argument("--dry-run", dest="dryRun", action="store_true",
                       help="print change lists without sending")
    sub.add_parser("selftest", parents=[common],
                   help="verify the client against a local mock server")
    args = parser.parse_args(argv)
    if args.pluginId is None:
        args.pluginId = readPluginId(args.root)
    return args


def main(argv=None):
    args = parseArgs(argv)
    if args.command == "forward":
        cmdForward(args)
    elif args.command == "ping":
        cmdPing(args)
    elif args.command == "plugins":
        cmdPlugins(args)
    elif args.command == "compare":
        cmdCompare(args)
    elif args.command == "sync":
        cmdSync(args)
    elif args.command == "watch":
        cmdWatch(args)
    elif args.command == "selftest":
        cmdSelftest(args)


if __name__ == "__main__":
    main()
