"""Generate offline release material from the same privacy text and sources as the app."""
from pathlib import Path
from html import escape
from hashlib import sha256
import json
import re
import struct
import xml.etree.ElementTree as ET
import zipfile

ROOT = Path(__file__).resolve().parents[1]
STORE = ROOT / "store"
PHONE = STORE / "en-US" / "phone"
ALTERNATIVES = STORE / "en-US" / "alternatives"
ALT_TEXT = STORE / "en-US" / "phone-alt-text.txt"
RES = ROOT / "app/src/main/res"
OUT = ROOT / "build/play"
OUT.mkdir(exist_ok=True, parents=True)


def resources(suffix=""):
    xml = ET.parse(RES / f"values{suffix}/privacy_strings.xml")
    return {element.attrib["name"]: element.text for element in xml.findall("string")}


def privacy_page():
    english = resources()
    body = []
    markdown = ["# OpenMinimal", "[English](#english) · [Türkçe](#türkçe)"]
    for lang, strings in (("en", english), ("tr", resources("-tr"))):
        markdown.extend(["## " + ("English" if lang == "en" else "Türkçe"),
                         f'**{strings["privacy_policy_title"]}**',
                         strings["privacy_intro"].replace("\\n", "\n\n")])
        body.append(f'<section id="{lang}" lang="{lang}"><h1>OpenMinimal · {escape(strings["privacy_policy_title"])}</h1>')
        body.append("<p>" + escape(strings["privacy_intro"]).replace("\\n", "<br>") + "</p>")
        for topic in ("local", "permissions", "sharing", "delete", "contact"):
            key = "privacy_" + topic
            markdown.append("### " + strings[key])
            body.append("<h2>" + escape(strings[key]) + "</h2>")
            if topic == "contact":
                address = escape(english["support_email"])
                markdown.append(f"<{address}>")
                body.append(f'<a href="mailto:{address}">{address}</a>')
            else:
                markdown.append(strings[key + "_body"])
                body.append("<p>" + escape(strings[key + "_body"]) + "</p>")
        body.append("</section>")
    template = """<!doctype html>
<html lang="en"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>OpenMinimal · Privacy policy / Gizlilik politikası</title>
<style>
:root{color-scheme:light dark;font:17px/1.65 system-ui,sans-serif}
body{max-width:42rem;margin:auto;padding:2rem 1.25rem 5rem}
h1,h2{line-height:1.2;letter-spacing:-.03em}h2{font-size:1.2rem;margin:2rem 0 0}
a{color:light-dark(#5b21b6,#c4b5fd)}section{padding:1rem 0 3rem}section+section{border-top:1px solid #888}
</style><nav><a href="#en">English</a> · <a href="#tr" lang="tr">Türkçe</a></nav>
"""
    (STORE / "privacy.html").write_text(template + "\n".join(body) + "\n</html>\n", encoding="utf-8")
    (ROOT / "PRIVACY.md").write_text("\n\n".join(markdown) + "\n", encoding="utf-8")


def check_graphic(path, size=None, rgba=False):
    data = path.read_bytes()
    assert data[:8] == b"\x89PNG\r\n\x1a\n", path
    w, h, depth, mode = struct.unpack(">IIBB", data[16:26])
    assert depth == 8 and mode == (6 if rgba else 2), (path, depth, mode)
    if size:
        assert (w, h) == size, path
    else:
        assert 320 <= min(w, h) and max(w, h) <= min(3840, min(w, h) * 2.3), path
        assert len(data) <= 8 * 1024**2, path


def check_listing():
    for locale in ("en-US", "tr-TR"):
        for field, limit in (("title", 30), ("short-description", 80), ("full-description", 4000),
                             ("release-notes", 500)):
            text = (STORE / locale / f"{field}.txt").read_text(encoding="utf-8").strip()
            assert 0 < len(text) <= limit, (locale, field, len(text))
            if field == "full-description":
                assert resources()["support_email"] in text
                assert "AccessibilityService" in text
    icon = STORE / "artwork/icon.png"
    check_graphic(icon, (512, 512), rgba=True)
    assert icon.stat().st_size <= 1024**2
    check_graphic(STORE / "artwork/feature.png", (1024, 500))
    phone = sorted(PHONE.glob("*.png"))
    assert 2 <= len(phone) <= 8, "Supply 2–8 phone screenshots"
    descriptions = dict(entry.split("\n", 1) for entry in ALT_TEXT.read_text(encoding="utf-8").strip().split("\n\n"))
    for shot in phone + sorted(ALTERNATIVES.glob("*.png")):
        check_graphic(shot, (1440, 2560))
        assert shot.stat().st_size <= 8 * 1024**2, shot
        assert 0 < len(descriptions.get(shot.name, "").strip()) <= 140, shot
    for locale in ("en", "tr"):
        video = STORE / "video" / f"openminimal-{locale}.mp4"
        with video.open("rb") as stream:
            assert stream.read(8)[4:] == b"ftyp", video


def check_preset_artwork(bundle):
    # Resource shrinking can rename assets. Match content so stale captures cannot silently ship.
    packaged = {sha256(bundle.read(name)).digest() for name in bundle.namelist()
                if name.startswith("base/res/") and name.endswith(".webp")}
    art = RES / "drawable-nodpi"
    previews = sorted(art.glob("store_preview_*.webp"))
    backgrounds = sorted(art.glob("store_wall_*.webp"))
    assert len(previews) >= len(list(PHONE.glob("*.png"))) + len(list(ALTERNATIVES.glob("*.png")))
    assert backgrounds
    for image in previews + backgrounds:
        data = image.read_bytes()
        assert data[:4] == b"RIFF" and data[8:12] == b"WEBP", image
        assert sha256(data).digest() in packaged, f"Missing or outdated catalog image: {image.name}"
    print(f"Preset Store: {len(previews)} previews and {len(backgrounds)} backgrounds")


def source_zip(version):
    # Allowlist build inputs, including uncommitted code. Never zip the working directory or local credentials.
    inputs = ["LICENSE", "NOTICE", "README.md", "README.tr.md", "PRIVACY.md", "docs/PRESET-CATALOG.md", "assets/icon.svg",
              "assets/readme/hero.png", "assets/readme/browse.gif", "gradlew", "gradlew.bat", "gradle.properties",
              "settings.gradle.kts", "build.gradle.kts", "gradle/libs.versions.toml",
              "gradle/wrapper/gradle-wrapper.jar", "gradle/wrapper/gradle-wrapper.properties",
              "app/build.gradle.kts", "app/compose_compiler_config.conf", "app/proguard-rules.pro"]
    inputs.extend(sorted(str(p.relative_to(ROOT)) for p in (ROOT / "app/src").rglob("*") if p.is_file()))
    inputs.extend(sorted(str(p.relative_to(ROOT)) for p in (STORE / "phone").glob("*.png")))
    path = OUT / f"OpenMinimal-{version}-source.zip"
    with zipfile.ZipFile(path, "w", compression=zipfile.ZIP_DEFLATED) as z:
        for name in inputs:
            src = ROOT / name
            assert not src.is_symlink() and src.resolve().is_relative_to(ROOT)
            assert src.suffix in {".kt", ".kts", ".xml", ".txt", ".jar", ".pro", ".conf", ".properties", ".bat", ".toml", ".md", ".png", ".gif", ".svg", ".webp", ".prof", ".profm", ""}, name
            assert not re.search(r"keystore|local\.properties|\.jks|secret|credentials", name, re.I), name
            z.write(src, f"OpenMinimal-{version}/{name}")
    print(path, len(inputs), "files")
    return path


def play_kit(version, source):
    """Local handoff only. The store accepts the signed bundle, not this archive."""
    bundle = ROOT / "app/build/outputs/bundle/release/app-release.aab"
    with zipfile.ZipFile(bundle) as z:
        assert z.testzip() is None
        check_preset_artwork(z)
        assert any(re.fullmatch(r"META-INF/[^/]+\.(RSA|DSA|EC)", s) for s in z.namelist()), "Unsigned AAB"
        for name, path in (("NOTICE", "NOTICE"), ("GPL-3.0.txt", "LICENSE"),
                           ("Apache-2.0.txt", "app/src/main/assets/Apache-2.0.txt")):
            assert z.read("base/assets/" + name) == (ROOT / path).read_bytes(), name
    files = [source, bundle, ROOT / "docs/RELEASING.md", STORE / "privacy.html",
             STORE / "artwork/icon.png", STORE / "artwork/feature.png"]
    for locale in ("en-US", "tr-TR"):
        for name in ("title", "short-description", "full-description", "release-notes"):
            files.append(STORE / locale / f"{name}.txt")
    # Keep the presentation order separate from the two optional replacements.
    files.extend(sorted(PHONE.glob("*.png")))
    files.extend(sorted(ALTERNATIVES.glob("*.png")))
    files.append(ALT_TEXT)
    files.extend(STORE / "video" / f"openminimal-{locale}.mp4" for locale in ("en", "tr"))
    path = OUT / f"OpenMinimal-{version}-play-kit.zip"
    hashes = []
    with zipfile.ZipFile(path, "w", compression=zipfile.ZIP_DEFLATED) as z:
        for f in files:
            assert not f.is_symlink() and f.resolve().is_relative_to(ROOT)
            name = str(f.relative_to(ROOT)) if f.is_relative_to(STORE) else f.name
            data = f.read_bytes()
            z.writestr(name, data)
            hashes.append(f"{sha256(data).hexdigest()}  {name}\n")
        z.writestr("SHA256SUMS", "".join(hashes))
    print(path)


if __name__ == "__main__":
    if not __debug__:
        raise SystemExit("Run without -O so release checks are enabled.")
    privacy_page()
    metadata = json.loads((ROOT / "app/build/outputs/apk/release/output-metadata.json").read_text())
    assert metadata["applicationId"] == "org.openminimal.launcher"
    element = metadata["elements"][0]
    version = element["versionName"]
    gradle = (ROOT / "app/build.gradle.kts").read_text()
    assert f'versionName = "{version}"' in gradle
    assert f'versionCode = {element["versionCode"]}' in gradle
    check_listing()
    play_kit(version, source_zip(version))
    print("Listing checks passed")
