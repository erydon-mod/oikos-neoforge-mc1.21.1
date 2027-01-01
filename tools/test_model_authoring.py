"""Read-only authoring checks. Optional ERYDON_SOURCE enables interop tests."""

import gzip
import hashlib
import json
import os
import runpy
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch

from panelling import inventory

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "src/main/resources/assets/oikos"
ERYDON = os.environ.get("ERYDON_SOURCE")
BANKS = {
    "cabinets": "1f07dd189715739e9f0a1afccc3a3128285218af8c59e09bfe05e2bc61ca5016",
    "chairs": "676d13e547ae2e03a100cea16e8bfd4428df620084cc07f28810a8b41a97ea14",
    "joinery": "ce91fd7239dd821f4c52675b8bf9b4ed035eb5b7ae487148ed5b2fb4bf799763",
    "panelling": "68a0fa17d175e1b455ec6c150111d0dabc9da04420ceb720da0379c4a68fc692",
    "spiral": "d8b5c4c424e9f36743cc86326d9d56f7069d3400a12c4431e009aa4ca03c6d48",
}


class AuthoringTests(unittest.TestCase):
    def test_legacy_geometry_and_inventory_still_load(self):
        for name, expected in BANKS.items():
            data = gzip.decompress((ASSETS / name / "meshes.bin.gz").read_bytes())
            self.assertIn(data[:4], (b"OIK1", b"OIK2"))
            self.assertEqual(expected, hashlib.sha256(data).hexdigest(), name)
        inventory.verify_frozen(ASSETS)
        for style in inventory.FROZEN:
            with self.assertRaisesRegex(ValueError, "Frozen"):
                inventory.inventory(style)
        modern = ASSETS / "models/block/panelling/modern.json"
        self.assertEqual(inventory.inventory("modern"), json.loads(modern.read_bytes())["elements"])

    def test_frozen_routes_cannot_write(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            for script in (ROOT / "tools").rglob("*.cjs"):
                target = root / script.relative_to(ROOT)
                target.parent.mkdir(exist_ok=True, parents=True)
                shutil.copyfile(script, target)
            files = set(root.rglob("*"))
            for family in BANKS:
                for command in (
                    ["node", f"tools/{family}/generate.cjs", "unavailable"],
                    ["node", "-e", f"require('./tools/mesh-writer.cjs')('src/{family}',new Map())"],
                ):
                    run = subprocess.run(command, cwd=root, capture_output=True, text=True)
                    self.assertNotEqual(run.returncode, 0)
                    self.assertIn("Frozen " + family, run.stderr)
                    self.assertEqual(files, set(root.rglob("*")))

    def test_shared_reader_rejects_legacy_displacement_without_losing_real_depth(self):
        subprocess.run(["node", "-e", """
            const assert = require("node:assert/strict");
            const {faces} = require("./tools/joinery/erydon.cjs");
            const element = {from:[0,0,.57], to:[16,16,3.43], faces:{north:{}, south:{}}};
            const model = {elements: [element]};
            assert.deepEqual(faces(model).map(q=>q[0][2]), [.57, 3.43]);
            for (const value of [-.0005,.0005]) {
              element.faces.north.erydon_normal_offset = value;
              const before = JSON.stringify(model);
              assert.throws(()=>faces(model, "sample"), /sample element 0.north/);
              assert.equal(JSON.stringify(model), before);
            }
        """], cwd=ROOT, check=True)

    @unittest.skipUnless(ERYDON, "use ERYDON_SOURCE with the authoring dependencies installed")
    def test_general_export_checks_inlays_before_the_first_write(self):
        generate = runpy.run_path(str(ROOT / "tools/generate.py"))["generate"]
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            assets = root / "assets/oikos"
            for style in inventory.FROZEN:
                name = f"models/block/panelling/{style}.json"
                icon = assets / name
                icon.parent.mkdir(parents=True, exist_ok=True)
                shutil.copyfile(ASSETS / name, icon)

            def snapshot():
                return {p: p.read_bytes() for p in root.rglob("*") if p.is_file()}

            with patch.dict(generate.__globals__, ROOT=root, ASSETS=assets):
                before = snapshot()
                with patch.dict(generate.__globals__, WOODS=("ash",)):
                    with self.assertRaisesRegex(ValueError, "Unsupported cutout floor inlay"):
                        generate()
                self.assertEqual(before, snapshot())
                obj = json.loads(icon.read_bytes())
                obj["elements"][0]["from"][2] += .001
                icon.write_text(json.dumps(obj), encoding="utf8")
                before = snapshot()
                with self.assertRaisesRegex(ValueError, "frozen .* inlay geometry"):
                    generate()
                self.assertEqual(before, snapshot())

    @unittest.skipUnless(ERYDON, "use ERYDON_SOURCE with the authoring dependencies installed")
    def test_inlay_registration_preserves_geometry_and_states(self):
        gen = runpy.run_path(str(ROOT / "tools/generate.py"))["generate"].__globals__
        woods, styles = gen["WOODS"], gen["PANEL_STYLES"]
        model, register = gen["model"], gen["register"]
        patterns = ["basketweave", *(f"{w}_{p}" for w in woods for p in ("herringbone", "floorboards"))]
        previous = None
        with tempfile.TemporaryDirectory() as temp:
            for location in ("first", "second"):
                root = Path(temp) / location
                assets = root / "assets/oikos"
                with patch.dict(gen, ROOT=root, ASSETS=assets):
                    states = {}
                    for pattern in patterns:
                        gen["polished_models"](pattern, register, model, states, parquet=True)
                    for wood in woods:
                        gen["polished_models"](wood, register, model, states)
                    ids = gen["inlaid_models"](woods, styles, states, register, model)
                    self.assertEqual(108, sum(map(len, ids.values())))
                    self.assertEqual(9, len(gen["register_panelling"]()))
                for style in inventory.FROZEN:
                    self.assertFalse((assets / f"models/block/panelling/{style}.json").exists())
                files = {f.relative_to(root): f.read_bytes() for f in root.rglob("*.json")}
                for name, data in files.items():
                    self.assertEqual(json.loads((ASSETS.parents[1] / name).read_bytes()), json.loads(data), name)
                if previous is not None:
                    self.assertEqual(previous, files)
                previous = files

    @unittest.skipUnless(ERYDON, "set ERYDON_SOURCE to check the Georgian wall importer")
    def test_unchanged_georgian_wall_import_is_deterministic(self):
        bank = Path("railings/wall/meshes.bin.gz")
        expected = gzip.decompress((ASSETS / bank).read_bytes())
        with tempfile.TemporaryDirectory() as temp:
            for location in ("first", "second"):
                root = Path(temp) / location
                for script in (ROOT / "tools").rglob("*.cjs"):
                    target = root / script.relative_to(ROOT)
                    target.parent.mkdir(exist_ok=True, parents=True)
                    shutil.copyfile(script, target)
                subprocess.run(["node", "tools/railings/wall.cjs", str(Path(ERYDON).resolve())],
                               cwd=root, check=True, stdout=subprocess.DEVNULL)
                self.assertEqual(expected, gzip.decompress((root / ASSETS.relative_to(ROOT) / bank).read_bytes()))
            # Displace a complete post face in the temporary importer, keeping
            # the input keys, face count and extents of the other groups.
            script = root / "tools/railings/wall.cjs"
            code = script.read_text(encoding="utf8").replace(
                "assert(error<", "for(const p of groups.get('wall/post')[0].pts) p[1]+=.01; assert(error<")
            script.write_text(code, encoding="utf8")
            output = root / ASSETS.relative_to(ROOT) / bank
            output.write_bytes(b"keep")
            run = subprocess.run(["node", "tools/railings/wall.cjs", str(Path(ERYDON).resolve())],
                                 cwd=root, capture_output=True, text=True)
            self.assertNotEqual(run.returncode, 0)
            self.assertIn("Unreviewed Georgian wall", run.stderr)
            self.assertEqual(output.read_bytes(), b"keep")

    @unittest.skipUnless(ERYDON, "set ERYDON_SOURCE to check the timber window importer")
    def test_emitted_windows_are_deterministic_and_reject_unreviewed_depth(self):
        folder = ROOT / "tools/windows"
        with patch.object(sys, "path", [str(folder), *sys.path]):
            build = runpy.run_path(str(folder / "generate.py"))
        generate = build["generate"]
        source = Path(ERYDON)
        generate(source, ASSETS, check=True)
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            for location in ("first", "second"):
                generate(source, root / location)
                for name in ("windows/meshes.bin.gz", "textures/block/window/lead.png"):
                    generated = (root / location / name).read_bytes()
                    unpack = gzip.decompress if name.endswith(".gz") else bytes
                    self.assertEqual(unpack((ASSETS / name).read_bytes()), unpack(generated))
                    if location == "second":
                        self.assertEqual((root / "first" / name).read_bytes(), generated)
            # Alter a whole emitted face after clipping. No banned keyword is
            # present, and topology alone cannot catch the resulting depth step.
            original = build["icons"]

            def changed(bank):
                original(bank)
                _, poly = bank["window/gothic/icon"][0]
                poly[:] = [(x, y, z + 1/1024) for x, y, z in poly]

            with patch.dict(generate.__globals__, icons=changed):
                with self.assertRaisesRegex(ValueError, "Unreviewed timber"):
                    generate(source, root / "invalid")
            self.assertFalse((root / "invalid").exists())

            # A source face with a legacy normal adjustment must be rejected
            # at import, including one that a later clipping pass would hide.
            path = Path("src/main/resources/assets/erydon/models/block/window/gothic/window_gothic_head.json")
            document = json.loads((source / path).read_bytes())
            side, face = next(iter(document["elements"][0]["faces"].items()))
            face["erydon_normal_offset"] = -.0005
            fixture = root / "legacy" / path
            fixture.parent.mkdir(parents=True)
            fixture.write_text(json.dumps(document), encoding="utf8")
            before = fixture.read_bytes()
            with self.assertRaisesRegex(ValueError, f"window_gothic_head.json element 0/{side}"):
                generate(root / "legacy", root / "invalid")
            self.assertEqual(before, fixture.read_bytes())
            self.assertFalse((root / "invalid").exists())


if __name__ == "__main__":
    unittest.main()
