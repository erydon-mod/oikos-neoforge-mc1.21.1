"""Lithotheca schema 1. Keep display names, registry IDs and four search facets independent."""
from collections import defaultdict
from pathlib import Path

# Canonical form and builder vocabulary. Reject any new form until it has an entry.
BATHROOMS = {
    'shower_cubicle': 'shower cubicle spray rain head glass enclosure tray',
    'bath': 'bathtub tub bath taps faucet',
    'sink': 'small sink large sink basin washbasin hand wash pedestal countertop taps',
    'toilet': 'toilet wc lavatory loo flush bowl seat lid',
    'bidet': 'bidet wash basin tap',
}
FORMS = {
    **BATHROOMS,
    'bookshelf': 'bookcase library shelves',
    'bookshelf_door': 'secret hidden passage bookcase library door',
    'wine_rack': 'cellar bottles vintner rack winerack',
    'cabinet': 'cupboard wardrobe display kitchen',
    'sofa': 'couch settee seating armchair upholstery living room sectional modular',
    'chair': 'seat seating dining',
    'table': 'dining coffee low desk',
    'light_switch': 'controller circuit link blinds bronze name plaque gang',
    'spotlight': 'ceiling spot light downlight recessed flush lamp 12cm 20 degree beam',
    'picture_light': 'art gallery painting wall spotlight',
    'table_lamp': 'light bedside shade',
    'desk_lamp': 'light study reading office',
    'flush_ceiling_light': 'flushmount overhead lamp',
    'wall_sconce': 'light wall lamp',
    'pendant_light': 'hanging ceiling lamp',
    'four_poster_bed': 'bedroom canopy bedding linen',
    'bedside_table': 'nightstand bedroom night stand',
    'dressing_table': 'vanity dresser console bedroom',
    'mirror': 'silver reflective looking glass frame',
    'panel_door': 'doorway entrance hinged double leaf archway panelled paneled',
    'panelling': 'paneling wainscot wainscoting dado wall panel',
    'coffered_ceiling': 'coffer soffit ceiling layer layers thin expandable',
    'cornice': 'crown moulding molding trim',
    'wall': 'wall baluster balustrade gallery balusters pier coping stair rail',
    'railing': 'railings balustrade banister bannister railing handrail',
    'blinds': 'shutters slats window venetian shade',
    'window_gothic': 'window pointed lancet tracery leaded light glass casement sill two way mirror',
    'window_modern': 'modern window vertical casement glass sill two way mirror',
    'window_romanesque': 'romanesque window round arch casement glass sill two way mirror',
    'window_byzantine': 'byzantine window sun fan fanlight arch bronze casement glass sill two way mirror',
    'window_french_georgian': 'window French Georgian fanlight sash casement glass sill two way mirror',
    'stairs_spiral_large': 'spiral stairs staircase winding stairwell steps helical large',
    'arch': 'archway opening doorway',
    'arch_layer': 'archway opening doorway vertical layer thin profile expandable',
    'alcove': 'niche recess display',
    'surround': 'fireplace mantel mantle jamb hearth',
    'block': 'full cube', 'layer': 'horizontal slab expandable',
    'layer_vertical': 'wall expandable', 'slice_vertical': 'corner filler expandable',
    'stairs': 'steps stair', 'stairs_shallow_bottom': 'stair steps shallow lower',
    'stairs_shallow_top': 'stair steps shallow upper',
}
LABELS = {'layer_vertical':'Vertical Layer', 'slice_vertical':'Vertical Slice',
          'window_gothic':'Window', 'window_french_georgian':'French Window', 'stairs_spiral_large':'Spiral Stairs',
          'window_modern':'Window', 'window_romanesque':'Window', 'window_byzantine':'Window',
          'stairs_shallow_bottom':'Shallow Stairs', 'stairs_shallow_top':'Shallow Stairs',
          'four_poster_bed':'Four Poster Bed', 'bookshelf_door':'Hidden Bookshelf Door'}
STYLES = ('georgian', 'modern', 'gothic', 'romanesque', 'byzantine')
FLOORS = {'polished':'Polished', 'floorboards':'Floorboards', 'basketweave':'Basketweave',
          'herringbone':'Herringbone'}
LIGHTS = {'picture_light','desk_lamp','table_lamp','wall_sconce','pendant_light','flush_ceiling_light','spotlight'}


def entry(name):
    form = max((suffix for suffix in FORMS if name.endswith('_'+suffix)), key=len)
    tokens = name.split('_')
    style = next((s.title() for s in STYLES if s in tokens), None)
    wood = tokens[0] if tokens[0] in ('oak','walnut','ebony') else None
    material = wood.title() if wood else 'Oak and Walnut' if 'basketweave' in tokens else 'Bronze'
    finish = 'Polished'
    words = ['erydon', 'oikos', FORMS[form]]
    floor = next((label for token,label in FLOORS.items() if token in tokens), None)
    if form in BATHROOMS:
        material, finish = 'Ceramic', 'White'
        words.append('bathroom suite white ceramic bronze fittings water')
        if name == 'georgian_bath':
            words.append('roll top solid bronze')
    elif form == 'spotlight':
        style = 'Modern'
        material = tokens[0].title()
        if tokens[0] in ('black', 'white'):
            finish, material = 'Gloss ' + material, 'Metal'
        words.append('lighting down lighter rim ' + tokens[0])
    elif form == 'railing':
        words.append('fence bars balcony stair rail baluster')
        material = tokens[0].title()
        if material == 'Iron':
            words += ['wrought forged blacksmith']
            finish = 'Forged'
    elif material == 'Bronze':
        if form != 'light_switch':
            words.append('lighting lamp small large')
            if form in ('table_lamp', 'desk_lamp', 'wall_sconce'): words.append('brass')
            if form == 'table_lamp' and style == 'Modern': words.append('square round')
            if form == 'pendant_light': words.append('suspension pendant chain')
            if form == 'wall_sconce': words.append('bracket wall mounted')
            if style == 'Gothic':
                if form == 'table_lamp':
                    finish = 'Silk'
                    words.append('warm grey')
                else:
                    finish = 'Candle'
                    words.append('candleholder candelabra taper wick flame')
                    if form == 'desk_lamp': words.append('grand seven candle candlestick')
                    if form == 'pendant_light': words.append('wheel chandelier')
            elif style == 'Georgian' and form in ('pendant_light','flush_ceiling_light','table_lamp'):
                finish = 'Alabaster'
                words.append('selenephos alabaster' if form == 'table_lamp' else 'selenephos')
    else:
        words.append('wood timber')
        if wood == 'ebony': words.append('macassar ebony dark black striped')
        if form == 'wall': finish = 'Turned'
        if form.startswith('window_'): finish = 'Glazed'
        if floor:
            finish = ('Inlaid ' if style else '') + floor
            if style: words.append('inlay border trim marquetry')
            if floor == 'Basketweave': words.append('oak walnut weave')
            if floor == 'Floorboards': words.append('boards planks')
            if floor != 'Polished' or style: words.append('parquet floor flooring')
            style = style or ('Flooring' if floor != 'Polished' else 'Joinery')
        elif form.startswith('bookshelf'):
            finish = 'Leather' if 'leather' in tokens else 'Alum Tawed'
            style = 'Library'
            if finish == 'Alum Tawed': words.append('white pale parchment')
        elif 'glazed' in tokens:
            style, finish = 'Cabinetry', 'Glazed'
            words.append('glass vitrine')
        elif form == 'wine_rack':
            style = 'Cellar'
            words.insert(3, 'glazed glass bronze hinged doors angled presentation shelf light strip switch')
        elif form == 'blinds':
            style, finish = 'Window Treatments', 'Slatted'
        elif form == 'chair':
            if 'shell' in tokens:
                style, finish = 'Modern', 'Bentwood'
                words.append('eames plywood')
            elif 'thronos' in tokens:
                style, finish = 'Greek', 'Gilt'
                words.append('throne classical meander gold')
            elif 'klismos' in tokens:
                style = 'Greek'
                words.append('classical')
        elif form == 'mirror':
            finish = 'Silver Gloss'
        elif form == 'four_poster_bed':
            words += ['double bed canopy duvet linen', 'sage blue wine charcoal blush ochre']
        elif form == 'sofa' and style == 'Georgian':
            words.append('chesterfield')
        elif form in ('arch','arch_layer','surround','alcove','cornice','panelling','panel_door','coffered_ceiling') and style != 'Modern':
            finish = 'Carved'
    if form in ('sofa', 'four_poster_bed', 'table_lamp'):
        finish = 'Silk'
        words.append('shot silk duck egg burgundy ivory white light grey dark blue moss')
    if not style: raise ValueError(name)
    # Lithotheca rejects the whole profile if any entry exceeds either limit.
    if len(words) > 16 or any(not word.strip() or len(word.encode('utf-16-le')) > 160 for word in words):
        raise ValueError(f'Invalid Lithotheca search terms for {name}: {words}')
    return dict(id='oikos:'+name, category=style, material=material, finish=finish,
                form=LABELS.get(form, form.replace('_',' ').title()), searchTerms=words)


def generate(root, write, ids):
    version = next(line.split('=')[1] for line in (Path(__file__).resolve().parents[1]/'gradle.properties')
                   .read_text().splitlines() if line.startswith('mod_version='))
    if len(ids) != len(set(ids)): raise ValueError('Duplicate catalogue ID')
    entries = [entry(key.removeprefix('oikos:')) for key in sorted(ids)]
    write(root/'assets/oikos/lithotheca.json', dict(schemaVersion=1, modId='oikos', modVersion=version,
          minecraftVersion='1.21.1', loader='fabric', entries=entries))
    tags = defaultdict(list)
    for row in entries:
        key = row['id']
        if row['material'] == 'Ceramic':
            tags['material/ceramic'].append(key)
            tags['color/white'].append(key)
            continue
        metal = row['material'] in ('Bronze', 'Iron', 'Brass', 'Silver', 'Metal')
        tags['material/metal' if metal else 'material/wood'].append(key)
        if metal:
            colour = key.split(':')[1].split('_')[0] if key.endswith('_spotlight') else row['material'].lower()
            tags['color/' + colour].append(key)
            if key.endswith('_spotlight'):
                tags['oikos/spotlights'].append(key)
            if key.endswith('_railing'):
                tags['oikos/railings'].append(key)
            else:
                tags['oikos/switches' if key.endswith('_switch') else 'oikos/lights'].append(key)
        else:
            for wood in ('oak', 'walnut', 'ebony'):
                if key.startswith('oikos:'+wood+'_') or (wood != 'ebony' and key.startswith('oikos:basketweave_')):
                    tags['oikos/'+wood].append(key)
        for suffix,tag in [('blinds','blinds'), ('arch','arches'), ('alcove','alcoves'), ('surround','surrounds'),
                           ('arch_layer','arches'), ('arch_layer','arch_layers'),
                           ('stairs_spiral_large','spiral_stairs'),
                           ('four_poster_bed','four_poster_beds'), ('bedside_table','bedside_tables'),
                           ('dressing_table','dressing_tables'), ('mirror','mirrors'),
                           ('wall','georgian_walls'), ('wine_rack','wine_racks'), ('panel_door','panel_doors'), ('bookshelf_door','hidden_doors'), ('wall_sconce','sconces')]:
            if key.endswith('_'+suffix): tags['oikos/'+tag].append(key)
        if '_window_' in key: tags['oikos/windows'].append(key)
    for label,values in tags.items():
        namespace, tag = label.split('/')
        for kind in ('block','item'):
            write(root/f'data/{namespace}/tags/{kind}/{tag}.json', dict(replace=False, values=values))
