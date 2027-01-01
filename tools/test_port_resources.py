"""Check the standalone catalogue. Set OIKOS_SOURCE to compare with the pinned tree."""
import json
import os
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]
RES = ROOT / 'src/main/resources'
ART = RES / 'assets/oikos'
IDS = {p.stem for p in (ART / 'blockstates').glob('*.json')}
REFERENCE = os.environ.get('OIKOS_SOURCE')


def load(path):
    return json.loads(path.read_bytes())


def files(root):
    return {path.relative_to(root) for path in root.rglob('*') if path.is_file()}


def models(node):
    if isinstance(node, dict):
        for key, value in node.items():
            if key in ('model', 'parent') and isinstance(value, str) and value.startswith('oikos:'):
                yield value.removeprefix('oikos:')
            yield from models(value)
    elif isinstance(node, list):
        for value in node:
            yield from models(value)


class Catalogue(unittest.TestCase):
    def test_block_and_item_models(self):
        self.assertEqual(386, len(IDS))
        self.assertEqual(IDS, {p.stem for p in (ART / 'models/item').glob('*.json')})
        for folder in ('blockstates', 'models'):
            for path in (ART / folder).rglob('*.json'):
                record = load(path)
                for parent in models(record):
                    self.assertTrue((ART / 'models' / (parent + '.json')).is_file(), (path.name, parent))
                for texture in record.get('textures', {}).values():
                    if isinstance(texture, str) and texture.startswith('oikos:'):
                        png = texture.removeprefix('oikos:') + '.png'
                        self.assertTrue((ART / 'textures' / png).is_file(), (path.name, png))
        for path in (ART / 'lang').glob('*.json'):
            self.assertFalse({'block.oikos.' + name for name in IDS} - load(path).keys(), path.name)

    def test_data_paths_and_ids(self):
        data = RES / 'data'
        drops = data / 'oikos/loot_table/blocks'
        self.assertEqual(IDS, {p.stem for p in drops.glob('*.json')})
        for pattern in ('*/tags/blocks', '*/tags/items', '*/loot_tables'):
            self.assertFalse(list(data.glob(pattern)))
        tagged = set()
        for path in data.glob('*/tags/*/**/*.json'):
            for value in load(path)['values']:
                if value.startswith('oikos:'):
                    tagged.add(value.removeprefix('oikos:'))
        self.assertEqual(IDS, tagged)
        for path in drops.glob('*.json'):
            table = load(path)
            self.assertEqual('minecraft:block', table['type'])
            entries = [entry for pool in table['pools'] for entry in pool['entries']]
            self.assertIn('oikos:' + path.stem, [entry.get('name') for entry in entries], path)

    @unittest.skipUnless(REFERENCE, 'Set OIKOS_SOURCE to the pinned 1.20.1 checkout')
    def test_original_art_meshes_models_and_tags(self):
        source = Path(REFERENCE) / 'src/main/resources'
        original = source / 'assets/oikos'
        self.assertEqual(files(original), files(ART))
        for name in files(original):
            if name.as_posix() == 'lithotheca.json':
                # This manifest names the build and target alongside its catalogue.
                properties = dict(line.split('=', 1) for line in (ROOT / 'gradle.properties').read_text().splitlines()
                                  if '=' in line and not line.startswith('#'))
                expected = load(original / name)
                expected.update(modVersion=properties['mod_version'], minecraftVersion=properties['minecraft_version'])
                self.assertEqual(expected, load(ART / name))
            else:
                self.assertEqual((original / name).read_bytes(), (ART / name).read_bytes(), str(name))
        for path in source.glob('data/*/tags/*/**/*.json'):
            dest = path.relative_to(source).as_posix().replace('/tags/blocks/', '/tags/block/')
            dest = dest.replace('/tags/items/', '/tags/item/')
            self.assertEqual(load(path), load(RES / dest), dest)


if __name__ == '__main__':
    unittest.main()
