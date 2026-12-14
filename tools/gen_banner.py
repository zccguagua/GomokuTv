# -*- coding: utf-8 -*-
"""生成五子棋 TV 横幅占位图（1280x720 PNG），不依赖第三方库。

用法：python tools/gen_banner.py [输出路径]
默认输出 app/src/main/res/drawable-nodpi/tv_gomoku_banner.png
"""
import math
import os
import struct
import sys
import zlib

W, H = 1280, 720

INK_TOP = (8, 19, 29)
INK_BOTTOM = (18, 43, 60)
WOOD = (226, 190, 128)
WOOD_EDGE = (122, 84, 42)
GRID = (58, 44, 26)
CREAM = (244, 240, 232)
MINT = (86, 214, 201)
GOLD = (255, 208, 106)
BLACK_STONE = (24, 24, 26)
WHITE_STONE = (238, 233, 220)

FONT = {
    "G": [".###.", "#...#", "#....", "#..##", "#...#", "#...#", ".###."],
    "O": [".###.", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."],
    "M": ["#...#", "##.##", "#.#.#", "#...#", "#...#", "#...#", "#...#"],
    "K": ["#...#", "#..#.", "#.#..", "##...", "#.#..", "#..#.", "#...#"],
    "U": ["#...#", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."],
    "F": ["#####", "#....", "#....", "####.", "#....", "#....", "#...."],
    "I": ["#####", "..#..", "..#..", "..#..", "..#..", "..#..", "#####"],
    "V": ["#...#", "#...#", "#...#", "#...#", "#...#", ".#.#.", "..#.."],
    "E": ["#####", "#....", "#....", "####.", "#....", "#....", "#####"],
    "N": ["#...#", "##..#", "#.#.#", "#..##", "#...#", "#...#", "#...#"],
    "A": [".###.", "#...#", "#...#", "#####", "#...#", "#...#", "#...#"],
    "R": ["####.", "#...#", "#...#", "####.", "#.#..", "#..#.", "#...#"],
    "W": ["#...#", "#...#", "#...#", "#.#.#", "#.#.#", "##.##", "#...#"],
    " ": [".....", ".....", ".....", ".....", ".....", ".....", "....."],
}

fb = [bytearray(W * 3) for _ in range(H)]


def lerp(a, b, t):
    return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(3))


def set_span(y, x0, x1, color):
    if y < 0 or y >= H:
        return
    x0 = max(0, x0)
    x1 = min(W, x1)
    if x0 >= x1:
        return
    fb[y][x0 * 3:x1 * 3] = bytes(color) * (x1 - x0)


def fill_rect(x0, y0, x1, y1, color):
    for y in range(max(0, y0), min(H, y1)):
        set_span(y, x0, x1, color)


def fill_rounded(x0, y0, x1, y1, radius, color):
    for y in range(max(0, y0), min(H, y1)):
        if y < y0 + radius:
            dy = (y0 + radius) - y
        elif y > y1 - radius:
            dy = y - (y1 - radius)
        else:
            dy = 0
        dx = 0
        if dy > 0:
            dx = int(round(radius - math.sqrt(max(0, radius * radius - dy * dy))))
        set_span(y, x0 + dx, x1 - dx, color)


def fill_circle(cx, cy, r, color):
    for dy in range(-r, r + 1):
        dx = int(math.isqrt(max(0, r * r - dy * dy)))
        set_span(cy + dy, cx - dx, cx + dx + 1, color)


def ring(cx, cy, r, width, color):
    for dy in range(-r, r + 1):
        dx = math.isqrt(max(0, r * r - dy * dy))
        set_span(cy + dy, cx - dx, cx - dx + width, color)
        set_span(cy + dy, cx + dx - width + 1, cx + dx + 1, color)
    for dx in range(-r, r + 1):
        dy = math.isqrt(max(0, r * r - dx * dx))
        set_span(cy - dy, cx + dx, cx + dx + 1, color)
        set_span(cy + dy, cx + dx, cx + dx + 1, color)


def draw_text(text, x, y, scale, color):
    cursor = x
    for ch in text:
        glyph = FONT.get(ch, FONT[" "])
        for row in range(7):
            for col in range(5):
                if glyph[row][col] == "#":
                    fill_rect(cursor + col * scale, y + row * scale,
                              cursor + (col + 1) * scale, y + (row + 1) * scale, color)
        cursor += scale * 6


def text_width(text, scale):
    return len(text) * scale * 6 - scale


# 背景：竖向渐变
for y in range(H):
    color = lerp(INK_TOP, INK_BOTTOM, y / (H - 1))
    set_span(y, 0, W, color)

# 左侧木色棋盘
BOARD_X0, BOARD_Y0 = 64, 64
BOARD_SIZE = 592
BOARD_X1, BOARD_Y1 = BOARD_X0 + BOARD_SIZE, BOARD_Y0 + BOARD_SIZE
fill_rounded(BOARD_X0 - 10, BOARD_Y0 - 10, BOARD_X1 + 10, BOARD_Y1 + 10, 46, WOOD_EDGE)
fill_rounded(BOARD_X0, BOARD_Y0, BOARD_X1, BOARD_Y1, 38, WOOD)

# 网格 15x15
PAD = 42
GRID_SIZE = BOARD_SIZE - PAD * 2
STEP = GRID_SIZE / 14.0


def grid_pos(i):
    return BOARD_X0 + PAD + i * STEP


for i in range(15):
    x = int(round(grid_pos(i)))
    y = int(round(grid_pos(i)))
    width = 3 if i in (0, 7, 14) else 1
    for dx in range(width):
        fill_rect(x + dx, BOARD_Y0 + PAD, x + dx + 1, BOARD_Y1 - PAD + 1, GRID)
        fill_rect(BOARD_X0 + PAD, y + dx, BOARD_X1 - PAD + 1, y + dx + 1, GRID)

STONE_R = int(STEP * 0.42)
BLACK_POINTS = [(4, 7), (5, 7), (6, 7), (7, 7), (8, 7)]
WHITE_POINTS = [(5, 5), (6, 5), (6, 6), (5, 8), (8, 6), (9, 7)]
LAST_POINT = BLACK_POINTS[-1]

for r, c in WHITE_POINTS:
    cx, cy = int(round(grid_pos(c))), int(round(grid_pos(r)))
    fill_circle(cx, cy, STONE_R, WHITE_STONE)
    ring(cx, cy, STONE_R, 2, (176, 170, 156))

for r, c in BLACK_POINTS:
    cx, cy = int(round(grid_pos(c))), int(round(grid_pos(r)))
    fill_circle(cx, cy, STONE_R, BLACK_STONE)

lx, ly = int(round(grid_pos(LAST_POINT[1]))), int(round(grid_pos(LAST_POINT[0])))
ring(lx, ly, STONE_R + 5, 4, GOLD)

# 右侧标题
title = "GOMOKU"
title_scale = 13
title_x = 700 + int((W - 700 - text_width(title, title_scale)) / 2)
title_y = 250
draw_text(title, title_x, title_y, title_scale, CREAM)

sub = "FIVE IN A ROW"
sub_scale = 4
sub_x = 700 + int((W - 700 - text_width(sub, sub_scale)) / 2)
sub_y = title_y + 7 * title_scale + 36
draw_text(sub, sub_x, sub_y, sub_scale, MINT)

# 标题下的一条金色装饰线
line_y = sub_y + 7 * sub_scale + 28
fill_rect(title_x + 8, line_y, title_x + text_width(title, title_scale) - 8, line_y + 5, GOLD)

# 底部小字提示（用同款字形）
hint = "15 X 15"
hint_scale = 3
hint_x = title_x + int((text_width(title, title_scale) - text_width(hint, hint_scale)) / 2)
draw_text(hint, hint_x, line_y + 34, hint_scale, GOLD)


def write_png(path):
    raw = bytearray()
    for row in fb:
        raw.append(0)
        raw.extend(row)

    def chunk(tag, data):
        return (struct.pack(">I", len(data)) + tag + data +
                struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF))

    png = (b"\x89PNG\r\n\x1a\n" +
           chunk(b"IHDR", struct.pack(">IIBBBBB", W, H, 8, 2, 0, 0, 0)) +
           chunk(b"IDAT", zlib.compress(bytes(raw), 9)) +
           chunk(b"IEND", b""))
    with open(path, "wb") as f:
        f.write(png)


if __name__ == "__main__":
    default = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))),
                           "app", "src", "main", "res", "drawable-nodpi", "tv_gomoku_banner.png")
    target = sys.argv[1] if len(sys.argv) > 1 else default
    write_png(target)
    print("wrote", target)
