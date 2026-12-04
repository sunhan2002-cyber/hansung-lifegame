import base64
import io
import json
import threading
import unittest
import urllib.request
import urllib.error
from http.server import ThreadingHTTPServer
from PIL import Image
from openai_photo_bridge import Bridge, BridgeError, extract_image, handler_for, normalized_png, payload, multipart, openai_json


def picture(color="orange"):
    data = io.BytesIO()
    Image.new("RGB", (128, 128), color).save(data, "PNG")
    return base64.b64encode(data.getvalue()).decode()


class BridgeTests(unittest.TestCase):
    def setUp(self):
        self.calls = []
        def provider(key, path, body):
            self.calls.append(body)
            return {"data": [{"b64_json": picture()}]}
        self.bridge = Bridge("synthetic-provider-test", "p" * 40, provider=provider)
        self.body = {"id": "3124495e-78e7-42a7-8a44-149b8fb16739", "consent": True, "photo": picture()}

    def test_consent_precedes_all_provider_calls(self):
        self.body["consent"] = False
        with self.assertRaises(BridgeError): self.bridge.generate(self.body)
        self.assertEqual([], self.calls)

    def test_six_images_in_age_order_with_app_style_and_no_private_key_in_payload(self):
        result = self.bridge.generate(self.body)
        self.assertEqual(6, len(result["images"]))
        self.assertEqual(6, self.bridge.calls)
        self.assertIn("one-year-old", self.calls[0]["prompt"])
        self.assertIn("seventy-five", self.calls[5]["prompt"])
        self.assertEqual(2, len(self.calls[0]["images"]))
        self.assertNotIn("synthetic-provider-test", json.dumps(self.calls))

    def test_multipart_sends_two_png_references_and_low_quality(self):
        data, kind = multipart(payload(picture(), picture(), "adult"))
        self.assertTrue(kind.startswith("multipart/form-data; boundary="))
        self.assertEqual(2, data.count(b'name="image[]"'))
        self.assertIn(b'name="quality"\r\n\r\nlow', data)
        self.assertIn(b'gpt-image-2.5-flare', data)
        self.assertNotIn(b'synthetic-provider-test', data)

    def test_quota_error_is_sanitized_and_not_retried(self):
        from unittest.mock import patch
        error = urllib.error.HTTPError("https://api.openai.com/v1/images/edits", 429, "quota", {},
            io.BytesIO(b'{"error":{"code":"insufficient_quota","message":"private provider detail"}}'))
        with patch("urllib.request.urlopen", side_effect=error) as call:
            with self.assertRaises(BridgeError) as found:
                openai_json("synthetic-provider-test", "images/edits", payload(picture(), picture(), "adult"))
        self.assertEqual("billing_required", found.exception.code)
        self.assertNotIn("private provider detail", found.exception.message)
        self.assertEqual(1, call.call_count)

    def test_duplicate_never_resubmits_paid_request(self):
        self.bridge.generate(self.body)
        with self.assertRaises(BridgeError) as error: self.bridge.generate(self.body)
        self.assertEqual("duplicate_request", error.exception.code)
        self.assertEqual(6, len(self.calls))

    def test_session_cap_prevents_more_paid_calls(self):
        self.bridge.generate(self.body)
        self.body["id"] = "b8109fd4-796a-4ebd-b7ef-d5693e9859ba"
        with self.assertRaises(BridgeError): self.bridge.generate(self.body)
        self.assertEqual(6, len(self.calls))

    def test_cancellation_stops_remaining_images_and_no_partial_result(self):
        def provider(key, path, body):
            self.bridge.cancel(self.body["id"])
            return {"candidates": []}
        self.bridge.provider = provider
        with self.assertRaises(BridgeError) as error: self.bridge.generate(self.body)
        self.assertEqual("cancelled", error.exception.code)
        self.assertEqual(1, self.bridge.calls)
        self.assertEqual({}, self.bridge.active)

    def test_quota_failure_is_not_retried_or_falsely_successful(self):
        def provider(*args): raise BridgeError("provider_429", "quota", 429)
        self.bridge.provider = provider
        with self.assertRaises(BridgeError): self.bridge.generate(self.body)
        self.assertEqual(1, self.bridge.calls)

    def test_cancel_before_admission_blocks_racing_upload(self):
        self.bridge.cancel(self.body["id"])
        with self.assertRaises(BridgeError) as error: self.bridge.generate(self.body)
        self.assertEqual("cancelled", error.exception.code)
        self.assertEqual([], self.calls)

    def test_invalid_or_text_only_output_is_rejected(self):
        for response in [{}, {"candidates": [{"finishReason": "SAFETY"}]},
                         {"candidates": [{"content": {"parts": [{"text": "no image"}]}}]}]:
            with self.assertRaises(BridgeError): extract_image(response)
        with self.assertRaises(BridgeError): normalized_png("not-an-image")

    def test_network_rejects_unpaired_clients_before_generation(self):
        server = ThreadingHTTPServer(("127.0.0.1", 0), handler_for(self.bridge))
        worker = threading.Thread(target=server.serve_forever, daemon=True); worker.start()
        url = "http://127.0.0.1:" + str(server.server_port)
        try:
            with self.assertRaises(urllib.error.HTTPError) as error: urllib.request.urlopen(url + "/health")
            self.assertEqual(401, error.exception.code)
            req = urllib.request.Request(url + "/health", headers={"Authorization": "Bearer " + "p" * 40})
            with urllib.request.urlopen(req) as response:
                self.assertTrue(json.load(response)["ready"])
            self.assertEqual([], self.calls)
        finally: server.shutdown(); server.server_close(); worker.join()


if __name__ == "__main__": unittest.main()
