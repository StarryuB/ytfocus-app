#!/bin/bash
cd /work/ytf-fuzz/repo
F=app/src/main/java/com/ytfocus/app/inject/JsonFilter.kt
cp $F /tmp/JF.orig
python3 - <<'PY'
p='app/src/test/java/com/ytfocus/app/inject/PropKwTest.kt'
s=open(p).read()
s=s.replace('private val rnd = Random(20261206L)','private val rnd = Random(System.getenv("YTF_PROP_SEED")?.toLong() ?: 20261206L).also {\n        System.getenv("YTF_PROP_LOCALE")?.let { l -> java.util.Locale.setDefault(java.util.Locale.forLanguageTag(l)) }\n    }')
open(p,'w').write(s)
PY
run(){ rm -rf app/build/test-results/testDebugUnitTest; /tmp/ytf-fz.sh 'com.ytfocus.app.inject.PropKwTest' "$1" >/dev/null 2>&1; echo "$1: $(grep -aE 'PROPKW cases' /work/ytf-fuzz/test-$1.log | head -1) $(grep -a 'PROPKW FAIL' /work/ytf-fuzz/test-$1.log | sed 's/ kw=.*//' | sort | uniq -c | tr '\n' ';') $(grep -aE '^e: ' /work/ytf-fuzz/test-$1.log | head -1|cut -c1-120)"; }
mut(){ name=$1; shift; cp /tmp/JF.orig $F; python3 - "$@" <<'PY'
import sys
a,b=sys.argv[1],sys.argv[2]
p='app/src/main/java/com/ytfocus/app/inject/JsonFilter.kt'
s=open(p).read()
assert s.count(a)>=1,a
open(p,'w').write(s.replace(a,b,1))
PY
run m_$name; }
: > /work/ytf-fuzz/mut.out
{
run base
mut noNFKD "Normalizer.Form.NFKD)" "Normalizer.Form.NFC)"
mut noDbar "t = t.replace('đ', 'd').replace('Đ', 'd').replace('ð', 'd').replace('Ð', 'd')" 't = t'
mut noExcl 'excl.none { it.hits(normText) }' 'true'
mut exclLoses 'return hit && excl.none { it.hits(normText) }' 'return if (excl.any { it.hits(normText) }) hit else false'
mut noLower 't.lowercase()' 't'
cp /tmp/JF.orig $F; sed -i 's/\.replace(CF_RE, "")//g' $F; run m_noCfAll
mut noFold 'if (b == null) "" else if (KEEP_MARKS_BASE.matches(b))' 'if (b == null) "" else if (true)'
mut exclAsciiSpace '(?:^|[\\t\\n\\u000B\\f\\r \\u00A0' '(?:^|[ \\u00A0'
mut wordNoM 'Regex("(^|[^\\p{L}\\p{N}\\p{M}])" + Regex.escape(phrase)' 'Regex("(^|[^\\p{L}\\p{N}])" + Regex.escape(phrase)'
mut noNFC 't = Normalizer.normalize(t, Normalizer.Form.NFC)' 't = t'
mut startsAsContains '2 -> normText.startsWith(phrase)' '2 -> normText.contains(phrase)'
cp /tmp/JF.orig $F
for sd in 1 2 3 4 5; do YTF_PROP_SEED=$sd run seed$sd; done
YTF_PROP_LOCALE=tr-TR run tr
YTF_PROP_LOCALE=tr-TR YTF_PROP_SEED=7 run tr7
echo DONE
} >> /work/ytf-fuzz/mut.out 2>&1
