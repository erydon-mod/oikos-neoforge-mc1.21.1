"""Read-only checks of the packed OIK1 bathroom library in native 64th-block units."""
from collections import Counter
from pathlib import Path
import sys
import unittest

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from cabinets.preview import groups


STYLES = ('modern', 'georgian', 'gothic')
CERAMIC, GLASS, BRONZE, WATER, JET = range(2, 7)


def normals(points):
    return np.cross(points[:, 2] - points[:, 0], points[:, 3] - points[:, 1])


def plane_faces(points, axis, value):
    flat = points[(points[:, :, axis] == value).all(axis=1)]
    return {tuple(sorted(map(tuple, np.delete(face, axis, axis=1)))) for face in flat}


def seam_edges(kinds, faces, y, flip=False):
    """Directed boundaries across a stack, with materials kept distinct."""
    edges = Counter()
    for kind, face in zip(kinds, faces):
        for i, (x, h, z) in enumerate(face):
            X, H, Z = face[(i+1) % 4]
            if h == y == H and (x, z) != (X, Z):
                edges[kind, ((X, Z), (x, z)) if flip else ((x, z), (X, Z))] += 1
    return edges


class BathroomGeometry(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.bank = groups('bathroom')

    def mesh(self, name):
        kinds, coords = self.bank[name]
        return kinds, coords[:, :, :3]

    def test_profile_dimensions(self):
        for style in STYLES:
            for fixture, top in [('toilet', 86), ('bidet', 64), ('sink', 76), ('large_sink', 76)]:
                name = style + '_' + fixture + '/'
                with self.subTest(name=name):
                    kinds, shell = self.mesh(name + 'base')
                    self.assertEqual(shell[:, :, 1].min(), 0, name)
                    self.assertEqual(shell[:, :, 1].max(), top, name)
                    _, wet = self.mesh(name + 'on')
                    # Locate the flat ceramic surface, excluding tap caps and cisterns.
                    rim = 64 if fixture.endswith('sink') else 52
                    part = shell[(kinds == CERAMIC) & (shell[:, :, 2].min(axis=1) < 25)]
                    self.assertTrue(plane_faces(part, 1, rim))
                    if fixture == 'toilet':
                        self.assertEqual(wet[:, :, 1].max(), 86)
                        self.assertEqual(wet[:, :, 1].min(), 44)
                        _, lid = self.mesh(name + 'off')
                        self.assertEqual(lid[:, :, 1].max(), 55)
                    elif fixture.endswith('sink'):
                        _, counter = self.mesh(name + 'counter/base')
                        self.assertEqual(counter[:, :, 1].min(), 0)
                        expected = 25.55 if style == 'modern' else 26.66
                        self.assertAlmostEqual(counter[:, :, 1].max(), expected, delta=.01)
                        self.assertEqual(wet[:, :, 1].min(), 59)
                        _, wet_counter = self.mesh(name + 'counter/on')
                        self.assertEqual(wet_counter[:, :, 1].min(), 10)
                        for section in ('base', 'on', 'counter/base', 'counter/on'):
                            self.assertNotIn(name + section + '2', self.bank)
                        half_width = 48 if fixture == 'large_sink' else 28
                        for body in (shell, counter):
                            self.assertEqual(body[:, :, 0].min(), 32-half_width)
                            self.assertEqual(body[:, :, 0].max(), 32+half_width)
                    else:
                        self.assertEqual(wet[:, :, 1].min(), 46)

    def test_bath_fittings_are_independent_of_the_shell(self):
        for style in STYLES:
            name = style + '_bath/'
            kinds, fittings = self.mesh(name + 'tap')
            water, stream = self.mesh(name + 'jet')
            self.assertTrue((water == WATER).all())
            self.assertTrue((kinds == BRONZE).any())
            self.assertEqual(stream[:, :, 1].min(), 32)
            for axis, centre in ((0, 32), (2, 44)):
                self.assertEqual(stream[:, :, axis].min()+stream[:, :, axis].max(), 2*centre)
            for mask in range(4):
                key = name + (f'join{mask}/' if mask else '')
                for suffix in ('', '2'):
                    materials, _ = self.mesh(key+'base'+suffix)
                    self.assertTrue((materials == CERAMIC).all())
                    _, pool = self.mesh(key+'on'+suffix)
                    self.assertTrue((pool[:, :, 1] == 32).all())
            # The valve feet must sit on ceramic for a single bath, an even
            # run whose centre is a seam, and a run with a flat centre bay.
            feet = fittings[(fittings[:, :, 1] == 38).all(axis=1)]
            self.assertGreater(len(feet), 0)
            for width in (1, 2, 3, 4):
                deck = []
                for i in range(width):
                    mask = int(i > 0) + 2*int(i < width-1)
                    key = name + (f'join{mask}/' if mask else '')
                    _, rear = self.mesh(key+'base2')
                    deck.extend(rear[(rear[:, :, 1] == 38).all(axis=1)] + [(i-(width-1)/2)*64, 0, 0])
                deck = np.array(deck)
                edge = np.roll(deck, -1, axis=1)-deck
                for point in np.unique(feet.reshape(-1, 3), axis=0):
                    side = np.cross(edge, point-deck)[:, :, 1]
                    self.assertTrue((side >= 0).all(axis=1).any(), (style, width, point))

    def test_all_shower_neighbours(self):
        for style in STYLES:
            for mask in range(16):
                name = style + '_shower_cubicle/' + (f'join{mask}/' if mask else '')
                with self.subTest(name=name):
                    lower, tray = self.mesh(name + 'base')
                    upper, head = self.mesh(name + 'base2')
                    frame, insert = self.mesh(name + 'base3')
                    wet, spray = self.mesh(name + 'on')
                    jets, streams = self.mesh(name + 'on2')
                    drops, flow = self.mesh(name + 'on3')
                    rear = not (mask & 8)
                    self.assertEqual(bool(np.any(upper == CERAMIC)), rear)
                    self.assertEqual(bool(np.any(jets == JET)), rear)
                    self.assertEqual(bool(np.any(wet == JET)), rear)
                    self.assertEqual(len(flow), 13*4 if rear else 0)
                    self.assertTrue((drops == JET).all())
                    self.assertEqual(tray[:, :, 1].max() == 67, rear)
                    for tags, part, top, end in ((frame, insert, upper, head), (drops, flow, jets, streams)):
                        self.assertTrue((part[:, :, 1].min(axis=1) == 0).all())
                        self.assertTrue((part[:, :, 1].max(axis=1) == 64).all())
                        self.assertEqual(seam_edges(tags, part, 0), seam_edges(top, end, 0))
                        self.assertEqual(seam_edges(tags, part, 0), seam_edges(tags, part, 64, flip=True))
                    self.assertEqual(seam_edges(wet, spray, 64, flip=True), seam_edges(drops, flow, 0))
                    # Only the riser enters the valve box. Every other lower
                    # boundary must continue through the middle section.
                    ends = seam_edges(frame, insert, 0)
                    riser = [k for k in ends if all(abs(x-32) < 2 and abs(z-57) < 2 for x, z in k[1])]
                    self.assertEqual(bool(riser), rear)
                    for k in riser:
                        del ends[k]
                    self.assertEqual(ends, seam_edges(lower, tray, 64, flip=True))
                    self.assertFalse(plane_faces(tray, 1, 64) & plane_faces(head, 1, 0))
                    glass = head[upper == GLASS]
                    self.assertEqual(set(glass[:, 0, 0]), {x for bit, x in [(1, 2), (2, 62)] if not mask & bit})
                    self.assertTrue(np.all(normals(glass)[:, 1:] == 0))
                    pool = spray[wet == WATER]
                    self.assertEqual(len(pool), 1)
                    self.assertTrue((pool[:, :, 1] == 4).all())
                    self.assertGreater(normals(pool)[0, 1], 0)
                    for bit, axis, edge in [(1, 0, 0), (2, 0, 64), (4, 2, 0), (8, 2, 64)]:
                        self.assertEqual(bool((pool[:, :, axis] == edge).any()), bool(mask & bit))
                        if mask & bit:
                            for part in (tray, insert, head, spray, flow, streams):
                                self.assertFalse(plane_faces(part, axis, edge))
                    if mask == 15:
                        self.assertEqual(len(tray), 2)
                        self.assertEqual(len(head), 0)

    def test_winding_bounds_and_liquid_seams(self):
        for name in self.bank:
            with self.subTest(name=name):
                tags, points = self.mesh(name)
                extra = 16 if '_large_sink/' in name and not name.endswith('/icon') else 0
                self.assertTrue(np.all(points >= [-extra, 0, 0]))
                self.assertTrue(np.all(points[:, :, (0, 2)] <= [64+extra, 64]))
                height = 64
                if not name.endswith('/icon'):
                    if '_sink/' in name and '/counter/' not in name:
                        height = 76
                    elif '_toilet/' in name:
                        height = 86
                    elif '_shower_cubicle/' in name and name.endswith('/base'):
                        height = 67
                self.assertTrue(np.all(points[:, :, 1] <= height))
                self.assertTrue(np.all(np.linalg.norm(normals(points), axis=1) > 0))
                # Packed triangles repeat one corner. Quads must never fold back over their diagonal.
                a = np.cross(points[:, 1]-points[:, 0], points[:, 2]-points[:, 0])
                b = np.cross(points[:, 2]-points[:, 0], points[:, 3]-points[:, 0])
                self.assertTrue(np.all(np.sum(a*b, axis=1) >= 0))
                liquid = points[(tags == WATER) | (tags == JET)]
                y = liquid[:, :, 1]
                self.assertFalse(np.any((y.min(axis=1) < 64) & (y.max(axis=1) > 64)))


if __name__ == '__main__':
    unittest.main()
