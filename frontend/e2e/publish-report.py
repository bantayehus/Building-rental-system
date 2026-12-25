"""Copies the last end-to-end run into docs/: a test report with one compressed screenshot per step
(docs/test-report/index.html) and the named screenshots used in the README (docs/screenshots/).

Run from the repository root after `npm run test:e2e`:  python3 frontend/e2e/publish-report.py
Needs Pillow (pip install pillow). Optional: BACKEND_TESTS="74 / 74" POSTMAN="163 / 163" for the summary boxes.
"""
import datetime, html, json, os, shutil
from PIL import Image

SRC = "frontend/e2e/screenshots"
OUT = "docs/test-report"
res = json.load(open("frontend/e2e/results.json"))
os.makedirs(os.path.join(OUT, "steps"), exist_ok=True)
for f in os.listdir(os.path.join(OUT, "steps")):
    os.remove(os.path.join(OUT, "steps", f))

for r in res:
    im = Image.open(os.path.join(SRC, r["shot"])).convert("RGB")
    if im.width > 1100:
        im = im.resize((1100, round(im.height * 1100 / im.width)), Image.LANCZOS)
    if im.height > 2600:
        im = im.crop((0, 0, im.width, 2600))
    r["img"] = f"steps/step-{r['n']:02d}.jpg"
    im.save(os.path.join(OUT, r["img"]), quality=72, optimize=True, progressive=True)

for f in os.listdir(SRC):
    if f[:2].isdigit() and f.endswith(".png"):
        shutil.copy(os.path.join(SRC, f), os.path.join("docs/screenshots", f))

e = html.escape
ok = sum(r["ok"] for r in res)
sections = list(dict.fromkeys(r["section"] for r in res))
cards = []
for s in sections:
    cards.append(f"<h2>{e(s)}</h2>")
    for r in (x for x in res if x["section"] == s):
        cards.append(
            f'<details class="step" open><summary><span class="n">{r["n"]}</span>'
            f'<span class="badge {"pass" if r["ok"] else "fail"}">{"PASS" if r["ok"] else "FAIL"}</span>'
            f'<span class="name">{e(r["name"])}</span><span class="ms">{r["ms"] / 1000:.1f} s</span></summary>'
            + (f'<pre>{e(r["error"])}</pre>' if r.get("error") else "")
            + f'<a href="{r["img"]}" target="_blank"><img loading="lazy" src="{r["img"]}" alt="Screenshot of step {r["n"]}"></a></details>')

boxes = [f"<div class=box><b>{ok} / {len(res)}</b>browser steps passed</div>"]
if os.environ.get("BACKEND_TESTS"):
    boxes.append(f"<div class=box><b>{e(os.environ['BACKEND_TESTS'])}</b>backend API tests passed</div>")
if os.environ.get("POSTMAN"):
    boxes.append(f"<div class=box><b>{e(os.environ['POSTMAN'])}</b>Postman requests passed</div>")

page = f"""<!DOCTYPE html><html lang="en"><head><meta charset="utf-8"><title>RentEase test report</title>
<meta name="viewport" content="width=device-width, initial-scale=1">
<style>
:root{{color-scheme:light dark;--bg:#f6f7fb;--card:#fff;--text:#18181b;--muted:#71717a;--line:#e4e4e7;--ok:#059669;--bad:#dc2626;--brand:linear-gradient(135deg,#4f46e5,#7c3aed)}}
@media (prefers-color-scheme:dark){{:root{{--bg:#09090b;--card:#18181b;--text:#fafafa;--muted:#a1a1aa;--line:#27272a}}}}
*{{box-sizing:border-box}}body{{margin:0;font:15px/1.5 system-ui,-apple-system,Segoe UI,Roboto,sans-serif;background:var(--bg);color:var(--text)}}
header{{background:var(--brand);color:#fff;padding:32px 24px}}header .in{{max-width:1150px;margin:0 auto}}header h1{{margin:0 0 4px;font-size:26px}}header p{{margin:0;opacity:.85}}
.sum{{display:grid;grid-template-columns:repeat(auto-fit,minmax(220px,1fr));gap:12px;margin-top:18px}}.box{{background:rgba(255,255,255,.15);border-radius:14px;padding:12px 16px}}.box b{{display:block;font-size:22px}}
main{{max-width:1150px;margin:0 auto;padding:24px}}h2{{font-size:18px;margin:30px 0 12px}}
.step{{background:var(--card);border:1px solid var(--line);border-radius:16px;margin:0 0 16px;overflow:hidden}}
.step summary{{display:flex;gap:12px;align-items:center;padding:14px 18px;cursor:pointer;list-style:none}}.step summary::-webkit-details-marker{{display:none}}
.n{{font-weight:700;color:var(--muted);min-width:28px}}.badge{{border-radius:999px;padding:2px 10px;font-size:12px;font-weight:700;color:#fff}}.pass{{background:var(--ok)}}.fail{{background:var(--bad)}}
.name{{flex:1;font-weight:600}}.ms{{color:var(--muted);font-size:12px}}.step img{{display:block;width:100%;border-top:1px solid var(--line)}}
pre{{margin:0;padding:12px 18px;color:var(--bad);white-space:pre-wrap;border-top:1px solid var(--line)}}
</style></head><body><header><div class="in"><h1>RentEase – end-to-end test report</h1>
<p>{datetime.date.today():%d %b %Y} · Chromium against the real Spring Boot API and PostgreSQL · one screenshot per step (click one to enlarge)</p>
<div class="sum">{''.join(boxes)}</div></div></header>
<main>{''.join(cards)}</main></body></html>"""
open(os.path.join(OUT, "index.html"), "w").write(page)
print(f"{ok}/{len(res)} steps -> {OUT}/index.html")
