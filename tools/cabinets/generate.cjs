'use strict';
require('../frozen-geometry.cjs')('cabinets');
const path = require('node:path');
const writeMeshes = require('../mesh-writer.cjs');
const casework = require('./casework.cjs');
const { mesh } = require('./surfaces.cjs');
const { objects, profiles } = require('./displays.cjs');
const materials = require('./materials.cjs');
const assets = path.resolve(__dirname, '../../src/main/resources/assets/oikos');
const groups = new Map();
for (const style of ['modern', 'gothic', 'georgian', 'glazed']) {
  for (const segment of ['single', 'bottom', 'top', 'base', 'extra', 'middle', 'crown']) {
    const pieces = casework(style, segment);
    const slice = segment === 'middle' ? 'bottom' : segment === 'crown' ? 'top' : segment;
    for (const part of ['case', 'left', 'right']) {
      // The raised pair retains the upper case. Base and extra share single leaves.
      if (segment === 'crown' && part === 'case') continue;
      const selected = pieces.filter((o) => o.part === part);
      if (selected.length) groups.set(style + '/' + segment + '/' + part, mesh(selected, slice));
    }
  }
}
for (let i = 0; i < 10; i++) {
  groups.set('display/' + i, mesh(require('./silhouettes.cjs')(i)));
  groups.set('detail/' + i, mesh(profiles(objects(i))));
}

writeMeshes(assets + '/cabinets', groups, materials.uv);
require('./fallback.cjs')(assets);
materials.save(assets + '/textures/block/cabinet');
