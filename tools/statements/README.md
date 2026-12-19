# Statement generator

`gen.py` writes every `config/levelN/statement_{en,fr}.html`, `welcome_{en,fr}.html` and
`stub.txt` from a single source, so rule changes are made once for all leagues and languages.

```bash
python3 tools/statements/gen.py .     # regenerate from the repository root (needs Pillow)
python3 tools/statements/check.py config/*/*.html   # tags, image URLs, cross-references to headings, EN/FR parity
```

Images: CodinGame strips data URIs and does not serve files next to the statement. `make_legend.py` (Pillow)
draws the sprites from the viewer art (tinted like `Palette`); `gen.py` composes them into complete 2x PNGs
(one per diagram, one legend per league and language, labels drawn with Liberation Sans) in `statement-assets/`
and the HTML references them with absolute URLs (`ASSETS_URL` in `gen.py`, raw.githubusercontent.com, main branch).
`statement-assets/` is tracked and gen.py deletes stale PNGs: commit it with the HTML. The images only appear on
CodinGame once pushed to `main`. To preview before pushing, replace `ASSETS_URL` by `file://.../statement-assets/`
in a copy of the HTML, never in the committed files.
