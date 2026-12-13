# Statement generator

`gen.py` writes every `config/levelN/statement_{en,fr}.html`, `welcome_{en,fr}.html` and
`stub.txt` from a single source, so rule changes are made once for all leagues and languages.

```bash
python3 tools/statements/gen.py .     # regenerate from the repository root
python3 tools/statements/check.py config/*/*.html   # check that every HTML file has balanced tags
```

`make_legend.py` (Pillow) draws the legend and diagram sprites from the viewer art (tinted like `Palette`); `gen.py`
imports it and inlines them as base64 data URIs (CodinGame does not serve images next to the statement).
