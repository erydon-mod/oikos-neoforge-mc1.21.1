"""North-facing door study using the production leaves, casing, hardware and arch meshes."""
from pathlib import Path
import json
import sys
from math import ceil, cos, sin, radians

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from cabinets.preview import ASSETS, COPPER, INK, OUT, camera, font, groups, page, project_wood, put, render_mesh
from joinery.preview import assembly, read

# The door owns z=0..64. The adjoining arch owns z=64..128.
ARCH = 64 + 4
GEORGIAN_ARCH = ARCH - 4  # The Georgian feet stand proud of the block face.
ARCH_CENTRE = 64 + 32


OUTLINES = json.loads((ASSETS/'joinery/door-crowns.json').read_text(encoding='utf8'))
FACE = .0625
RAILS = {
    'gothic': [(0,FACE),(4,FACE),(4.8,.95),(6.3,.95),(7.1,FACE),(8.2,FACE),(9.6,3.2)],
    'georgian': [(0,FACE),(3.4,FACE),(4,.85),(4.85,.85),(5.45,.24),(6.15,FACE),(6.85,.24),(7.65,FACE),(8.6,3.2)],
    'modern': [(0,FACE),(5,FACE),(5.25,1.3),(6.5,1.3),(6.75,FACE),(7.6,FACE),(8,3.2)]
}


def head(design, width, height):
    style = section(design,1,1,0,0)['meshes'][0].split('/')[0].removeprefix('arch_')
    return style, min(height, ceil(width/3) if style == 'georgian' else 1 if width < 3 else ceil(2*width/3))


def fitted_planes(design, width, height, col, row):
    style, rows = head(design, width, height)
    line = OUTLINES[f'{style}_{width}x{rows}']
    overlap = .45
    cuts = []
    for (x,y),(u,v) in zip(line,line[1:]):
        dx, dy = u-x, v-y
        norm = np.hypot(dx,dy)
        for sign in ([1] if dy == 0 else [1,-1]):
            nx, ny = sign*dy/norm, dx/norm
            limit = nx*((x if sign == 1 else width*64-x)-64*col) + ny*(64*(row+1)-y) + overlap
            if limit <= min(0, nx)*64:
                return None
            if limit-(max(0,nx)+ny)*64 <= 10:
                cuts.append((nx,ny,limit))
    return cuts


def section(design, width, height, col, row):
    n = design['limit']
    slot = (((width-1)*n+height-1)*n+col)*n+row
    return design['sections'][design['lookup'][slot*2]]


def arch_rim(design, width):
    if width == 1:
        return 4
    n = design['limit']
    base = section(design, width, n, 0, n-1)
    return max(ceil(4*box[3]) for box in base['collision'])


def clearance(boxes):
    heights = np.full(64, 64.)
    for x, y, _, end, *_ in boxes:
        span = heights[max(0,int(x*4+.5)):max(0,int(end*4+.5))]
        np.minimum(span, y*4, out=span)
    return heights


def crown_planes(boxes):
    """Manual Georgian offset before an automatic fit."""
    heights = clearance(boxes)
    if np.all(heights <= 0):
        return None
    usable = heights > 0
    if not np.any(usable & (heights < 64)):
        return ()
    overlap = 1.5
    if usable.sum() < 2:
        return ()
    hull = []
    for k in np.flatnonzero(usable):
        x, y = k+.5, heights[k]
        while len(hull) >= 2:
            a, b = hull[-2]
            c, d = hull[-1]
            if (c-a)*(y-d) < (d-b)*(x-c):
                break
            hull.pop()
        hull.append((x,y))
    # Each plane keeps ax + by <= c. The two vertical edges meet the jambs.
    planes = []
    if hull[0][0] > .5:
        planes.append((-1,0,1.5-hull[0][0]))
    if hull[-1][0] < 63.5:
        planes.append((1,0,hull[-1][0]+1.5))
    for (x,y),(u,v) in zip(hull,hull[1:]):
        slope = (v-y)/(u-x)
        # Allow the same overlap horizontally at a steep spring as at the crown.
        planes.append((-slope, 1, y-slope*x+overlap*max(1,abs(slope))))
    return planes


def clip_polygon(points, planes):
    for a,b,c in planes:
        distances = points[:,0]*a + points[:,1]*b - c
        if distances.max() <= 0:
            continue
        if distances.min() >= 0:
            points = []
            break
        polygon = []
        for k, d in enumerate(distances):
            prev = distances[k-1]
            if prev*d < 0:
                polygon.append(points[k-1] + (points[k]-points[k-1])*prev/(prev-d))
            if d <= 0:
                polygon.append(points[k])
        points = np.asarray(polygon)
    return points


def cap_edges(a, b, h, planes, crown=False):
    edges = []
    outline = clip_polygon(np.array([[a,0],[a,h],[b,h],[b,0]],float), planes)
    for i, (x,y) in enumerate(outline):
        u,v = outline[i-1]
        if (x == u and x in (a,b)) or (y == v and (y == 0 or (y == h and not crown))):
            continue
        edges.append([[p,q,z,(p if abs(x-u)>abs(y-v) else q)/4,(z-28)/4]
                      for p,q,z in [(u,v,35.9375),(x,y,35.9375),(x,y,28.0625),(u,v,28.0625)]])
    return np.zeros(len(edges),dtype=int), np.array(edges).reshape(-1,4,5)


def head_moulding(left, right, planes, style, spring=0):
    """A raised rail, inset band and bevel parallel to the underside of the arch."""
    bounds = np.array([[left,0],[left,64],[right,64],[right,0]],float)
    profile = RAILS[style]
    if spring:
        planes = [*planes, (0,1,spring)]
    sides = [p for p in planes if p[1] == 0]
    edges = [np.array(p)/np.hypot(*p[:2]) for p in planes if p[1] != 0]
    result, materials = [], []
    if spring:
        fill = clip_polygon(bounds, [*planes[:-1], (0,-1,-spring)])
        for i in range(1,len(fill)-1,2):
            xy = fill[[0,i,i+1,min(i+2,len(fill)-1)]]
            for z,step in [(28+FACE,1),(36-FACE,-1)]:
                result.append(np.column_stack((xy,np.full(4,z),xy/4))[::step])
                materials.append(0)
    for line in edges:
        a,b,c = line
        # Split at the bisectors where the next edge becomes nearer.
        region = clip_polygon(bounds, sides + [other-line for other in edges if other is not line])
        if len(region) < 3:
            continue
        for (start,z0),(end,z1) in zip(profile,profile[1:]):
            cut = clip_polygon(region, [(a,b,c-start),(-a,-b,end-c)])
            for i in range(1, len(cut)-1, 2):
                xy = cut[[0,i,i+1,min(i+2,len(cut)-1)]]
                d = c-xy@line[:2]
                z = 28+z0+(z1-z0)*(d-start)/(end-start)
                for face in (np.column_stack((xy,z,xy/4)),np.column_stack((xy,64-z,xy/4))[::-1]):
                    result.append(face)
                    materials.append(int(start == profile[2][0] and style != 'modern'))
    return np.array(materials,dtype=int), np.array(result).reshape(-1,4,5)


def clip_crown(mat, vertices, tile, planes, inset=0, spring=0):
    """Clip the closed mesh before turning the leaf, interpolating UVs at each cut."""
    result, indices = [], []
    field = [(a,b,c-inset) for a,b,c in planes]
    if spring and inset:
        field.append((0,1,spring-inset))
    for i, points in enumerate(vertices):
        points = clip_polygon(points, field if abs(points[0,2]-points[2,2]) < 4 else planes)
        for k in range(1, len(points)-1, 2):
            result.append(points[[0,k,k+1,min(k+2,len(points)-1)]])
            indices.append(i)
    return mat[indices], np.asarray(result).reshape(-1,4,5), tile[indices]


def bank(style, width, parts, angle=0, depth=32, rim=4, arch=None, automatic=False):
    edge_size = 9 if width == 1 and depth == GEORGIAN_ARCH else rim
    meeting = .015 if automatic else .15
    spring = 0
    if automatic and len(parts) == 1 and width >= 3:
        spring = {'gothic':39, 'modern':32}.get(head(arch,width,1)[0],0)
    data = []
    for col in range(width):
        left, right = col == 0, col == width-1
        a, b = (edge_size if left else meeting), (64-edge_size if right else 64-meeting)
        for level, part in enumerate(parts):
            top = level == len(parts)-1
            planes = ()
            if automatic:
                planes = fitted_planes(arch,width,len(parts),col,len(parts)-1-level)
                if planes is None:
                    continue
            elif arch is not None and depth == GEORGIAN_ARCH:
                planes = crown_planes(section(arch,width,len(parts),col,len(parts)-1-level)['collision'])
            def add(geometry, moving=False, carving=False, shift=0, upright=False, cap=False, moulding=False):
                mat, points = geometry
                v = points.copy()
                if cap:
                    # The game drops zero-area intersections at course boundaries.
                    p = v[:,:,:3]
                    area = np.cross(p[:,2]-p[:,0],p[:,3]-p[:,1])
                    keep = np.linalg.norm(area,axis=1) > 1e-7
                    mat, v = mat[keep], v[keep]
                if moulding:
                    front = v[:,:,2].mean(axis=1) < 32
                    tile = (-level % 6)*6 + np.where(front,col,-1-col)%6
                    v[:,:,3] = np.where(front[:,None],v[:,:,0],64-v[:,:,0])/4
                    v[:,:,4] = (64-v[:,:,1])/4
                else:
                    tile = project_wood(v, mat, level, -1-col)
                if upright:
                    points = v[:,:,:3]
                    normals = np.cross(points[:,2]-points[:,0],points[:,3]-points[:,1])
                    vertical = (mat == 0) & (np.argmax(abs(normals),axis=1) != 1)
                    tile[vertical] = (5-tile[vertical]%6)*6 + tile[vertical]//6
                    v[vertical,:,3], v[vertical,:,4] = v[vertical,:,4], 16-v[vertical,:,3]
                x, y, z = (v[:, :, i] for i in range(3))
                z += depth - 32
                x += shift
                if moving and not cap:
                    if carving:
                        x[:] = a+x*(b-a)/64
                        if top and not automatic:
                            y *= 60/64
                    else:
                        x += b-64 if left else a
                        if top:
                            y -= 21
                    if spring:
                        scale = .625 if spring == 39 else .5
                        if carving:
                            y[:] = np.where(y <= 42, scale*y, 64-(64-y)*(64-42*scale)/22)
                        else:
                            y -= 34*(1-scale)
                elif not cap and depth in (ARCH, GEORGIAN_ARCH):
                    z += 4.25 if automatic or edge_size != rim else 1.25
                if planes and not cap:
                    inset = RAILS[style][-2][0] if automatic and carving else 0
                    mat, v, tile = clip_crown(mat, v, tile, planes, inset, spring)
                    x, y, z = (v[:, :, i] for i in range(3))
                if moving:
                    towards_left = col <= width-1-col
                    hinge = rim-64*col if towards_left else 64-rim+64*(width-1-col)
                    turn = radians(angle if towards_left else -angle)
                    dx, dz = x-hinge, z-depth+4
                    if not (left or right):
                        t = angle/90
                        span = 1-.999*t
                        dx *= span
                        if automatic:
                            pivot = 64*(len(parts)-head(arch,width,len(parts))[1]-level)
                            if pivot <= 0:
                                y[:] = pivot+(y-pivot)*span
                        dz = 4 + (dz-4)*(.23+.77*(1-t)**5 if automatic else 1-.65*t)
                    x[:] = hinge + cos(turn)*dx + sin(turn)*dz
                    z[:] = depth-4 + cos(turn)*dz - sin(turn)*dx
                x += 64*col
                y += 64*level
                data.append((mat,v,tile))
            hardware = groups('doors')
            if top and not automatic:
                add(hardware['lintel'])
            for edge, enabled in [('left',left),('right',right)]:
                if enabled:
                    key = edge+('60' if top and not automatic else '64')
                    add(hardware[key],shift=(edge_size-4)*(1 if edge == "left" else -1), upright=True)
            if angle < 90 or left or right:
                key = "bottom" if part == "dado" else part
                if planes:
                    caps = cap_edges(a,b,60 if top and not automatic else 64,planes,top and automatic)
                    if len(caps[0]):
                        add(caps, True, cap=True)
                    if automatic:
                        rail = head_moulding(a,b,planes,style,spring)
                        if len(rail[0]):
                            add(rail, True, cap=True, moulding=True)
                prefix = 'fitted/' if automatic else ''
                for piece in ('uprights','rails'):
                    add(hardware[f'{prefix}{style}/{key}/{piece}'],True,True,upright=piece=='uprights')
                if not level and (left or right):
                    add(hardware[style+('/left' if left else '/right')],True)
    return tuple(np.concatenate(row) for row in zip(*data))


def fitted(frames, design, style, width, parts, angle, depth, automatic=False):
    arch = assembly(frames, design, width, len(parts))
    arch[0][:] = 1 - arch[0]
    arch[1][:,:,2] += 64
    if depth == ARCH and section(design,1,1,0,0)['meshes'][0].startswith('arch_georgian/'):
        depth = GEORGIAN_ARCH
    door = bank(style, width, parts, angle, depth, arch_rim(design, width), design, automatic)
    if angle == 0 and depth in (ARCH, GEORGIAN_ARCH):
        face = door[1][door[0] == 0,:,2].min()
        assert depth-4 <= face <= depth-3.93
        assert door[1][door[0] == 4,:,2].min() < face
    return tuple(np.concatenate((a,b)) for a,b in zip(arch,door))


def placement():
    """Top-down projection of both occupied rows, including the actual grips."""
    image, draw = page('Fitting a panel door', 1420, 940)
    draw.text((1358,115),'Georgian    /    View from above', font=font(23), fill=COPPER, anchor='rs')
    draw.line((58,151,1362,151), fill='#cebfaf', width=2)
    frames, designs = read()
    design = designs['georgian_arch']
    _, frame, _ = assembly(frames, design, 2, 3)
    feet = frame[frame[:,:,1].max(axis=1) <= 64.01].copy()
    feet[:,:,2] += 64
    for x, complete, title in [(380,False,'1    Start one row in front'), (1040,True,'2    Fill the width and height')]:
        draw.text((x,190),title,font=font(32,True),fill=INK,anchor='mt')
        edge, mid = x-256, 522
        def plan(faces, colour):
            for quad in faces:
                draw.polygon([(round(edge+4*p[0]),round(mid+4*(64-p[2]))) for p in quad],fill=colour)
        for y,fill in [(mid-256,'#d9e4df'),(mid,'#f2dfbf')]:
            draw.rectangle((edge,y,edge+512,y+256),fill=fill,outline='#94836c',width=2)
            for k in range(0,256,14):
                draw.line((x,y+k,x,y+k+7),fill='#ad9e8b',width=2)
        plan(feet, '#516e67')
        parts = ('dado','middle','crown')
        if complete:
            mats, door, _ = bank('georgian',2,parts,0,GEORGIAN_ARCH,arch_rim(design,2),design,True)
        else:
            mats, door, _ = bank('georgian',1,parts)
            centre = x+128
            draw.ellipse((centre-28,622,centre+28,678),outline=COPPER,width=3)
            draw.line((centre-14,650,centre+14,650),fill=COPPER,width=4)
            draw.line((centre,636,centre,664),fill=COPPER,width=4)
        base = door[:,:,1].max(axis=1) <= 64.01
        plan(door[base & (mats != 4)], '#563928')
        plan(door[base & (mats == 4)], '#be7d24')
        if complete:
            assert abs(door[base & (mats == 0),:,2].min() - feet[:,:,2].min()) < .07
            for centre in [x-128,x+128]:
                draw.line((centre,673,centre,570), fill=COPPER, width=4)
                draw.polygon([(centre,551),(centre-11,574),(centre+11,574)],fill=COPPER)
        for y,colour,label in [(346,'#314c45','Arch'),(726,'#70411e','Door')]:
            for centre in [x-128,x+128]:
                name = 'Next block' if not complete and label == 'Door' and centre > x else label+' block'
                draw.text((centre,y),name,font=font(23),fill=colour,anchor='mm')
        draw.text((x,807),'Player side',font=font(23),fill=COPPER,anchor='mt')
    draw.text((710,877),'The finished door sits flush with the arch automatically. The handles project towards you.',
              font=font(26),fill=INK,anchor='mm')
    image.save(OUT/'panel-door-placement.png')


def fitted_proof():
    image, draw = page('Fitted panel doors', 2460, 2040)
    draw.text((2402,116),'Closed, opening and open    /    Automatic arch fit',
              font=font(23),fill=COPPER,anchor='rs')
    for y in (151,987,1552):
        draw.line((58,y,2402,y),fill='#cebfaf',width=2)
    frames, designs = read()
    for i, style in enumerate(('modern','georgian','gothic')):
        x = 440+i*790
        draw.text((x,188),style.title(),font=font(36,True),fill=INK,anchor='mt')
        design = designs[style+'_arch']
        def view(width, wood, angle, yaw, dx, y, size):
            parts = ('dado','middle','crown') if width < 3 else ('dado','extra','middle','crown')
            model = fitted(frames,design,style,width,parts,angle,ARCH,True)
            put(image,render_mesh(wood,model,yaw,6,size),x+dx,y)
        view(2,'walnut',0,10,-136,250,636)
        view(2,'walnut',50,14,234,250,302)
        view(2,'walnut',90,32,234,584,302)
        for angle,yaw,dx in [(0,9,-253),(48,12,-17),(90,28,230)]:
            view(1,'oak',angle,yaw,dx,1024,434)
        view(3,'ebony',0,10,-185,1591,344)
        view(3,'ebony',61,21,183,1591,344)
        for y, label in [(924,'Paired walnut doors    /    Oak arch'),
                         (1491,'Single oak door    /    Walnut arch'), (1968,'Ebony doors    /    Three-block oak arch')]:
            draw.text((x,y),label,font=font(24),fill=COPPER,anchor='mt')
    image.save(OUT/'fitted-panel-doors.png')


def proof():
    image, draw = page('Panel doors', 2130, 1980)
    draw.text((2070,116),'Modern, Georgian and Gothic    /    Both faces carved',
              font=font(23), fill=COPPER, anchor='rs')
    draw.line((58,151,2072,151),fill='#cebfaf',width=2)
    frames, designs = read()
    for i, style in enumerate(('modern', 'georgian', 'gothic')):
        x = 395 + 670*i
        draw.text((x,180), style.title(), font=font(34,True), fill=INK, anchor='mt')
        for j, (wood, count, angle, yaw, offset) in enumerate([
            ('walnut',1,0,8,-160), ('walnut',1,90,32,135),
            ('oak',2,0,6,-151), ('oak',2,58,15,160)]):
            model = bank(style,count,('bottom','top'),angle)
            view = render_mesh(wood,model,yaw,6,390 if j<2 else 289)
            put(image,view,x+offset,(240 if j<2 else 744))
        for y, label in [(650,'Walnut    /    Single leaf'),(1050,'Oak    /    Paired leaves')]:
            draw.text((x,y), label,font=font(22),fill=COPPER,anchor='mt')
        for shift,parts,yaw,size in [(-204,('single',),-8,175),
                                     (0,('dado','extra','middle','crown'),8,294),
                                     (190,('bottom','top'),170,294)]:
            model = bank(style,1,parts)
            put(image,render_mesh('ebony',model,yaw,6,size),x+shift,1444-size)
        draw.text((x,1466),'Ebony    /    Low, tall and reverse face',font=font(22),fill=COPPER,anchor='mt')
        # Oak around an ebony leaf makes the difference in depth visible.
        design = designs[style+'_arch']
        for shift,depth,label in [(-156,ARCH,'arch'),(156,ARCH_CENTRE,'arch_centre')]:
            model = fitted(frames, design, style, 3, ('dado','middle','crown'), 0, depth)
            view = render_mesh('ebony',model,25,7,300)
            put(image,view,x+shift,1560)
            draw.text((x+shift,1886),label,font=font(22),fill=COPPER,anchor='mt')
    image.save(OUT/'panel-doors.png')


def ironmongery():
    """Front castings from the production mesh on a flat sample of each wood."""
    img, draw = page('Door furniture', 1560, 925)
    draw.text((1500,115),'Polished bronze    /    Walnut and oak',font=font(23),fill=COPPER,anchor='rs')
    draw.line((58,151,1502,151),fill='#cebfaf',width=2)
    for i,(style,label) in enumerate([('modern','Straight lever'), ('georgian','Bun knob'), ('gothic','Drop pull')]):
        x = 299+480*i
        draw.text((x,181),style.title(),font=font(33,True),fill=INK,anchor='mt')
        draw.text((x,231),label,font=font(21),fill=COPPER,anchor='mt')
        kinds,v = groups('doors')[style+'/left']
        front = v[:,:,2].mean(axis=1) < 32
        hardware = v[front].copy()
        hardware[:,:,0] += 4 if i == 0 else 0
        hardware[:,:,0] -= 26.5
        hardware[:,:,1] -= 21
        # Use a small timber swatch so all three fittings appear at the same scale.
        wood = np.array([[[x,y,28,0,0] for x,y in [(19,24),(19,40),(45,40),(45,24)]]],dtype=float)
        geometry = np.concatenate(([0],kinds[front])), np.concatenate((wood,hardware))
        for row,(timber,yaw) in enumerate([('walnut', 0 if style == 'modern' else -12), ('oak',38)]):
            tiles = project_wood(geometry[1],geometry[0],row)
            yaw, pitch = (yaw,9) if row == 0 else (yaw,14)
            xy = (geometry[1][:,:,:3] @ camera(yaw,pitch).T)[:,:,:2]
            size = 16*np.ptp(xy,axis=(0,1)).max()
            put(img,render_mesh(timber,(*geometry,tiles),yaw,pitch,size),x,279+row*307)
    img.save(OUT/'door-ironmongery.png')


def swing_frame(step):
    # Match HingeMotion's seven ticks and keep the camera fixed on the threshold.
    t = step/14
    angle = 90*t*t*(3-2*t)
    img, draw = page('Panel doors', 1290, 654)
    draw.text((1234, 115), 'Opening and closing    /    Seven ticks', font=font(22), fill=COPPER, anchor='rs')
    draw.line((58, 151, 1232, 151), fill='#cebfaf', width=2)
    for x, style, width, wood, title in [
            (188, 'modern', 1, 'walnut', 'Modern'),
            (536, 'georgian', 2, 'oak', 'Georgian'),
            (1001, 'gothic', 3, 'ebony', 'Gothic')]:
        if width == 3:
            meshes, designs = read()
            model = fitted(meshes, designs['gothic_arch'], style, width, ('dado','middle','crown'), angle, ARCH)
        else:
            model = bank(style, width, ('bottom','top'), angle)
        yaw, pitch = 16, 6
        scale = 1.78 if width == 3 else 2.7
        points = (model[1][:,:,:3]-[width*32,0,96 if width == 3 else 32]) @ camera(yaw,pitch).T
        low = points.min(axis=(0,1))
        extent = (points.max(axis=(0,1))-low)[:2].max()
        view = render_mesh(wood, model, yaw, pitch, scale*extent)
        img.paste(view, (round(x+scale*low[0]), round(538+scale*low[1])), view)
        draw.text((x,578),title,font=font(27,True),fill=INK,anchor='mt')
    return img


def swing():
    from concurrent.futures import ProcessPoolExecutor
    with ProcessPoolExecutor(max_workers=3) as pool:
        frames = list(pool.map(swing_frame, range(15)))
    # Share the timber palette to keep stationary trim, grain and labels stable.
    from PIL import Image
    palette = frames[0].quantize(colors=256)
    frames = [frame.quantize(palette=palette, dither=Image.Dither.NONE) for frame in frames]
    sequence = frames + frames[-2:0:-1]
    times = [1250 if i % 14 == 0 else 30 if i % 2 else 20 for i in range(len(sequence))]
    frames[0].save(OUT/'panel-door-swing.gif',save_all=True,append_images=sequence[1:],loop=0,duration=times)


if __name__ == '__main__':
    if '--swing' in sys.argv:
        swing()
    elif '--fitted' in sys.argv:
        placement()
        fitted_proof()
    else:
        proof()
        ironmongery()
