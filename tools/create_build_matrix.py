#!/usr/bin/env python3
"""Create the validated Android x profile build matrix for GitHub Actions."""
from __future__ import annotations
import itertools
import json
import os
import pathlib
import sys

HASHES = {
    "15": "15ea323edf870cee8f704767b41aefba7f0b30276b84ab49197c3003e0693f31",
    "16": "797b9a935634cd07ead5f22416ba3190d62d70450f42b5b234f2c3c3d6fb9751",
    "17": "cdc9f68317fa8a1814895449d8e305a74d822479a1383810dd3de48099cc188c",
}
MANIFESTS = {
    "15": "oneui7-5.15.153",
    "16": "oneui8-5.15.180",
    "17": "oneui9-5.15.197",
}
PROFILES = ("fpk-stock", "fpk-mglru", "fpk-performance")
ROOT_ENGINES = ("clean", "kernelsu-next", "apatch", "magisk")


def selected_flags(env: dict[str, str], prefix: str, values: tuple[str, ...]) -> list[str]:
    selected = [value for value in values if env.get(f"{prefix}_{value.replace('-', '_')}", "false").lower() == "true"]
    if not selected:
        raise ValueError(f"Selecciona al menos una opción de {prefix}.")
    return selected


def build_matrix(env: dict[str, str], root: pathlib.Path) -> dict:
    versions = [v for v in ("15", "16", "17") if env.get(f"ANDROID_{v}", "false").lower() == "true"]
    if not versions:
        raise ValueError("Selecciona al menos una versión Android (15, 16 o 17).")
    profiles = selected_flags(env, "PROFILE", PROFILES)
    susfs = env.get("SUSFS", "0")
    engine = env.get("ROOT_ENGINE", "clean")
    if susfs not in ("0", "1"):
        raise ValueError("SUSFS debe ser 0 o 1.")
    if engine not in ROOT_ENGINES:
        raise ValueError(f"Motor de superusuario no reconocido: {engine}.")
    if engine != "clean":
        raise ValueError(
            f"{engine} aún no tiene integración FPK validada para RKP/KDP/DEFEX/"
            "PROCA/CFI/SELinux. Solo Clean puede compilarse por ahora."
        )
    if susfs == "1":
        for version in versions:
            manifest_path = root / "patches" / "susfs" / MANIFESTS[version] / "manifest.json"
            if not manifest_path.is_file():
                raise ValueError(f"Falta el manifest SUSFS de Android {version}.")
            manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
            if manifest.get("status") != "ready" or not manifest.get("patches"):
                raise ValueError(
                    f"SUSFS Android {version} sigue port_pending; se cancela antes "
                    "de consumir recursos de compilación."
                )
    include = []
    for version, profile in itertools.product(versions, profiles):
        include.append({
            "android": version,
            "variant": profile,
            "susfs": susfs,
            "root_engine": engine,
            "asset": f"SM-A356E_{version}_Opensource.zip",
            "sha256": HASHES[version],
            "source_url": (
                f"https://github.com/{env['GITHUB_REPOSITORY']}"
                f"/releases/download/samsung-sources/SM-A356E_{version}_Opensource.zip"
            ),
        })
    return {"include": include}


def self_test() -> None:
    root = pathlib.Path(__file__).resolve().parents[1]
    base = {"SUSFS": "0", "ROOT_ENGINE": "clean", "GITHUB_REPOSITORY": "owner/repo"}
    all_selected = {**base, **{f"ANDROID_{v}": "true" for v in ("15", "16", "17")},
                    **{f"PROFILE_{p.replace('-', '_')}": "true" for p in PROFILES}}
    result = build_matrix(all_selected, root)
    assert len(result["include"]) == 9
    assert len({(x["android"], x["variant"]) for x in result["include"]}) == 9
    assert all(x["susfs"] == "0" and x["root_engine"] == "clean" for x in result["include"])
    one_android = {**base, "ANDROID_15": "true", "PROFILE_fpk_stock": "true",
                   "PROFILE_fpk_mglru": "true", "PROFILE_fpk_performance": "true"}
    assert len(build_matrix(one_android, root)["include"]) == 3
    three_android = {**base, "ANDROID_15": "true", "ANDROID_16": "true",
                     "ANDROID_17": "true", "PROFILE_fpk_performance": "true"}
    assert len(build_matrix(three_android, root)["include"]) == 3
    for bad in (
        {**base, "PROFILE_fpk_stock": "true", "SUSFS": "1", "ANDROID_15": "true"},
        {**base, "PROFILE_fpk_stock": "true", "ROOT_ENGINE": "magisk", "ANDROID_15": "true"},
        {**base, "PROFILE_fpk_stock": "true"},
    ):
        try:
            build_matrix(bad, root)
        except ValueError:
            pass
        else:
            raise AssertionError("Invalid or unsupported matrix selection was accepted")
    print("FPK build matrix self-test: PASS (9-way, profile-only, Android-only, fail-closed)")


def main() -> int:
    if "--self-test" in sys.argv:
        self_test()
        return 0
    output = os.environ.get("GITHUB_OUTPUT")
    if not output:
        raise SystemExit("GITHUB_OUTPUT is required.")
    matrix = build_matrix(dict(os.environ), pathlib.Path.cwd())
    with open(output, "a", encoding="utf-8") as stream:
        stream.write("matrix=" + json.dumps(matrix, separators=(",", ":")) + "\n")
    print(f"Validated {len(matrix['include'])} unique FPK kernel build(s).")
    return 0


if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except (OSError, ValueError, json.JSONDecodeError) as exc:
        print(f"::error::{exc}", file=sys.stderr)
        raise SystemExit(2)
