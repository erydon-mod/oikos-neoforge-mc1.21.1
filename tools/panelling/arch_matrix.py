"""Compare the same three-by-four fitted opening in every door and arch style."""
from door_preview import ARCH, fitted, read
from cabinets.preview import COPPER, INK, OUT, font, page, put, render_mesh


def proof():
    styles = ('gothic', 'georgian', 'modern')
    rows = ('dado', 'extra', 'middle', 'crown')
    frames, designs = read()

    def view(door, arch, size, angle=0, yaw=0, pitch=0):
        model = fitted(frames, designs[arch+'_arch'], door, 3, rows, angle, ARCH, True)
        return render_mesh('oak', model, yaw, pitch, size)

    sheet, draw = page('Fitted doors and arches', 2940, 2320)
    draw.text((2882, 116), 'Polished oak doors    /    Walnut arches    /    Three blocks wide, four high',
              font=font(23), fill=COPPER, anchor='rs')
    rule = '#cebfaf'
    draw.line((58, 151, 2882, 151), fill=rule, width=2)
    draw.line((1908, 186, 1908, 2264), fill=rule, width=2)
    for i, style in enumerate(styles):
        draw.text((506+554*i, 190), style.title()+' arch', font=font(35, True), fill=INK, anchor='mt')
        y = 256+682*i
        draw.text((144, y+278), style.title(), font=font(35, True), fill=INK, anchor='mt')
        draw.text((144, y+332), 'D O O R', font=font(21), fill=COPPER, anchor='mt')
        if i:
            draw.line((58, y-21, 1865, y-21), fill=rule, width=2)
        for j, arch in enumerate(styles):
            put(sheet, view(style, arch, 638), 506+554*j, y)

    x = 2424
    draw.text((x, 190), 'Gothic door and arch', font=font(35, True), fill=INK, anchor='mt')
    head = view('gothic', 'gothic', 1200)
    put(sheet, head.crop((0, 0, head.width, 600)), x, 256)
    draw.text((x, 884), 'Pointed head    /    Front view', font=font(23), fill=COPPER, anchor='mt')
    draw.line((1965, 955, 2882, 955), fill=rule, width=2)
    swing = view('gothic', 'gothic', 1200, angle=45, yaw=18, pitch=6)
    swing.thumbnail((916, 1180))
    put(sheet, swing, x, 1590-swing.height//2)
    draw.text((x, 2210), 'Paired leaves    /    Open at 45°', font=font(23), fill=COPPER, anchor='mt')
    sheet.save(OUT/'fitted-arch-matrix.png')


if __name__ == '__main__':
    proof()
