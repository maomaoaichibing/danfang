from __future__ import annotations

from collections import Counter
import hashlib
import json
from pathlib import Path

from calm_content.catalog_audit import (
    audit_pack,
    render_audit_json,
    render_audit_markdown,
)
from calm_content.contract import decode_pack


REPO_ROOT = Path(__file__).resolve().parents[2]
PACK_PATH = REPO_ROOT / "contracts" / "bundled" / "initial-pack.v3.json"
AUDIT_ROOT = (
    REPO_ROOT
    / "content-source"
    / "catalog-audits"
    / "production-2026.10.03.1"
)
AUDIT_JSON = AUDIT_ROOT / "audit.json"
AUDIT_MARKDOWN = AUDIT_ROOT / "audit.md"
EXPECTED_INPUT_SHA256 = "6750ddfb2df0d68c718b2a17d47ab796bce49b3b4c2135229fddb869671d5cfe"


def test_production_audit_is_bound_to_exact_formal_pack_and_regenerates() -> None:
    before = PACK_PATH.read_bytes()
    before_mtime = PACK_PATH.stat().st_mtime_ns
    assert hashlib.sha256(before).hexdigest() == EXPECTED_INPUT_SHA256
    pack = decode_pack(before)

    assert pack.content_version == "2026.10.03.1"
    assert len(pack.items) == 256
    assert Counter(item.format.value for item in pack.items) == {
        "breathing": 10,
        "text": 50,
        "audio": 196,
    }

    report = audit_pack(pack, input_sha256=EXPECTED_INPUT_SHA256)
    expected_json = render_audit_json(report)
    expected_markdown = render_audit_markdown(report)

    assert AUDIT_JSON.read_bytes() == expected_json
    assert AUDIT_MARKDOWN.read_bytes() == expected_markdown
    decoded_report = json.loads(expected_json)
    assert decoded_report["inputSha256"] == EXPECTED_INPUT_SHA256
    assert decoded_report["contentVersion"] == "2026.10.03.1"
    assert decoded_report["itemCount"] == 256
    assert decoded_report["formatCounts"] == {
        "audio": 196,
        "breathing": 10,
        "text": 50,
        "video": 0,
    }
    assert len(decoded_report["listeningQueue"]) == 196
    assert "视频供给：0" in expected_markdown.decode("utf-8")
    assert "不表示客户端不支持视频" in expected_markdown.decode("utf-8")

    assert PACK_PATH.read_bytes() == before
    assert PACK_PATH.stat().st_mtime_ns == before_mtime

def test_formal_bundled_audio_uses_range_capable_cos_host() -> None:
    raw = PACK_PATH.read_bytes()
    assert hashlib.sha256(raw).hexdigest() == EXPECTED_INPUT_SHA256
    pack = decode_pack(raw)
    audio = [item for item in pack.items if item.format.value == "audio"]
    assert len(audio) == 196
    prefix = "https://danfang-media-1392341443.cos.ap-beijing.myqcloud.com/production/audio/"
    for item in audio:
        url = item.media.media_url
        assert url.startswith(prefix), url
        assert "gongzhen-content" not in url
        assert url.endswith(".m4a")

