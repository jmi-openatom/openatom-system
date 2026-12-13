"""Regression tests for private leave attachments and POST routing."""

import base64
import tempfile
import types
import unittest
from pathlib import Path
from unittest.mock import AsyncMock, Mock, patch

from test_group_welcome import Plugin


PNG = base64.b64decode(
    "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jRZkAAAAASUVORK5CYII="
)
DATA_URL = "data:image/png;base64," + base64.b64encode(PNG).decode()
GLOBALS = Plugin._request.__globals__


class ContextManager:
    def __init__(self, value):
        self.value = value

    async def __aenter__(self):
        return self.value

    async def __aexit__(self, *args):
        pass


class LeaveAttachmentsTest(unittest.IsolatedAsyncioTestCase):
    def setUp(self):
        with patch.object(Plugin, "_ensure_callback_server"):
            self.plugin = Plugin(None, {"base_url": "http://api.jmi-openatom.cn/api/v1"})

    def event(self, text="", images=()):
        image_type = type("Image", (), {})
        chain = []
        for url in images:
            image = image_type()
            image.url = url
            chain.append(image)
        return types.SimpleNamespace(
            message_str=text,
            message_obj=types.SimpleNamespace(message=chain, group_id=""),
            unified_msg_origin="qq:FriendMessage:123",
            stop_event=Mock(),
        )

    def test_production_http_is_upgraded_and_internal_http_is_preserved(self):
        self.assertEqual(self.plugin.base_url, "https://api.jmi-openatom.cn/api/v1")
        for address in ("http://backend:8921/api/v1", "http://localhost:8921/api/v1",
                        "http://api.jmi-openatom.cn.example/api/v1"):
            self.assertEqual(self.plugin._normalize_base_url(address + "/"), address)

    async def test_text_link_is_extracted_whole_and_downloaded(self):
        url = "https://example.test/image?file=abc&key=123"
        event = self.event(text=f"证明图片：{url}。\n请查看")
        attachments = self.plugin._event_attachments(event)
        self.assertEqual([item["content"] for item in attachments], [url])
        with patch.object(Plugin, "_download_image_as_data_url", new=AsyncMock(return_value=(DATA_URL, None))) as download:
            prepared, error = await self.plugin._prepare_leave_attachments(attachments)
        download.assert_awaited_once_with(url)
        self.assertIsNone(error)
        self.assertEqual(prepared[0]["content"], DATA_URL)
        self.assertEqual(prepared[0]["size"], len(PNG))
        self.assertEqual(prepared[0]["type"], "image/png")

    async def test_local_file_uri_base64_and_data_url(self):
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / "证明 图片.png"
            path.write_bytes(PNG)
            for content in (str(path), path.as_uri(), DATA_URL,
                            "base64://" + base64.b64encode(PNG).decode()):
                prepared, error = await self.plugin._prepare_leave_attachments([{"content": content}])
                self.assertIsNone(error, content)
                self.assertEqual(prepared[0]["content"], DATA_URL)

    async def test_invalid_and_oversized_data_urls_are_rejected(self):
        for content in ("data:image/png;base64,invalid", "data:image/png,abc"):
            prepared, error = await self.plugin._prepare_leave_attachments([{"content": content}])
            self.assertEqual(prepared, [])
            self.assertIsNotNone(error)
        with patch.dict(GLOBALS, MAX_ATTACHMENT_BYTES=len(PNG) - 1):
            prepared, error = await self.plugin._prepare_leave_attachments([{"content": DATA_URL}])
        self.assertEqual(prepared, [])
        self.assertIsNotNone(error)

    async def test_failed_download_keeps_session_and_does_not_submit(self):
        state = {"step": "attachments", "qqOpenid": "123", "title": "例会", "reason": "身体不适"}
        self.plugin.leave_sessions["private:123"] = state
        event = self.event(images=["https://example.test/expired"])
        with patch.object(Plugin, "_ensure_callback_server"), \
             patch.object(Plugin, "_event_sender_id", return_value="123"), \
             patch.object(Plugin, "_plain_result", side_effect=lambda event, text: text), \
             patch.object(Plugin, "_download_image_as_data_url", new=AsyncMock(return_value=(None, "图片下载失败 HTTP 403"))), \
             patch.object(Plugin, "_request", new=AsyncMock()) as request:
            replies = [reply async for reply in self.plugin.handle_leave_conversation(event)]
        request.assert_not_awaited()
        self.assertIn("HTTP 403", replies[0])
        self.assertIs(self.plugin.leave_sessions["private:123"], state)

    async def test_image_conversation_submits_content_and_clears_session(self):
        self.plugin.leave_sessions["private:123"] = {
            "step": "attachments", "qqOpenid": "123", "title": "例会", "reason": "身体不适",
        }
        event = self.event(images=["https://example.test/image"])
        with patch.object(Plugin, "_ensure_callback_server"), \
             patch.object(Plugin, "_event_sender_id", return_value="123"), \
             patch.object(Plugin, "_plain_result", side_effect=lambda event, text: text), \
             patch.object(Plugin, "_download_image_as_data_url", new=AsyncMock(return_value=(DATA_URL, None))), \
             patch.object(Plugin, "_request", new=AsyncMock(return_value={"ok": True, "body": {"data": 42}})) as request:
            replies = [reply async for reply in self.plugin.handle_leave_conversation(event)]
        self.assertEqual(request.call_args.args, ("POST", "/bot/leave-applications"))
        self.assertEqual(request.call_args.kwargs["body"]["attachments"][0]["content"], DATA_URL)
        self.assertNotIn("private:123", self.plugin.leave_sessions)
        self.assertIn("编号 42", replies[0])

    async def test_write_request_does_not_follow_redirects_and_reports_route(self):
        response = types.SimpleNamespace(status=301, text=AsyncMock(return_value="Moved"))
        session = types.SimpleNamespace(request=Mock(return_value=ContextManager(response)))
        http = types.SimpleNamespace(
            ClientTimeout=Mock(), ClientSession=Mock(return_value=ContextManager(session)),
        )
        with patch.dict(GLOBALS, aiohttp=http):
            result = await self.plugin._request("POST", "/bot/leave-applications", body={})
        self.assertFalse(result["ok"])
        self.assertFalse(session.request.call_args.kwargs["allow_redirects"])
        self.assertTrue(session.request.call_args.args[1].startswith("https://"))
        message = self.plugin._format_error(result)
        self.assertIn("POST /bot/leave-applications", message)
        self.assertIn("重定向", message)
        result["status"] = 405
        message = self.plugin._format_error(result)
        self.assertIn("机器人请假", message)
        self.assertNotIn("QQ 绑定", message)

    async def test_remote_download_validates_bytes_and_limits_stream(self):
        async def chunks(data):
            for chunk in data:
                yield chunk

        async def download(data, headers=None, status=200):
            response = types.SimpleNamespace(status=status, headers=headers or {},
                content=types.SimpleNamespace(iter_chunked=lambda size: chunks(data)))
            session = types.SimpleNamespace(get=Mock(return_value=ContextManager(response)))
            http = types.SimpleNamespace(ClientTimeout=Mock(),
                ClientSession=Mock(return_value=ContextManager(session)))
            with patch.dict(GLOBALS, aiohttp=http):
                return await self.plugin._download_image_as_data_url("https://example.test/image")

        data, error = await download([PNG[:10], PNG[10:]], {"Content-Type": "application/octet-stream"})
        self.assertIsNone(error)
        self.assertEqual(data, DATA_URL)
        data, error = await download([b"<html>Expired</html>"], {"Content-Type": "image/png"})
        self.assertIsNone(data)
        self.assertIsNotNone(error)
        with patch.dict(GLOBALS, MAX_ATTACHMENT_BYTES=10):
            data, error = await download([PNG[:9], PNG[9:]])
        self.assertIsNone(data)
        self.assertIn("6MB", error)
        data, error = await download([], status=403)
        self.assertIsNone(data)
        self.assertIn("HTTP 403", error)


if __name__ == "__main__":
    unittest.main()
