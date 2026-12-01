"""Sets one string list of the height category in a cavesandcliffsbackport.cfg (Forge config format).

    python -I tools/height/set_list.py <cfg> <key> <comma-separated values>

An empty value list empties it. A key Forge has not written yet (a new setting) is added to the height category.
Only that key changes; the file keeps its line endings.
"""
import re
import sys

KEY_INDENT = " " * 8
VALUE_INDENT = " " * 12
CLOSE = " " * 9 + ">"


def main():
    path, key, values = sys.argv[1], sys.argv[2], sys.argv[3]
    with open(path, encoding="utf-8", newline="") as f:
        s = f.read()
    nl = "\r\n" if "\r\n" in s else "\n"
    s = s.replace("\r\n", "\n")
    body = "".join(VALUE_INDENT + v + "\n" for v in values.split(",") if v)
    pattern = r"(\n" + KEY_INDENT + "S:" + re.escape(key) + r" <\n)(.*?)(\s*>)"
    s, n = re.subn(pattern, lambda m: m.group(1) + body + CLOSE, s, count=1, flags=re.S)
    if n != 1:
        m = re.search(r"^\s*height \{\n", s, flags=re.M)
        if not m:
            raise SystemExit("no height category in " + path)
        s = s[:m.end()] + KEY_INDENT + "S:" + key + " <\n" + body + CLOSE + "\n\n" + s[m.end():]
    with open(path, "w", encoding="utf-8", newline="") as f:
        f.write(s.replace("\n", nl))


if __name__ == "__main__":
    main()
