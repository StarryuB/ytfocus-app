import io
# --- JsonFilter.kt: NFKD + unicode whitespace ---
p='app/src/main/java/com/ytfocus/app/inject/JsonFilter.kt'
s=open(p,encoding='utf8').read()
old="""        var t = Normalizer.normalize(s, Normalizer.Form.NFD)
        t = t.replace(Regex("\\\\p{M}+"), "")
        t = t.replace('\u0111', 'd').replace('\u0110', 'd')
        return t.lowercase().replace(Regex("\\\\s+"), " ").trim()"""
new="""        /* NFKD (not NFD): also folds full-width, circled, math-bold and ligature forms
           to plain ASCII, so styled titles cannot evade keyword matching.
           Mirrors injection.js norm(). */
        var t = Normalizer.normalize(s, Normalizer.Form.NFKD)
        t = t.replace(Regex("\\\\p{M}+"), "")
        t = t.replace('\u0111', 'd').replace('\u0110', 'd')
        /* UNICODE_CHARACTER_CLASS so \\s collapses NBSP and other Unicode spaces
           (JS \\s already does; without it the JSON filter and the DOM filter disagree). */
        return t.lowercase().replace(WS_RE, " ").trim()"""
assert old in s, 'norm block not found'
s=s.replace(old,new)
anchor='object JsonFilter {\n'
add='object JsonFilter {\n\n    private val WS_RE = Regex("\\\\s+", RegexOption.UNICODE_CHARACTER_CLASS)\n'
assert anchor in s
s=s.replace(anchor,add,1)
open(p,'w',encoding='utf8').write(s)
print('JsonFilter.kt patched')

# --- injection.js: NFKD ---
p='app/src/main/assets/injection.js'
s=open(p,encoding='utf8').read()
old=".normalize('NFD')"
assert old in s
s=s.replace(old,".normalize('NFKD') /* NFKD folds full-width/circled/math-bold/ligatures; mirror of JsonFilter.norm */")
open(p,'w',encoding='utf8').write(s)
print('injection.js patched')
