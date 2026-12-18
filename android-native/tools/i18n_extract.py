"""Kotlin string-literal scanner used to localise the app (fa → ar, en).

  python3 i18n_extract.py list  <src_dir> <out.json>          # unique Persian literals not yet wrapped in tr(...)
  python3 i18n_extract.py apply <src_dir> <translations.json>  # wraps each literal: "fa" → tr("fa", "ar", "en")

A literal is the exact source text between the quotes (templates like $x / ${expr} are kept verbatim, so the
Arabic and English versions must use the same template expressions). Literals already inside tr(…) are skipped.
"""
import json, os, re, sys

PERSIAN = re.compile('[\u0600-\u06FF]')


def scan(src):
    """Yields (start, end, raw) of every top-level double-quoted string literal (not raw triple-quoted)."""
    i, n = 0, len(src)
    out = []
    def skip_string(i):
        # i at opening quote; returns index after closing quote; handles ${ ... } with nested strings
        j = i + 1
        while j < n:
            c = src[j]
            if c == '\\': j += 2; continue
            if c == '"': return j + 1
            if c == '$' and j + 1 < n and src[j + 1] == '{':
                j = skip_block(j + 2); continue
            j += 1
        return n
    def skip_block(j):
        depth = 1
        while j < n and depth:
            c = src[j]
            if c == '"':
                if src.startswith('"""', j): j = src.index('"""', j + 3) + 3; continue
                j = skip_string(j); continue
            if c == '\'':
                j = src.index('\'', j + 2 if src[j + 1] == '\\' else j + 1) + 1; continue
            if c == '{': depth += 1
            elif c == '}': depth -= 1
            j += 1
        return j
    while i < n:
        c = src[i]
        if src.startswith('//', i): i = src.find('\n', i); i = n if i < 0 else i; continue
        if src.startswith('/*', i): i = src.find('*/', i) + 2; continue
        if src.startswith('"""', i): i = src.index('"""', i + 3) + 3; continue
        if c == '\'' :
            # char literal ('a', '\n', '\u0640'); a stray apostrophe is skipped
            m = re.match(r"'(\\u[0-9a-fA-F]{4}|\\.|[^'\\])'", src[i:i + 8])
            i = i + (len(m.group(0)) if m else 1); continue
        if c == '"':
            e = skip_string(i)
            out.append((i, e, src[i + 1:e - 1]))
            i = e; continue
        i += 1
    return out


def wrapped(src, start):
    k = start - 1
    while k >= 0 and src[k] in ' \n\t': k -= 1
    return src[max(0, k - 2):k + 1] == 'tr('


def candidates(src):
    """Persian literals not yet localised: skips tr("fa", "ar", "en") arguments and SearchIndex synonym tables."""
    lits = scan(src)
    out = []; skip = 0
    for idx, (s, e, raw) in enumerate(lits):
        if skip:
            skip -= 1
            continue
        if wrapped(src, s):
            skip = 2
            continue
        if PERSIAN.search(raw): out.append((s, e, raw))
    return out


def files(d):
    for root, _, fs in os.walk(d):
        for f in fs:
            if f.endswith('.kt'): yield os.path.join(root, f)


def nested_persian(raw):
    return bool(re.search(r'\$\{[^}]*"[^"]*[\u0600-\u06FF]', raw))


if __name__ == '__main__':
    mode, d, path = sys.argv[1:4]
    if mode == 'list':
        seen = {}
        for f in files(d):
            src = open(f, encoding='utf-8').read()
            if f.endswith(('SearchIndex.kt', 'I18n.kt', 'IslamicAssetsRepository.kt')): continue
            for s, e, raw in candidates(src):
                seen.setdefault(raw, os.path.relpath(f, d))
        json.dump([{'fa': k, 'file': v} for k, v in seen.items()], open(path, 'w'), ensure_ascii=False, indent=0)
        print(len(seen))
    else:
        tr = json.load(open(path, encoding='utf-8'))
        missing = set(); changed = 0
        for f in files(d):
            src = open(f, encoding='utf-8').read()
            if f.endswith(('SearchIndex.kt', 'I18n.kt', 'IslamicAssetsRepository.kt')): continue
            lits = candidates(src)
            if not lits: continue
            out = []; last = 0
            for s, e, raw in lits:
                t = tr.get(raw)
                if not t: missing.add(raw); continue
                ar, en = t
                out.append(src[last:s]); out.append('tr("%s", "%s", "%s")' % (raw, ar, en)); last = e; changed += 1
            out.append(src[last:])
            new = ''.join(out)
            if new != src:
                if 'import ir.ashganharam.app.core.i18n.tr' not in new and not f.endswith('/i18n/I18n.kt'):
                    new = re.sub(r'^(package [^\n]+\n)', r'\1\nimport ir.ashganharam.app.core.i18n.tr\n', new, count=1)
                open(f, 'w', encoding='utf-8').write(new)
        print('wrapped', changed, 'missing', len(missing))
        for m in sorted(missing)[:50]: print('  MISSING', m)
