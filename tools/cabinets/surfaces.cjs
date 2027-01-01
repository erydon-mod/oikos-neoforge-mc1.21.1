'use strict';

// Rotations are composed in the prop's local coordinates before the case
// is divided into the 64-texel slabs which belong to each world position.
function rotate(item) {
  if (!item.rot) return (point) => point;
  const { x, y, z, w, h, d } = item;
  const [px, py, pz] = item.pivot || [x + w / 2, y + h / 2, z + d / 2];
  const [sx, sy, sz] = item.rot.map((a) => Math.sin((a * Math.PI) / 180));
  const [cx, cy, cz] = item.rot.map((a) => Math.cos((a * Math.PI) / 180));
  return ([u, v, t]) => {
    u -= px;
    v -= py;
    t -= pz;
    [v, t] = [cx * v - sx * t, sx * v + cx * t];
    [u, t] = [cy * u + sy * t, cy * t - sy * u];
    [u, v] = [cz * u - sz * v, sz * u + cz * v];
    return [u + px, v + py, t + pz];
  };
}

function surfaces(item, emit) {
  const { x, y, z, w, h, d, m, slope: r = 0, ends = 3 } = item;
  const apply = rotate(item);
  function quad(verts, material = m) {
    emit(verts.map(apply), material);
  }
  if (item.turn) {
    const [rx, tx, rz, tz, count] = item.turn;
    const ring = (u, v, b) =>
      Array.from({ length: count }, (_, i) => {
        const a = ((i - 0.5) * Math.PI * 2) / count;
        const k = item.flute && i % 2 ? item.flute : 1;
        return [x + w / 2 + k * u * Math.sin(a), b, z + d / 2 - k * v * Math.cos(a)];
      });
    const lo = ring(rx, rz, y),
      hi = ring(tx, tz, y + h);
    for (let i = 0; i < count; i++) {
      const j = (i + 1) % count;
      quad([hi[i], hi[j], lo[j], lo[i]], item.rim?.[i] || m);
    }
    // Strip the even polygon into planar quads. Avoid triangle fans with
    // coincident vertices, which can produce unstable normals in shaders.
    for (let i = 0; i < count / 2 - 1; i++) {
      const j = count - 1 - i;
      if (item.top !== false) quad([hi[j], hi[j - 1], hi[i + 1], hi[i]]);
      if (item.bottom !== false) quad([lo[i], lo[i + 1], lo[j - 1], lo[j]]);
    }
    return;
  }
  const u = x + w,
    v = y + h,
    e = z + d;
  const [a, b, c, l, p, q, t, s] = item.points || [
    [x + r, v - r, z],
    [u - r, v - r, z],
    [u - r, y + r, z],
    [x + r, y + r, z],
    [x, v, e],
    [u, v, e],
    [u, y, e],
    [x, y, e],
  ];
  quad([a, b, c, l]);
  if (item.panel || m === 'inlay') return;
  if (item.soffit) {
    quad([q, p, s, t]);
    quad([l, c, t, s]);
    return;
  }
  if (item.hinge) {
    if (x < 32) quad([b, q, t, c]);
    else quad([p, a, l, s]);
    return;
  }
  if (m === 'glass') {
    quad([q, p, s, t]);
    return;
  }
  if (ends & 2) quad([b, q, t, c]);
  if (!item.points || m === 'brass') quad([q, p, s, t]);
  if (ends & 1) quad([p, a, l, s]);
  quad([p, q, b, a]);
  quad([l, c, t, s]);
}

// A face which straddles the join must have identical edge positions on
// both sides, including the little mitres either side of a Georgian panel.
function split(points, top) {
  const result = [];
  for (let i = 0; i < points.length; i++) {
    const a = points[i],
      b = points[(i + 1) % points.length];
    if (top ? a[1] >= 64 : a[1] <= 64) result.push(a);
    if ((a[1] - 64) * (b[1] - 64) < 0) {
      const t = (64 - a[1]) / (b[1] - a[1]);
      result.push([a[0] + (b[0] - a[0]) * t, 64, a[2] + (b[2] - a[2]) * t]);
    }
  }
  if (top) return result.map(([x, y, z]) => [x, y - 64, z]);
  return result;
}

function normal([a, b, , d]) {
  const x = b[0] - a[0],
    y = b[1] - a[1],
    z = b[2] - a[2];
  const X = d[0] - a[0],
    Y = d[1] - a[1],
    Z = d[2] - a[2];
  return [y * Z - z * Y, z * X - x * Z, x * Y - y * X];
}

function round(pts) {
  return pts.map((v) => v.map((u) => Math.round(u * 256) / 256));
}

function quads(points, emit) {
  const p = round(points);
  if (p.length === 3 || p.length === 5) {
    const [a, b, c] = p;
    emit([a, b, round([b.map((v, k) => (v + c[k]) / 2)])[0], c]);
    p.splice(1, 1);
  }
  if (p.length === 4) emit(p);
}

// Reject backs which cannot face any point of the opening. This is done
// once here, never on the render thread or as the player moves.
function throughOpening(pts, [x, y, z]) {
  const [u, v, w] = pts[0];
  const lower = pts.every((p) => p[1] < 32);
  return x * ((x > 0 ? 61 : 3) - u) + y * ((y > 0 ? (lower ? 31 : 61) : lower ? 5 : 33) - v) + z * (4.5 - w) > 0;
}

// Elide a surface against a larger solid, e.g. the underside of a rail
// sitting on its stile. Never cull against another moving part.
function covered(solids, pts, normal) {
  return solids.some(({ x, y, z, w, h, d }) =>
    pts.every(([a, b, c]) => {
      a += normal[0] * 0.008;
      b += normal[1] * 0.008;
      c += normal[2] * 0.008;
      return (
        a >= x - 0.002 &&
        a <= x + w + 0.002 &&
        b >= y - 0.002 &&
        b <= y + h + 0.002 &&
        c >= z - 0.002 &&
        c <= z + d + 0.002
      );
    }),
  );
}

// A tilted solid (a folded towel, for example) can hide other faces even
// when it does not fill an axis-aligned box. Bound only convex, opaque
// pieces by their outward planes, in the same coordinates as the mesh.
const opaque = (m) => !['glass', 'glassware', 'jade', 'inlay'].includes(m);
const dot = (a, b) => a[0] * b[0] + a[1] * b[1] + a[2] * b[2];

function convex(item) {
  if (!opaque(item.m) || item.points || item.panel || item.hinge || item.soffit) return false;
  if (!item.turn) return (item.slope || item.rot) && (item.ends ?? 3) === 3;
  // Only closed, unfluted turns with planar sides can safely occlude.
  const [rx, tx, rz, tz] = item.turn;
  return !item.flute && item.top !== false && item.bottom !== false && rx * tz === tx * rz;
}

function planes(item) {
  const result = [];
  surfaces(item, (points) => {
    const n = normal(points), length = Math.hypot(...n);
    if (length < 1e-6) return;
    const unit = n.map((v) => v / length);
    result.push([unit, dot(unit, points[0])]);
  });
  return result.length >= 6 ? result : null;
}

function mesh(items, segment) {
  const result = [];
  const solids = items.filter((o) => !o.turn && !o.rot && !o.points && !o.panel && !o.slope && o.m !== 'glass');
  const tilted = items.filter(convex).map(planes).filter(Boolean);
  for (const item of items) {
    surfaces(item, (points, m) => {
      const top = segment === 'top';
      if (
        (top && points.every((p) => p[1] <= 64) && points.some((p) => p[1] < 64)) ||
        (!top && points.every((p) => p[1] >= 64) && points.some((p) => p[1] > 64))
      )
        return;
      if (top || segment === 'bottom') {
        if (points.every((p) => p[1] === 64) && normal(points)[1] > 0 === top) return;
        points = split(points, top);
      }
      quads(points, (pts) => {
        const n = normal(pts),
          length = Math.hypot(...n);
        if (length < 1e-6) return;
        const unit = n.map((v) => v / length);
        if (!segment && !throughOpening(pts, n)) return;
        const world = top ? pts.map(([x, y, z]) => [x, y + 64, z]) : pts;
        if (covered(solids, world, unit)) return;
        if (opaque(m) && tilted.some((body) => body.every(([axis, distance]) => {
          const limit = distance + 0.002 - Math.max(0, dot(axis, unit) * 0.008);
          return world.every((p) => dot(axis, p) <= limit);
        }))) return;
        result.push({ pts, unit, m });
      });
    });
  }
  return result;
}
module.exports = { mesh, normal };
