#!/usr/bin/env python3
"""Smart upstream sync script for XT Music (com.xt.music).

Fetches and merges or cherry-picks upstream Echo-Music changes while preserving
XT Music branding, package structure (com/xt/music), launcher icons, and
WelcomeDialog removal.
"""

from __future__ import annotations

import argparse
import pathlib
import re
import shutil
import subprocess
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
APP_SRC = ROOT / "app" / "src"

LIB_MODULES = [
    "core",
    "lyrics",
    "playback",
    "domain",
    "metadata",
    "usbaudio",
    "audio-dsp",
    "dsp-core",
    "canvas",
    "applecanvas",
    "echomusiccanvas",
    "artistvideo",
    "shazamkit",
    "unison",
]

PROTECTED_OURS = [
    "app/build.gradle.kts",
    "app/src/main/res/values/app_name.xml",
    "app/src/main/res/values/ic_launcher_background.xml",
    "app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml",
    "app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml",
    "app/src/main/kotlin/com/xt/music/ui/screens/settings/AboutScreen.kt",
    "app/src/main/kotlin/com/xt/music/ui/screens/settings/AiSettings.kt",
    "app/src/main/kotlin/com/xt/music/ui/screens/settings/ExtensionSettings.kt",
    "app/src/main/kotlin/com/xt/music/ui/screens/SplashOnboardingScreen.kt",
    "app/src/main/kotlin/com/xt/music/ui/component/HeaderOptionDrawer.kt",
    "app/src/main/kotlin/com/xt/music/ui/component/RefreshAiRecommendationDialog.kt",
    "app/src/main/kotlin/com/xt/music/ai/AiPlaylistGenerator.kt",
    "app/src/main/kotlin/com/xt/music/ai/AiPlaylistModifier.kt",
    "app/src/main/kotlin/com/xt/music/ai/AiRecommendationHelper.kt",
    "app/src/main/kotlin/com/xt/music/recognition/MusicRecognitionService.kt",
    "app/src/main/kotlin/com/xt/music/listentogether/ListenTogetherServers.kt",
    "app/src/test/kotlin/com/xt/music/listentogether/ListenTogetherServersTest.kt",
    "app/src/main/kotlin/com/xt/music/echomusic/component/UpdateAvailableDialog.kt",
    "app/src/main/kotlin/com/xt/music/echomusic/UpdateNotificationHelper.kt",
    "app/src/main/kotlin/com/xt/music/echomusic/updater/echomusicupdater.kt",
    "lyrics/src/main/kotlin/echo/music/iad1tya/api/OpenRouterService.kt",
    "lyrics/src/main/kotlin/echo/music/iad1tya/api/OpenRouterStreamingService.kt",
    "echomusiccanvas/src/main/kotlin/com/music/echo/echomusiccanvas/EchoMusicCanvasProvider.kt",
    "shazamkit/src/main/kotlin/com/music/shazamkit/Shazam.kt",
    ".github/workflows/android-build.yml",
    "README.md",
]

PROTECTED_DELETED = [
    "app/src/main/kotlin/com/music/echo/ui/screens/WelcomeDialog.kt",
    "app/src/main/kotlin/com/xt/music/ui/screens/WelcomeDialog.kt",
    "app/src/main/kotlin/com/xt/music/echomusic/commitscreen/commitscreen.kt",
    "app/src/main/kotlin/com/xt/music/echomusic/commitscreen/commiitem.kt",
    "app/src/main/kotlin/com/music/echo/echomusic/commitscreen/commitscreen.kt",
    "app/src/main/kotlin/com/music/echo/echomusic/commitscreen/commiitem.kt",
]


def run_git(args: list[str], check: bool = True) -> subprocess.CompletedProcess[str]:
    """Run a git command inside the repository root."""
    return subprocess.run(
        ["git", *args],
        cwd=ROOT,
        text=True,
        capture_output=True,
        check=check,
    )


def collect_library_symbols() -> tuple[dict[tuple[str, str], str], dict[str, set[str]]]:
    """Collect top-level symbols and packages defined in non-app library modules."""
    lib_symbols: dict[tuple[str, str], str] = {}
    lib_pkgs_by_new: dict[str, set[str]] = {}
    decl_re = re.compile(
        r"^(?:@\S+(?:\([^)]*\))?\s+)*"
        r"(?:public\s+|internal\s+|private\s+|sealed\s+|data\s+|enum\s+|annotation\s+|"
        r"abstract\s+|open\s+|inline\s+|value\s+|suspend\s+|operator\s+|infix\s+|const\s+)*"
        r"(?:class|interface|object|fun|val|var|typealias)\s+"
        r"(?:<[^>\n]*(?:<[^>\n]*>[^>\n]*)*>\s+)?(?:[^\s(]+\.)?([A-Za-z_][A-Za-z0-9_]*)",
        re.M,
    )

    for mod in LIB_MODULES:
        src = ROOT / mod / "src"
        if not src.exists():
            continue
        for kt in src.rglob("*.kt"):
            text = kt.read_text(encoding="utf-8", errors="ignore")
            m = re.search(r"^package\s+([\w.]+)", text, re.M)
            if not m:
                continue
            pkg = m.group(1)
            if "echo.music.iad1tya" not in pkg and "com.music.echo" not in pkg:
                continue
            new_pkg = pkg.replace("echo.music.iad1tya", "com.xt.music").replace(
                "com.music.echo", "com.xt.music"
            )
            lib_pkgs_by_new.setdefault(new_pkg, set()).add(pkg)
            for dm in decl_re.finditer(text):
                lib_symbols[(new_pkg, dm.group(1))] = pkg

    return lib_symbols, lib_pkgs_by_new


def move_new_app_sources() -> int:
    """Move any newly added Kotlin files from old package folders into com/xt/music."""
    moved = 0
    for variant in ["main", "test", "foss", "gms"]:
        kotlin_root = APP_SRC / variant / "kotlin"
        dest_root = kotlin_root / "com" / "xt" / "music"
        for src_rel in ["com/music/echo", "echo/music/iad1tya"]:
            src_dir = kotlin_root / src_rel
            if not src_dir.exists():
                continue
            for src_file in list(src_dir.rglob("*")):
                if not src_file.is_file():
                    continue
                rel = src_file.relative_to(src_dir)
                dst_file = dest_root / rel
                dst_file.parent.mkdir(parents=True, exist_ok=True)
                shutil.move(str(src_file), str(dst_file))
                moved += 1
            shutil.rmtree(src_dir)
        for empty_candidate in [kotlin_root / "com" / "music", kotlin_root / "echo"]:
            if empty_candidate.exists() and not any(empty_candidate.rglob("*")):
                shutil.rmtree(empty_candidate)
    return moved


def refactor_app_packages(
    lib_symbols: dict[tuple[str, str], str],
    lib_pkgs_by_new: dict[str, set[str]],
) -> int:
    """Update app package references to com.xt.music while preserving library imports."""
    old_pkg_re = re.compile(r"\b(echo\.music\.iad1tya|com\.music\.echo)\b")
    sym_re = re.compile(r"\b(com\.xt\.music(?:\.[a-z0-9_]+)+)\.([A-Za-z_][A-Za-z0-9_]*)\b")
    star_re = re.compile(r"^(import\s+)(com\.xt\.music(?:\.[a-z0-9_]+)+)\.\*\s*$", re.M)
    pkg_re = re.compile(r"^package\s+([\w.]+)\s*$", re.M)

    app_pkgs = set()
    for p in APP_SRC.rglob("*.kt"):
        pm = pkg_re.search(p.read_text(encoding="utf-8", errors="ignore"))
        if pm:
            app_pkgs.add(pm.group(1))

    targets = list(APP_SRC.rglob("*"))
    targets.append(ROOT / "app" / "proguard-rules.pro")

    updated = 0
    for path in targets:
        if not path.is_file() or path.suffix not in {".kt", ".java", ".xml", ".proto", ".pro"}:
            continue
        text = path.read_text(encoding="utf-8", errors="ignore")
        new_text = old_pkg_re.sub("com.xt.music", text)

        if path.suffix in {".kt", ".java"}:
            new_text = sym_re.sub(
                lambda m: (
                    f"{lib_symbols[(m.group(1), m.group(2))]}.{m.group(2)}"
                    if (m.group(1), m.group(2)) in lib_symbols
                    else m.group(0)
                ),
                new_text,
            )

            def repl_star(m: re.Match[str]) -> str:
                prefix, pkg = m.group(1), m.group(2)
                if pkg not in lib_pkgs_by_new:
                    return m.group(0)
                lines = []
                if pkg in app_pkgs:
                    lines.append(f"{prefix}{pkg}.*")
                for old_pkg in sorted(lib_pkgs_by_new[pkg]):
                    lines.append(f"{prefix}{old_pkg}.*")
                return "\n".join(lines)

            new_text = star_re.sub(repl_star, new_text)

            # Deduplicate consecutive identical import lines
            dedup_lines = []
            seen_imports: set[str] = set()
            for line in new_text.splitlines():
                if line.startswith("import "):
                    if line in seen_imports:
                        continue
                    seen_imports.add(line)
                dedup_lines.append(line)
            new_text = "\n".join(dedup_lines) + ("\n" if new_text.endswith("\n") else "")

            pm = pkg_re.search(new_text)
            if pm and pm.group(1) in lib_pkgs_by_new:
                for old_pkg in sorted(lib_pkgs_by_new[pm.group(1)]):
                    imp = f"import {old_pkg}.*"
                    if imp not in new_text:
                        new_text = new_text.replace(pm.group(0), f"{pm.group(0)}\n\n{imp}", 1)

        if new_text != text:
            path.write_text(new_text, encoding="utf-8")
            updated += 1
    return updated


def update_xml_branding() -> int:
    """Replace Echo Music / echomusic in XML <string> values with XT Music."""
    res_root = APP_SRC / "main" / "res"
    str_tag_re = re.compile(r'(<string\s+name="[^"]+"[^>]*>)(.*?)(</string>)', re.S)
    name_re = re.compile(r"(?<!://)(?<!\.)\b(?:Echo\s*Music|echomusic|EchoMusic)\b", re.I)

    changed_files = 0
    for path in res_root.rglob("*.xml"):
        if "values" not in path.parent.name:
            continue
        text = path.read_text(encoding="utf-8", errors="ignore")

        def repl_tag(match: re.Match[str]) -> str:
            prefix, val, suffix = match.group(1), match.group(2), match.group(3)
            if any(tok in val for tok in ("http://", "https://", ".app", ".com", "@")):
                parts = re.split(r"(https?://\S+|\S+\.(?:app|com|org)\S*)", val)
                new_val = "".join(
                    part if idx % 2 == 1 else name_re.sub("XT Music", part)
                    for idx, part in enumerate(parts)
                )
            else:
                new_val = name_re.sub("XT Music", val)
            return prefix + new_val + suffix

        new_text = str_tag_re.sub(repl_tag, text)
        if new_text != text:
            path.write_text(new_text, encoding="utf-8")
            changed_files += 1
    return changed_files


def _replace_pairs(path: pathlib.Path, pairs: list[tuple[str, str]]) -> bool:
    """Apply literal string replacements to a file if it exists; return True if modified."""
    if not path.is_file():
        return False
    text = path.read_text(encoding="utf-8", errors="ignore")
    new_text = text
    for old, new in pairs:
        new_text = new_text.replace(old, new)
    if new_text != text:
        path.write_text(new_text, encoding="utf-8")
        return True
    return False


def apply_itmusic_overrides() -> int:
    """Re-apply XT Music UI branding, server URLs, and hidden/removed sections after upstream sync."""
    kt_root = APP_SRC / "main" / "kotlin" / "com" / "xt" / "music"
    changed = 0

    # 1. Remove CommitScreen directory if upstream re-created it
    commit_dir = kt_root / "echomusic" / "commitscreen"
    if commit_dir.exists():
        shutil.rmtree(commit_dir)
        changed += 1

    # 2. Keep Updater pointing to VPS instead of echomusic.fun
    if _replace_pairs(
        kt_root / "ui" / "screens" / "settings" / "UpdateSettings.kt",
        [
            ("https://echomusic.fun", "http://api.truehdhub.com/releases/latest"),
        ],
    ):
        changed += 1

    update_settings = kt_root / "ui" / "screens" / "settings" / "UpdateSettings.kt"
    if update_settings.is_file():
        t = update_settings.read_text(encoding="utf-8", errors="ignore")
        cleaned = re.sub(
            r'\n\s*Text\(\s*text\s*=\s*"To download updates, you will be redirected to our official site containing ads\.[^"]*",[\s\S]*?\)\s*\n',
            "\n",
            t,
        )
        if cleaned != t:
            update_settings.write_text(cleaned, encoding="utf-8")
            changed += 1

    # 3. Clear old Discord RPC default URLs
    for rel, old_vals in [
        (kt_root / "ui" / "screens" / "settings" / "DiscordExperimental.kt", ['"https://echomusic.fun"']),
        (
            kt_root / "ui" / "screens" / "settings" / "DiscordSettings.kt",
            ['"https://github.com/EchoMusicApp/Echo-Music"'],
        ),
        (kt_root / "utils" / "DiscordRPC.kt", ['"https://github.com/EchoMusicApp/Echo-Music"']),
    ]:
        if _replace_pairs(rel, [(v, '""') for v in old_vals]):
            changed += 1

    # 4. Remove Commits route & search entry
    if _replace_pairs(
        kt_root / "ui" / "screens" / "NavigationBuilder.kt",
        [
            ("import com.xt.music.echomusic.commitscreen.CommitScreen\n", ""),
            ('  composable("settings/commits") { CommitScreen(navController, scrollBehavior) }\n', ""),
        ],
    ):
        changed += 1

    searchable = kt_root / "ui" / "screens" / "settings" / "SearchableSettings.kt"
    if searchable.is_file():
        t = searchable.read_text(encoding="utf-8", errors="ignore")
        cleaned = re.sub(
            r'\s*SearchableSetting\(\s*"Commits",\s*"View recent git commit history and changes",\s*"About",\s*"settings/commits",\s*\),',
            "",
            t,
        )
        if cleaned != t:
            searchable.write_text(cleaned, encoding="utf-8")
            changed += 1

    # 5. Keep DesktopReleaseBannerCard removed in SettingDialoge.kt
    setting_dialog = kt_root / "ui" / "screens" / "SettingDialoge.kt"
    if setting_dialog.is_file():
        t = setting_dialog.read_text(encoding="utf-8", errors="ignore")
        cleaned = t.replace("import com.xt.music.constants.DismissDesktopReleaseBannerKey\n", "")
        cleaned = cleaned.replace("import echo.music.iad1tya.constants.DismissDesktopReleaseBannerKey\n", "")
        cleaned = re.sub(
            r"\s*val \(dismissDesktopBanner, onDismissDesktopBannerChange\) =\s*rememberPreference\(DismissDesktopReleaseBannerKey, false\)\n",
            "\n",
            cleaned,
        )
        cleaned = re.sub(
            r"\s*// New Release Section\s*if \(!dismissDesktopBanner\) \{[\s\S]*?\n\s*\}\n",
            "\n",
            cleaned,
        )
        cleaned = re.sub(r"\n@Composable\nprivate fun DesktopReleaseBannerCard\([\s\S]*$", "", cleaned)
        if cleaned != t:
            setting_dialog.write_text(cleaned, encoding="utf-8")
            changed += 1

    # 6. Keep Echo -> IT user-facing branding across strings.xml and Kotlin UI files
    if _replace_pairs(
        APP_SRC / "main" / "res" / "values" / "strings.xml",
        [
            (">Echo Extractor<", ">XT Extractor<"),
            ("Manage Echo Extractor settings", "Manage XT Extractor settings"),
            (">Echo Brain (Beta)<", ">XT Brain (Beta)<"),
            (">Enable Echo Brain<", ">Enable XT Brain<"),
        ],
    ):
        changed += 1

    kt_brand_pairs = [
        ('"Echo Connect"', '"XT Connect"'),
        ('"Echo Connect (LAN Sync)"', '"XT Connect (LAN Sync)"'),
        ('"Echo Wrapped"', '"XT Wrapped"'),
        ('"Share Echo Wrapped"', '"Share XT Wrapped"'),
        ('"Echo_Wrapped_', '"XT_Wrapped_'),
        ("unlock your Echo Wrapped.", "unlock your XT Wrapped."),
        ('"Echo Cat Icon"', '"XT Cat Icon"'),
        ('"Echo Find (Shazam)"', '"XT Find (Shazam)"'),
        ('"Echo Tuning"', '"XT Tuning"'),
        ('"Echo Brain Recommendation"', '"XT Brain Recommendation"'),
        ("added by Echo Brain ", "added by XT Brain "),
        ('"Echo Desktop"', '"XT Desktop"'),
        ("6-digit Echo Connect code", "6-digit XT Connect code"),
        ('"Echo Music"', '"XT Music"'),
        ('"EchoMusic/', '"XTMusic/'),
        ('"EchoMusic-Android"', '"XTMusic-Android"'),
        ("support@echomusic.app", ""),
    ]
    for kt_file in kt_root.rglob("*.kt"):
        if _replace_pairs(kt_file, kt_brand_pairs):
            changed += 1

    # 6b. Keep all outgoing share links, canvas URL, updater APK, and AI headers on XT Music / api.truehdhub.com
    for mod_dir in [APP_SRC, ROOT / "core" / "src", ROOT / "innertube" / "src"]:
        if not mod_dir.exists():
            continue
        for kt_file in mod_dir.rglob("*.kt"):
            if _replace_pairs(kt_file, [("https://share.echomusic.fun", "https://api.truehdhub.com")]):
                changed += 1

    if _replace_pairs(
        ROOT / "echomusiccanvas" / "src" / "main" / "kotlin" / "com" / "music" / "echo" / "echomusiccanvas" / "EchoMusicCanvasProvider.kt",
        [("https://canvas.echomusic.fun/canvas.json", "http://api.truehdhub.com/canvas.json")],
    ):
        changed += 1

    if _replace_pairs(
        kt_root / "echomusic" / "updater" / "echomusicupdater.kt",
        [("/echomusic.apk", "/XT-Music.apk")],
    ):
        changed += 1

    for api_rel in [
        ROOT / "lyrics" / "src" / "main" / "kotlin" / "echo" / "music" / "iad1tya" / "api" / "OpenRouterService.kt",
        ROOT / "lyrics" / "src" / "main" / "kotlin" / "echo" / "music" / "iad1tya" / "api" / "OpenRouterStreamingService.kt",
    ]:
        if _replace_pairs(
            api_rel,
            [
                ("https://github.com/EchoMusicApp/Echo-Music", "http://api.truehdhub.com"),
                ('"X-Title", "echomusic"', '"X-Title", "XT Music"'),
            ],
        ):
            changed += 1

    # 6c. Keep 320kbps.echomusic.fun option commented out in ExtensionSettings & SearchableSettings
    ext_settings = kt_root / "ui" / "screens" / "settings" / "ExtensionSettings.kt"
    if ext_settings.is_file():
        et = ext_settings.read_text(encoding="utf-8", errors="ignore")
        if "320kbps.echomusic.fun" in et:
            cleaned_et = re.sub(
                r'\s*Material3SettingsItem\(\s*title\s*=\s*\{\s*Text\("High Quality \(320kbps\) Music"\)\s*\},[\s\S]*?uriHandler\.openUri\("https://320kbps\.echomusic\.fun/"\)[\s\S]*?\},\s*\),',
                "",
                et,
            )
            if cleaned_et != et:
                ext_settings.write_text(cleaned_et, encoding="utf-8")
                changed += 1

    if searchable.is_file():
        st = searchable.read_text(encoding="utf-8", errors="ignore")
        cleaned_st = re.sub(
            r'\s*SearchableSetting\(\s*"High Quality \(320kbps\) Music",[\s\S]*?"settings/extensions",\s*\),',
            "",
            st,
        )
        if cleaned_st != st:
            searchable.write_text(cleaned_st, encoding="utf-8")
            changed += 1

    # 6d. Keep api.truehdhub.com deep-link filter & 0.5f TopAppBar opacity
    manifest_file = APP_SRC / "main" / "AndroidManifest.xml"
    if manifest_file.is_file():
        mt = manifest_file.read_text(encoding="utf-8", errors="ignore")
        if 'android:host="api.truehdhub.com"' not in mt and 'android:host="share.echomusic.fun"' in mt:
            new_mt = mt.replace(
                '<!-- Echo Music Share Links -->',
                '<!-- XT Music Share Links -->\n'
                '            <intent-filter android:autoVerify="true">\n'
                '                <action android:name="android.intent.action.VIEW" />\n'
                '                <category android:name="android.intent.category.DEFAULT" />\n'
                '                <category android:name="android.intent.category.BROWSABLE" />\n'
                '                <data android:scheme="http" />\n'
                '                <data android:scheme="https" />\n'
                '                <data android:host="api.truehdhub.com" />\n'
                '                <data android:pathPrefix="/watch" />\n'
                '                <data android:pathPrefix="/playlist" />\n'
                '                <data android:pathPrefix="/channel" />\n'
                '            </intent-filter>\n\n'
                '            <!-- Legacy Share Links -->',
            )
            if new_mt != mt:
                manifest_file.write_text(new_mt, encoding="utf-8")
                changed += 1

    main_activity = kt_root / "MainActivity.kt"
    if _replace_pairs(
        main_activity,
        [
            (
                'uri.host == "youtu.be" || uri.host == "share.echomusic.fun" ->',
                'uri.host == "youtu.be" || uri.host == "share.echomusic.fun" || uri.host == "api.truehdhub.com" ->',
            ),
            (
                "containerColor = MaterialTheme.colorScheme.surface,\n                        scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,",
                "containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.5f),\n                        scrolledContainerColor =\n                          MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.5f),",
            ),
        ],
    ):
        changed += 1

    # 7. Keep allowBackup="false" and R8 hardening rules
    if _replace_pairs(
        APP_SRC / "main" / "AndroidManifest.xml",
        [('android:allowBackup="true"', 'android:allowBackup="false"')],
    ):
        changed += 1

    proguard_file = ROOT / "app" / "proguard-rules.pro"
    if proguard_file.is_file():
        pt = proguard_file.read_text(encoding="utf-8", errors="ignore")
        if "-repackageclasses 'o'" not in pt:
            hardening_block = (
                "\n## Reverse-Engineering & Release Hardening\n"
                "-repackageclasses 'o'\n"
                "-allowaccessmodification\n"
                "-renamesourcefileattribute SourceFile\n\n"
                "# Strip verbose/debug logs in release builds\n"
                "-assumenosideeffects class android.util.Log {\n"
                "    public static boolean isLoggable(java.lang.String, int);\n"
                "    public static int v(...);\n"
                "    public static int i(...);\n"
                "    public static int d(...);\n"
                "}\n"
            )
            proguard_file.write_text(pt.rstrip() + "\n" + hardening_block, encoding="utf-8")
            changed += 1

    return changed


def resolve_protected_conflicts() -> list[str]:
    """Keep XT Music customizations on protected files and return remaining conflicts."""
    status = run_git(["diff", "--name-only", "--diff-filter=U"], check=False)
    unmerged = [line.strip() for line in status.stdout.splitlines() if line.strip()]
    remaining: list[str] = []

    for path in unmerged:
        if path in PROTECTED_OURS:
            run_git(["checkout", "--ours", path], check=False)
            run_git(["add", path], check=False)
        elif path in PROTECTED_DELETED or path.startswith("app/src/main/res/mipmap-"):
            if path.startswith("app/src/main/res/mipmap-") and "ic_launcher" in path:
                run_git(["checkout", "--ours", path], check=False)
                run_git(["add", path], check=False)
            else:
                run_git(["rm", "-f", path], check=False)
        else:
            remaining.append(path)

    return remaining


def main() -> int:
    parser = argparse.ArgumentParser(
        description="Sync upstream Echo-Music commits/branches into XT Music (com.xt.music)."
    )
    group = parser.add_mutually_exclusive_group(required=True)
    group.add_argument("--cherry-pick", metavar="COMMIT", help="Upstream commit hash to cherry-pick")
    group.add_argument("--merge", metavar="REF", help="Upstream branch/ref to merge (e.g. upstream/main)")
    parser.add_argument(
        "--remote",
        default="echo-upstream",
        help="Git remote name to fetch from (default: echo-upstream, fallback: upstream)",
    )
    parser.add_argument("--no-fetch", action="store_true", help="Skip 'git fetch'")
    args = parser.parse_args()

    remotes = run_git(["remote"]).stdout.split()
    fetch_remote = args.remote if args.remote in remotes else "upstream"
    if not args.no_fetch:
        if fetch_remote not in remotes:
            print(f"Error: '{fetch_remote}' remote not found. Add it with:")
            print("  git remote add echo-upstream https://github.com/EchoMusicApp/Echo-Music.git")
            return 1
        print(f"Fetching {fetch_remote}...")
        fetch_res = run_git(["fetch", fetch_remote], check=False)
        if fetch_res.returncode != 0:
            print(fetch_res.stderr)
            return fetch_res.returncode

    git_cmd = ["cherry-pick", args.cherry_pick] if args.cherry_pick else ["merge", "--no-commit", args.merge]
    print(f"Running: git {' '.join(git_cmd)}")
    res = run_git(git_cmd, check=False)
    if res.stdout:
        print(res.stdout.strip())
    if res.stderr:
        print(res.stderr.strip())

    moved = move_new_app_sources()
    lib_symbols, lib_pkgs_by_new = collect_library_symbols()
    updated_pkgs = refactor_app_packages(lib_symbols, lib_pkgs_by_new)
    updated_xml = update_xml_branding()
    applied_overrides = apply_itmusic_overrides()
    remaining_conflicts = resolve_protected_conflicts()

    print("\n--- XT Music Sync Summary ---")
    print(f"Moved new source files to com/xt/music: {moved}")
    print(f"Updated package/import references:      {updated_pkgs} files")
    print(f"Updated XML branding strings:           {updated_xml} files")
    print(f"Applied XT Music overrides:             {applied_overrides} items")

    if remaining_conflicts:
        print("\nManual conflicts remaining (resolve, then commit):")
        for c in remaining_conflicts:
            print(f"  - {c}")
        return 2

    print("\nNo unresolved conflicts! Review 'git status' and run:")
    print("  ./gradlew :app:compileUniversalFossDebugKotlin")
    return 0


if __name__ == "__main__":
    sys.exit(main())
