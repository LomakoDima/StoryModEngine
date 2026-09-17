import json
import math
import os
import re
import sys
import xml.etree.ElementTree as ET

from PIL import Image, ImageDraw

SOURCE = sys.argv[1] if len(sys.argv) > 1 else r'C:\Users\lomak\OneDrive\Documents\ProgrammingProjects\game-editor-icons'
TARGET = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'assets', 'storymodengine', 'textures', 'gui')
PREVIEW = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'editor_icons_preview.png')

CELL = 48
COLUMNS = 8
SUPER = 8
VIEW = 24.0

TOKEN = re.compile(r'[A-Za-z]|[-+]?(?:\d*\.\d+|\d+\.?)(?:[eE][-+]?\d+)?')


def arc_points(x1, y1, rx, ry, phi, large, sweep, x2, y2):
    if rx == 0 or ry == 0:
        return [(x2, y2)]
    phi = math.radians(phi)
    cp, sp = math.cos(phi), math.sin(phi)
    dx, dy = (x1 - x2) / 2, (y1 - y2) / 2
    x1p = cp * dx + sp * dy
    y1p = -sp * dx + cp * dy
    rx, ry = abs(rx), abs(ry)
    lam = (x1p * x1p) / (rx * rx) + (y1p * y1p) / (ry * ry)
    if lam > 1:
        s = math.sqrt(lam)
        rx *= s
        ry *= s
    num = rx * rx * ry * ry - rx * rx * y1p * y1p - ry * ry * x1p * x1p
    den = rx * rx * y1p * y1p + ry * ry * x1p * x1p
    coef = math.sqrt(max(0.0, num / den)) if den else 0.0
    if large == sweep:
        coef = -coef
    cxp = coef * rx * y1p / ry
    cyp = -coef * ry * x1p / rx
    cx = cp * cxp - sp * cyp + (x1 + x2) / 2
    cy = sp * cxp + cp * cyp + (y1 + y2) / 2

    def angle(ux, uy, vx, vy):
        a = math.atan2(ux * vy - uy * vx, ux * vx + uy * vy)
        return a

    t1 = angle(1, 0, (x1p - cxp) / rx, (y1p - cyp) / ry)
    dt = angle((x1p - cxp) / rx, (y1p - cyp) / ry, (-x1p - cxp) / rx, (-y1p - cyp) / ry)
    if not sweep and dt > 0:
        dt -= 2 * math.pi
    elif sweep and dt < 0:
        dt += 2 * math.pi
    steps = max(4, int(abs(dt) / (math.pi / 24)))
    out = []
    for i in range(1, steps + 1):
        t = t1 + dt * i / steps
        x = rx * math.cos(t)
        y = ry * math.sin(t)
        out.append((cp * x - sp * y + cx, sp * x + cp * y + cy))
    return out


def cubic(p0, p1, p2, p3, steps=16):
    out = []
    for i in range(1, steps + 1):
        t = i / steps
        mt = 1 - t
        x = mt ** 3 * p0[0] + 3 * mt * mt * t * p1[0] + 3 * mt * t * t * p2[0] + t ** 3 * p3[0]
        y = mt ** 3 * p0[1] + 3 * mt * mt * t * p1[1] + 3 * mt * t * t * p2[1] + t ** 3 * p3[1]
        out.append((x, y))
    return out


def parse_path(d):
    tokens = TOKEN.findall(d)
    subpaths = []
    current = []
    closed = False
    x = y = 0.0
    sx = sy = 0.0
    last_ctrl = None
    command = None
    i = 0

    def num():
        nonlocal i
        value = float(tokens[i])
        i += 1
        return value

    def flush():
        nonlocal current, closed
        if len(current) > 1:
            subpaths.append((current, closed))
        current = []
        closed = False

    while i < len(tokens):
        if re.match(r'[A-Za-z]', tokens[i]):
            command = tokens[i]
            i += 1
        rel = command.islower()
        c = command.upper()
        if c == 'M':
            flush()
            nx, ny = num(), num()
            x, y = (x + nx, y + ny) if rel else (nx, ny)
            sx, sy = x, y
            current = [(x, y)]
            command = 'l' if rel else 'L'
            last_ctrl = None
        elif c == 'L':
            nx, ny = num(), num()
            x, y = (x + nx, y + ny) if rel else (nx, ny)
            current.append((x, y))
            last_ctrl = None
        elif c == 'H':
            nx = num()
            x = x + nx if rel else nx
            current.append((x, y))
            last_ctrl = None
        elif c == 'V':
            ny = num()
            y = y + ny if rel else ny
            current.append((x, y))
            last_ctrl = None
        elif c == 'C':
            vals = [num() for _ in range(6)]
            if rel:
                vals = [vals[k] + (x if k % 2 == 0 else y) for k in range(6)]
            current.extend(cubic((x, y), (vals[0], vals[1]), (vals[2], vals[3]), (vals[4], vals[5])))
            last_ctrl = (vals[2], vals[3])
            x, y = vals[4], vals[5]
        elif c == 'S':
            vals = [num() for _ in range(4)]
            if rel:
                vals = [vals[k] + (x if k % 2 == 0 else y) for k in range(4)]
            c1 = (2 * x - last_ctrl[0], 2 * y - last_ctrl[1]) if last_ctrl else (x, y)
            current.extend(cubic((x, y), c1, (vals[0], vals[1]), (vals[2], vals[3])))
            last_ctrl = (vals[0], vals[1])
            x, y = vals[2], vals[3]
        elif c == 'A':
            rx, ry, phi, large, sweep, nx, ny = num(), num(), num(), num(), num(), num(), num()
            if rel:
                nx, ny = x + nx, y + ny
            current.extend(arc_points(x, y, rx, ry, phi, bool(large), bool(sweep), nx, ny))
            x, y = nx, ny
            last_ctrl = None
        elif c == 'Z':
            if current:
                current.append((sx, sy))
                closed = True
                flush()
                current = [(sx, sy)]
            x, y = sx, sy
            last_ctrl = None
        else:
            raise ValueError('unsupported command ' + command)
    flush()
    return subpaths


def ellipse_path(cx, cy, rx, ry):
    steps = 64
    pts = [(cx + rx * math.cos(2 * math.pi * k / steps), cy + ry * math.sin(2 * math.pi * k / steps)) for k in range(steps + 1)]
    return [(pts, True)]


def rect_path(x, y, w, h, rx, ry):
    if rx <= 0 and ry <= 0:
        return [([(x, y), (x + w, y), (x + w, y + h), (x, y + h), (x, y)], True)]
    rx = min(rx or ry, w / 2)
    ry = min(ry or rx, h / 2)
    pts = []
    corners = [(x + w - rx, y + ry, -90), (x + w - rx, y + h - ry, 0), (x + rx, y + h - ry, 90), (x + rx, y + ry, 180)]
    for cx, cy, start in corners:
        for k in range(9):
            a = math.radians(start + 90 * k / 8)
            pts.append((cx + rx * math.cos(a), cy + ry * math.sin(a)))
    pts.append(pts[0])
    return [(pts, True)]


def attr(element, name, inherited, default=None):
    value = element.get(name)
    if value is None:
        return inherited.get(name, default)
    return value


def render_icon(path, size):
    tree = ET.parse(path)
    root = tree.getroot()
    scale = size * SUPER / VIEW
    canvas = Image.new('L', (size * SUPER, size * SUPER), 0)
    draw = ImageDraw.Draw(canvas)
    inherited = {k: v for k, v in root.attrib.items()}
    for element in root.iter():
        tag = element.tag.split('}')[-1]
        if tag == 'path':
            shapes = parse_path(element.get('d'))
        elif tag == 'circle':
            r = float(element.get('r'))
            shapes = ellipse_path(float(element.get('cx', 0)), float(element.get('cy', 0)), r, r)
        elif tag == 'rect':
            shapes = rect_path(float(element.get('x', 0)), float(element.get('y', 0)), float(element.get('width')), float(element.get('height')),
                               float(element.get('rx', element.get('ry', 0))), float(element.get('ry', element.get('rx', 0))))
        elif tag == 'svg':
            continue
        else:
            raise ValueError('unsupported element ' + tag + ' in ' + path)
        fill = attr(element, 'fill', inherited, 'none')
        stroke = attr(element, 'stroke', inherited, 'none')
        width = float(attr(element, 'stroke-width', inherited, '1')) * scale
        if fill not in ('none', None):
            for points, _ in shapes:
                if len(points) >= 3:
                    draw.polygon([(px * scale, py * scale) for px, py in points], fill=255)
        if stroke not in ('none', None):
            radius = width / 2
            for points, closed in shapes:
                scaled = [(px * scale, py * scale) for px, py in points]
                for a, b in zip(scaled, scaled[1:]):
                    ax, ay = a
                    bx, by = b
                    length = math.hypot(bx - ax, by - ay)
                    if length > 1e-6:
                        nx, ny = -(by - ay) / length * radius, (bx - ax) / length * radius
                        draw.polygon([(ax + nx, ay + ny), (bx + nx, by + ny), (bx - nx, by - ny), (ax - nx, ay - ny)], fill=255)
                for px, py in scaled:
                    draw.ellipse([px - radius, py - radius, px + radius, py + radius], fill=255)
    alpha = canvas.resize((size, size), Image.LANCZOS)
    icon = Image.new('RGBA', (size, size), (255, 255, 255, 0))
    icon.putalpha(alpha)
    return icon


def main():
    names = sorted(f[:-4] for f in os.listdir(SOURCE) if f.endswith('.svg'))
    rows = math.ceil(len(names) / COLUMNS)
    atlas = Image.new('RGBA', (COLUMNS * CELL, rows * CELL), (255, 255, 255, 0))
    mapping = {}
    for index, name in enumerate(names):
        icon = render_icon(os.path.join(SOURCE, name + '.svg'), CELL)
        column, row = index % COLUMNS, index // COLUMNS
        atlas.paste(icon, (column * CELL, row * CELL))
        mapping[name] = index
    os.makedirs(TARGET, exist_ok=True)
    atlas.save(os.path.join(TARGET, 'editor_icons.png'))
    with open(os.path.join(TARGET, 'editor_icons.json'), 'w', encoding='utf-8') as out:
        json.dump({'cell': CELL, 'columns': COLUMNS, 'width': atlas.width, 'height': atlas.height, 'icons': mapping}, out, indent=2)
    preview = Image.new('RGBA', atlas.size, (30, 34, 40, 255))
    preview.alpha_composite(atlas)
    preview = preview.resize((atlas.width * 2, atlas.height * 2), Image.NEAREST)
    preview.save(PREVIEW)
    print('icons', len(names), 'atlas', atlas.size)


main()
