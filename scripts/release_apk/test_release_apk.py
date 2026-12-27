#!/usr/bin/env python3
"""Unit tests for scripts/release_apk/release_apk.py."""

from __future__ import annotations

import json
import sys
import tempfile
import unittest
from pathlib import Path
from unittest import mock

SCRIPT_DIR = Path(__file__).resolve().parent
REPO_ROOT = SCRIPT_DIR.parent.parent
if str(SCRIPT_DIR) not in sys.path:
    sys.path.insert(0, str(SCRIPT_DIR))

import release_apk  # noqa: E402


class TestReleaseApkScript(unittest.TestCase):
    def test_parse_real_build_gradle_kts(self) -> None:
        gradle_path = REPO_ROOT / "app" / "build.gradle.kts"
        info = release_apk.parse_gradle_version_info(gradle_path)
        self.assertGreaterEqual(info.version_code, 1)
        self.assertTrue(bool(info.version_name))
        # Current repo app/build.gradle.kts has versionCode = 4, versionName = "2.1", no signingConfigs
        self.assertEqual(info.version_code, 4)
        self.assertEqual(info.version_name, "2.1")
        self.assertFalse(info.has_release_signing)

    def test_parse_gradle_with_release_signing(self) -> None:
        sample = """
        android {
            defaultConfig {
                versionCode = 10
                versionName = "3.0.1"
            }
            signingConfigs {
                create("release") {
                    storeFile = file("release.jks")
                }
            }
            buildTypes {
                release {
                    signingConfig = signingConfigs.getByName("release")
                }
            }
        }
        """
        with tempfile.TemporaryDirectory() as tmp:
            p = Path(tmp) / "build.gradle.kts"
            p.write_text(sample, encoding="utf-8")
            info = release_apk.parse_gradle_version_info(p)
            self.assertEqual(info.version_code, 10)
            self.assertEqual(info.version_name, "3.0.1")
            self.assertTrue(info.has_release_signing)

    def test_resolve_build_type_auto_fallback_to_debug_when_unsigned(self) -> None:
        unsigned = release_apk.LocalVersionInfo(4, "2.1", has_release_signing=False)
        bt, notice = release_apk.resolve_build_type("auto", unsigned)
        self.assertEqual(bt, "debug")
        self.assertIsNotNone(notice)

        signed = release_apk.LocalVersionInfo(5, "2.2", has_release_signing=True)
        bt2, notice2 = release_apk.resolve_build_type("auto", signed)
        self.assertEqual(bt2, "release")
        self.assertIsNone(notice2)

    def test_detect_bucket_from_real_google_services(self) -> None:
        with mock.patch.dict("os.environ", {}, clear=False):
            # Ensure FIREBASE_STORAGE_BUCKET does not interfere
            env_backup = release_apk.os.environ.pop("FIREBASE_STORAGE_BUCKET", None)
            try:
                bucket = release_apk.detect_storage_bucket(REPO_ROOT)
                self.assertEqual(bucket, "gymplayer-2bc5b.firebasestorage.app")
            finally:
                if env_backup is not None:
                    release_apk.os.environ["FIREBASE_STORAGE_BUCKET"] = env_backup

    def test_detect_bucket_fallback_to_firebaserc_and_env(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            (root / ".firebaserc").write_text(
                json.dumps({"projects": {"default": "demo-proj"}}),
                encoding="utf-8",
            )
            with mock.patch.dict("os.environ", {}, clear=True):
                self.assertEqual(
                    release_apk.detect_storage_bucket(root),
                    "demo-proj.firebasestorage.app",
                )
            with mock.patch.dict("os.environ", {"FIREBASE_STORAGE_BUCKET": "gs://custom-bucket/"}, clear=True):
                self.assertEqual(
                    release_apk.detect_storage_bucket(root),
                    "custom-bucket",
                )

    def test_version_comparison_decisions(self) -> None:
        # 1. Empty remote -> NEW_RELEASE
        d_empty = release_apk.decide_release_action(4, "2.1", None)
        self.assertEqual(d_empty.action, release_apk.ACTION_NEW_RELEASE)

        # 2. Local newer -> NEW_RELEASE
        remote_v3 = release_apk.RemoteReleaseInfo(version_code=3, version_name="2.0")
        d_new = release_apk.decide_release_action(4, "2.1", remote_v3)
        self.assertEqual(d_new.action, release_apk.ACTION_NEW_RELEASE)

        # 3. Same versionCode -> OVERWRITE
        remote_v4 = release_apk.RemoteReleaseInfo(version_code=4, version_name="2.1")
        d_same = release_apk.decide_release_action(4, "2.1", remote_v4)
        self.assertEqual(d_same.action, release_apk.ACTION_OVERWRITE)

        # 4. Local older -> DOWNGRADE_BLOCKED
        remote_v5 = release_apk.RemoteReleaseInfo(version_code=5, version_name="2.2")
        d_old = release_apk.decide_release_action(4, "2.1", remote_v5)
        self.assertEqual(d_old.action, release_apk.ACTION_DOWNGRADE_BLOCKED)

    def test_latest_json_payload_matches_app_update_manager_schema(self) -> None:
        payload = release_apk.build_latest_metadata_payload(
            version_code=5,
            version_name="2.2",
            release_notes="Bug fixes",
        )
        # Exact keys parsed by AppUpdateManager.kt:parseReleaseMetadataJson
        self.assertEqual(payload["versionCode"], 5)
        self.assertEqual(payload["versionName"], "2.2")
        self.assertEqual(payload["apkPath"], "app_releases/gymplayer-ver5.apk")
        self.assertEqual(payload["downloadUrl"], "")
        self.assertEqual(payload["releaseNotes"], "Bug fixes")
        self.assertIn("updatedAt", payload)

        # Round-trip parse check
        raw = json.dumps(payload, ensure_ascii=False)
        parsed = release_apk.parse_remote_metadata_json(raw)
        self.assertIsNotNone(parsed)
        assert parsed is not None
        self.assertEqual(parsed.version_code, 5)
        self.assertEqual(parsed.version_name, "2.2")
        self.assertEqual(parsed.apk_path, "app_releases/gymplayer-ver5.apk")
        self.assertEqual(parsed.release_notes, "Bug fixes")

    def test_dry_run_end_to_end_skip_build_with_mocked_remote(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            fake_apk = Path(tmp) / "app-debug.apk"
            fake_apk.write_bytes(b"PK\x03\x04fake-apk-content")

            with mock.patch.object(
                release_apk,
                "fetch_remote_latest_metadata",
                return_value=(
                    release_apk.RemoteReleaseInfo(version_code=3, version_name="2.0"),
                    "mock",
                ),
            ):
                rc = release_apk.run_release(
                    [
                        "--project-root",
                        str(REPO_ROOT),
                        "--apk",
                        str(fake_apk),
                        "--notes",
                        "Test release",
                        "--dry-run",
                    ]
                )
                self.assertEqual(rc, 0)

    def test_dry_run_blocks_downgrade_without_force(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            fake_apk = Path(tmp) / "app-debug.apk"
            fake_apk.write_bytes(b"PK\x03\x04fake-apk-content")

            with mock.patch.object(
                release_apk,
                "fetch_remote_latest_metadata",
                return_value=(
                    release_apk.RemoteReleaseInfo(version_code=99, version_name="9.9"),
                    "mock",
                ),
            ):
                rc = release_apk.run_release(
                    [
                        "--project-root",
                        str(REPO_ROOT),
                        "--apk",
                        str(fake_apk),
                        "--dry-run",
                    ]
                )
                self.assertEqual(rc, 2)


if __name__ == "__main__":
    unittest.main()
