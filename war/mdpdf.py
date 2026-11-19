#!/usr/bin/env python3
"""pdf-build.py styling with input and output: python3 mdpdf.py in.md out.pdf title"""
import markdown, subprocess, pathlib, re, sys
src=pathlib.Path(sys.argv[1]); title=sys.argv[3]
md=src.read_text()
md=re.sub(r'^- \[ \] ', '- ☐ ', md, flags=re.M)
body=markdown.markdown(md, extensions=['tables','sane_lists'])
css='''
@page { size: Letter; margin: 18mm 16mm; }
html { font-size: 12.5pt; }
body { font-family: -apple-system, "Helvetica Neue", Helvetica, Arial, sans-serif; color:#1a1a1a; line-height:1.5; max-width: 760px; margin: 0 auto; padding: 24px; }
h1 { font-size: 30pt; margin: 0 0 6px; letter-spacing:-0.5px; }
h1 + p { font-size: 11pt; color:#555; margin-top:0; }
h2 { font-size: 19pt; margin: 34px 0 10px; padding: 8px 12px; background:#0b3d91; color:#fff; border-radius:6px; page-break-after: avoid; }
h3 { font-size: 13.5pt; margin: 20px 0 6px; color:#0b3d91; page-break-after: avoid; }
p { margin: 6px 0 10px; }
table { border-collapse: collapse; width:100%; margin: 8px 0 16px; font-size: 11pt; page-break-inside: avoid; }
th { background:#e8eef9; text-align:left; padding:8px 10px; border:1px solid #c9d3ea; }
td { padding:7px 10px; border:1px solid #d9dfec; vertical-align:top; }
tr:nth-child(even) td { background:#f6f8fc; }
ul, ol { padding-left: 22px; margin: 4px 0 12px; }
li { margin: 4px 0; }
strong { color:#000; }
hr { border:0; border-top:2px solid #e3e3e3; margin: 22px 0; }
code { background:#f1f1f1; padding:1px 5px; border-radius:4px; font-size:10.5pt; }
h2:first-of-type { page-break-before: auto; }
'''
html=f'<!doctype html><html><head><meta charset="utf-8"><title>{title}</title><style>{css}</style></head><body>{body}</body></html>'
out=pathlib.Path('/tmp/mdpdf.html'); out.write_text(html)
pdf=pathlib.Path(sys.argv[2])
subprocess.run(['/Applications/Google Chrome.app/Contents/MacOS/Google Chrome','--headless=new','--disable-gpu','--no-pdf-header-footer',f'--print-to-pdf={pdf}',f'file://{out}'],check=True,capture_output=True,timeout=120)
print('wrote',pdf, pdf.stat().st_size,'bytes')
