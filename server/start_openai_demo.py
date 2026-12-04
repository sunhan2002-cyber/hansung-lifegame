"""Pair the installed DEBUG app with this PC. Provider key is prompted without echo.
Requires Python/Pillow, adb, a running device, installed debug APK. No secret is written.
"""
import argparse
import getpass
import json
import os
from pathlib import Path
import secrets
import subprocess
import sys
from openai_photo_bridge import Bridge, handler_for
from http.server import ThreadingHTTPServer

def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--serial", default="emulator-5580")
    p.add_argument("--adb", default=str(Path.home() / "AppData/Local/Android/Sdk/platform-tools/adb.exe"))
    args = p.parse_args()
    key = os.environ.get("OPENAI_API_KEY") or getpass.getpass("OpenAI API key (hidden): ")
    token = secrets.token_urlsafe(32)
    config = json.dumps({"endpoint": "http://127.0.0.1:8878", "token": token})
    adb = [args.adb, "-s", args.serial]
    subprocess.run(adb + ["reverse", "tcp:8878", "tcp:8878"], check=True)
    subprocess.run(adb + ["shell", "run-as com.example.lifegame sh -c 'cat > files/photo_bridge.json'"],
                   input=config.encode(), check=True)
    bridge = Bridge(key, token)
    server = ThreadingHTTPServer(("127.0.0.1", 8878), handler_for(bridge))
    server.daemon_threads = True
    subprocess.run(adb + ["shell", "am", "force-stop", "com.example.lifegame"], check=True)
    subprocess.run(adb + ["shell", "am", "start", "-n", "com.example.lifegame/.MainActivity"], check=True)
    print("OpenAI bridge READY; at most 6 OpenAI image requests this session. Close with Ctrl+C.")
    try: server.serve_forever()
    except KeyboardInterrupt: pass
    finally: server.server_close()

if __name__ == "__main__": main()
