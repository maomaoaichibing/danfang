from __future__ import annotations

import argparse
from collections import Counter
from datetime import datetime, timezone
from pathlib import Path
import sys

from .contract import ContractError, decode_pack
from .publication import PublicationError, publish_pack
from .server import ServerConfig, create_server
from .validation import validate_pack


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

    serve_command = commands.add_parser("serve", help="serve published content")
    serve_command.add_argument("--public-dir", type=Path, required=True)
    serve_command.add_argument("--host", default="127.0.0.1")
    serve_command.add_argument("--port", type=int, default=8080)
    return parser


def main(argv: list[str] | None = None) -> int:
    arguments = build_parser().parse_args(argv)
    now = datetime.now(timezone.utc)
    try:
        if arguments.command == "validate":
            pack = decode_pack(arguments.pack.read_bytes())
            validate_pack(pack, expected_version=pack.content_version, app_version=1, now=now)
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
            )
            print(
                f"published contentVersion={manifest.content_version} "
                f"sha256={manifest.sha256}"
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
    except OSError as error:
        print(f"error io_error: {error}", file=sys.stderr)
        return 2


if __name__ == "__main__":
    raise SystemExit(main())
