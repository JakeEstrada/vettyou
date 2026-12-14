"""Split the waving mascot artwork into the layers the help widget animates.

Usage: python3 frontend/scripts/mascot_layers.py <source.png> <out-dir> [preview-dir]

Writes body.webp (no right arm), arm-rest.webp (left arm mirrored, hanging) and
arm-wave.webp (the raised arm). All three share one canvas so they stack exactly.
Coordinates below are for the 1080x1456 source.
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
MIRROR_X = 540
REST_SHIFT_Y = -36


def is_skin(pixel):
    r, g, b, a = pixel
    return a > 0 and g - b >= 18 and (r + g + b) / 3 >= 70


def flood(px, seed, box, allowed=lambda x, y: True):
    x0, y0, x1, y1 = box
    seen = {seed}
    queue = deque([seed])
    while queue:
        x, y = queue.popleft()
        for nx, ny in ((x + 1, y), (x - 1, y), (x, y + 1), (x, y - 1)):
            if (x0 <= nx < x1 and y0 <= ny < y1 and (nx, ny) not in seen
                    and allowed(nx, ny) and is_skin(px[nx, ny])):
                seen.add((nx, ny))
                queue.append((nx, ny))
    return seen


def clear_of_leg(x, y):
    hem_y, last_x = HAND_MEETS_LEG
    return y < hem_y or x < last_x


def inside_sleeve(x, y):
    (ax, ay), (bx, by) = CUFF_TOP, CUFF_BOTTOM
    return (bx - ax) * (y - ay) - (by - ay) * (x - ax) > 0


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

    rest = Image.new("RGBA", art.size)
    rest_px = rest.load()
    for x, y in rest_pixels:
        rest_px[2 * MIRROR_X - x, y + REST_SHIFT_Y] = px[x, y]

    layers = {"body": finish(body), "arm-rest": finish(rest), "arm-wave": finish(wave)}
    for name, image in layers.items():
        image.save(f"{out_dir}/{name}.webp", "WEBP", quality=88, method=6)

    pivot_x = ((CUFF_TOP[0] + CUFF_BOTTOM[0]) / 2 - CANVAS[0]) / (CANVAS[2] - CANVAS[0]) * 100
    pivot_y = ((CUFF_TOP[1] + CUFF_BOTTOM[1]) / 2 - CANVAS[1]) / (CANVAS[3] - CANVAS[1]) * 100
    print(f"size {layers['body'].size}  wave pivot {pivot_x:.1f}% {pivot_y:.1f}%")
    print(f"wave pixels {len(wave_pixels)}  rest pixels {len(rest_pixels)}")

    if preview_dir:
        pivot = (round(pivot_x * OUT_WIDTH / 100), round(pivot_y * layers["body"].height / 100))
        for label, angle in (("rest", None), ("wave-0", 0), ("wave-up", 14), ("wave-down", -10)):
            frame = Image.new("RGBA", layers["body"].size, (5, 5, 5, 255))
            if angle is None:
                frame.alpha_composite(layers["arm-rest"])
                frame.alpha_composite(layers["body"])
            else:
                frame.alpha_composite(layers["body"])
                frame.alpha_composite(layers["arm-wave"].rotate(angle, Image.BICUBIC, center=pivot))
            frame.resize((frame.width * 2, frame.height * 2), Image.LANCZOS).save(f"{preview_dir}/{label}.png")


if __name__ == "__main__":
    main()
