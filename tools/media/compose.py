"""Puts recordings and screenshots from a running app into plain frames. Used by scenes.py beside this file.

Needs ffmpeg, img2webp (from libwebp) and Chrome or Chromium, which draws the frame and its text.
"""
import base64
import glob
import os
import shutil
import subprocess
import tempfile

CHROME = os.environ.get("CHROME", "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome")
FPS = 15


def ff(*a):
    subprocess.run(["ffmpeg", "-v", "error", "-y", *map(str, a)], check=True)


class Scene:
    """A dark card with holes in it. Recordings play behind the holes."""

    def __init__(self, w, h, bg, rim, fonts, radius=36, glow=None):
        self.w, self.h, self.bg, self.rim, self.radius = w, h, bg, rim, radius
        self.fonts, self.clips, self.cut, self.over = fonts, [], [], []
        self.glow = glow or ""

    def put(self, src, x, y, w, h, r=0, start=0.0, crop=None, rim=7, fps=None, grow=1.0):
        """A picture or recording. crop is ffmpeg's w:h:x:y, r the corner radius (half the width makes it round)."""
        self.clips.append((src, x, y, w, h, start, crop, fps, grow))
        self.cut.append(f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="{r}" fill="#000"/>')
        self.over.append(f'<rect x="{x - rim / 2}" y="{y - rim / 2}" width="{w + rim}" height="{h + rim}" rx="{r + rim / 2}" fill="none" stroke="{self.rim}" stroke-width="{rim}"/>')

    def text(self, words, x, y, size, fill, font, anchor="start", spacing=0):
        words = words.replace("&", "&amp;")
        self.over.append(f'<text x="{x}" y="{y}" font-family="{font}" font-size="{size}" fill="{fill}" text-anchor="{anchor}" letter-spacing="{spacing}">{words}</text>')

    def svg(self, markup):
        self.over.append(markup)

    def frame(self, out, corners=True):
        faces = "".join("@font-face{font-family:%s;src:url(data:font/ttf;base64,%s)}" % (n, base64.b64encode(open(p, "rb").read()).decode()) for n, p in self.fonts.items())
        box = f'<rect width="{self.w}" height="{self.h}" rx="{self.radius if corners else 0}"'
        svg = (f'<svg xmlns="http://www.w3.org/2000/svg" width="{self.w}" height="{self.h}" style="display:block"><defs><mask id="m">{box} fill="#fff"/>{"".join(self.cut)}</mask></defs>'
               f'<g mask="url(#m)">{box} fill="{self.bg}"/>{self.glow}</g>{"".join(self.over)}</svg>')
        with tempfile.TemporaryDirectory() as d:
            with open(f"{d}/f.html", "w") as f:
                f.write(f"<style>{faces}html,body{{margin:0;background:transparent}}text{{white-space:pre}}</style>{svg}")
            subprocess.run([CHROME, "--headless", "--disable-gpu", "--hide-scrollbars", "--default-background-color=00000000", f"--user-data-dir={d}/c",
                            f"--window-size={self.w},{self.h}", "--virtual-time-budget=2000", f"--screenshot={out}", f"file://{d}/f.html"], check=True, capture_output=True, timeout=90)

    def _graph(self, seconds, still):
        args, parts = [], [f"color=black@0:s={self.w}x{self.h}:r={FPS}:d={seconds},format=rgba[b0]"]
        for i, (src, x, y, w, h, start, crop, fps, grow) in enumerate(self.clips):
            if src.endswith(".png"):
                args += ["-loop", "1", "-r", str(FPS), "-t", str(seconds), "-i", src]
            else:
                args += (["-r", str(fps)] if fps else []) + ["-ss", str(start), "-i", src]
            take = (f"crop={crop}," if crop else "") + f"scale={w}:{h}:flags=lanczos,setsar=1,setpts=(PTS-STARTPTS)/{grow},fps={FPS},format=rgba"
            parts.append(f"[{i}:v]{take}[c{i}]")
            parts.append(f"[b{i}][c{i}]overlay={x}:{y}:eof_action=repeat:format=rgb[b{i + 1}]")
        return args, parts, len(self.clips)

    def still(self, out, corners=True):
        """One picture: .webp or .png. A recording gives its frame at `start`."""
        with tempfile.TemporaryDirectory() as d:
            self.frame(f"{d}/frame.png", corners)
            args, parts, n = self._graph(1, True)
            parts.append(f"[b{n}][{n}:v]overlay=0:0:format=rgb")
            ff(*args, "-i", f"{d}/frame.png", "-filter_complex", ";".join(parts), "-frames:v", 1, "-map_metadata", -1, f"{d}/o.png")
            if out.endswith(".png"):
                shutil.copy(f"{d}/o.png", out)
            else:
                subprocess.run(["cwebp", "-quiet", "-q", "88", "-sharp_yuv", "-metadata", "none", f"{d}/o.png", "-o", out], check=True)
        print(out, os.path.getsize(out) // 1024, "KB")


    def loop(self, out, seconds, quality=70, fade=0.6, first=0.0):
        """An animated WebP whose end melts into its beginning. The recordings must last seconds + fade.
        It opens at `first`, the moment to see when a browser shows only a still."""
        with tempfile.TemporaryDirectory() as d:
            self.frame(f"{d}/frame.png")
            args, parts, n = self._graph(seconds + fade, False)
            parts += [f"[b{n}]split[p][q]", f"[p]trim=0:{fade},setpts=PTS-STARTPTS,format=rgba[head]", f"[q]trim={fade},setpts=PTS-STARTPTS[rest]",
                      f"[head]fade=in:st=0:d={fade}:alpha=1,setpts=PTS+{seconds - fade}/TB[late]", "[rest][late]overlay=0:0:eof_action=pass:format=rgb[mix]", f"[mix][{n}:v]overlay=0:0:format=rgb"]
            ff(*args, "-loop", "1", "-r", str(FPS), "-i", f"{d}/frame.png", "-filter_complex", ";".join(parts), "-frames:v", int(seconds * FPS), "-fps_mode", "cfr", "-r", FPS, f"{d}/%04d.png")
            files = sorted(glob.glob(f"{d}/[0-9]*.png"))
            subprocess.run(["img2webp", "-loop", "0", "-min_size", "-sharp_yuv", "-lossy", "-q", str(quality), "-m", "4", "-d", str(round(1000 / FPS)), *files[round(first * FPS):], *files[:round(first * FPS)], "-o", out], check=True, capture_output=True)
        print(out, os.path.getsize(out) // 1024, "KB")
