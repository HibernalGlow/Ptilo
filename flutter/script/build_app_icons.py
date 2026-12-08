#!/usr/bin/env python3
"""从 `vendor/ptilo/docs/assets/ptilo-icon-fuyunjian-md3e.svg` 生成 Android 启动图标。

此前 `android/app/src/main/res/mipmap-*/ic_launcher_{background,foreground}.png`
是直接从 Venire 壳拷来的，导致 Android 8+ 的 adaptive icon 显示 Venire 图标；
本脚本用 Ptilo 自己的 MD3 Expressive 图源重建，按 Android 图标规范拆成：

- `ic_launcher.png`：legacy 方形图标（API < 26），六档密度
- `ic_launcher_background.png`：`#22324B` 纯色底板（adaptive background 会被系统裁形）
- `ic_launcher_foreground.png`：云朵 + 流金四芒星，缩放到 adaptive 安全区内

依赖：`rsvg-convert`、`magick`（Homebrew 安装）。

用法：
    python3 script/build_app_icons.py
"""

from __future__ import annotations

import subprocess
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SOURCE = ROOT.parent / "docs/assets/ptilo-icon-fuyunjian-md3e.svg"
RES = ROOT / "android/app/src/main/res"

BASE_COLOR = "#22324B"
GLYPH_SCALE = 0.62  # adaptive 前景安全区（66/108）内的留白
LEGACY = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}
ADAPTIVE = {"mdpi": 108, "hdpi": 162, "xhdpi": 216, "xxhdpi": 324, "xxxhdpi": 432}


def split_glyph(svg: str) -> str:
    """取掉外层 12 边形底板，只保留云朵/星形图形，包进定宽画布。"""
    _, rest = svg.split("<!-- 云素白主云弧", 1)
    return (
        '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108" '
        'width="512" height="512" fill="none"><!-- 云素白主云弧' + rest
    ).replace("</svg>", "")


def main() -> None:
    svg = SOURCE.read_text(encoding="utf-8")
    glyph = split_glyph(svg)
    glyph_body = glyph.split('fill="none">', 1)[1]
    work = Path(tempfile.mkdtemp())

    (work / "legacy.svg").write_text(svg, encoding="utf-8")
    (work / "background.svg").write_text(
        '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108" '
        f'width="512" height="512"><rect width="108" height="108" fill="{BASE_COLOR}"/></svg>',
        encoding="utf-8",
    )
    (work / "foreground.svg").write_text(
        glyph
        + f'<g transform="translate(54,54) scale({GLYPH_SCALE}) translate(-54,-54)">'
        + glyph_body
        + "</g></svg>",
        encoding="utf-8",
    )

    for dpi, size in LEGACY.items():
        subprocess.run(
            ["rsvg-convert", "-w", str(size), "-h", str(size),
             str(work / "legacy.svg"), "-o", str(RES / f"mipmap-{dpi}/ic_launcher.png")],
            check=True,
        )

    for dpi, size in ADAPTIVE.items():
        for layer, suffix in (("background", "background"), ("foreground", "foreground")):
            dst = RES / f"mipmap-{dpi}/ic_launcher_{suffix}.png"
            subprocess.run(
                ["rsvg-convert", "-w", str(size), "-h", str(size),
                 str(work / f"{layer}.svg"), "-o", str(dst)],
                check=True,
            )
            subprocess.run(["magick", str(dst), "-strip", str(dst)], check=True)

    print("Android icons regenerated from", SOURCE.relative_to(ROOT.parent))


if __name__ == "__main__":
    main()
