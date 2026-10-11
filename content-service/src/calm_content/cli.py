from __future__ import annotations

import argparse
from collections import Counter
from datetime import datetime, timezone
import hashlib
import json
import os
from pathlib import Path
import sys
import tempfile
from typing import Sequence

from .catalog_audit import (
    AuditSeverity,
    audit_pack,
    render_audit_json,
    render_audit_markdown,
)
from .compiler import (
    DEFAULT_METHOD_WEIGHTS,
    compile_ready,
    compile_review_v4,
    load_editorial_files,
    render_review_packet,
)
from .contract import ContentMethod, ContractError, decode_pack
from .cos_media import (
    MediaUploadError,
    MediaUploadSpec,
    TencentCosClient,
    upload_immutable_media,
)
from .editorial import EditorialRecord
from .gold_cohort import compile_gold_review_v4, load_gold_cohort
from .publication import PublicationError, publish_pack
from .release_bundle import ReleaseBundleError, build_release_bundle
from .media_validation import HttpMediaProbe
from .self_check import check_service
from .server import ServerConfig, create_server
from .validation import validate_pack
from .review_register import load_review_register, render_reader_review


_NON_EDITORIAL_JSON = {"review-register.json", "source-attribution.json"}


def build_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(prog="calm-content")
    commands = parser.add_subparsers(dest="command", required=True)

    validate_command = commands.add_parser("validate", help="validate a content pack")
    validate_command.add_argument("pack", type=Path)

    publish_command = commands.add_parser("publish", help="publish a validated content pack")
    publish_command.add_argument("pack", type=Path)
    publish_command.add_argument("--releases-dir", type=Path, required=True)
    publish_command.add_argument("--public-dir", type=Path, required=True)
    publish_command.add_argument("--base-url", required=True)
    publish_command.add_argument("--min-app-version", type=int, default=1)
    publish_command.add_argument("--media-probe-timeout", type=float, default=10.0)

    serve_command = commands.add_parser("serve", help="serve published content")
    serve_command.add_argument("--public-dir", type=Path, required=True)
    serve_command.add_argument("--host", default="127.0.0.1")
    serve_command.add_argument("--port", type=int, default=8080)

    check_command = commands.add_parser("self-check", help="check a live content service")
    check_command.add_argument("base_url")
    check_command.add_argument("--timeout", type=float, default=5.0)

    compile_command = commands.add_parser("compile", help="compile ready editorial records")
    compile_command.add_argument("source_dir", type=Path)
    compile_command.add_argument("--output", type=Path, required=True)
    compile_command.add_argument("--content-version", required=True)

    compile_review_v4_command = commands.add_parser(
        "compile-review-v4",
        help="compile editorial records into an isolated schema-v4 review pack",
    )
    compile_review_v4_command.add_argument("source_dir", type=Path)
    compile_review_v4_command.add_argument("--output", type=Path, required=True)
    compile_review_v4_command.add_argument("--content-version", required=True)
    compile_review_v4_command.add_argument("--pack-id", required=True)
    compile_review_v4_command.add_argument("--generated-at", required=True)

    review_command = commands.add_parser("review-packet", help="render editorial review packet")
    review_command.add_argument("source_dir", type=Path)
    review_command.add_argument("--output", type=Path, required=True)

    reader_review_command = commands.add_parser(
        "reader-review", help="render the gold cohort reader review"
    )
    reader_review_command.add_argument("source_dir", type=Path)
    reader_review_command.add_argument("--register", type=Path, required=True)
    reader_review_command.add_argument("--output", type=Path, required=True)

    compile_gold_command = commands.add_parser(
        "compile-gold-review", help="compile the isolated gold text review pack"
    )
    compile_gold_command.add_argument("source_dir", type=Path)
    compile_gold_command.add_argument("--register", type=Path, required=True)
    compile_gold_command.add_argument("--output", type=Path, required=True)
    compile_gold_command.add_argument("--content-version", required=True)
    compile_gold_command.add_argument("--pack-id", required=True)
    compile_gold_command.add_argument("--generated-at", required=True)

    audit_command = commands.add_parser(
        "catalog-audit",
        help="audit a formal content pack without modifying it",
    )
    audit_command.add_argument("pack", type=Path)
    audit_command.add_argument("--json-output", type=Path, required=True)
    audit_command.add_argument("--markdown-output", type=Path, required=True)
    audit_command.add_argument(
        "--fail-on",
        choices=("blocker", "never"),
        default="blocker",
    )

    upload_command = commands.add_parser("upload-media", help="upload immutable media to Tencent COS")
    upload_command.add_argument("file", type=Path)
    upload_command.add_argument("--kind", required=True)
    upload_command.add_argument("--prefix", required=True)
    upload_command.add_argument("--public-base-url", required=True)
    upload_command.add_argument("--mime-type", required=True)
    upload_command.add_argument("--media-probe-timeout", type=float, default=30.0)

    release_command = commands.add_parser("prepare-release", help="build an immutable CVM release bundle")
    release_command.add_argument("--public-root", type=Path, required=True)
    release_command.add_argument("--release-root", type=Path, required=True)
    release_command.add_argument("--release-id", required=True)
    return parser


def main(argv: list[str] | None = None) -> int:
    arguments = build_parser().parse_args(argv)
    now = datetime.now(timezone.utc)
    try:
        if arguments.command == "validate":
            pack = decode_pack(arguments.pack.read_bytes())
            validate_pack(
                pack,
                expected_version=pack.content_version,
                app_version=pack.schema_version,
                now=now,
            )
            counts = Counter(item.type for item in pack.items if item.enabled)
            print(
                f"valid contentVersion={pack.content_version} "
                f"breathing={counts['breathing']} reflection={counts['reflection']}"
            )
            return 0

        if arguments.command == "publish":
            manifest = publish_pack(
                arguments.pack,
                arguments.releases_dir,
                arguments.public_dir,
                arguments.base_url,
                arguments.min_app_version,
                now,
                media_probe=HttpMediaProbe(arguments.media_probe_timeout),
            )
            print(
                f"published contentVersion={manifest.content_version} "
                f"sha256={manifest.sha256}"
            )
            return 0

        if arguments.command == "self-check":
            report = check_service(arguments.base_url, arguments.timeout)
            if report.ok:
                print(
                    f"ok contentVersion={report.manifest_version} "
                    f"itemCount={report.item_count}"
                )
                return 0
            print(f"error self_check_failed: {','.join(report.problems)}", file=sys.stderr)
            return 2

        if arguments.command == "compile":
            records = load_editorial_files(_editorial_paths(arguments.source_dir))
            weights = _weights_for_present_methods(records)
            payload = compile_ready(records, arguments.content_version, weights)
            arguments.output.parent.mkdir(parents=True, exist_ok=True)
            arguments.output.write_bytes(payload)
            print(f"compiled contentVersion={arguments.content_version} itemCount={len(records)}")
            return 0

        if arguments.command == "compile-review-v4":
            try:
                generated_at = datetime.fromisoformat(arguments.generated_at.replace("Z", "+00:00"))
            except ValueError as error:
                raise ContractError(
                    "invalid_generated_at",
                    "$pack.generatedAt",
                    "must be an ISO timestamp",
                ) from error
            records = load_editorial_files(_editorial_paths(arguments.source_dir))
            payload = compile_review_v4(
                records,
                arguments.content_version,
                arguments.pack_id,
                generated_at,
            )
            arguments.output.parent.mkdir(parents=True, exist_ok=True)
            arguments.output.write_bytes(payload)
            print(
                f"compiled-review-v4 contentVersion={arguments.content_version} "
                f"itemCount={len(records)}"
            )
            return 0

        if arguments.command == "review-packet":
            records = load_editorial_files(_editorial_paths(arguments.source_dir))
            arguments.output.parent.mkdir(parents=True, exist_ok=True)
            arguments.output.write_bytes(render_review_packet(records))
            print(f"review-packet itemCount={len(records)}")
            return 0

        if arguments.command == "reader-review":
            cohort = load_gold_cohort(arguments.source_dir)
            register = load_review_register(arguments.register)
            payload = render_reader_review(cohort, register)
            _write_outputs_atomically(((arguments.output, payload),))
            print(f"reader-review itemCount={len(cohort.records)}")
            return 0

        if arguments.command == "compile-gold-review":
            allowed_output_dir = Path(__file__).resolve().parents[3] / "build" / "content-review"
            output = arguments.output.resolve()
            if not output.is_relative_to(allowed_output_dir.resolve()):
                raise ContractError(
                    "gold_review_output_outside_isolation",
                    str(arguments.output),
                    f"must be inside {allowed_output_dir}",
                )
            try:
                generated_at = datetime.fromisoformat(arguments.generated_at.replace("Z", "+00:00"))
            except ValueError as error:
                raise ContractError(
                    "invalid_generated_at", "$pack.generatedAt", "must be an ISO timestamp"
                ) from error
            cohort = load_gold_cohort(arguments.source_dir)
            register = load_review_register(arguments.register)
            payload = compile_gold_review_v4(
                cohort,
                register,
                content_version=arguments.content_version,
                pack_id=arguments.pack_id,
                generated_at=generated_at,
            )
            _write_outputs_atomically(((output, payload),))
            print(
                f"compiled-gold-review contentVersion={arguments.content_version} "
                f"itemCount={len(cohort.records)}"
            )
            return 0

        if arguments.command == "catalog-audit":
            if arguments.json_output.resolve() == arguments.markdown_output.resolve():
                raise ContractError(
                    "duplicate_audit_output",
                    "$arguments",
                    "JSON and Markdown outputs must use different paths",
                )
            raw = arguments.pack.read_bytes()
            pack = decode_pack(raw)
            report = audit_pack(
                pack,
                input_sha256=hashlib.sha256(raw).hexdigest(),
            )
            _write_outputs_atomically(
                (
                    (arguments.json_output, render_audit_json(report)),
                    (arguments.markdown_output, render_audit_markdown(report)),
                )
            )
            blocker_count = sum(
                finding.severity is AuditSeverity.BLOCKER
                for finding in report.findings
            )
            warning_count = sum(
                finding.severity is AuditSeverity.WARNING
                for finding in report.findings
            )
            print(
                f"catalog-audit contentVersion={report.content_version} "
                f"blockers={blocker_count} warnings={warning_count}"
            )
            if arguments.fail_on == "blocker" and blocker_count:
                return 2
            return 0

        if arguments.command == "upload-media":
            environment = _required_cos_environment()
            result = upload_immutable_media(
                MediaUploadSpec(
                    path=arguments.file,
                    kind=arguments.kind,
                    object_prefix=arguments.prefix,
                    public_base_url=arguments.public_base_url,
                    mime_type=arguments.mime_type,
                ),
                TencentCosClient(
                    secret_id=environment["TENCENT_SECRET_ID"],
                    secret_key=environment["TENCENT_SECRET_KEY"],
                    bucket=environment["TENCENT_COS_BUCKET"],
                    region=environment["TENCENT_COS_REGION"],
                ),
                HttpMediaProbe(arguments.media_probe_timeout),
            )
            print(
                json.dumps(
                    {
                        "objectKey": result.object_key,
                        "mediaUrl": result.public_url,
                        "mimeType": result.mime_type,
                        "byteSize": result.byte_size,
                        "sha256": result.sha256,
                        "uploaded": result.uploaded,
                    },
                    ensure_ascii=False,
                )
            )
            return 0

        if arguments.command == "prepare-release":
            bundle = build_release_bundle(
                arguments.public_root,
                arguments.release_root,
                arguments.release_id,
                now,
            )
            print(
                f"prepared releaseId={bundle.release_id} "
                f"contentVersion={bundle.metadata['contentVersion']}"
            )
            return 0

        server = create_server(
            ServerConfig(
                public_dir=arguments.public_dir,
                host=arguments.host,
                port=arguments.port,
            )
        )
        print(f"serving http://{arguments.host}:{arguments.port}", flush=True)
        try:
            server.serve_forever()
        except KeyboardInterrupt:
            pass
        finally:
            server.server_close()
        return 0
    except ContractError as error:
        print(f"error {error.code}: {error}", file=sys.stderr)
        return 2
    except PublicationError as error:
        print(f"error {error.code}: {error.message}", file=sys.stderr)
        return 2
    except MediaUploadError as error:
        print(f"error {error.code}: {error.message}", file=sys.stderr)
        return 2
    except ReleaseBundleError as error:
        print(f"error {error.code}: {error.message}", file=sys.stderr)
        return 2
    except OSError as error:
        print(f"error io_error: {error}", file=sys.stderr)
        return 2


def _editorial_paths(source_dir: Path) -> list[Path]:
    if not source_dir.is_dir():
        raise ContractError("invalid_source_dir", str(source_dir), "must be a directory")
    paths = sorted(
        path
        for path in source_dir.glob("*.json")
        if path.name not in _NON_EDITORIAL_JSON
    )
    if not paths:
        raise ContractError("empty_source_dir", str(source_dir), "no JSON source files found")
    return paths


def _required_cos_environment() -> dict[str, str]:
    names = (
        "TENCENT_SECRET_ID",
        "TENCENT_SECRET_KEY",
        "TENCENT_COS_BUCKET",
        "TENCENT_COS_REGION",
    )
    missing = [name for name in names if not os.environ.get(name)]
    if missing:
        raise MediaUploadError(
            "missing_cos_environment",
            f"missing environment variables: {', '.join(missing)}",
        )
    return {name: os.environ[name] for name in names}


def _write_outputs_atomically(outputs: Sequence[tuple[Path, bytes]]) -> None:
    temporary_paths: list[Path] = []
    try:
        for output, payload in outputs:
            output.parent.mkdir(parents=True, exist_ok=True)
            with tempfile.NamedTemporaryFile(
                mode="wb",
                dir=output.parent,
                prefix=f".{output.name}.",
                delete=False,
            ) as handle:
                handle.write(payload)
                handle.flush()
                os.fsync(handle.fileno())
                temporary_paths.append(Path(handle.name))
        for temporary, (output, _) in zip(temporary_paths, outputs):
            os.replace(temporary, output)
    finally:
        for temporary in temporary_paths:
            temporary.unlink(missing_ok=True)


def _weights_for_present_methods(
    records: Sequence[EditorialRecord],
) -> dict[ContentMethod, float]:
    present = {record.item.method for record in records}
    retained_total = sum(DEFAULT_METHOD_WEIGHTS[method] for method in present)
    if retained_total <= 0:
        raise ContractError("missing_methods", "$editorial", "no supported methods found")
    return {
        method: (DEFAULT_METHOD_WEIGHTS[method] / retained_total if method in present else 0.0)
        for method in DEFAULT_METHOD_WEIGHTS
    }


if __name__ == "__main__":
    raise SystemExit(main())
