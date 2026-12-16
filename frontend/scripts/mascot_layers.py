"""Split the waving mascot artwork into the layers the help widget animates.

Usage: python3 frontend/scripts/mascot_layers.py <source.png> <out-dir> [preview-dir]

Writes body.webp (no head, no right side), head.webp, arm-wave.webp (the raised
arm), side-wave.webp (the right side as drawn, raised sleeve included) and
side-rest.webp (the left side mirrored: a hanging sleeve and arm). Also writes
the both-arms pose: body-open.webp (neither hanging arm), side-left.webp and
arm-left.webp (the raised right side mirrored). All of them share one canvas
so they stack exactly. Coordinates below are for the 1080x1456 source.
"""

import sys
from collections import deque

from PIL import Image

CANVAS = (140, 100, 880, 1300)
OUT_WIDTH = 240

WAVE_SEED = (790, 760)
WAVE_BOX = (640, 640, 880, 920)
# The raised arm enters the sleeve along this line; arm pixels on the body side become sleeve.
CUFF_TOP = (684, 803)
CUFF_BOTTOM = (712, 884)
SLEEVE_INSIDE = (38, 38, 41, 255)

REST_SEED = (330, 1000)
REST_BOX = (280, 880, 430, 1170)
# Below the shirt hem the left hand touches the left leg; stop the fill there.
HAND_MEETS_LEG = (1078, 382)
# The torso and legs are symmetric about this column. The resting right side is
# the left side mirrored from SIDE_X outward, which starts right of the logo, and
# down to LEGS_Y, where only the hanging hand continues over the original leg.
MIRROR_X = 544
SIDE_X = 640
LEGS_Y = 1090
FEATHER = 18

HEAD_SEED = (540, 400)
# The head tapers straight into the neck; the collar starts just below this row.
HEAD_CUT_Y = 780
# The body keeps this many rows of neck under the head so a tilt never opens a gap.
NECK_OVERLAP = 24
HEAD_PIVOT = (535, 790)


def is_skin(pixel):
    r, g, b, a = pixel
    return a > 0 and g - b >= 18 and (r + g + b) / 3 >= 70


def is_opaque(pixel):
    return pixel[3] > 0


def flood(px, seed, box, allowed=lambda x, y: True, keep=is_skin):
    x0, y0, x1, y1 = box
    seen = {seed}
    queue = deque([seed])
    while queue:
        x, y = queue.popleft()
        for nx, ny in ((x + 1, y), (x - 1, y), (x, y + 1), (x, y - 1)):
            if (x0 <= nx < x1 and y0 <= ny < y1 and (nx, ny) not in seen
                    and allowed(nx, ny) and keep(px[nx, ny])):
                seen.add((nx, ny))
                queue.append((nx, ny))
    return seen


def clear_of_leg(x, y):
    hem_y, last_x = HAND_MEETS_LEG
    return y < hem_y or x < last_x


def inside_sleeve(x, y):
    (ax, ay), (bx, by) = CUFF_TOP, CUFF_BOTTOM
    return (bx - ax) * (y - ay) - (by - ay) * (x - ax) > 0


def split_side(body, rest_pixels, px):
    """Moves the right side out of the body into a waving and a resting version."""
    body_px = body.load()
    source = body.copy().load()
    rest = Image.new("RGBA", body.size)
    wave = Image.new("RGBA", body.size)
    rest_px, wave_px = rest.load(), wave.load()
    for y in range(min(body.height, LEGS_Y + FEATHER)):
        for x in range(SIDE_X, body.width):
            ramp = min(1.0, (x - SIDE_X) / FEATHER) * min(1.0, (LEGS_Y + FEATHER - y) / FEATHER)
            mirrored = source[2 * MIRROR_X - x, y]
            r, g, b, a = mirrored
            rest_px[x, y] = (r, g, b, round(a * ramp))
            wave_px[x, y] = source[x, y]
            r, g, b, a = source[x, y]
            if ramp >= 1:
                body_px[x, y] = (0, 0, 0, 0)
            elif mirrored[3] == 0:
                # Outside the resting outline, e.g. the shoulder the raised arm pulls up.
                body_px[x, y] = (r, g, b, round(a * (1 - ramp) ** 2))
    for x, y in rest_pixels:
        if y >= LEGS_Y:
            rest_px[2 * MIRROR_X - x, y] = px[x, y]
    return rest, wave


def mirror(layer):
    """Reflects a layer across the torso so the raised right arm can be the left arm too."""
    reflected = Image.new("RGBA", layer.size)
    source, dest = layer.load(), reflected.load()
    width, height = layer.size
    for y in range(height):
        for x in range(width):
            opposite = 2 * MIRROR_X - x
            if 0 <= opposite < width:
                dest[x, y] = source[opposite, y]
    return reflected


def finish(layer):
    cropped = layer.crop(CANVAS)
    height = round(cropped.height * OUT_WIDTH / cropped.width)
    return cropped.resize((OUT_WIDTH, height), Image.LANCZOS)


def main():
    source, out_dir = sys.argv[1], sys.argv[2]
    preview_dir = sys.argv[3] if len(sys.argv) > 3 else None
    art = Image.open(source).convert("RGBA")
    px = art.load()

    wave_pixels = flood(px, WAVE_SEED, WAVE_BOX)
    rest_pixels = flood(px, REST_SEED, REST_BOX, clear_of_leg)

    body = art.copy()
    body_px = body.load()
    wave = Image.new("RGBA", art.size)
    wave_px = wave.load()
    for x, y in wave_pixels:
        wave_px[x, y] = px[x, y]
        body_px[x, y] = SLEEVE_INSIDE if inside_sleeve(x, y) else (0, 0, 0, 0)

    head_pixels = flood(body_px, HEAD_SEED, (0, 0, art.width, HEAD_CUT_Y), keep=is_opaque)
    neck_row = [x for x, y in head_pixels if y == HEAD_CUT_Y - 1]
    neck_left, neck_right = min(neck_row), max(neck_row)
    head = Image.new("RGBA", art.size)
    head_px = head.load()
    for x, y in head_pixels:
        r, g, b, a = body_px[x, y]
        under_neck = y >= HEAD_CUT_Y - NECK_OVERLAP and neck_left <= x <= neck_right
        if under_neck:
            # Fade the head into the neck strip the body keeps, so the cut has no edge.
            a = round(a * (HEAD_CUT_Y - y) / NECK_OVERLAP)
        else:
            body_px[x, y] = (0, 0, 0, 0)
        head_px[x, y] = (r, g, b, a)

    side_rest, side_wave = split_side(body, rest_pixels, px)
    arm_left, side_left = mirror(wave), mirror(side_wave)
    opened = body.copy()
    opened_px = opened.load()
    resting = side_rest.load()
    width, height = body.size
    for y in range(height):
        for x in range(width):
            if resting[x, y][3] > 8:
                left = 2 * MIRROR_X - x
                if 0 <= left < width:
                    opened_px[left, y] = (0, 0, 0, 0)
    for x, y in rest_pixels:
        opened_px[x, y] = (0, 0, 0, 0)

    layers = {"body": finish(body), "head": finish(head), "arm-wave": finish(wave),
              "side-wave": finish(side_wave), "side-rest": finish(side_rest),
              "body-open": finish(opened), "side-left": finish(side_left), "arm-left": finish(arm_left)}
    for name, image in layers.items():
        image.save(f"{out_dir}/{name}.webp", "WEBP", quality=88, method=6)

    def percent(point):
        return ((point[0] - CANVAS[0]) / (CANVAS[2] - CANVAS[0]) * 100,
                (point[1] - CANVAS[1]) / (CANVAS[3] - CANVAS[1]) * 100)

    cuff = ((CUFF_TOP[0] + CUFF_BOTTOM[0]) / 2, (CUFF_TOP[1] + CUFF_BOTTOM[1]) / 2)
    wave_pivot, head_pivot = percent(cuff), percent(HEAD_PIVOT)
    print(f"size {layers['body'].size}  wave pivot {wave_pivot[0]:.1f}% {wave_pivot[1]:.1f}%"
          f"  head pivot {head_pivot[0]:.1f}% {head_pivot[1]:.1f}%")
    print(f"wave pixels {len(wave_pixels)}  rest pixels {len(rest_pixels)}  head pixels {len(head_pixels)}")

    if preview_dir:
        size = layers["body"].size

        def at(pivot):
            return (round(pivot[0] * size[0] / 100), round(pivot[1] * size[1] / 100))

        poses = (("rest", None, 0), ("wave-0", 0, 0), ("wave-up", 14, 0), ("wave-down", -10, 0),
                 ("head-left", None, 4), ("head-right", None, -4), ("wave-tilt", 0, 5))
        for label, angle, tilt in poses:
            frame = Image.new("RGBA", size, (5, 5, 5, 255))
            frame.alpha_composite(layers["body"])
            frame.alpha_composite(layers["side-rest" if angle is None else "side-wave"])
            frame.alpha_composite(layers["head"].rotate(tilt, Image.BICUBIC, center=at(head_pivot)))
            if angle is not None:
                frame.alpha_composite(layers["arm-wave"].rotate(angle, Image.BICUBIC, center=at(wave_pivot)))
            frame.resize((size[0] * 2, size[1] * 2), Image.LANCZOS).save(f"{preview_dir}/{label}.png")


if __name__ == "__main__":
    main()
