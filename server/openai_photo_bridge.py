"""Local demo bridge. OpenAI credentials stay in RAM; bind only to loopback.

Start with --session-input and provide one JSON line on stdin, or use environment
OPENAI_API_KEY and LIFEGAME_BRIDGE_TOKEN. No credentials/photos are written to disk.
"""
from __future__ import annotations
import argparse
import base64
import binascii
from decimal import Decimal
import getpass
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import io
import json
import os
from pathlib import Path
import secrets
import sys
import threading
import time
import urllib.error
import urllib.request
import uuid
from PIL import Image

MODEL = "gpt-image-2.5-flare"
ROOT = Path(__file__).resolve().parents[1]
AGES = ["a one-year-old baby", "an eight-year-old child", "a fifteen-year-old teenager",
        "a twenty-five-year-old adult", "a fifty-year-old adult with wrinkles and graying hair",
        "a seventy-five-year-old elder with visible wrinkles, aged cheeks and gray hair"]
MAX_BODY = 2_000_000
MAX_PROVIDER_BODY = 16_000_000


class BridgeError(Exception):
    def __init__(self, code, message, status=502):
        self.code, self.message, self.status = code, message, status


def multipart(body):
    boundary = "lifegame-" + secrets.token_hex(16)
    chunks = []
    for name, value in body.items():
        if name == "images":
            for index, encoded in enumerate(value):
                chunks.append((f'--{boundary}\r\nContent-Disposition: form-data; name="image[]"; filename="reference{index}.png"\r\nContent-Type: image/png\r\n\r\n').encode() + base64.b64decode(encoded, validate=True) + b"\r\n")
        else:
            chunks.append((f'--{boundary}\r\nContent-Disposition: form-data; name="{name}"\r\n\r\n{value}\r\n').encode())
    chunks.append(f'--{boundary}--\r\n'.encode())
    return b"".join(chunks), "multipart/form-data; boundary=" + boundary


def openai_json(key, path, body=None):
    data, content_type = multipart(body) if body is not None else (None, "application/json")
    request = urllib.request.Request("https://api.openai.com/v1/" + path,
        data=data, headers={"Authorization": "Bearer " + key, "Content-Type": content_type})
    try:
        with urllib.request.urlopen(request, timeout=120) as response:
            raw = response.read(MAX_PROVIDER_BODY + 1)
            if len(raw) > MAX_PROVIDER_BODY:
                raise BridgeError("oversized_output", "생성 그림이 허용 크기를 넘었습니다.")
            return json.loads(raw)
    except urllib.error.HTTPError as error:
        status = error.code
        try:
            details = json.loads(error.read(16000)).get("error", {})
            reason = details.get("code", "")
        except (ValueError, OSError): reason = ""
        finally: error.close()
        if reason in ("insufficient_quota", "billing_hard_limit_reached", "billing_not_active"):
            raise BridgeError("billing_required", "OpenAI API 크레딧과 결제 상태를 확인해 주세요.", 429) from None
        messages = {400: "이미지 생성 요청이 거절되었습니다.", 401: "서버 API 키 인증에 실패했습니다.",
            403: "OpenAI 이미지 모델 권한 또는 조직 인증을 확인해 주세요.",
            429: "OpenAI 요청 한도에 도달했습니다. 결제·사용 한도를 확인해 주세요."}
        raise BridgeError("provider_" + str(status), messages.get(status, "OpenAI 서버 오류입니다."),
                          status if status in (400, 401, 403, 429) else 502) from None
    except (TimeoutError, urllib.error.URLError, json.JSONDecodeError):
        raise BridgeError("provider_unavailable", "OpenAI 서버 응답을 받지 못했습니다.") from None


def normalized_png(encoded):
    try:
        raw = base64.b64decode(encoded, validate=True)
        if len(raw) > 1_500_000:
            raise ValueError()
        with Image.open(io.BytesIO(raw)) as image:
            if image.width * image.height > 4_000_000 or image.width < 32 or image.height < 32:
                raise ValueError()
            image.load()
            image = image.convert("RGB")
            image.thumbnail((512, 512))
            out = io.BytesIO()
            image.save(out, "PNG") # Re-encode without source metadata.
        return base64.b64encode(out.getvalue()).decode()
    except (ValueError, TypeError, OSError, binascii.Error, Image.DecompressionBombError):
        raise BridgeError("invalid_photo", "사진 형식이나 크기가 올바르지 않습니다.", 400) from None


def extract_image(response):
    try:
        raw = base64.b64decode(response["data"][0]["b64_json"], validate=True)
        with Image.open(io.BytesIO(raw)) as image:
            if image.width * image.height > 4_000_000 or abs(image.width / image.height - 1) > 0.03:
                raise ValueError()
            image.load()
            out = io.BytesIO()
            image.convert("RGBA").resize((128, 128), Image.Resampling.NEAREST).save(out, "PNG")
            return base64.b64encode(out.getvalue()).decode()
    except (KeyError, IndexError, TypeError, ValueError, OSError, binascii.Error, Image.DecompressionBombError):
        raise BridgeError("no_image", "OpenAI가 사용할 수 있는 얼굴 그림을 반환하지 않았습니다.") from None


def payload(photo, style, age):
    prompt = (f"Image 1 identifies the real person. Image 2 is ONLY the game's drawing style reference. "
        f"Draw the person from image 1 as {age}, preserving their recognizable face shape, skin tone, "
        "eyes, nose and hair identity. Match image 2's warm, friendly chibi RPG head proportions, "
        "large eyes, limited palette, dark outline and crisp 64-pixel-art density. "
        "One front-facing head with all hair visible, centered with generous white margins. "
        "Head only, no shoulders, no body, no neck, no text, no props, plain pure white background. "
        "Do not copy the identity from image 2. Clearly reflect the requested age.")
    return {"model": MODEL, "prompt": prompt, "images": [photo, style],
            "n": "1", "size": "1024x1024", "quality": "low", "output_format": "png"}



class Bridge:
    def __init__(self, key, token, provider=openai_json, limit=6):
        if not key or len(token) < 24:
            raise ValueError("Missing provider key or strong pairing token")
        self.key, self.token, self.provider = key, token, provider
        self.limit = limit # Hard admission cap: at most 6 provider calls per server lifetime by default.
        self.calls = 0
        self.lock = threading.Lock()
        self.active = {}
        self.seen = set()
        self.cancelled = set()
        reference = Image.open(ROOT / "app/src/main/assets/images/avatar_age/face_sheet_style_reference.png")
        tile = reference.crop((0, reference.height // 2, reference.width // 3, reference.height))
        flat = Image.new("RGB", tile.size, "white")
        if tile.mode == "RGBA": flat.paste(tile, mask=tile.getchannel("A"))
        else: flat.paste(tile)
        flat.thumbnail((256, 256))
        out = io.BytesIO(); flat.save(out, "PNG")
        self.style = base64.b64encode(out.getvalue()).decode()

    def generate(self, data):
        if data.get("consent") is not True:
            raise BridgeError("consent_required", "사진 외부 전송 동의가 필요합니다.", 400)
        identifier = data.get("id", "")
        try: uuid.UUID(identifier)
        except (ValueError, TypeError, AttributeError):
            raise BridgeError("invalid_id", "요청 ID가 올바르지 않습니다.", 400) from None
        photo = normalized_png(data.get("photo", ""))
        stop = threading.Event()
        with self.lock:
            if identifier in self.cancelled:
                raise BridgeError("cancelled", "얼굴 생성을 취소했습니다.", 409)
            if identifier in self.seen:
                raise BridgeError("duplicate_request", "이미 처리한 요청입니다. 자동으로 재과금하지 않습니다.", 409)
            if self.active:
                raise BridgeError("busy", "다른 얼굴을 생성 중입니다.", 429)
            if self.calls + 6 > self.limit:
                raise BridgeError("session_limit", "중계 서버의 생성 한도에 도달했습니다.", 429)
            self.seen.add(identifier)
            self.active[identifier] = stop
        try:
            images = []
            for age in AGES:
                if stop.is_set(): raise BridgeError("cancelled", "얼굴 생성을 취소했습니다.", 409)
                with self.lock:
                    if self.calls >= self.limit: raise BridgeError("session_limit", "생성 한도에 도달했습니다.", 429)
                    self.calls += 1 # Count ambiguous/failed admissions too; never blindly retry paid calls.
                response = self.provider(self.key, "images/edits", payload(photo, self.style, age))
                if stop.is_set(): raise BridgeError("cancelled", "얼굴 생성을 취소했습니다.", 409)
                images.append(extract_image(response))
            return {"images": images, "model": MODEL}
        finally:
            with self.lock: self.active.pop(identifier, None)

    def cancel(self, identifier):
        try: uuid.UUID(identifier)
        except (ValueError, TypeError, AttributeError):
            raise BridgeError("invalid_id", "요청 ID가 올바르지 않습니다.", 400) from None
        with self.lock:
            self.cancelled.add(identifier)
            event = self.active.get(identifier)
            if event: event.set()
        # An already admitted provider call cannot be cancelled by this local server.
        return {"cancelled": bool(event), "note": "진행 중인 OpenAI 요청의 과금은 취소되지 않을 수 있습니다."}


def handler_for(bridge):
    class Handler(BaseHTTPRequestHandler):
        def log_message(self, *args): pass
        def reply(self, code, value):
            raw = json.dumps(value, ensure_ascii=False).encode()
            self.send_response(code); self.send_header("Content-Type", "application/json; charset=utf-8")
            self.send_header("Cache-Control", "no-store"); self.send_header("Content-Length", str(len(raw)))
            self.end_headers()
            try: self.wfile.write(raw)
            except (BrokenPipeError, ConnectionResetError): pass
        def authorized(self):
            return secrets.compare_digest(self.headers.get("Authorization", ""), "Bearer " + bridge.token)
        def do_GET(self):
            if not self.authorized(): return self.reply(401, {"error": "중계 서버 인증이 필요합니다."})
            if self.path != "/health": return self.reply(404, {})
            self.reply(200, {"ready": True, "model": MODEL, "calls": bridge.calls, "limit": bridge.limit})
        def do_POST(self):
            if not self.authorized(): return self.reply(401, {"error": "중계 서버 인증이 필요합니다."})
            if self.path != "/face-sheet": return self.reply(404, {})
            if self.headers.get("Origin"): return self.reply(403, {"error": "브라우저 호출은 지원하지 않습니다."})
            try:
                length = int(self.headers.get("Content-Length", "0"))
                if not 0 < length <= MAX_BODY: raise BridgeError("invalid_size", "요청 크기가 올바르지 않습니다.", 413)
                self.connection.settimeout(20)
                data = json.loads(self.rfile.read(length))
                if not isinstance(data, dict): raise ValueError()
                self.reply(200, bridge.generate(data))
            except BridgeError as error: self.reply(error.status, {"error": error.message, "code": error.code})
            except (ValueError, TypeError, TimeoutError): self.reply(400, {"error": "요청 형식이 올바르지 않습니다."})
            except Exception: self.reply(500, {"error": "중계 서버 내부 오류입니다."})
        def do_DELETE(self):
            if not self.authorized(): return self.reply(401, {"error": "중계 서버 인증이 필요합니다."})
            if not self.path.startswith("/face-sheet/"): return self.reply(404, {})
            self.reply(200, bridge.cancel(self.path.rsplit("/", 1)[-1]))
    return Handler


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--session-input", action="store_true")
    parser.add_argument("--port", type=int, default=8877)
    parser.add_argument("--max-images", type=int, default=6)
    args = parser.parse_args()
    if args.session_input:
        config = json.loads(sys.stdin.readline())
        key, token = config["key"], config["token"]
        config.clear()
    else:
        key = os.environ.get("OPENAI_API_KEY") or getpass.getpass("OpenAI API key (hidden): ")
        token = os.environ.get("LIFEGAME_BRIDGE_TOKEN") or getpass.getpass("App pairing token (hidden): ")
    server = ThreadingHTTPServer(("127.0.0.1", args.port), handler_for(Bridge(key, token, limit=args.max_images)))
    server.daemon_threads = True
    print(f"READY loopback:{args.port}; max-images={args.max_images}; credentials not persisted", flush=True)
    try: server.serve_forever()
    except KeyboardInterrupt: pass
    finally: server.server_close()


if __name__ == "__main__": main()
