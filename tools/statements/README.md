# Statement generator

`gen.py` writes every `config/levelN/statement_{en,fr}.html`, `welcome_{en,fr}.html` and
`stub.txt` from a single source, so rule changes are made once for all leagues and languages.

```bash
python3 tools/statements/gen.py .     # regenerate from the repository root
python3 tools/statements/check.py config/*/*.html   # check that every HTML file has balanced tags
```

`make_legend.py` (Pillow) draws the images of the legend and of the diagrams, `config/levelN/g-*.png`, from the viewer
sprites (tinted like `Palette`); run it before `gen.py` when the viewer art or colours change:

```bash
python3 tools/statements/make_legend.py .
```
