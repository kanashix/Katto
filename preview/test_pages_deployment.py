"""Simulate deployment recovery without an account, credentials or network."""

import importlib.util
import json
import os
from pathlib import Path
import subprocess
import tempfile
import unittest
from unittest.mock import Mock, patch


spec = importlib.util.spec_from_file_location(
    "pages_deployment", Path(__file__).with_name("pages-deployment.py")
)
deployment = importlib.util.module_from_spec(spec)
spec.loader.exec_module(deployment)

PREVIOUS = "01234567-0000-4000-8000-000000000001"
CANDIDATE = "12345678-0000-4000-8000-000000000002"
OTHER = "23456789-0000-4000-8000-000000000003"
LABEL = "github-actions:123:1"
SHA = "f" * 40


def release(deployment_id, label, status="success"):
    return {
        "id": deployment_id,
        "url": f"https://{deployment_id[:8]}.demo-preview.pages.dev",
        "environment": "production",
        "latest_stage": {"status": status},
        "deployment_trigger": {"metadata": {"commit_hash": SHA, "commit_message": label}},
    }


class DeploymentRecoveryTest(unittest.TestCase):
    def run_recovery(self, states, outcome, expected_error=None):
        previous = release(PREVIOUS, "previous")
        states = iter(states)
        rollback_calls = []

        def api(path="", data=None):
            if path == f"/deployments/{PREVIOUS}":
                return previous
            if path == f"/deployments/{PREVIOUS}/rollback":
                rollback_calls.append(data)
                return previous
            if path == "":
                return next(states)
            self.fail(f"Unexpected API call: {path}")

        with tempfile.TemporaryDirectory() as directory:
            output = Path(directory, "outputs")
            with patch.dict(os.environ, {
                "GITHUB_OUTPUT": str(output),
                "GITHUB_SHA": SHA,
                "PAGES_PROJECT": "demo-preview",
                "PAGES_RUN_LABEL": LABEL,
                "PUBLISH_OUTCOME": outcome,
                "ROLLBACK_DEPLOYMENT": PREVIOUS,
            }, clear=True), patch.object(deployment, "pages", api), patch.object(deployment.time, "sleep", Mock()):
                if expected_error:
                    with self.assertRaisesRegex(RuntimeError, expected_error):
                        deployment.restore()
                else:
                    deployment.restore()
            return rollback_calls, output.read_text() if output.exists() else ""

    def test_verification_deadline_after_publication_restores_last_verified_version(self):
        active = release(CANDIDATE, LABEL)
        previous = release(PREVIOUS, "previous")
        calls, output = self.run_recovery([
            {"canonical_deployment": active}, {"canonical_deployment": previous},
        ], "success")
        self.assertEqual(calls, [{}])
        self.assertIn("restored=true", output)

    def test_timed_out_publication_can_become_active_after_cli_exits(self):
        previous = release(PREVIOUS, "previous")
        pending = release(CANDIDATE, LABEL, "active")
        active = release(CANDIDATE, LABEL)
        calls, output = self.run_recovery([
            {"canonical_deployment": previous, "latest_deployment": pending},
            {"canonical_deployment": active, "latest_deployment": active},
            {"canonical_deployment": previous},
        ], "failure")
        self.assertEqual(calls, [{}])
        self.assertIn("restored=true", output)

    def test_confirmed_failure_before_publication_preserves_previous_without_rollback(self):
        calls, output = self.run_recovery([{
            "canonical_deployment": release(PREVIOUS, "previous"),
            "latest_deployment": release(CANDIDATE, LABEL, "failure"),
        }], "failure")
        self.assertEqual(calls, [])
        self.assertEqual(output, "")

    def test_different_production_version_is_never_rolled_back(self):
        calls, output = self.run_recovery([
            {"canonical_deployment": release(OTHER, "someone-else")},
        ], "failure", expected_error="Outro deploy está ativo")
        self.assertEqual(calls, [])
        self.assertEqual(output, "")

    def test_indeterminate_timeout_does_not_claim_recovery(self):
        state = {"canonical_deployment": release(PREVIOUS, "previous")}
        calls, output = self.run_recovery(
            [state] * 6, "failure", expected_error="publicação não pôde ser confirmada"
        )
        self.assertEqual(calls, [])
        self.assertEqual(output, "")


class PublicVerificationTest(unittest.TestCase):
    def check_bundle(self, mode):
        public = "https://demo-preview.invalid"
        assets = {
            "v7/index.html": ("text/html", "<title>Katto</title>"),
            "v7/styles.css": ("text/css", "@font-face{src:url(Figtree-Variable.woff2)}"),
            "v7/brand-colors.css": ("text/css", ""),
            "easeui/src/components.css": ("text/css", ""),
            "v7/icons.js": ("application/javascript", ""),
            "v7/goals.js": ("application/javascript", ""),
            "v7/subscriptions.js": ("application/javascript", "'assets/brands/googleone.svg'"),
            "v7/easeui.js": ("application/javascript", ""),
            "assets/fonts/Satoshi-Variable.woff2": ("font/woff2", "satoshi fixture"),
            "assets/fonts/Figtree-Variable.woff2": ("font/woff2", "figtree fixture"),
            "v7/assets/brands/googleone.svg": ("image/svg+xml", "<svg/>"),
        }
        with tempfile.TemporaryDirectory() as directory:
            fixture = Path(directory)
            for name, (_, body) in assets.items():
                file = fixture / name
                file.parent.mkdir(parents=True, exist_ok=True)
                file.write_text(body)
            curl = fixture / "curl"
            curl.write_text("""#!/usr/bin/env python3
import json, os, pathlib, sys, time
if os.environ["MODE"] == "stall":
    time.sleep(5)
origin = os.environ["FIXTURE_ORIGIN"]
assert sys.argv[-1].startswith(origin + "/")
route = sys.argv[-1].removeprefix(origin + "/")
asset = route or "v7/index.html"
if os.environ["MODE"] == "missing-logo" and asset.endswith("/googleone.svg"):
    sys.exit(22)
target = pathlib.Path(sys.argv[sys.argv.index("--output") + 1])
target.write_bytes((pathlib.Path(os.environ["FIXTURE_DIR"]) / asset).read_bytes())
print("200|" + origin + "/" + (route or "v7/") + "|" + json.loads(os.environ["FIXTURE_MIMES"])[asset])
""")
            curl.chmod(0o755)
            sleep = fixture / "sleep"
            sleep.write_text("#!/bin/sh\nexit 0\n")
            sleep.chmod(0o755)
            env = {
                "PATH": f"{fixture}:{os.environ['PATH']}",
                "MODE": mode,
                "FIXTURE_DIR": str(fixture),
                "FIXTURE_ORIGIN": public,
                "FIXTURE_MIMES": json.dumps({name: mime for name, (mime, _) in assets.items()}),
            }
            script = Path(__file__).with_name("verify-pages.sh")
            return subprocess.run(
                ["timeout", "1s" if mode == "stall" else "5s", "bash", str(script), public, str(fixture)],
                capture_output=True, text=True, env=env, timeout=8, check=False,
            )

    def test_verification_checks_google_one_asset(self):
        good = self.check_bundle("valid")
        self.assertEqual(good.returncode, 0, good.stderr)
        self.assertIn("/v7/assets/brands/googleone.svg", good.stdout)
        missing = self.check_bundle("missing-logo")
        self.assertNotEqual(missing.returncode, 0)

    def test_stalled_verification_exits_at_shared_deadline(self):
        self.assertEqual(self.check_bundle("stall").returncode, 124)
