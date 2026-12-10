p='app/src/main/java/com/ytfocus/app/inject/JsonFilter.kt'
s=open(p,encoding='utf8').read()
s=s.replace('private val WS_RE = Regex("\\\\s+", RegexOption.UNICODE_CHARACTER_CLASS)',
            'private val WS_RE = Regex("[\\\\s\\\\u00a0\\\\u1680\\\\u2000-\\\\u200a\\\\u2028\\\\u2029\\\\u202f\\\\u205f\\\\u3000]+")')
open(p,'w',encoding='utf8').write(s)
print('ws regex fixed')
