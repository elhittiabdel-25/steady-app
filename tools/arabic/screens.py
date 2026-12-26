"""The texts of the app's own screens (written in the Kotlin files), and what Arabic is still missing for them.

  python3 tools/arabic/screens.py            every text without Arabic yet, by file
  python3 tools/arabic/screens.py all        every text
The Arabic is in tools/arabic/words.txt: "English = Arabic", one per line; \\n is a new line. `build` turns it into assets/ar/words.json.
"""
import json, os, re, sys
ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
SRC = ROOT + '/app/src/main/java/app/steady'
SKIP = re.compile(r'^(?:[a-z0-9_:./-]+|[A-Z][A-Z0-9_]+|#[0-9A-Fa-f]+|%[^ ]*|[a-z]+[A-Z][A-Za-z]*)$')

def strings(path):
    """every text in quotes of a Kotlin file, with its line; an inserted value becomes ${...}"""
    s = open(path).read(); i = 0; line = 1; out = []; n = len(s)
    while i < n:
        c = s[i]
        if c == '\n': line += 1; i += 1; continue
        if s.startswith('//', i): i = s.find('\n', i); i = n if i < 0 else i; continue
        if s.startswith('/*', i): j = s.find('*/', i) + 2; line += s.count('\n', i, j); i = j; continue
        if c == "'":
            m = re.match(r"'(?:\\u[0-9A-Fa-f]{4}|\\.|[^\\'])'", s[i:]);
            if m: i += m.end(); continue
        if s.startswith('"""', i): j = s.find('"""', i + 3) + 3; line += s.count('\n', i, j); i = j; continue
        if c == '"':
            j = i + 1; buf = ''; depth = 0
            while True:
                d = s[j]
                if d == '\\':
                    e = s[j + 1]
                    if e == 'u': buf += chr(int(s[j + 2:j + 6], 16)); j += 6
                    else: buf += {'n': '\n', 't': '\t'}.get(e, e); j += 2
                    continue
                if s.startswith('${', j):
                    k = j + 2; depth = 1; inner = []
                    while depth:
                        if s[k] == '{': depth += 1
                        elif s[k] == '}': depth -= 1
                        elif s[k] == '"':
                            m = re.match(r'"((?:\\.|[^"\\])*)"', s[k:]); inner.append(m.group(1)); k += m.end() - 1
                        k += 1
                    buf += '\u27e6' + s[j + 2:k - 1] + '\u27e7'; j = k; out += [(line, x) for x in inner]; continue
                if d == '$' and re.match(r'\$[A-Za-z_]', s[j:]):
                    m = re.match(r'\$[A-Za-z_][A-Za-z0-9_]*', s[j:]); buf += '\u27e6' + m.group(0)[1:] + '\u27e7'; j += m.end(); continue
                if d == '"': break
                buf += d; j += 1
            out.append((line, buf)); i = j + 1; continue
        i += 1
    return out

def files():
    for d, _, fs in sorted(os.walk(SRC)):
        for f in sorted(fs):
            if f.endswith('.kt') and not d.endswith('/live'): yield os.path.join(d, f)

def wanted(t): return bool(re.search('[A-Za-z]{2}', re.sub('\u27e6.*?\u27e7', '', t))) and not SKIP.match(t)

if __name__ == '__main__':
    sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
    only = [a for a in sys.argv[1:] if a.endswith('.kt')]
    seen = set(); total = 0
    for p in files():
        if only and not any(p.endswith('/' + o) for o in only): continue
        rows = [(l, t) for l, t in strings(p) if wanted(t) and t not in seen and not seen.add(t)]
        if rows: print('##', p[len(SRC) + 1:])
        for l, t in rows: print(f'{l}: ' + t.replace('\n', '\\n')); total += len(re.findall(r"[A-Za-z']+", t))
    print('words:', total)
