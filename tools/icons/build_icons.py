import json
import math
import os
import re
import sys
import xml.etree.ElementTree as ET

from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
SVG_DIR = os.path.join(HERE, 'svg')
REPO = os.path.abspath(os.path.join(HERE, '..', '..'))
OUT_PNG = os.path.join(REPO, 'src', 'main', 'resources', 'assets', 'storymodengine', 'textures', 'gui', 'editor_icons.png')
OUT_WORLD_PNG = os.path.join(REPO, 'src', 'main', 'resources', 'assets', 'storymodengine', 'textures', 'gui', 'editor_icons_world.png')
OUT_JSON = os.path.join(REPO, 'src', 'main', 'resources', 'assets', 'storymodengine', 'textures', 'gui', 'editor_icons.json')
SHEET_PNG = os.path.join(HERE, 'contact_sheet.png')

VIEWBOX = 24.0
CELL = 64
COLUMNS = 13
MASK = 192
SUPER = MASK / CELL
SCALE = MASK / VIEWBOX
RANGE = 8.0
STROKE = 2.0
CURVE_STEPS = 24

FILLED = {'play', 'pause', 'stop', 'keyframe', 'star_filled'}

NUMBER = re.compile(r'[-+]?(?:\d*\.\d+|\d+\.?)(?:[eE][-+]?\d+)?')
COMMAND = re.compile(r'([MmLlHhVvCcSsQqTtAaZz])')


def numbers(text):
    return [float(v) for v in NUMBER.findall(text)]


def flatten_cubic(p0, p1, p2, p3, out):
    for i in range(1, CURVE_STEPS + 1):
        t = i / CURVE_STEPS
        u = 1.0 - t
        x = u * u * u * p0[0] + 3 * u * u * t * p1[0] + 3 * u * t * t * p2[0] + t * t * t * p3[0]
        y = u * u * u * p0[1] + 3 * u * u * t * p1[1] + 3 * u * t * t * p2[1] + t * t * t * p3[1]
        out.append((x, y))


def flatten_quadratic(p0, p1, p2, out):
    for i in range(1, CURVE_STEPS + 1):
        t = i / CURVE_STEPS
        u = 1.0 - t
        x = u * u * p0[0] + 2 * u * t * p1[0] + t * t * p2[0]
        y = u * u * p0[1] + 2 * u * t * p1[1] + t * t * p2[1]
        out.append((x, y))


def flatten_arc(p0, rx, ry, rotation, large, sweep, p1, out):
    if rx == 0 or ry == 0 or (abs(p0[0] - p1[0]) < 1e-9 and abs(p0[1] - p1[1]) < 1e-9):
        out.append(p1)
        return
    rx = abs(rx)
    ry = abs(ry)
    phi = math.radians(rotation)
    cos_phi = math.cos(phi)
    sin_phi = math.sin(phi)
    dx = (p0[0] - p1[0]) / 2.0
    dy = (p0[1] - p1[1]) / 2.0
    x1 = cos_phi * dx + sin_phi * dy
    y1 = -sin_phi * dx + cos_phi * dy
    lam = (x1 * x1) / (rx * rx) + (y1 * y1) / (ry * ry)
    if lam > 1.0:
        scale = math.sqrt(lam)
        rx *= scale
        ry *= scale
    numerator = rx * rx * ry * ry - rx * rx * y1 * y1 - ry * ry * x1 * x1
    denominator = rx * rx * y1 * y1 + ry * ry * x1 * x1
    factor = math.sqrt(max(0.0, numerator / denominator)) if denominator else 0.0
    if large == sweep:
        factor = -factor
    cx1 = factor * rx * y1 / ry
    cy1 = -factor * ry * x1 / rx
    cx = cos_phi * cx1 - sin_phi * cy1 + (p0[0] + p1[0]) / 2.0
    cy = sin_phi * cx1 + cos_phi * cy1 + (p0[1] + p1[1]) / 2.0

    def angle_of(ux, uy):
        return math.atan2(uy, ux)

    theta1 = angle_of((x1 - cx1) / rx, (y1 - cy1) / ry)
    theta2 = angle_of((-x1 - cx1) / rx, (-y1 - cy1) / ry)
    delta = theta2 - theta1
    if sweep and delta < 0:
        delta += 2 * math.pi
    elif not sweep and delta > 0:
        delta -= 2 * math.pi
    steps = max(4, int(CURVE_STEPS * abs(delta) / (2 * math.pi)) + 2)
    for i in range(1, steps + 1):
        theta = theta1 + delta * i / steps
        px = cos_phi * rx * math.cos(theta) - sin_phi * ry * math.sin(theta) + cx
        py = sin_phi * rx * math.cos(theta) + cos_phi * ry * math.sin(theta) + cy
        out.append((px, py))


class PathScanner:

    def __init__(self, text):
        self.text = text
        self.index = 0

    def skip(self):
        while self.index < len(self.text) and self.text[self.index] in ', \t\r\n':
            self.index += 1

    def command(self):
        self.skip()
        if self.index < len(self.text) and self.text[self.index].isalpha():
            letter = self.text[self.index]
            self.index += 1
            return letter
        return None

    def has_number(self):
        self.skip()
        if self.index >= len(self.text):
            return False
        character = self.text[self.index]
        return character.isdigit() or character in '.-+'

    def number(self):
        self.skip()
        match = NUMBER.match(self.text, self.index)
        if not match:
            raise ValueError('expected a number at %d in %r' % (self.index, self.text))
        self.index = match.end()
        return float(match.group())

    def flag(self):
        self.skip()
        character = self.text[self.index]
        self.index += 1
        return 1 if character == '1' else 0


def parse_path(data):
    scanner = PathScanner(data)
    subpaths = []
    current = []
    point = (0.0, 0.0)
    start = (0.0, 0.0)
    previous_cubic = None
    previous_quadratic = None
    command = None
    while True:
        letter = scanner.command()
        if letter is not None:
            command = letter
        elif command is None or not scanner.has_number():
            break
        upper = command.upper()
        relative = command.islower()
        if upper == 'Z':
            if current:
                current.append(start)
                subpaths.append((current, True))
                current = []
            point = start
            continue
        first = True
        while scanner.has_number():
            if upper == 'M':
                x = scanner.number(); y = scanner.number()
                if relative:
                    x += point[0]; y += point[1]
                if first:
                    if current:
                        subpaths.append((current, False))
                    current = [(x, y)]
                    start = (x, y)
                else:
                    current.append((x, y))
                point = (x, y)
                previous_cubic = previous_quadratic = None
            elif upper == 'L':
                x = scanner.number(); y = scanner.number()
                if relative:
                    x += point[0]; y += point[1]
                current.append((x, y))
                point = (x, y)
                previous_cubic = previous_quadratic = None
            elif upper == 'H':
                x = scanner.number()
                if relative:
                    x += point[0]
                current.append((x, point[1]))
                point = (x, point[1])
                previous_cubic = previous_quadratic = None
            elif upper == 'V':
                y = scanner.number()
                if relative:
                    y += point[1]
                current.append((point[0], y))
                point = (point[0], y)
                previous_cubic = previous_quadratic = None
            elif upper in ('C', 'S'):
                if upper == 'C':
                    x1 = scanner.number(); y1 = scanner.number()
                    x2 = scanner.number(); y2 = scanner.number()
                    x = scanner.number(); y = scanner.number()
                    if relative:
                        x1 += point[0]; y1 += point[1]
                        x2 += point[0]; y2 += point[1]
                        x += point[0]; y += point[1]
                else:
                    x2 = scanner.number(); y2 = scanner.number()
                    x = scanner.number(); y = scanner.number()
                    if relative:
                        x2 += point[0]; y2 += point[1]
                        x += point[0]; y += point[1]
                    if previous_cubic:
                        x1 = 2 * point[0] - previous_cubic[0]
                        y1 = 2 * point[1] - previous_cubic[1]
                    else:
                        x1, y1 = point
                flatten_cubic(point, (x1, y1), (x2, y2), (x, y), current)
                previous_cubic = (x2, y2)
                previous_quadratic = None
                point = (x, y)
            elif upper in ('Q', 'T'):
                if upper == 'Q':
                    x1 = scanner.number(); y1 = scanner.number()
                    x = scanner.number(); y = scanner.number()
                    if relative:
                        x1 += point[0]; y1 += point[1]
                        x += point[0]; y += point[1]
                else:
                    x = scanner.number(); y = scanner.number()
                    if relative:
                        x += point[0]; y += point[1]
                    if previous_quadratic:
                        x1 = 2 * point[0] - previous_quadratic[0]
                        y1 = 2 * point[1] - previous_quadratic[1]
                    else:
                        x1, y1 = point
                flatten_quadratic(point, (x1, y1), (x, y), current)
                previous_quadratic = (x1, y1)
                previous_cubic = None
                point = (x, y)
            elif upper == 'A':
                rx = scanner.number(); ry = scanner.number(); rotation = scanner.number()
                large = scanner.flag(); sweep = scanner.flag()
                x = scanner.number(); y = scanner.number()
                if relative:
                    x += point[0]; y += point[1]
                flatten_arc(point, rx, ry, rotation, large, sweep, (x, y), current)
                previous_cubic = previous_quadratic = None
                point = (x, y)
            else:
                scanner.number()
            if upper == 'M':
                upper = 'L'
            first = False
    if current:
        subpaths.append((current, False))
    return subpaths


def rounded_rect(x, y, width, height, rx, ry):
    rx = min(rx, width / 2.0)
    ry = min(ry, height / 2.0)
    points = []
    if rx <= 0 or ry <= 0:
        points = [(x, y), (x + width, y), (x + width, y + height), (x, y + height), (x, y)]
        return [(points, True)]
    points.append((x + rx, y))
    points.append((x + width - rx, y))
    flatten_arc((x + width - rx, y), rx, ry, 0, 0, 1, (x + width, y + ry), points)
    points.append((x + width, y + height - ry))
    flatten_arc((x + width, y + height - ry), rx, ry, 0, 0, 1, (x + width - rx, y + height), points)
    points.append((x + rx, y + height))
    flatten_arc((x + rx, y + height), rx, ry, 0, 0, 1, (x, y + height - ry), points)
    points.append((x, y + ry))
    flatten_arc((x, y + ry), rx, ry, 0, 0, 1, (x + rx, y), points)
    return [(points, True)]


def ellipse_points(cx, cy, rx, ry):
    points = []
    steps = 64
    for i in range(steps + 1):
        angle = 2 * math.pi * i / steps
        points.append((cx + rx * math.cos(angle), cy + ry * math.sin(angle)))
    return [(points, True)]


def subpaths_of(element):
    tag = element.tag.split('}')[-1]
    if tag == 'path':
        return parse_path(element.get('d', ''))
    if tag == 'circle':
        cx = float(element.get('cx', 0)); cy = float(element.get('cy', 0)); r = float(element.get('r', 0))
        return ellipse_points(cx, cy, r, r)
    if tag == 'ellipse':
        cx = float(element.get('cx', 0)); cy = float(element.get('cy', 0))
        return ellipse_points(cx, cy, float(element.get('rx', 0)), float(element.get('ry', 0)))
    if tag == 'rect':
        x = float(element.get('x', 0)); y = float(element.get('y', 0))
        width = float(element.get('width', 0)); height = float(element.get('height', 0))
        rx = float(element.get('rx', 0) or 0)
        ry = float(element.get('ry', rx) or rx)
        return rounded_rect(x, y, width, height, rx, ry)
    if tag == 'line':
        return [([(float(element.get('x1', 0)), float(element.get('y1', 0))),
                  (float(element.get('x2', 0)), float(element.get('y2', 0)))], False)]
    if tag in ('polyline', 'polygon'):
        values = numbers(element.get('points', ''))
        points = [(values[i], values[i + 1]) for i in range(0, len(values) - 1, 2)]
        if tag == 'polygon' and points:
            points.append(points[0])
        return [(points, tag == 'polygon')]
    return []


def render_mask(path, filled):
    image = Image.new('1', (MASK, MASK), 0)
    draw = ImageDraw.Draw(image)
    root = ET.parse(path).getroot()
    shapes = []
    for element in root.iter():
        shapes.extend(subpaths_of(element))
    width = STROKE * SCALE
    radius = width / 2.0
    if filled:
        for points, closed in shapes:
            if closed and len(points) >= 3:
                draw.polygon([(px * SCALE, py * SCALE) for px, py in points], fill=1)
    for points, _ in shapes:
        scaled = [(px * SCALE, py * SCALE) for px, py in points]
        if len(scaled) >= 2:
            draw.line(scaled, fill=1, width=int(round(width)))
        for px, py in scaled:
            draw.ellipse((px - radius, py - radius, px + radius, py + radius), fill=1)
    return image.load(), image


INF = 1e20


def edt1d(values):
    n = len(values)
    d = [0.0] * n
    v = [0] * n
    z = [0.0] * (n + 1)
    k = 0
    v[0] = 0
    z[0] = -INF
    z[1] = INF
    for q in range(1, n):
        s = ((values[q] + q * q) - (values[v[k]] + v[k] * v[k])) / (2.0 * q - 2.0 * v[k])
        while s <= z[k]:
            k -= 1
            s = ((values[q] + q * q) - (values[v[k]] + v[k] * v[k])) / (2.0 * q - 2.0 * v[k])
        k += 1
        v[k] = q
        z[k] = s
        z[k + 1] = INF
    k = 0
    for q in range(n):
        while z[k + 1] < q:
            k += 1
        d[q] = (q - v[k]) ** 2 + values[v[k]]
    return d


def edt2d(grid, size):
    for x in range(size):
        column = [grid[y * size + x] for y in range(size)]
        result = edt1d(column)
        for y in range(size):
            grid[y * size + x] = result[y]
    for y in range(size):
        base = y * size
        row = grid[base:base + size]
        result = edt1d(row)
        grid[base:base + size] = result
    return grid


def signed_field(pixels):
    inside = [0.0 if pixels[x, y] else INF for y in range(MASK) for x in range(MASK)]
    outside = [INF if pixels[x, y] else 0.0 for y in range(MASK) for x in range(MASK)]
    edt2d(inside, MASK)
    edt2d(outside, MASK)
    field = [0.0] * (MASK * MASK)
    for i in range(MASK * MASK):
        if inside[i] == 0.0:
            field[i] = math.sqrt(outside[i])
        else:
            field[i] = -math.sqrt(inside[i])
    return field


def cell_bytes(field):
    data = bytearray(CELL * CELL)
    half = SUPER / 2.0
    for y in range(CELL):
        sy = min(MASK - 1, int(y * SUPER + half))
        for x in range(CELL):
            sx = min(MASK - 1, int(x * SUPER + half))
            distance = field[sy * MASK + sx] / SUPER
            value = 0.5 + distance / RANGE
            data[y * CELL + x] = max(0, min(255, int(round(value * 255.0))))
    return data


def main():
    names = sorted(f[:-4] for f in os.listdir(SVG_DIR) if f.endswith('.svg'))
    rows = (len(names) + COLUMNS - 1) // COLUMNS
    size = max(COLUMNS, rows) * CELL
    atlas = Image.new('RGBA', (size, size), (0, 0, 0, 255))
    pixels = atlas.load()
    world = Image.new('RGBA', (size, size), (255, 255, 255, 0))
    worldPixels = world.load()
    index = {}
    edge = RANGE / 255.0
    for position, name in enumerate(names):
        mask, image = render_mask(os.path.join(SVG_DIR, name + '.svg'), name in FILLED)
        field = signed_field(mask)
        data = cell_bytes(field)
        ox = (position % COLUMNS) * CELL
        oy = (position // COLUMNS) * CELL
        for y in range(CELL):
            for x in range(CELL):
                value = data[y * CELL + x]
                pixels[ox + x, oy + y] = (value, value, value, 255)
                coverage = (value - 127.5) * edge + 0.5
                alpha = max(0, min(255, int(round(coverage * 255.0))))
                worldPixels[ox + x, oy + y] = (255, 255, 255, alpha)
        index[name] = position
        sys.stdout.write('\r%d/%d %s          ' % (position + 1, len(names), name))
        sys.stdout.flush()
    print()
    atlas.save(OUT_PNG)
    world.save(OUT_WORLD_PNG)
    json.dump({
        'cell': CELL,
        'columns': COLUMNS,
        'width': size,
        'height': size,
        'sdf': True,
        'range': RANGE,
        'icons': dict(sorted(index.items())),
    }, open(OUT_JSON, 'w'), indent=2)
    print('atlas', size, 'x', size, 'icons', len(names))
    make_sheet(names)


def make_sheet(names):
    sizes = [12, 16, 24]
    pad = 6
    columns = 13
    rows = (len(names) + columns - 1) // columns
    cell_w = sum(sizes) + pad * (len(sizes) + 1)
    cell_h = max(sizes) + pad * 2
    sheet = Image.new('RGBA', (columns * cell_w, rows * cell_h), (30, 33, 39, 255))
    for position, name in enumerate(names):
        mask, image = render_mask(os.path.join(SVG_DIR, name + '.svg'), name in FILLED)
        rendered = image.convert('L')
        ox = (position % columns) * cell_w + pad
        oy = (position // columns) * cell_h
        for target in sizes:
            small = rendered.resize((target, target), Image.LANCZOS)
            tinted = Image.new('RGBA', (target, target), (227, 232, 240, 0))
            tinted.putalpha(small)
            sheet.alpha_composite(tinted, (ox, oy + (cell_h - target) // 2))
            ox += target + pad
    sheet.save(SHEET_PNG)
    print('sheet', SHEET_PNG)


if __name__ == '__main__':
    main()
