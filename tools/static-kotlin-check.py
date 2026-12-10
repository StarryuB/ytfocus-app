#!/usr/bin/env python3
"""static-kotlin-check: finds the compile errors that lane merges produce, without gradle or kotlinc.

A heuristic checker, not a compiler. It reads every .kt file of the app, builds a scope tree (file, class,
function, lambda, block) and reports:
  undeclared      a bare lower-case name that no enclosing scope, import, supertype or same-package top level declares
  val-reassign    `name = ...` (or ++/--, or += on a numeric/string val) where name is a val/parameter with an initializer
  redeclaration   the same val/var twice in one scope, or two functions with the same name and parameter types in one scope
  missing-import  a project class/function used from another package without an import
  bad-import      an import of a project package member that does not exist, or two imports of one simple name
  dup-import      the same import twice
  arg-count       a call to a project function that exists once, with too few/many/unknown-named arguments
  brackets        unbalanced (), [], {}
  unknown-member  `Type.name` where Type is a project class/object whose members (with supertypes) do not include name; also arg-count of Type.fn(...)
  unresolved-call a bare call to a function that is declared nowhere (project, imports, stdlib list); skipped when a supertype is outside the project
Everything it cannot decide it leaves alone: it prefers a missed error to a false alarm.

Usage:  python3 tools/static-kotlin-check.py [--root DIR] [--src REL]... [--report PREFIX]... [--allow FILE] [--no-calls]
Default sources: app/src/main/java and app/src/test/java (both are indexed; --report limits which files are reported).
Exit 1 when it prints a finding.  Whitelist: tools/static-kotlin-check.allow (see the file header).
Output line:  path:line: [category] message
"""
import os
import re
import sys
import argparse
from collections import defaultdict

KEYWORDS = set("""as break class continue do else false for fun if in interface is null object package return super this throw true
try typealias typeof val var when while by catch constructor delegate dynamic field file finally get import init param property
receiver set setparam value where abstract actual annotation companion const crossinline data enum expect external final infix inline
inner internal lateinit noinline open operator out override private protected public reified sealed suspend tailrec vararg it
yield value""".split())
INFIX = set('provides providesDefault coroutineScope and or xor shl shr ushr to until step downTo inv isAlwaysOn isLockdownEnabled'.split())
ROOT_PKGS = set("android androidx java javax kotlin kotlinx com org dalvik libcore sun".split())
# bare lower-case names that come from Context/Service/Activity/Receiver/Compose receivers or the language, not from this project
FRAMEWORK_NAMES = set("""applicationContext baseContext resources assets packageName packageManager contentResolver intent window lifecycle
lifecycleScope application mainLooper classLoader applicationInfo filesDir cacheDir theme display isFinishing onBackPressedDispatcher
activity javaClass classLoader hashCode message cause stackTrace localizedMessage size length indices lastIndex name ordinal
args it field value""".split())
STDLIB_TYPES = set("""Any Nothing Unit Boolean Byte Short Int Long Float Double Char String Array BooleanArray ByteArray ShortArray IntArray
LongArray FloatArray DoubleArray CharArray UByte UShort UInt ULong List MutableList Set MutableSet Map MutableMap Collection MutableCollection
Iterable MutableIterable Iterator MutableIterator ListIterator Sequence Pair Triple Lazy Result Regex MatchResult Comparable Comparator Number
CharSequence StringBuilder Throwable Exception Error RuntimeException IllegalStateException IllegalArgumentException NullPointerException
IndexOutOfBoundsException UnsupportedOperationException NumberFormatException ArithmeticException ClassCastException ConcurrentModificationException
NoSuchElementException OutOfMemoryError StackOverflowError AssertionError NoClassDefFoundError ExceptionInInitializerError LinkageError
InterruptedException CloneNotSupportedException Thread Runnable Runtime System Math Object Class Enum Void Process ProcessBuilder Character
Integer Cloneable AutoCloseable Closeable Deprecated Override Suppress Volatile Synchronized Transient JvmStatic JvmField JvmOverloads JvmName
Throws OptIn Target Retention Repeatable ReplaceWith DeprecationLevel IntRange LongRange CharRange IntProgression LongProgression
Annotation Function Function0 Function1 Function2 Function3 KClass KProperty KFunction KProperty0 KProperty1 Comparator ThreadLocal StringBuffer
Iterable ArrayList HashMap HashSet LinkedHashMap LinkedHashSet ArrayDeque Appendable UninitializedPropertyAccessException
Metadata PublishedApi DslMarker ExperimentalStdlibApi SuppressWarnings FunctionalInterface SafeVarargs""".split())
STDLIB_FUNS = set('''listOf mutableListOf arrayListOf listOfNotNull emptyList setOf mutableSetOf hashSetOf linkedSetOf sortedSetOf emptySet mapOf mutableMapOf hashMapOf
linkedMapOf sortedMapOf emptyMap arrayOf arrayOfNulls emptyArray intArrayOf longArrayOf byteArrayOf shortArrayOf charArrayOf booleanArrayOf floatArrayOf doubleArrayOf
ubyteArrayOf uintArrayOf sequenceOf emptySequence generateSequence sequence iterator buildList buildMap buildSet buildString println print readLine readln readlnOrNull
require requireNotNull check checkNotNull error assert TODO lazy lazyOf run with apply let also repeat synchronized use to maxOf minOf pairOf
lateinit enumValues enumValueOf enumEntries typeOf suspendCoroutine runCatching arrayListOf Array IntArray ByteArray LongArray BooleanArray CharArray FloatArray DoubleArray
ShortArray String Pair Triple Regex StringBuilder Char Int Long Short Byte Float Double Boolean Throwable Exception RuntimeException
IllegalStateException IllegalArgumentException UnsupportedOperationException NumberFormatException List Map Set MutableList MutableMap MutableSet ArrayList HashMap HashSet
LinkedHashMap LinkedHashSet Thread Runnable Object Any Unit Nothing Result Sequence Comparator Lazy Error AssertionError StackOverflowError OutOfMemoryError
IndexOutOfBoundsException NullPointerException ClassCastException ArithmeticException IllegalAccessException ConcurrentModificationException NoSuchElementException
InterruptedException arrayOfNulls compareBy compareByDescending naturalOrder reverseOrder nullsFirst nullsLast maxOf minOf measureTimeMillis measureNanoTime
assertEquals assertTrue assertFalse assertNull assertNotNull assertSame assertNotSame assertArrayEquals fail assertThrows assertThat suspendCancellableCoroutine
mutableStateOf mutableIntStateOf mutableLongStateOf mutableFloatStateOf derivedStateOf remember rememberSaveable rememberCoroutineScope produceState snapshotFlow
flow flowOf emptyFlow callbackFlow channelFlow runBlocking launch async coroutineScope supervisorScope withContext withTimeout withTimeoutOrNull delay yield
currentCoroutineContext awaitAll joinAll cancel ensureActive'''.split())
RECV_LOWER = set("""apply with run buildString buildList buildMap buildSet semantics drawBehind drawWithContent drawWithCache graphicsLayer
composed pointerInput edit use block action content builder configure Modifier""".split())
CONT_END = set([',', '(', '[', '=', '->', '.', '?.', '?:', '&&', '||', '+', '-', '*', '/', '%', ':', '{', '==', '!=', '<', '>', '<=', '>=',
                '+=', '-=', '*=', '/=', '%=', '!', '..', '::', 'in', 'is', 'as', 'by', 'else', 'if', 'when', 'while', 'for', '@', '⟦'])
CONT_START = set(['.', '?.', '?:', '&&', '||', ':', '->', '*', '/', '%', '==', '!=', '<=', '>=', '=', 'else', 'catch', 'finally', 'by', 'as', 'is', 'in'])
ASSIGN = set(['=', '+=', '-=', '*=', '/=', '%='])

SYM_MULTI = ['...', '===', '!==', '..<', '->', '::', '?.', '?:', '!!', '==', '!=', '<=', '>=', '&&', '||', '+=', '-=', '*=', '/=', '%=', '++', '--', '..']
NUM_RE = re.compile(r'0[xX][0-9a-fA-F_]+[uUL]*|0[bB][01_]+[uUL]*|\d[\d_]*(?:\.\d[\d_]*)?(?:[eE][+-]?\d+)?[fFLuU]*')
ID_RE = re.compile(r'[^\W\d]\w*', re.UNICODE)


# ---------------------------------------------------------------- lexer
def lex(text):
    toks = []
    n = len(text)

    def scan_string(i, line, raw):
        # i is after the opening quote(s); returns (i, line) after the closing quote(s)
        while i < n:
            c = text[i]
            if raw:
                if text.startswith('"""', i):
                    j = i + 3
                    while j < n and text[j] == '"':
                        j += 1
                    return j, line
            else:
                if c == '"':
                    return i + 1, line
                if c == '\\':
                    i += 2
                    continue
                if c == '\n':
                    return i, line
            if c == '\n':
                line += 1
            if c == '$' and i + 1 < n:
                d = text[i + 1]
                if d == '{':
                    toks.append(('sym', '⟦', line))
                    i, line = lex_code(i + 2, line, True)
                    toks.append(('sym', '⟧', line))
                    continue
                m = ID_RE.match(text, i + 1)
                if m:
                    toks.append(('sym', '⟦', line))
                    toks.append(('id', m.group(0), line))
                    toks.append(('sym', '⟧', line))
                    i = m.end()
                    continue
            i += 1
        return i, line

    def lex_code(i, line, stop_brace):
        depth = 0
        while i < n:
            c = text[i]
            if c == '\n':
                line += 1
                i += 1
                continue
            if c in ' \t\r':
                i += 1
                continue
            if text.startswith('//', i):
                j = text.find('\n', i)
                i = n if j < 0 else j
                continue
            if text.startswith('/*', i):
                d = 1
                i += 2
                while i < n and d > 0:
                    if text.startswith('/*', i):
                        d += 1
                        i += 2
                    elif text.startswith('*/', i):
                        d -= 1
                        i += 2
                    else:
                        if text[i] == '\n':
                            line += 1
                        i += 1
                continue
            if text.startswith('"""', i):
                toks.append(('str', '""', line))
                i, line = scan_string(i + 3, line, True)
                continue
            if c == '"':
                toks.append(('str', '""', line))
                i, line = scan_string(i + 1, line, False)
                continue
            if c == "'":
                if i + 1 < n and text[i + 1] == '\\':
                    j = i + 3
                else:
                    j = i + 2
                while j < n and text[j] != "'" and text[j] != '\n':
                    j += 1
                toks.append(('str', "''", line))
                i = j + 1
                continue
            if c == '`':
                j = text.find('`', i + 1)
                if j > 0:
                    toks.append(('id', text[i + 1:j], line))
                    i = j + 1
                    continue
            m = ID_RE.match(text, i)
            if m:
                toks.append(('id', m.group(0), line))
                i = m.end()
                continue
            if c.isdigit():
                m = NUM_RE.match(text, i)
                toks.append(('num', m.group(0), line))
                i = m.end()
                continue
            if c == '{':
                depth += 1
            elif c == '}':
                if depth == 0 and stop_brace:
                    return i + 1, line
                depth -= 1
            for s in SYM_MULTI:
                if text.startswith(s, i):
                    toks.append(('sym', s, line))
                    i += len(s)
                    break
            else:
                toks.append(('sym', c, line))
                i += 1
        return i, line

    lex_code(0, 1, False)
    return toks


# ---------------------------------------------------------------- model
class Scope(object):
    def __init__(self, kind, parent, line):
        self.kind = kind
        self.parent = parent
        self.line = line
        self.nullv = set()
        self.is_interface = False
        self.is_abstract = False
        self.delegated = False
        self.vtypes = {}
        self.decl = {}          # name -> (kind, hasInit, line, initKind)
        self.funs = defaultdict(list)   # name -> [param type signature]
        self.recv = False
        self.supers = []
        self.name = None
        self.is_companion = False
        self.is_enum = False
        self.entries_open = False
        self.body_depth = -1


class FileModel(object):
    def __init__(self, path, rel, text):
        self.path = path
        self.rel = rel
        self.text = text
        self.pkg = ''
        self.imports = []       # (fqn, simple, alias, star, line)
        self.toks = lex(text)
        self.findings = []
        self.uses = []          # (idx, scope)
        self.calls = []         # (idx, scope)
        self.assigns = []       # (idx, scope, op)
        self.types = []         # (idx, scope)
        self.top_decl = set()
        self.nested_decl = set()
        self.fundecls = []      # (name, params, line, scope, is_ext, has_vararg)
        self.class_members = defaultdict(set)
        self.class_supers = {}
        self.class_names = set()
        self.members = []       # (type idx, member idx)
        self.vis = defaultdict(list)        # (owner class, member) -> [mods]
        self.enum_entries = defaultdict(list)
        self.sealed = set()
        self.ctors = defaultdict(list)      # class -> [[param dicts]]
        self.abs_props = defaultdict(set)
        self.pk = defaultdict(list)
        self.private_set = set()
        self.last_prop = None
        self.class_scopes = []
        self.skip_lines = set()
        self.decl_pos = set()
        self.param_pos = set()
        self.root = Scope('file', None, 1)
        self.parse_header()

    def add(self, line, cat, msg):
        self.findings.append((self.rel, line, cat, msg))

    def parse_header(self):
        for ln, raw in enumerate(self.text.split('\n'), 1):
            s = raw.strip()
            m = re.match(r'package\s+([\w.]+)', s)
            if m:
                self.pkg = m.group(1)
                self.skip_lines.add(ln)
                continue
            m = re.match(r'import\s+([\w.`]+?)(\.\*)?(?:\s+as\s+(\w+))?\s*(?:;|//.*)?$', s)
            if m and s.startswith('import '):
                fqn = m.group(1).replace('`', '')
                star = bool(m.group(2))
                simple = fqn.split('.')[-1]
                self.imports.append((fqn, simple, m.group(3), star, ln))
                self.skip_lines.add(ln)


MODSET = set('private protected internal public override open abstract final sealed data enum inline value suspend operator infix tailrec external lateinit const companion'.split())


def mods_before(toks, i):
    out = set()
    j = i - 1
    while j >= 0 and toks[j][0] == 'id' and toks[j][1] in MODSET:
        out.add(toks[j][1])
        j -= 1
    return out


def owner_of(scope):
    if scope.kind == 'class':
        if scope.is_companion and scope.parent is not None and scope.parent.kind == 'class':
            return scope.parent.name
        return scope.name
    return None


def matching(toks, i, open_t, close_t):
    """index of the token that closes the bracket opened at i"""
    d = 0
    n = len(toks)
    while i < n:
        t = toks[i][1]
        if toks[i][0] == 'sym':
            if t == open_t:
                d += 1
            elif t == close_t:
                d -= 1
                if d == 0:
                    return i
        i += 1
    return -1


def split_top(toks, a, b, generics=False):
    """split toks[a:b] on commas at depth 0; returns list of (start, end)"""
    out = []
    d = 0
    s = a
    for i in range(a, b):
        k, t, _ = toks[i]
        if k == 'sym':
            if t in '([{⟦':
                d += 1
            elif t in ')]}⟧':
                d -= 1
            elif generics and t == '<' and i > a and toks[i - 1][0] == 'id':
                d += 1
            elif generics and t == '>' and d > 0:
                d -= 1
            elif t == ',' and d == 0:
                out.append((s, i))
                s = i + 1
    if s < b:
        out.append((s, b))
    return out


def skip_angle(toks, j):
    """toks[j] is '<'; returns index after the matching '>' (or j when it is not generics)"""
    d = 0
    k = j
    n = len(toks)
    while k < n and k < j + 60:
        t = toks[k][1]
        if toks[k][0] == 'sym':
            if t == '<':
                d += 1
            elif t == '>':
                d -= 1
                if d == 0:
                    return k + 1
            elif t in ('{', '}', ';', '=', '&&', '||'):
                return j
            elif t not in (',', '?', '.', '(', ')', '->', '@', '*', ':'):
                return j
        elif toks[k][0] == 'num' or toks[k][0] == 'str':
            return j
        k += 1
    return j


def parse_params(toks, a, b, fm):
    """params between '(' at a-1 and ')' at b. returns list of dicts"""
    out = []
    for s, e in split_top(toks, a, b, True):
        k = s
        vararg = False
        isprop = None
        mods = []
        while k < e:
            kk, t, _ = toks[k]
            if kk == 'sym' and t == '@':
                k += 2
                if k < e and toks[k][1] == '(':
                    k = matching(toks, k, '(', ')') + 1
                continue
            if kk == 'id' and t in ('vararg', 'noinline', 'crossinline', 'private', 'public', 'protected', 'internal', 'override', 'open', 'final'):
                mods.append(t)
                if t == 'vararg':
                    vararg = True
                k += 1
                continue
            if kk == 'id' and t in ('val', 'var'):
                isprop = t
                k += 1
                continue
            break
        if k >= e or toks[k][0] != 'id':
            continue
        name = toks[k][1]
        ty = []
        default = False
        kk2 = k + 1
        if kk2 < e and toks[kk2][1] == ':':
            kk2 += 1
            d = 0
            while kk2 < e:
                t = toks[kk2][1]
                if toks[kk2][0] == 'sym':
                    if t in '([{':
                        d += 1
                    elif t in ')]}':
                        d -= 1
                    elif t == '=' and d == 0:
                        default = True
                        break
                ty.append(t)
                kk2 += 1
        fm.param_pos.add(k)
        out.append({'name': name, 'type': ' '.join(ty), 'default': default, 'vararg': vararg, 'prop': isprop, 'idx': k, 'mods': mods})
    return out


# ---------------------------------------------------------------- parser
def build(fm, project):
    toks = fm.toks
    n = len(toks)
    sc = [fm.root]          # scope stack
    br = []                 # bracket stack: [text, scope or None, prevtext]
    pend = []               # pending scopes: dicts
    last_close = {}         # idx of ')' -> prev token text of its '('
    prev_open_text = []

    def tk(i):
        return toks[i] if 0 <= i < n else ('none', '', 0)

    def declare(scope, name, kind, has_init, line, init_kind=''):
        if name == '_' or not name:
            return
        old = scope.decl.get(name)
        if old and old[0] in ('val', 'var') and kind in ('val', 'var') and scope.kind != 'file' and old[2] != line:
            fm.add(line, 'redeclaration', "'%s' is declared twice in the same scope (first at line %d)" % (name, old[2]))
        scope.decl[name] = (kind, has_init, line, init_kind)
        if scope.kind in ('class', 'file') and kind in ('val', 'var', 'fun', 'class'):
            if scope.kind == 'file':
                fm.top_decl.add(name)
            else:
                fm.nested_decl.add(name)
                if scope.name:
                    fm.class_members[scope.name].add(name)

    def push_pending(scope, kind, depth, body_ok=True):
        pend.append({'scope': scope, 'kind': kind, 'depth': depth, 'saw_eq': False, 'body_ok': body_ok})
        sc.append(scope)

    def pop_pending(item):
        pend.remove(item)
        if sc and sc[-1] is item['scope']:
            sc.pop()
        else:
            try:
                sc.remove(item['scope'])
            except ValueError:
                pass

    def callee_before(i):
        """name of the call a '{' at i is a trailing lambda of, or None"""
        if i == 0:
            return None
        pk, pt, _ = toks[i - 1]
        if pk == 'sym' and pt == ')':
            return last_close.get(i - 1)
        if pk == 'id':
            return pt
        return None

    i = 0
    while i < n:
        k, t, ln = toks[i]
        cur = sc[-1]
        depth = len(br)
        # ---- pending statement ends
        while pend:
            it = pend[-1]
            close = False
            if k == 'sym' and t in (')', ']', '}', '⟧') and it['depth'] >= depth:
                close = True
            elif k == 'sym' and t == ';' and it['depth'] == depth:
                close = True
            elif it['depth'] == depth and i > 0 and ln > toks[i - 1][2]:
                pt = toks[i - 1][1]
                if toks[i - 1][0] == 'sym' and pt in CONT_END:
                    pass
                elif toks[i - 1][0] == 'id' and (pt in ('in', 'is', 'as', 'by', 'else', 'if', 'when', 'while', 'for', 'try', 'do') or pt in INFIX):
                    pass
                elif it['kind'] == 'control' and (it.get('hdr_end') == i - 1 or (toks[i - 1][1] == ')' and last_close.get(i - 1) in ('if', 'while', 'for'))):
                    pass
                elif (k == 'sym' and t in CONT_START) or (k == 'id' and t in CONT_START):
                    pass
                elif k == 'sym' and t == '{' and it['body_ok'] and not it['saw_eq']:
                    pass
                else:
                    close = True
            if close:
                pop_pending(it)
                continue
            break
        cur = sc[-1]
        depth = len(br)

        if k == 'sym':
            if t in ('(', '[', '⟦'):
                br.append([t, None, toks[i - 1][1] if i else ''])
            elif t in (')', ']', '⟧'):
                if br:
                    e = br.pop()
                    if t == ')':
                        last_close[i] = e[2]
                else:
                    fm.add(ln, 'brackets', "unmatched '%s'" % t)
            elif t == '{':
                bound = None
                if pend:
                    it = pend[-1]
                    if it['depth'] == depth and it['body_ok'] and not it['saw_eq'] and (it['kind'] != 'control' or it.get('hdr_end') == i - 1):
                        bound = it
                if bound:
                    pend.remove(bound)
                    scope = bound['scope']
                    scope.body_depth = depth + 1
                    br.append(['{', scope, ''])
                    if scope.kind == 'class' and scope.is_enum:
                        scope.entries_open = True
                else:
                    pk, pt, _ = tk(i - 1)
                    kind = 'lambda'
                    if (pk == 'sym' and pt == '->') or (pk == 'id' and pt in ('else', 'try', 'finally', 'do', 'init')):
                        kind = 'block'
                    elif pk == 'sym' and pt == ')' and last_close.get(i - 1) in ('when', 'if', 'while', 'for', 'catch', 'switch'):
                        kind = 'block'
                    elif pk == 'id' and pt in ('get', 'set'):
                        kind = 'block'
                    scope = Scope(kind, cur, ln)
                    if kind == 'lambda':
                        c = callee_before(i)
                        if c and ((c[0].isupper()) or c in RECV_LOWER or c in project['recv_funs']):
                            scope.recv = True
                        # lambda parameters
                        j = i + 1
                        lim = min(n, i + 45)
                        found = -1
                        while j < lim:
                            kk, tt, _ = toks[j]
                            if kk == 'sym' and tt == '->':
                                found = j
                                break
                            if kk == 'id' or (kk == 'sym' and tt in (',', ':', '<', '>', '?', '.', '(', ')', '*', '&')):
                                j += 1
                                continue
                            break
                        if found > i + 1:
                            for s, e in split_top(toks, i + 1, found):
                                if toks[s][1] == '(':
                                    for s2, e2 in split_top(toks, s + 1, e - 1 if toks[e - 1][1] == ')' else e):
                                        if toks[s2][0] == 'id':
                                            scope.decl[toks[s2][1]] = ('param', True, toks[s2][2], '')
                                            fm.decl_pos.add(s2)
                                elif toks[s][0] == 'id':
                                    scope.decl[toks[s][1]] = ('param', True, toks[s][2], '')
                                    fm.decl_pos.add(s)
                    sc.append(scope)
                    br.append(['{', scope, ''])
            elif t == '}':
                if br:
                    e = br.pop()
                    scope = e[1]
                    if scope is not None:
                        if sc and sc[-1] is scope:
                            sc.pop()
                        elif scope in sc:
                            sc.remove(scope)
                        if scope.is_companion and scope.parent is not None:
                            for nm, v in scope.decl.items():
                                scope.parent.decl.setdefault(nm, v)
                            if scope.parent.name:
                                fm.class_members[scope.parent.name] |= set(scope.decl.keys())
                else:
                    fm.add(ln, 'brackets', "unmatched '}'")
            elif t == '=':
                for it in pend:
                    if it['depth'] == depth and it['kind'] in ('fun', 'class'):
                        it['saw_eq'] = True
                # assignment candidate
                pass
            i_next = i + 1
        elif k == 'id':
            skip_use = (ln in fm.skip_lines) or (i in fm.decl_pos)
            prevk, prevt, _ = tk(i - 1)
            nextk, nextt, _ = tk(i + 1)
            if ln in fm.skip_lines:
                i += 1
                continue
            if t in ('val', 'var') and not (prevk == 'sym' and prevt in ('.', '::', '@')):
                j = i + 1
                if tk(j)[1] == '<':
                    j = skip_angle(toks, j)
                names = []
                if tk(j)[1] == '(':
                    e = matching(toks, j, '(', ')')
                    for s2, e2 in split_top(toks, j + 1, e):
                        if toks[s2][0] == 'id':
                            names.append(toks[s2][1])
                            fm.decl_pos.add(s2)
                    j = e
                else:
                    # extension receiver: val Foo.bar
                    while tk(j + 1)[1] == '.' and tk(j)[0] == 'id':
                        j += 2
                    if tk(j)[0] == 'id':
                        names.append(tk(j)[1])
                        fm.decl_pos.add(j)
                has_init = False
                init_kind = ''
                if names:
                    nl = tk(j)[2]
                    kk = j + 1
                    d = 0
                    has_get = False
                    has_by = False
                    while kk < n and toks[kk][2] == nl:
                        kt, kv = toks[kk][0], toks[kk][1]
                        if kt == 'sym' and kv in '([{⟦':
                            d += 1
                        elif kt == 'sym' and kv in ')]}⟧':
                            d -= 1
                        elif kt == 'id' and kv in ('get', 'set') and d == 0:
                            has_get = has_get or kv == 'get'
                            break
                        elif kt == 'id' and kv == 'by' and d == 0:
                            has_by = True
                            break
                        elif kt == 'sym' and kv == '=' and d == 0:
                            has_init = True
                            nk = tk(kk + 1)
                            init_kind = 'lit' if nk[0] in ('num', 'str') else 'other'
                            break
                        kk += 1
                    if kk < n and toks[kk][2] > nl and toks[kk][1] == 'get':
                        has_get = True
                    declty = ''
                    if len(names) == 1:
                        isnull = False
                        q = j + 1
                        if tk(q)[1] == ':':
                            q += 1
                            tys = []
                            d = 0
                            while q < n and toks[q][2] == nl and q < j + 40:
                                kk2, tt2, _ = toks[q]
                                if kk2 == 'sym' and tt2 == '=' and d == 0:
                                    break
                                if kk2 == 'id' and tt2 == 'by' and d == 0:
                                    break
                                if kk2 == 'sym' and tt2 in ('(', '<', '['):
                                    d += 1
                                elif kk2 == 'sym' and tt2 in (')', '>', ']'):
                                    d -= 1
                                tys.append(tt2)
                                q += 1
                            isnull = bool(tys) and tys[-1] == '?' and ('->' not in tys or (len(tys) > 1 and tys[-2] == ')'))
                            declty = ''.join(tys)
                        elif tk(j + 1)[1] == '=' and tk(j + 2)[1] == 'null':
                            isnull = True
                        elif tk(j + 1)[1] == '=' and tk(j + 2)[0] == 'id' and tk(j + 2)[1][:1].isupper() and tk(j + 3)[1] == '(':
                            ce = matching(toks, j + 3, '(', ')')
                            nx = tk(ce + 1) if ce > 0 else ('sym', '.', 0)
                            if ce > 0 and (nx[1] in (';', '}', ')', ',') or nx[2] != toks[ce][2]) and nx[1] not in ('.', '?.', '?:', '!!', '{'):
                                declty = tk(j + 2)[1]
                        if declty and re.fullmatch(r'[A-Z]\w*\??', declty):
                            cur.vtypes[names[0]] = declty.rstrip('?')
                        if isnull:
                            cur.nullv.add(names[0])
                    for nm in names:
                        if j in fm.param_pos:
                            continue
                        if cur.kind == 'class' and owner_of(cur):
                            fm.vis[(owner_of(cur), nm)].append(mods_before(toks, i))
                            fm.pk[(owner_of(cur), nm)].append(t)
                            fm.last_prop = (owner_of(cur), nm)
                            if (cur.is_interface or 'abstract' in mods_before(toks, i)) and not has_init and not has_get and not has_by:
                                fm.abs_props[owner_of(cur)].add(nm)
                        declare(cur, nm, t, has_init, ln, init_kind)
                i += 1
                continue
            if t == 'fun' and nextt != 'interface' and not (prevk == 'sym' and prevt in ('.', '::', '@')) and not (nextk == 'sym' and nextt == '('):
                j = i + 1
                if tk(j)[1] == '<':
                    j = skip_angle(toks, j)
                kk = j
                lim = min(n, j + 40)
                while kk < lim and toks[kk][1] != '(':
                    kk += 1
                if kk < lim and kk > j and toks[kk - 1][0] == 'id':
                    name = toks[kk - 1][1]
                    is_ext = (kk - 2 >= j) and toks[kk - 2][1] == '.'
                    e = matching(toks, kk, '(', ')')
                    if e > 0:
                        params = parse_params(toks, kk + 1, e, fm)
                        scope = Scope('fun', cur, ln)
                        scope.name = None
                        scope.recv = is_ext
                        for p in params:
                            scope.decl[p['name']] = ('param', True, ln, '')
                            fm.decl_pos.add(p['idx'])
                        fm.decl_pos.add(kk - 1)
                        # type parameters
                        if tk(i + 1)[1] == '<':
                            for q in range(i + 1, j):
                                if toks[q][0] == 'id':
                                    fm.nested_decl.add(toks[q][1])
                        sig = tuple(p['type'] for p in params)
                        if name in cur.funs and sig in cur.funs[name] and cur.kind != 'file' or (cur.kind == 'file' and name in cur.funs and sig in cur.funs[name] and not is_ext):
                            fm.add(ln, 'redeclaration', "function '%s(%s)' is declared twice in the same scope" % (name, ', '.join(sig)))
                        cur.funs[name].append(sig)
                        declare(cur, name, 'fun', True, ln)
                        rt = []
                        q = e + 1
                        if tk(q)[1] == ':':
                            q += 1
                            d = 0
                            while q < n and q - e < 45:
                                kk, tt, ll = toks[q]
                                if kk == 'sym':
                                    if tt == '{' and d == 0:
                                        break
                                    if tt == '}' and d == 0:
                                        break
                                    if tt in ('(', '[', '{', '⟦'):
                                        d += 1
                                    elif tt in (')', ']', '}', '⟧'):
                                        d -= 1
                                    elif tt == '=' and d == 0:
                                        break
                                if kk == 'id' and tt == 'where' and d == 0:
                                    break
                                if kk == 'id' and d == 0 and ll != toks[q - 1][2] and tt in ('fun', 'val', 'var', 'class', 'interface', 'object', 'override', 'private', 'internal', 'public', 'protected', 'abstract', 'open', 'sealed', 'data', 'enum', 'companion', 'init', 'constructor', 'typealias', 'const', 'lateinit', 'suspend', 'inline'):
                                    break
                                rt.append(tt)
                                q += 1
                        nullable = bool(rt) and rt[-1] == '?' and ('->' not in rt or (len(rt) > 1 and rt[-2] == ')'))
                        fmods = mods_before(toks, i)
                        if cur.kind == 'class' and owner_of(cur):
                            fm.vis[(owner_of(cur), name)].append(fmods)
                        has_body = tk(q)[1] in ('{', '=')
                        is_abs = cur.kind == 'class' and not has_body and (cur.is_interface or 'abstract' in fmods)
                        for p in params:
                            if re.fullmatch(r'[A-Z]\w*\??', p['type']) and not p['vararg']:
                                scope.vtypes[p['name']] = p['type'].rstrip('?')
                        fm.fundecls.append((name, params, ln, cur, is_ext, any(p['vararg'] for p in params), nullable, fmods, fm.rel, is_abs))
                        push_pending(scope, 'fun', depth)
                i += 1
                continue
            if t in ('class', 'interface', 'object') and not (prevk == 'sym' and prevt in ('::', '.')) and not (nextk == 'sym' and nextt in ('::', '.')):
                j = i + 1
                name = None
                if tk(j)[0] == 'id' and tk(j)[1] not in ('by',):
                    name = tk(j)[1]
                    fm.decl_pos.add(j)
                    j += 1
                scope = Scope('class', cur, ln)
                scope.name = name
                scope.is_interface = (t == 'interface')
                _cm = mods_before(toks, i)
                scope.is_abstract = ('abstract' in _cm) or ('sealed' in _cm) or t == 'interface'
                fm.class_scopes.append((scope, t, ln))
                if name:
                    fm.class_names.add(name)
                if t == 'object' and prevk == 'id' and prevt == 'companion':
                    scope.is_companion = True
                if prevk == 'id' and prevt == 'enum':
                    scope.is_enum = True
                if tk(j)[1] == '<':
                    j2 = skip_angle(toks, j)
                    for q in range(j, j2):
                        if toks[q][0] == 'id':
                            fm.nested_decl.add(toks[q][1])
                    j = j2
                if name and 'sealed' in mods_before(toks, i):
                    fm.sealed.add(name)
                if tk(j)[1] == 'constructor':
                    fm.decl_pos.add(j)
                    j += 1
                if name and tk(j)[1] != '(':
                    fm.ctors[name].append([])
                if tk(j)[1] == '(':
                    e = matching(toks, j, '(', ')')
                    if e > 0:
                        pp = parse_params(toks, j + 1, e, fm)
                        if name:
                            fm.ctors[name].append(pp)
                            for p in pp:
                                if p['prop']:
                                    fm.vis[(name, p['name'])].append(set(p['mods']))
                                    fm.pk[(name, p['name'])].append(p['prop'])
                        for p in pp:
                            scope.decl[p['name']] = (p['prop'] or 'param', True, ln, '')
                            if re.fullmatch(r'[A-Z]\w*\??', p['type']) and not p['vararg']:
                                scope.vtypes[p['name']] = p['type'].rstrip('?')
                            if p['prop'] == 'var' and p['type'].endswith('?'):
                                scope.nullv.add(p['name'])
                            fm.decl_pos.add(p['idx'])
                            if p['prop'] and name:
                                fm.class_members[name].add(p['name'])
                                fm.nested_decl.add(p['name'])
                        j = e + 1
                # supertypes
                supers = []
                if tk(j)[1] == ':':
                    q = j + 1
                    d = 0
                    while q < n and q < j + 80:
                        kk, tt, ll = toks[q]
                        if kk == 'sym' and tt in '([{⟦' and not (tt == '{' and d == 0):
                            d += 1
                        elif kk == 'sym' and tt in ')]}⟧':
                            d -= 1
                        elif kk == 'sym' and tt == '{' and d == 0:
                            break
                        elif kk == 'id' and d == 0 and tt == 'by':
                            scope.delegated = True
                        elif kk == 'id' and d == 0 and tt[:1].isupper():
                            if not (toks[q - 1][1] == '.'):
                                supers.append(tt)
                            elif tt[:1].isupper() and toks[q + 1][1] in ('(', ',', '{', ')') and '?qualified' not in supers:
                                supers.append('?qualified')
                        if q + 1 < n and toks[q + 1][2] > ll and d == 0 and kk == 'sym' and tt not in (',', ':'):
                            break
                        if q + 1 < n and toks[q + 1][2] > ll and d == 0 and kk == 'id' and toks[q + 1][1] not in ('by', 'where') and toks[q + 1][1] != '{' and toks[q + 1][0] == 'id':
                            break
                        q += 1
                scope.supers = supers
                if name:
                    fm.class_supers[name] = supers
                    declare(cur, name, 'class', True, ln)
                    if cur.kind == 'file':
                        fm.top_decl.add(name)
                    else:
                        fm.nested_decl.add(name)
                push_pending(scope, 'class', depth)
                i += 1
                continue
            if t in ('for', 'catch') and nextt == '(':
                e = matching(toks, i + 1, '(', ')')
                if e > 0:
                    scope = Scope('control', cur, ln)
                    if t == 'catch':
                        if tk(i + 2)[0] == 'id':
                            scope.decl[tk(i + 2)[1]] = ('param', True, ln, '')
                            fm.decl_pos.add(i + 2)
                    else:
                        q = i + 2
                        while q < e and toks[q][1] != 'in':
                            if toks[q][0] == 'id' and toks[q - 1][1] in ('(', ','):
                                scope.decl[toks[q][1]] = ('param', True, ln, '')
                                fm.decl_pos.add(q)
                            q += 1
                    push_pending(scope, 'control', depth)
                    pend[-1]['hdr_end'] = e
                i += 1
                continue
            if t == 'set' and prevk == 'id' and prevt in ('private', 'protected') and fm.last_prop:
                fm.private_set.add(fm.last_prop)
            if t == 'set' and nextt == '(' and tk(i + 2)[0] == 'id' and tk(i + 3)[1] == ')':
                scope = Scope('fun', cur, ln)
                scope.decl[tk(i + 2)[1]] = ('param', True, ln, '')
                fm.decl_pos.add(i + 2)
                push_pending(scope, 'control', depth)
                pend[-1]['hdr_end'] = i + 3
                i += 1
                continue
            if t == 'when' and nextt == '(' and tk(i + 2)[1] == 'val':
                e = matching(toks, i + 1, '(', ')')
                if e > 0 and tk(i + 3)[0] == 'id':
                    scope = Scope('control', cur, ln)
                    scope.decl[tk(i + 3)[1]] = ('val', True, ln, '')
                    fm.decl_pos.add(i + 3)
                    push_pending(scope, 'control', depth)
                i += 1
                continue
            # enum entries
            if cur.kind == 'class' and cur.is_enum and cur.entries_open and depth == cur.body_depth and prevt in ('{', ',') and t[:1].isupper():
                fm.nested_decl.add(t)
                cur.decl.setdefault(t, ('val', True, ln, ''))
                if cur.name:
                    fm.class_members[cur.name].add(t)
                    fm.enum_entries[cur.name].append(t)
                i += 1
                continue
            if cur.kind == 'class' and cur.is_enum and cur.entries_open and t in ('fun', 'val', 'var', 'class', 'object', 'companion', 'private', 'override'):
                cur.entries_open = False
            if t == 'constructor' and cur.kind == 'class' and cur.name and nextt == '(' and i not in fm.decl_pos:
                e2 = matching(toks, i + 1, '(', ')')
                if e2 > 0:
                    fm.ctors[cur.name].append(parse_params(toks, i + 2, e2, fm))
                i += 1
                continue
            # ---- plain identifier use
            if skip_use or t in KEYWORDS:
                i += 1
                continue
            if prevk == 'sym' and prevt == '.' and tk(i - 2)[0] == 'id' and tk(i - 2)[1][:1].isupper() and not (tk(i - 3)[0] == 'sym' and tk(i - 3)[1] in ('.', '?.', '::')) and t[:1].islower():
                fm.members.append((i - 2, i))
            if prevk == 'sym' and prevt in ('.', '?.', '::', '@'):
                i += 1
                continue
            if t == '_' or t in INFIX or (t in ROOT_PKGS and nextt == '.') or (nextk == 'sym' and nextt == ':' and br and br[-1][0] == '('):
                i += 1
                continue
            if nextt == '.' and t[0].islower():
                q = i
                while tk(q)[0] == 'id' and tk(q)[1][:1].islower() and tk(q + 1)[1] == '.':
                    q += 2
                if q > i + 2 and tk(q)[0] == 'id' and tk(q)[1][:1].isupper():
                    i += 1
                    continue
            if nextk == 'sym' and nextt == '@' and tk(i + 2)[0] != 'num':
                i += 1
                continue
            if t[0].isupper():
                if not (prevk == 'sym' and prevt == '@' and False):
                    fm.types.append((i, cur))
                i += 1
                continue
            # lower-case name: call, named argument, assignment target, or read
            inparen = bool(br) and br[-1][0] in ('(', '⟦') and br[-1][0] != '⟦'
            if nextk == 'sym' and nextt == '=' and inparen:
                i += 1
                continue
            is_call = False
            if nextk == 'sym' and nextt == '(':
                is_call = True
            elif nextk == 'sym' and nextt == '{':
                is_call = True
            elif nextk == 'sym' and nextt == '<':
                j2 = skip_angle(toks, i + 1)
                if j2 != i + 1 and tk(j2)[1] in ('(', '{'):
                    is_call = True
            if is_call:
                fm.calls.append((i, cur))
                i += 1
                continue
            stmt_start = (prevk == 'sym' and prevt in ('{', '}', ';', ')', '->')) or (prevk == 'id' and prevt == 'else') or (i > 0 and ln > toks[i - 1][2] and not (toks[i - 1][1] in CONT_END))
            if stmt_start and nextk == 'sym' and nextt in ASSIGN | set(['++', '--']):
                fm.assigns.append((i, cur, nextt))
            elif prevk == 'sym' and prevt in ('++', '--') and stmt_start is False and False:
                pass
            fm.uses.append((i, cur))
        i += 1
    if br:
        e = br[-1]
        fm.add(toks[-1][2] if toks else 1, 'brackets', "unclosed '%s' at end of file" % e[0])
    for it in list(pend):
        pass


# ---------------------------------------------------------------- resolution
def lookup(scope, name, project, fm, seen_classes=None):
    """returns (decl tuple, via_recv) or (None, via_recv)"""
    via = False
    s = scope
    while s is not None:
        if name in s.decl:
            return s.decl[name], via
        if s.kind == 'class' and s.supers:
            if inherited(s.supers, name, project, set()):
                return ('val', True, 0, ''), via
        if s.recv:
            via = True
        s = s.parent
    return None, via


def inherited(supers, name, project, seen):
    for sp in supers:
        if sp in seen:
            continue
        seen.add(sp)
        if name in project['class_members'].get(sp, ()):
            return True
        if inherited(project['class_supers'].get(sp, []), name, project, seen):
            return True
    return False


def check_file(fm, project, allow, opts):
    toks = fm.toks
    imported = {}
    star_pkgs = set()
    ext_star = False
    seen_imp = {}
    for fqn, simple, alias, star, ln in fm.imports:
        if star:
            star_pkgs.add(fqn)
            if not any(fqn == p or fqn.startswith(p + '.') for p in project['packages']):
                ext_star = True
            continue
        nm = alias or simple
        key = (fqn, alias)
        if key in seen_imp and not (simple in allow['names'] or (fm.rel, simple) in allow['file_names']):
            fm.add(ln, 'dup-import', "import %s appears twice (also line %d)" % (fqn, seen_imp[key]))
        else:
            seen_imp[key] = ln
        if nm in imported and imported[nm] != fqn:
            fm.add(ln, 'bad-import', "'%s' is imported from both %s and %s" % (nm, imported[nm], fqn))
        imported[nm] = fqn
        pkg = '.'.join(fqn.split('.')[:-1])
        if pkg in project['packages'] and simple != 'R' and simple not in project['pkg_names'].get(pkg, ()):
            fm.add(ln, 'bad-import', "%s: package %s has no top-level '%s'" % (fqn, pkg, simple))
    # undeclared / missing import on bare lower-case names
    for idx, scope in fm.uses:
        k, name, ln = toks[idx]
        if name in FRAMEWORK_NAMES or name in allow['names'] or (fm.rel, name) in allow['file_names']:
            continue
        d, via = lookup(scope, name, project, fm)
        if d is not None:
            continue
        if name in imported or name in fm.top_decl or name in fm.nested_decl:
            continue
        pk = project['pkg_names_by_name'].get(name)
        if pk is not None:
            if fm.pkg in pk:
                continue
            if any(p in star_pkgs for p in pk):
                continue
            if name in project['nested_names']:
                continue
            fm.add(ln, 'missing-import', "'%s' is declared in package %s, not imported in %s" % (name, sorted(pk)[0], fm.pkg))
            continue
        if via:
            continue
        if name in project['nested_names'] or name in project['member_names_any'] and False:
            continue
        if name in project['all_class_member_names']:
            # a member of some other class: only flag when no class in this file or its supertypes could own it
            continue
        fm.add(ln, 'undeclared', "'%s' is not declared in any enclosing scope, import or supertype" % name)
    # calls to functions that exist nowhere
    if not ext_star:
        for idx, scope in fm.calls:
            k, name, ln = toks[idx]
            if name in allow['names'] or (fm.rel, name) in allow['file_names'] or name in STDLIB_FUNS or name in FRAMEWORK_NAMES or name in INFIX:
                continue
            if name in imported or name in project['fun_table'] or name in project['all_class_member_names'] or name in project['nested_names']:
                continue
            if name in project['pkg_names_by_name'] or name in project['ext_names']:
                continue
            if idx > 0 and toks[idx - 1][1] in ('fun', 'val', 'var', 'class', 'object', 'interface'):
                continue
            d, via = lookup(scope, name, project, fm)
            if d is not None or via:
                continue
            # inherited from a supertype outside the project: cannot know
            s_ = scope
            lenient = False
            while s_ is not None:
                if s_.kind == 'class':
                    cl_, closed_ = class_closure(s_.name, project) if s_.name else (set(), True)
                    if not closed_ or (s_.supers and not all(sp in project['class_names'] for sp in s_.supers)):
                        lenient = True
                        break
                s_ = s_.parent
            if lenient:
                continue
            fm.add(ln, 'unresolved-call', "function '%s' is not declared anywhere in the project, imports or the standard library list" % name)
    # calls to top-level functions of another package without import
    for idx, scope in fm.calls:
        k, name, ln = toks[idx]
        if name in allow['names'] or (fm.rel, name) in allow['file_names']:
            continue
        d, via = lookup(scope, name, project, fm)
        if d is not None or via:
            continue
        if name in imported or name in fm.top_decl or name in fm.nested_decl:
            continue
        pk = project['pkg_names_by_name'].get(name)
        if pk is not None and fm.pkg not in pk and not any(p in star_pkgs for p in pk):
            if name in project['all_class_member_names'] or name in project['nested_names']:
                continue
            fm.add(ln, 'missing-import', "function '%s' is declared in package %s, not imported in %s" % (name, sorted(pk)[0], fm.pkg))
    # missing import for project classes used from another package
    if not ext_star:
        for idx, scope in fm.types:
            k, name, ln = toks[idx]
            if not any(c.islower() for c in name):
                continue
            if name in imported or name in fm.top_decl or name in fm.nested_decl:
                continue
            d, via = lookup(scope, name, project, fm)
            if d is not None:
                continue
            pk = project['pkg_names_by_name'].get(name)
            if pk is None:
                continue
            if fm.pkg in pk or any(p in star_pkgs for p in pk):
                continue
            if name in project['nested_names']:
                continue
            fm.add(ln, 'missing-import', "'%s' is declared in package %s, not imported in %s" % (name, sorted(pk)[0], fm.pkg))
    # val reassignment
    for idx, scope, op in fm.assigns:
        k, name, ln = toks[idx]
        s = scope
        via = False
        found = None
        while s is not None:
            if name in s.decl:
                found = s.decl[name]
                break
            if s.recv:
                via = True
            s = s.parent
        if not found or via:
            continue
        kind, has_init, dline, init_kind = found
        if kind == 'param' and dline and op in ('=', '++', '--'):
            fm.add(ln, 'val-reassign', "'%s' is a parameter (declared line %d): a parameter cannot be reassigned" % (name, dline))
        elif kind == 'val' and has_init:
            if op in ('=', '++', '--') or init_kind == 'lit':
                fm.add(ln, 'val-reassign', "'%s' is a val with an initializer (line %d): it cannot be reassigned" % (name, dline))
    # argument counts
    if opts.calls:
        for idx, scope in fm.calls:
            k, name, ln = toks[idx]
            if name in allow['names']:
                continue
            decls = project['fun_table'].get(name)
            if not decls or len(decls) != 1:
                continue
            nm, params, dline, dscope, is_ext, has_va = decls[0][0][:6]
            if is_ext or has_va:
                continue
            r = dscope
            while r.parent is not None:
                r = r.parent
            if r is not fm.root and dscope.kind != 'file':
                continue
            if r is fm.root and dscope.kind == 'fun':
                continue
            d, via = lookup(scope, name, project, fm)
            if d is not None and d[0] != 'fun':
                continue
            if via:
                continue
            if toks[idx + 1][1] != '(':
                continue
            if idx > 0 and toks[idx - 1][1] == 'fun':
                continue
            arg_check(fm, idx, name, params, dline)
    member_checks(fm, project, allow, opts)
    when_checks(fm, project)
    smartcast_checks(fm)
    nullability_checks(fm, project)
    shape_checks(fm, project)
    import_checks(fm, project, opts)
    override_checks(fm, project)
    assign_checks(fm, project)
    impl_checks(fm, project)
    for idx, scope in fm.calls:
        name = toks[idx][1]
        if name in STDLIB_FUNS or name in allow['names'] or toks[idx + 1][1] != '(':
            continue
        decls = project['fun_table'].get(name)
        if not decls:
            continue
        d, via = lookup(scope, name, project, fm)
        if (d is not None and d[0] != 'fun') or via:
            continue
        imp = {}
        for fq, sm, al, st, _l in fm.imports:
            if not st:
                imp[al or sm] = fq
        fds = []
        for x in decls:
            fd = x[0]
            if fd[8] == fm.rel:
                fds.append(fd)
            elif fd[3].kind == 'file' and 'private' not in fd[7] and not fd[4]:
                if project['rel_pkg'].get(fd[8]) == fm.pkg or imp.get(name, '').rsplit('.', 1)[0] == project['rel_pkg'].get(fd[8]):
                    fds.append(fd)
        if not fds:
            continue
        named_check(fm, idx, [[p['name'] for p in fd[1]] for fd in fds], '%s(...)' % name)
        if len(fds) >= 2:
            arity_any(fm, idx, '%s(...)' % name, [fd[1] for fd in fds])
        if len(fds) == 1 and fds[0][6] and not fds[0][4]:
            nullable_chain(fm, idx, name + '(...)')
    for idx, scope in fm.types:
        name = toks[idx][1]
        if idx + 1 < len(toks) and toks[idx + 1][1] == '(' and name in project['ctors'] and name in project['class_names']:
            if idx > 0 and toks[idx - 1][1] in ('.', 'fun', 'class', 'object', 'interface', '::'):
                continue
            if name in project['fun_table'] or name in STDLIB_TYPES:
                continue
            if name not in fm.class_names:
                fq = [i_[0] for i_ in fm.imports if not i_[3] and (i_[2] or i_[1]) == name]
                inproj = fq and fq[0].rsplit('.', 1)[0] in project['packages']
                same_pkg = (not fq) and fm.pkg in project['pkg_names_by_name'].get(name, ())
                if not (inproj or same_pkg):
                    continue
            named_check(fm, idx, project['ctors'][name], '%s(...)' % name)
            if project['cdecls'].get(name, 1) <= 1:
                arity_any(fm, idx, '%s(...)' % name, project['ctors'][name])


def arg_check(fm, idx, name, params, dline):
    toks = fm.toks
    ln = toks[idx][2]
    e = matching(toks, idx + 1, '(', ')')
    if e < 0:
        return
    chunks = split_top(toks, idx + 2, e)
    pos = 0
    named = []
    for s_, en in chunks:
        if en - s_ >= 2 and toks[s_][0] == 'id' and toks[s_ + 1][1] == '=':
            named.append(toks[s_][1])
        else:
            pos += 1
    trailing = e + 1 < len(toks) and toks[e + 1][1] == '{' and toks[e + 1][2] == toks[e][2]
    pnames = [p['name'] for p in params]
    if trailing and params:
        named.append(pnames[-1])
    total = len(params)
    if pos > total:
        fm.add(ln, 'arg-count', "%s(...) takes at most %d arguments, called with %d (declared line %d)" % (name, total, pos + len(named), dline))
        return
    bad_named = [x for x in named if x not in pnames]
    if bad_named:
        fm.add(ln, 'arg-count', "%s(...) has no parameter named %s (declared line %d)" % (name, bad_named[0], dline))
        return
    covered = set(pnames[:pos]) | set(named)
    missing = [p['name'] for p in params if not p['default'] and p['name'] not in covered]
    if missing:
        fm.add(ln, 'arg-count', "%s(...) is missing argument %s (declared line %d)" % (name, missing[0], dline))


NULLSAFE_OK = set('let run also apply takeIf takeUnless equals toString hashCode orEmpty isNullOrEmpty isNullOrBlank plus contentEquals contentToString contentHashCode to'.split())


def named_check(fm, idx, cands, label):
    """cands: list of parameter-name lists (one per overload / constructor). Flags a named argument that no candidate has."""
    toks = fm.toks
    if toks[idx + 1][1] != '(' or not cands:
        return
    e = matching(toks, idx + 1, '(', ')')
    if e < 0:
        return
    allnames = set()
    for c in cands:
        allnames |= set(x['name'] if isinstance(x, dict) else x for x in c)
    for s_, en in split_top(toks, idx + 2, e):
        if en - s_ >= 3 and toks[s_][0] == 'id' and toks[s_ + 1][1] == '=' and toks[s_ + 2][1] != '=':
            if toks[s_][1] not in allnames:
                fm.add(toks[s_][2], 'named-arg', "%s has no parameter named '%s'" % (label, toks[s_][1]))


def nullable_chain(fm, idx, label):
    """call at idx (name token, '(' follows) returning T?: report when it is followed by a plain '.'"""
    toks = fm.toks
    e = matching(toks, idx + 1, '(', ')')
    if e < 0 or e + 1 >= len(toks):
        return
    if toks[e + 1][1] == '.' and toks[e + 1][0] == 'sym' and e + 2 < len(toks) and toks[e + 2][1] not in NULLSAFE_OK:
        fm.add(toks[idx][2], 'nullable-use', "%s returns a nullable type and its result is used with '.' (needs ?. or !!)" % label)
        return
    # val x = call(...)  then the first mention of x is `x.`
    if idx >= 3:
        q = idx - 1
        while q >= 1 and toks[q][1] in ('.',) or (q >= 1 and toks[q][0] == 'id' and toks[q][1][:1].isupper() and toks[q - 1][1] == '.'):
            q -= 1
        if toks[q][0] == 'id' and toks[q][1][:1].isupper() and toks[q - 1][1] in ('=',):
            q -= 1
        if toks[q][1] == '=' and q >= 3 and (toks[e + 1][2] != toks[e][2] or toks[e + 1][1] in (';', '}')):
            r = q - 1
            while r >= 2 and toks[r][2] == toks[q][2] and toks[r][1] != ':' and q - r < 30:
                r -= 1
            if toks[r][1] == ':' and toks[r - 1][0] == 'id' and toks[r - 2][1] in ('val', 'var'):
                tys = [toks[x][1] for x in range(r + 1, q)]
                if tys and tys[-1] != '?':
                    fm.add(toks[idx][2], 'nullable-assign', "'%s' is declared non-null (%s) but %s returns a nullable type" % (toks[r - 1][1], ' '.join(tys), label))
                    return
        if toks[q][1] == '=' and q >= 2 and toks[q - 1][0] == 'id' and toks[q - 2][1] in ('val', 'var'):
            if toks[e + 1][2] != toks[e][2] or toks[e + 1][1] in (';', '}'):
                name = toks[q - 1][1]
                d = 0
                for j in range(e + 1, min(len(toks), e + 400)):
                    k, t, ln = toks[j]
                    if k == 'sym' and t in ('{', '(', '[', '⟦'):
                        d += 1
                    elif k == 'sym' and t in ('}', ')', ']', '⟧'):
                        d -= 1
                        if d < 0:
                            break
                    elif k == 'id' and t == name and toks[j - 1][1] not in ('.', '?.', '::'):
                        if toks[j + 1][1] == '.' and toks[j + 1][0] == 'sym' and toks[j + 2][1] not in NULLSAFE_OK:
                            fm.add(ln, 'nullable-use', "'%s' comes from %s which returns a nullable type, and its first use is a plain '.'" % (name, label))
                        break


def fun_ranges(fm):
    """every `fun` with a block body: dict(name, mods, params[(name,type_tokens,vararg)], ret[tokens], bs, be, fi)"""
    toks = fm.toks
    n = len(toks)
    out = []
    for i in range(n - 3):
        if not (toks[i][0] == 'id' and toks[i][1] == 'fun'):
            continue
        j = i + 1
        if toks[j][1] == '<':
            d = 0
            while j < n:
                if toks[j][1] == '<':
                    d += 1
                elif toks[j][1] == '>':
                    d -= 1
                    if d == 0:
                        j += 1
                        break
                j += 1
        while j + 2 < n and toks[j + 1][1] == '.' and toks[j][0] == 'id':
            j += 2
        if toks[j][0] != 'id' or toks[j + 1][1] != '(':
            continue
        name = toks[j][1]
        pe = matching(toks, j + 1, '(', ')')
        if pe < 0:
            continue
        params = []
        for a, b in split_top(toks, j + 2, pe, generics=True):
            k = a
            while k < b and toks[k][0] == 'id' and toks[k][1] in ('vararg', 'noinline', 'crossinline', 'val', 'var'):
                k += 1
            va = any(toks[x][1] == 'vararg' for x in range(a, k))
            if k + 1 < b and toks[k][0] == 'id' and toks[k + 1][1] == ':':
                e2 = b
                for x in range(k + 2, b):
                    if toks[x][1] == '=' and toks[x][0] == 'sym':
                        e2 = x
                        break
                params.append((toks[k][1], [toks[x][1] for x in range(k + 2, e2)], va, a))
        q = pe + 1
        ret = []
        if toks[q][1] == ':':
            q += 1
            d = 0
            while q < n:
                kk, tt, ll = toks[q]
                if kk == 'sym':
                    if tt in ('{', '=') and d == 0:
                        break
                    if tt in ('(', '[', '<'):
                        d += 1
                    elif tt in (')', ']', '>'):
                        d -= 1
                    elif tt == '}' and d == 0:
                        break
                if kk == 'id' and d == 0 and (tt == 'where' or (ll != toks[q - 1][2] and tt in ('fun', 'val', 'var', 'class', 'override', 'private', 'internal', 'public', 'abstract', 'open'))):
                    break
                ret.append(tt)
                q += 1
        if q >= n:
            continue
        if toks[q][1] == '{':
            be = matching(toks, q, '{', '}')
            if be > 0:
                out.append({'name': name, 'mods': mods_before(toks, i), 'params': params, 'ret': ret, 'bs': q, 'be': be, 'fi': i, 'expr': False})
        elif toks[q][1] == '=':
            out.append({'name': name, 'mods': mods_before(toks, i), 'params': params, 'ret': ret, 'bs': q, 'be': -1, 'fi': i, 'expr': True})
    return out


def plain_type(tt, project):
    """a single non-null simple type name we can reason about, else None"""
    if len(tt) != 1 or not re.fullmatch(r'[A-Z]\w*', tt[0]):
        return None
    t = tt[0]
    if t in SIMPLE_TYPES or (t in project['class_names'] and project['cdecls'].get(t, 1) <= 1):
        return t
    return None


def nullability_checks(fm, project):
    toks = fm.toks
    n = len(toks)
    frs = fun_ranges(fm)
    unique_fun = {}
    for nm, lst in project['fun_table'].items():
        if len(lst) == 1 and not lst[0][0][4]:
            unique_fun[nm] = lst[0][0]
    # (A) return null in a function with a plain non-null return type
    for fr in frs:
        t = plain_type(fr['ret'], project)
        if not t:
            continue
        if fr['expr']:
            q = fr['bs'] + 1
            if toks[q][1] == 'null' and (q + 1 >= n or toks[q + 1][2] != toks[q][2] or toks[q + 1][1] in (';', '}')):
                fm.add(toks[q][2], 'null-return', "function '%s' returns %s (non-null) but its expression body is null" % (fr['name'], t))
            continue
        k = fr['bs'] + 1
        while k < fr['be']:
            if toks[k][0] == 'id' and toks[k][1] == 'fun' and toks[k - 1][1] != '::':
                nxt = [x for x in frs if x['fi'] == k]
                if nxt and not nxt[0]['expr']:
                    k = nxt[0]['be'] + 1
                    continue
            if toks[k][0] == 'id' and toks[k][1] == 'fun' and toks[k + 1][1] == '(':
                pe_ = matching(toks, k + 1, '(', ')')
                q_ = pe_ + 1
                while pe_ > 0 and q_ < fr['be'] and toks[q_][1] not in ('{', '=') and q_ - pe_ < 30:
                    q_ += 1
                if pe_ > 0 and toks[q_][1] == '{':
                    k = matching(toks, q_, '{', '}') + 1
                    continue
            if toks[k][0] == 'id' and toks[k][1] == 'return' and toks[k + 1][1] == 'null' and toks[k + 1][0] == 'id' and (toks[k + 2][2] != toks[k + 1][2] or toks[k + 2][1] in (';', '}')):
                fm.add(toks[k][2], 'null-return', "function '%s' returns %s (non-null) but has 'return null'" % (fr['name'], t))
            k += 1
    # (B) a nullable parameter whose first use is as the argument of a project function that wants the non-null type
    for fr in frs:
        if fr['expr']:
            continue
        for pname, ptoks, va, _pa in fr['params']:
            if va or len(ptoks) != 2 or ptoks[1] != '?' or not re.fullmatch(r'[A-Z]\w*', ptoks[0]):
                continue
            base = ptoks[0]
            for j in range(fr['bs'] + 1, fr['be']):
                if toks[j][0] == 'id' and toks[j][1] == pname and toks[j - 1][1] not in ('.', '?.', '::'):
                    pv, nx = toks[j - 1][1], toks[j + 1][1]
                    if pv in ('(', ',') and nx in (',', ')'):
                        # find the call
                        d = 0
                        o = j - 1
                        pos = 0
                        while o > fr['bs']:
                            tk_ = toks[o]
                            if tk_[0] == 'sym' and tk_[1] in (')', ']', '}'):
                                d += 1
                            elif tk_[0] == 'sym' and tk_[1] in ('(', '[', '{'):
                                if d == 0:
                                    break
                                d -= 1
                            elif d == 0 and tk_[1] == ',':
                                pos += 1
                            o -= 1
                        if toks[o][1] == '(' and toks[o - 1][0] == 'id' and toks[o - 2][1] not in ('.', '?.', 'fun'):
                            cn = toks[o - 1][1]
                            want = None
                            if cn in unique_fun and cn not in project['class_names'] and project['cdecls'].get(cn, 0) == 0:
                                prm = unique_fun[cn][1]
                                if pos < len(prm) and not any(x['vararg'] for x in prm):
                                    ptt = prm[pos]['type'].split()
                                    want = plain_type(ptt, project)
                            elif cn in project['ctors'] and len(project['ctors'][cn]) == 1 and project['cdecls'].get(cn, 1) <= 1 and cn not in project['fun_table']:
                                prm = project['ctors'][cn][0]
                                if pos < len(prm) and not any(x['vararg'] for x in prm):
                                    want = plain_type(prm[pos]['type'].split(), project)
                            if want and want == base and not any(isinstance(x, str) for x in ()):
                                # positional: needs no earlier named argument; a named one is handled by position only if none seen
                                fm.add(toks[j][2], 'nullable-arg', "'%s' is %s? and its first use passes it to %s(...) which takes non-null %s" % (pname, base, cn, want))
                    break
    # (C) a project suspend function called from a context that cannot suspend
    sus = set(nm for nm, lst in project['fun_table'].items() if lst and all('suspend' in l[0][7] for l in lst))
    sus = set(nm for nm in sus if nm not in STDLIB_FUNS and nm not in UNIVERSAL_MEMBERS and nm not in project['ext_names'])
    if not sus:
        return
    for fr in frs:
        if fr['expr'] or 'suspend' in fr['mods']:
            continue
        fr_in = [x for x in frs if x['fi'] > fr['fi'] and not x['expr'] and x['be'] < fr['be']]
        skip = set()
        for x in fr_in:
            skip.update(range(x['fi'], x['be'] + 1))
        for j in range(fr['bs'] + 1, fr['be']):
            if j in skip or toks[j][0] != 'id' or toks[j][1] not in sus or toks[j + 1][1] != '(':
                continue
            nm = toks[j][1]
            if toks[j - 1][1] in ('.', '?.', '::', 'fun') or (toks[j - 1][0] == 'id' and toks[j - 1][1] in ('fun', 'val', 'var', 'class')):
                if not (toks[j - 1][1] == '.' and toks[j - 2][0] == 'id' and toks[j - 2][1][:1].isupper() and toks[j - 2][1] in project['class_names']):
                    continue
            if toks[j - 1][1] == 'fun':
                continue
            # every unmatched '{' between the body start and j must be a plain block
            d = 0
            ok = True
            o = j - 1
            while o > fr['bs']:
                tk_ = toks[o]
                if tk_[0] == 'sym' and tk_[1] == '}':
                    d += 1
                elif tk_[0] == 'sym' and tk_[1] == '{':
                    if d == 0:
                        pv = toks[o - 1]
                        if pv[1] in ('else', 'try', 'finally', 'do'):
                            pass
                        elif pv[1] == ')':
                            # find matching '('
                            dd = 0
                            r = o - 1
                            while r > fr['bs']:
                                if toks[r][1] == ')':
                                    dd += 1
                                elif toks[r][1] == '(':
                                    dd -= 1
                                    if dd == 0:
                                        break
                                r -= 1
                            if toks[r - 1][1] not in ('if', 'while', 'for', 'when', 'catch', 'switch'):
                                ok = False
                                break
                        else:
                            ok = False
                            break
                    else:
                        d -= 1
                o -= 1
            if ok:
                fm.add(toks[j][2], 'suspend-call', "suspend function '%s' is called from non-suspend function '%s' (no coroutine builder or suspend lambda around the call)" % (nm, fr['name']))


GEN_CONTAINERS = set('List MutableList Set MutableSet Collection MutableCollection Iterable Map MutableMap'.split())
GEN_SIMPLE = set('Int Long String Boolean Float Double Byte Short Char'.split())


def type_args(tt):
    """('List', ['String']) for tokens List < String >; None when anything else is inside"""
    if len(tt) < 4 or tt[1] != '<' or tt[-1] != '>' or tt[0] not in GEN_CONTAINERS:
        return None
    inner = [x for x in tt[2:-1]]
    args = []
    cur = []
    for x in inner:
        if x == ',':
            args.append(cur)
            cur = []
        else:
            cur.append(x)
    args.append(cur)
    if any(len(a) != 1 or a[0] not in GEN_SIMPLE for a in args):
        return None
    need = 2 if tt[0] in ('Map', 'MutableMap') else 1
    if len(args) != need:
        return None
    return tt[0], [a[0] for a in args]


def call_of_arg(toks, j, lo):
    """j is an argument token: (callee name token index, position) or None"""
    d = 0
    o = j - 1
    pos = 0
    while o > lo:
        tk_ = toks[o]
        if tk_[0] == 'sym' and tk_[1] in (')', ']', '}'):
            d += 1
        elif tk_[0] == 'sym' and tk_[1] in ('(', '[', '{'):
            if d == 0:
                break
            d -= 1
        elif d == 0 and tk_[1] == ',':
            pos += 1
        o -= 1
    if toks[o][1] == '(' and toks[o - 1][0] == 'id' and toks[o - 2][1] not in ('.', '?.', 'fun'):
        return o - 1, pos
    return None


def shape_checks(fm, project):
    toks = fm.toks
    n = len(toks)
    frs = fun_ranges(fm)
    unique_fun = {}
    for nm, lst in project['fun_table'].items():
        if len(lst) == 1 and not lst[0][0][4]:
            unique_fun[nm] = lst[0][0]
    NOEXIT = set('return throw TODO error fail exitProcess while do for'.split())
    # (1) missing return
    for fr in frs:
        if fr['expr'] or not fr['ret'] or fr['ret'][0] in ('Unit', 'Nothing') or 'abstract' in fr['mods']:
            continue
        if any(toks[x][0] == 'id' and toks[x][1] in NOEXIT for x in range(fr['bs'] + 1, fr['be'])):
            continue
        fm.add(toks[fr['fi']][2], 'missing-return', "function '%s' declares return type %s and its block body has no return, throw or loop" % (fr['name'], ' '.join(fr['ret'])))
    for fr in frs:
        lo, hi = fr['bs'], fr['be']
        if fr['expr']:
            d_ = 0
            hi = lo + 1
            while hi < n:
                kk_, tt_, ll_ = toks[hi]
                if kk_ == 'sym' and tt_ in ('(', '[', '{', '⟦'):
                    d_ += 1
                elif kk_ == 'sym' and tt_ in (')', ']', '}', '⟧'):
                    d_ -= 1
                    if d_ < 0:
                        break
                elif d_ == 0 and ll_ != toks[hi - 1][2] and kk_ == 'id' and tt_ in ('fun', 'val', 'var', 'class', 'object', 'interface', 'override', 'private', 'internal', 'public', 'protected', 'abstract', 'open', 'companion', 'init', 'enum', 'sealed', 'data', 'suspend', 'inline', 'const', 'lateinit', 'typealias', 'constructor'):
                    break
                hi += 1
        # candidates: (name, type tokens, start index)
        cands = [(pn, pt, lo + 1) for pn, pt, va, _pa in fr['params'] if not va]
        for x in range(lo + 1, hi):
            if toks[x][0] == 'id' and toks[x][1] in ('val', 'var') and toks[x + 1][0] == 'id' and toks[x + 2][1] == ':':
                e = x + 3
                tt = []
                while e < hi and toks[e][2] == toks[x][2] and not (toks[e][0] == 'sym' and toks[e][1] in ('=', ';')) and not (toks[e][0] == 'id' and toks[e][1] == 'by'):
                    tt.append(toks[e][1])
                    e += 1
                cands.append((toks[x + 1][1], tt, e))
        def decl_count(nm):
            c = sum(1 for pn, _, _, _ in fr['params'] if pn == nm)
            c += sum(1 for x in range(lo + 1, hi) if toks[x][0] == 'id' and toks[x][1] in ('val', 'var') and toks[x + 1][1] == nm)
            c += sum(1 for x in range(lo + 1, hi) if toks[x][1] == nm and toks[x - 1][1] in ('(', ',') and toks[x + 1][1] == ':')
            c += sum(1 for x in range(lo + 1, hi) if toks[x][0] == 'id' and toks[x][1] == nm and toks[x + 1][1] in ('->',) or (toks[x][1] == nm and toks[x - 1][1] == '{' and toks[x + 1][1] == ','))
            return c
        for nm, tt, st in cands:
            ta = type_args(tt)
            if not ta or decl_count(nm) != 1:
                continue
            kind, args = ta
            # (2) generic argument mismatch on the first use
            for j in range(st, hi):
                if toks[j][0] == 'id' and toks[j][1] == nm and toks[j - 1][1] not in ('.', '?.', '::', 'val', 'var'):
                    if toks[j - 1][1] in ('(', ',') and toks[j + 1][1] in (',', ')'):
                        r = call_of_arg(toks, j, lo)
                        if r:
                            ci, pos = r
                            cn = toks[ci][1]
                            if cn in unique_fun and project['cdecls'].get(cn, 0) == 0 and cn not in project['class_names']:
                                prm = unique_fun[cn][1]
                                if pos < len(prm) and not any(x['vararg'] for x in prm):
                                    wa = type_args(prm[pos]['type'].split())
                                    if wa and wa[0] == kind and wa[1] != args and not (kind in ('Map', 'MutableMap') and False):
                                        fm.add(toks[j][2], 'generic-mismatch', "'%s' is %s<%s> but %s(...) takes %s<%s>" % (nm, kind, ', '.join(args), cn, wa[0], ', '.join(wa[1])))
                    break
            # (3) map key literal of another type
            if kind in ('Map', 'MutableMap'):
                K = args[0]
                for j in range(st, hi - 3):
                    if toks[j][0] == 'id' and toks[j][1] == nm and toks[j - 1][1] not in ('.', '?.', '::') and toks[j + 1][1] == '[':
                        kt = toks[j + 2]
                        if toks[j + 3][1] != ']':
                            continue
                        bad = (kt[0] == 'str' and kt[1] == '""' and K != 'String') or (kt[0] == 'num' and re.fullmatch(r'\d+', kt[1]) and K in ('String', 'Boolean', 'Char'))
                        if bad:
                            fm.add(kt[2], 'map-key', "'%s' is Map<%s, %s> and is indexed with a %s literal" % (nm, args[0], args[1], 'String' if kt[0] == 'str' else 'Int'))
    # (4) uninitialized local read before it is assigned
    for fr in frs:
        if fr['expr']:
            continue
        lo, hi = fr['bs'], fr['be']
        for x in range(lo + 1, hi - 3):
            if toks[x][0] == 'id' and toks[x][1] in ('val', 'var') and toks[x + 1][0] == 'id' and toks[x + 2][1] == ':' and 'lateinit' not in mods_before(toks, x):
                ln = toks[x][2]
                e = x + 3
                ok = True
                while e < hi and toks[e][2] == ln:
                    if (toks[e][0] == 'sym' and toks[e][1] in ('=', '{', '(', '->')) or (toks[e][0] == 'id' and toks[e][1] == 'by'):
                        ok = False
                        break
                    e += 1
                if not ok or e >= hi - 1:
                    continue
                nm = toks[x + 1][1]
                for j in range(e, hi):
                    if toks[j][0] == 'id' and toks[j][1] == nm and toks[j - 1][1] not in ('.', '?.', '::', 'val', 'var'):
                        if toks[j + 1][1] in ('=',) or (toks[j + 1][1] in ('+=', '-=') and False):
                            break
                        # a nested declaration with the same name ends the check
                        if toks[j - 1][1] in ('(', ',') and toks[j + 1][1] in (':', '->', ','):
                            break
                        fm.add(toks[j][2], 'uninitialized', "'%s' (declared line %d without a value) is read before it is assigned" % (nm, ln))
                        break
    # (5) break/continue outside a loop, and labels that do not exist
    loops = []
    for i in range(n - 2):
        if toks[i][0] != 'id':
            continue
        if toks[i][1] in ('for', 'while') and toks[i + 1][1] == '(':
            pe = matching(toks, i + 1, '(', ')')
            if pe < 0 or pe + 1 >= n:
                continue
            if toks[pe + 1][1] == '{':
                be = matching(toks, pe + 1, '{', '}')
                if be > 0:
                    loops.append((pe + 1, be))
            else:
                l0 = toks[pe + 1][2]
                e = pe + 1
                while e < n and toks[e][2] <= l0 + 3:
                    e += 1
                loops.append((pe + 1, e))
        elif toks[i][1] == 'do' and toks[i + 1][1] == '{':
            be = matching(toks, i + 1, '{', '}')
            if be > 0:
                loops.append((i + 1, be))
    labels = set(toks[i][1] for i in range(n - 1) if toks[i][0] == 'id' and toks[i + 1][1] == '@')
    plain_ids = set(toks[i][1] for i in range(1, n) if toks[i][0] == 'id' and toks[i - 1][1] != '@')
    for i in range(n - 1):
        k, t, ln = toks[i]
        if k != 'id' or t not in ('break', 'continue', 'return') or toks[i - 1][1] in ('.', '?.', '::', '@'):
            continue
        lab = toks[i + 2][1] if toks[i + 1][1] == '@' and i + 2 < n and toks[i + 1][2] == ln else None
        if t in ('break', 'continue'):
            if lab is None and not any(a <= i <= b for a, b in loops):
                fm.add(ln, 'loop-jump', "'%s' is outside of any loop" % t)
            if lab is not None and lab not in labels:
                fm.add(ln, 'bad-label', "'%s@%s': no loop is labelled %s@" % (t, lab, lab))
        elif lab is not None and lab not in labels and lab not in plain_ids:
            fm.add(ln, 'bad-label', "'return@%s': %s is neither a label nor a function name in this file" % (lab, lab))


STD_IMPORTS = {}
for _pkg, _names in (
    ('java.io', 'File IOException InputStream OutputStream ByteArrayInputStream ByteArrayOutputStream BufferedInputStream BufferedOutputStream BufferedReader BufferedWriter InputStreamReader OutputStreamWriter FileInputStream FileOutputStream FileReader FileWriter PrintWriter EOFException FileNotFoundException Closeable'),
    ('java.net', 'Socket ServerSocket InetAddress InetSocketAddress URL URI HttpURLConnection SocketTimeoutException UnknownHostException'),
    ('android.content', 'Context Intent SharedPreferences BroadcastReceiver ComponentName'),
    ('android.util', 'Log'),
    ('android.os', 'Bundle Handler Looper ParcelFileDescriptor Build'),
    ('android.net', 'Uri VpnService'),
    ('java.util.concurrent', 'TimeUnit ConcurrentHashMap Executors ExecutorService CountDownLatch ThreadPoolExecutor SynchronousQueue LinkedBlockingQueue ConcurrentLinkedQueue'),
    ('java.util.concurrent.atomic', 'AtomicInteger AtomicLong AtomicBoolean AtomicReference'),
    ('org.json', 'JSONObject JSONArray JSONException'),
    ('javax.net.ssl', 'SSLContext SSLSocket SSLSocketFactory SSLServerSocket SSLEngine SSLSession SSLParameters KeyManager TrustManager KeyManagerFactory TrustManagerFactory X509TrustManager X509ExtendedTrustManager HttpsURLConnection SSLPeerUnverifiedException SSLHandshakeException SSLProtocolException'),
    ('java.security', 'KeyStore KeyPair MessageDigest SecureRandom Signature KeyFactory KeyPairGenerator'),
    ('java.util.regex', 'Pattern Matcher'),
    ('org.junit', 'Test Before After Rule'),
):
    for _n in _names.split():
        STD_IMPORTS[_n] = _pkg + '.' + _n
STD_FUNS = {'thread': 'kotlin.concurrent.thread'}
for _n in 'assertEquals assertTrue assertFalse assertNull assertNotNull assertSame assertNotSame assertArrayEquals fail assertThrows'.split():
    STD_FUNS[_n] = 'org.junit.Assert.' + _n
KEEP_IMPORT = set('getValue setValue provideDelegate invoke plus minus times div rem unaryMinus unaryPlus not inc dec get set contains iterator next hasNext compareTo rangeTo equals component1 component2 component3 component4 component5 plusAssign minusAssign timesAssign divAssign'.split())


def annotated(toks, fi, name):
    """is `@name` among the annotations/modifiers right before the fun at fi"""
    j = fi - 1
    steps = 0
    while j >= 1 and steps < 12:
        steps += 1
        if toks[j][0] == 'id' and toks[j][1] in MODSET:
            j -= 1
        elif toks[j][0] == 'id' and toks[j - 1][1] == '@':
            if toks[j][1] == name:
                return True
            j -= 2
        elif toks[j][1] == ')':
            d = 0
            while j >= 1:
                if toks[j][1] == ')':
                    d += 1
                elif toks[j][1] == '(':
                    d -= 1
                    if d == 0:
                        break
                j -= 1
            j -= 1
        else:
            break
    return False


def plain_context(toks, bs, j):
    """True when every unmatched '{' between the function body start bs and token j is a plain block (no lambda)"""
    d = 0
    o = j - 1
    while o > bs:
        tk_ = toks[o]
        if tk_[0] == 'sym' and tk_[1] == '}':
            d += 1
        elif tk_[0] == 'sym' and tk_[1] == '{':
            if d == 0:
                pv = toks[o - 1]
                if pv[1] in ('else', 'try', 'finally', 'do'):
                    pass
                elif pv[1] == ')':
                    dd = 0
                    r = o - 1
                    while r > bs:
                        if toks[r][1] == ')':
                            dd += 1
                        elif toks[r][1] == '(':
                            dd -= 1
                            if dd == 0:
                                break
                        r -= 1
                    if toks[r - 1][1] not in ('if', 'while', 'for', 'when', 'catch'):
                        return False
                else:
                    return False
            else:
                d -= 1
        o -= 1
    return True


def import_checks(fm, project, opts=None):
    toks = fm.toks
    n = len(toks)
    text_lines = fm.text.split('\n')
    body_text = '\n'.join(l for l in text_lines if not l.lstrip().startswith('import '))
    # unused imports
    seen_fqn = set()
    for fqn, simple, alias, star, ln in fm.imports:
        if star or not (opts and getattr(opts, 'unused', False)) or fqn in seen_fqn:
            continue
        seen_fqn.add(fqn)
        nm = alias or simple
        if not nm or nm in KEEP_IMPORT or not re.fullmatch(r'\w+', nm):
            continue
        if not re.search(r'(?<![\w.])' + re.escape(nm) + r'\b', body_text) and not re.search(r'\b' + re.escape(nm) + r'\b', body_text):
            fm.add(ln, 'unused-import', "import %s is not used in this file" % fqn)
    # common library symbols used without an import
    imported = set((a or sm) for _f, sm, a, st, _l in fm.imports if not st)
    stars = set(f for f, sm, a, st, _l in fm.imports if st)
    stars = set(x.rstrip('.*') if x.endswith('.*') else x for x in stars)
    declared = set(project['class_names']) | set(project['fun_table'].keys()) | fm.top_decl | fm.nested_decl
    local_decl = set()
    for i in range(n - 1):
        if toks[i][0] == 'id' and toks[i][1] in ('val', 'var', 'class', 'object', 'interface', 'fun', 'typealias') and toks[i + 1][0] == 'id':
            local_decl.add(toks[i + 1][1])
    seen = set()
    for i in range(1, n - 1):
        k, t, ln = toks[i]
        if k != 'id' or t in seen:
            continue
        fq = STD_IMPORTS.get(t)
        isfun = False
        if fq is None and t in STD_FUNS and toks[i + 1][1] in ('(', '{'):
            fq = STD_FUNS[t]
            isfun = True
        if fq is None or t in imported or t in declared or t in local_decl:
            continue
        if toks[i - 1][1] in ('.', '?.', '::', 'val', 'var', 'fun', 'class', 'object', 'interface') or (toks[i - 1][1] == '@' and toks[i - 2][1] == '@'):
            continue
        pkg = fq.rsplit('.', 1)[0]
        if pkg in stars or (isfun and fq.rsplit('.', 1)[0] + '.*' in stars) or fm.pkg == pkg:
            continue
        if toks[i + 1][1] == '=' and toks[i + 1][0] == 'sym' and toks[i - 1][1] in ('(', ','):
            continue  # named argument
        seen.add(t)
        fm.add(ln, 'missing-import', "'%s' is used but not imported (%s)" % (t, fq))
    # @Composable functions called from a function that is not composable
    comp = set()
    for nm, lst in project['fun_table'].items():
        pass
    comp_funs = project.get('composables')
    if not comp_funs:
        return
    for fr in fun_ranges(fm):
        if fr['expr'] or annotated(toks, fr['fi'], 'Composable'):
            continue
        for j in range(fr['bs'] + 1, fr['be']):
            if toks[j][0] != 'id' or toks[j][1] not in comp_funs or toks[j + 1][1] != '(' or toks[j - 1][1] in ('.', '?.', '::', 'fun', '@'):
                continue
            if plain_context(toks, fr['bs'], j):
                fm.add(toks[j][2], 'composable-call', "@Composable function '%s' is called from '%s' which is not @Composable and has no composable lambda around the call" % (toks[j][1], fr['name']))



def smartcast_checks(fm):
    toks = fm.toks
    n = len(toks)
    scope_of = {}
    for idx, sc in fm.uses:
        scope_of[idx] = sc

    def mutable_prop(i):
        sc = scope_of.get(i)
        name = toks[i][1]
        if sc is None:
            return None
        s_ = sc
        while s_ is not None:
            if name in s_.decl:
                d = s_.decl[name]
                if s_.kind in ('class', 'file') and d[0] == 'var' and name in s_.nullv:
                    return d[2]
                return None
            if s_.recv:
                return None
            s_ = s_.parent
        return None

    def plain_deref(j, name):
        return toks[j][0] == 'id' and toks[j][1] == name and toks[j - 1][1] not in ('.', '?.', '::') and toks[j + 1][1] == '.' and toks[j + 1][0] == 'sym'

    def region_scan(a, b, name, dline, ln0):
        for j in range(a, b):
            if toks[j][0] == 'id' and toks[j][1] == name and toks[j - 1][1] not in ('.', '?.', '::'):
                if toks[j + 1][1] in ('=', '+=', '-='):
                    return True
                if plain_deref(j, name):
                    fm.add(toks[j][2], 'smart-cast', "smart cast to non-null is impossible: '%s' is a mutable property (var, line %d), use a local copy or ?." % (name, dline))
                    return True
        return False

    def stmt_end(a):
        """index after the statement starting at a: a block, or tokens up to a line end at depth 0"""
        if toks[a][1] == '{':
            return matching(toks, a, '{', '}') + 1
        d = 0
        j = a
        while j < n:
            k, t, ln = toks[j]
            if k == 'sym' and t in ('(', '[', '{', '⟦'):
                d += 1
            elif k == 'sym' and t in (')', ']', '}', '⟧'):
                d -= 1
            if d <= 0 and j + 1 < n and toks[j + 1][2] > ln and toks[j][1] not in (',', '&&', '||', '.', '?.', '?:', '=', '+', '-'):
                return j + 1
            j += 1
        return n

    for i in range(1, n - 1):
        k, t, ln = toks[i]
        if not (k == 'sym' and t in ('!=', '==') and toks[i + 1][1] == 'null' and toks[i - 1][0] == 'id'):
            continue
        name = toks[i - 1][1]
        if toks[i - 2][1] in ('.', '?.', '::'):
            continue
        dline = mutable_prop(i - 1)
        if dline is None:
            continue
        # enclosing paren group on the same statement
        d = 0
        j = i - 2
        open_ = -1
        while j >= 0 and i - j < 80:
            kk, tt, _ = toks[j]
            if kk == 'sym' and tt in (')', ']'):
                d += 1
            elif kk == 'sym' and tt in ('(', '['):
                if d == 0:
                    open_ = j
                    break
                d -= 1
            elif kk == 'sym' and tt in ('{', '}', ';') and d == 0:
                break
            j -= 1
        if t == '!=':
            end = len(toks)
            if open_ >= 0:
                end = matching(toks, open_, '(' if toks[open_][1] == '(' else '[', ')' if toks[open_][1] == '(' else ']')
                if end < 0:
                    continue
            else:
                end = stmt_end(i + 2)
            if region_scan(i + 2, end, name, dline, ln):
                continue
            if open_ >= 1 and toks[open_ - 1][1] in ('if', 'while') and end + 1 < n:
                region_scan(end + 1, stmt_end(end + 1), name, dline, ln)
        else:
            if open_ < 1 or toks[open_ - 1][1] != 'if' or toks[open_][1] != '(':
                continue
            if not (open_ + 1 == i - 1):
                continue
            end = matching(toks, open_, '(', ')')
            if end < 0 or toks[i + 2][1] not in (')', '||') or end + 1 >= n:
                continue
            b0 = end + 1
            first = toks[b0 + 1][1] if toks[b0][1] == '{' else toks[b0][1]
            if first not in ('return', 'throw', 'continue', 'break'):
                continue
            after = stmt_end(b0)
            d2 = 0
            for j in range(after, min(n, after + 600)):
                kk, tt, ll = toks[j]
                if kk == 'sym' and tt in ('{', '(', '[', '⟦'):
                    d2 += 1
                elif kk == 'sym' and tt in ('}', ')', ']', '⟧'):
                    d2 -= 1
                    if d2 < 0:
                        break
                elif kk == 'id' and tt == name and toks[j - 1][1] not in ('.', '?.', '::'):
                    if plain_deref(j, name):
                        fm.add(ll, 'smart-cast', "smart cast to non-null is impossible: '%s' is a mutable property (var, line %d), use a local copy or ?." % (name, dline))
                    break


def when_checks(fm, project):
    toks = fm.toks
    n = len(toks)
    for i, (k, t, ln) in enumerate(toks):
        if not (k == 'id' and t == 'when') or i == 0:
            continue
        pk, pt, _ = toks[i - 1]
        j = i + 1
        if toks[j][1] != '(':
            continue
        j = matching(toks, j, '(', ')') + 1
        if j <= 0 or j >= n or toks[j][1] != '{':
            continue
        end = matching(toks, j, '{', '}')
        if end < 0:
            continue
        conds = []
        has_else = False
        unknown = False
        d = 0
        for a in range(j + 1, end):
            kk, tt, ll = toks[a]
            if kk == 'sym' and tt in ('(', '[', '{', '⟦'):
                d += 1
            elif kk == 'sym' and tt in (')', ']', '}', '⟧'):
                d -= 1
            elif kk == 'sym' and tt == '->' and d == 0:
                b = a - 1
                seq = []
                while b > j:
                    k2, t2, l2 = toks[b]
                    if (k2 == 'id' or (k2 == 'sym' and t2 in ('.', ','))) and (l2 == ll or (toks[b + 1][1] == ',' and True) or (t2 == ',')):
                        seq.append(toks[b])
                        b -= 1
                        continue
                    break
                seq.reverse()
                cur = []
                items = []
                for x in seq:
                    if x[1] == ',':
                        items.append(cur)
                        cur = []
                    else:
                        cur.append(x[1])
                items.append(cur)
                for it in items:
                    if it == ['else']:
                        has_else = True
                        continue
                    isflag = bool(it) and it[0] == 'is'
                    body = it[1:] if isflag else it
                    if not body or any(x in KEYWORDS and x != 'is' for x in body) or any(x == '.' and False for x in body):
                        unknown = True
                        continue
                    segs = [x for x in body if x != '.']
                    if len(segs) != len([x for x in body if x != '.']) or not all(x[:1].isalpha() or x[:1] == '_' for x in segs):
                        unknown = True
                        continue
                    conds.append((isflag, segs))
        if unknown or has_else or not conds:
            continue
        names = set(sg[-1] for _, sg in conds)
        # enum
        qual = set(sg[-2] for _, sg in conds if len(sg) >= 2)
        cand = []
        if not any(f for f, _ in conds):
            defs = []
            if len(qual) == 1 and list(qual)[0] in project['enum_defs']:
                defs = [(list(qual)[0], d_) for d_ in project['enum_defs'][list(qual)[0]]]
            elif not qual:
                defs = [(E, d_) for E, dl in project['enum_defs'].items() for d_ in dl]
            cand = sorted(set((E, d_) for E, d_ in defs if d_ and names <= set(d_)))
            if len(cand) == 1:
                E, ent = cand[0]
                miss = [x for x in ent if x not in names]
                if miss:
                    fm.add(ln, 'when-missing-branch', "when on enum %s has no 'else' and misses %s" % (E, ', '.join(miss)))
                continue
            if cand:
                continue
        # sealed
        sc = []
        for S in project['sealed']:
            subs = project['subclasses'].get(S, set())
            if subs and names <= subs:
                sc.append(S)
        if len(sc) == 1:
            S = sc[0]
            subs = project['subclasses'][S]
            miss = [x for x in sorted(subs) if x not in names and not project['subclasses'].get(x)]
            if miss:
                fm.add(ln, 'when-missing-branch', "when on sealed %s has no 'else' and misses %s" % (S, ', '.join(miss)))


def call_shape(fm, idx):
    toks = fm.toks
    e = matching(toks, idx + 1, '(', ')')
    if e < 0:
        return None
    pos = 0
    named = []
    spread = False
    for s_, en in split_top(toks, idx + 2, e):
        if en - s_ >= 3 and toks[s_][0] == 'id' and toks[s_ + 1][1] == '=' and toks[s_ + 2][1] != '=':
            named.append(toks[s_][1])
        else:
            if toks[s_][1] == '*':
                spread = True
            pos += 1
    pj = idx - 1
    supercall = pj >= 0 and toks[pj][1] in (':', ',') or (idx >= 1 and toks[idx - 1][1] == 'object')
    trailing = (not supercall) and e + 1 < len(toks) and toks[e + 1][1] == '{'
    if supercall:
        trailing = False
    return pos, named, trailing, spread


def accepts(params, shape):
    pos, named, trailing, spread = shape
    if spread:
        return True
    names = [p['name'] for p in params]
    va = any(p['vararg'] for p in params)
    total = len(params)
    if trailing:
        if not params:
            return False
        covered = set(names[:pos]) | set(named) | set([names[-1]])
        if not va and pos > total - 1:
            return False
    else:
        covered = set(names[:pos]) | set(named)
        if not va and pos > total:
            return False
    if any(x not in names for x in named):
        return False
    return all(p['default'] or p['vararg'] or p['name'] in covered for p in params)


def arity_any(fm, idx, label, plists):
    shape = call_shape(fm, idx)
    if shape is None or not plists:
        return
    if any(accepts(pl, shape) for pl in plists):
        return
    if any(x not in [p['name'] for pl in plists for p in pl] for x in shape[1]):
        return  # unknown parameter name: named-arg reports it
    pos, named, trailing, spread = shape
    sigs = ' | '.join('(' + ', '.join(p['name'] for p in pl) + ')' for pl in plists[:3])
    fm.add(fm.toks[idx][2], 'arg-count', "%s is called with %d positional + %d named%s argument(s) and no declaration accepts that: %s" % (label, pos, len(named), ' + trailing lambda' if trailing else '', sigs))


def closure_list(sups, project):
    seen = set()
    ok = True
    for sp in sups:
        if sp not in project['class_names']:
            ok = False
            continue
        _, o = class_closure(sp, project, seen)
        ok = ok and o
    return seen, ok


SIMPLE_TYPES = set('Int Long String Boolean Float Double Byte Short Char Unit'.split())


def override_checks(fm, project):
    for fd in fm.fundecls:
        name, params, ln, scope, is_ext, va, nl, mods, rel, ab = fd
        if 'override' not in mods or scope.kind != 'class' or is_ext or name in UNIVERSAL_MEMBERS:
            continue
        sup = scope.supers
        if not sup or any(project['cdecls'].get(sp, 1) > 1 for sp in sup):
            continue
        cl, closed = closure_list(sup, project)
        if not closed or any(project['cdecls'].get(c, 1) > 1 for c in cl):
            continue
        cands = [x for c in cl for x in project['class_funs'].get(c, []) if x[0] == name]
        if not cands:
            if any(name in project['class_members'].get(c, ()) for c in cl):
                continue
            fm.add(ln, 'overrides-nothing', "'%s' is marked override but no supertype (%s) declares it" % (name, ', '.join(sup)))
            continue
        same = [x for x in cands if len(x[1]) == len(params) or x[5]]
        if not same:
            fm.add(ln, 'overrides-nothing', "override fun %s takes %d parameter(s), the supertype declares %s" % (name, len(params), ' | '.join('%d' % len(x[1]) for x in cands)))
            continue
        if va or any(x[5] for x in same):
            continue
        mine = [p['type'].replace(' ', '').rstrip('?') for p in params]
        bad = True
        for x in same:
            theirs = [p['type'].replace(' ', '').rstrip('?') for p in x[1]]
            if not (all(a in SIMPLE_TYPES and b in SIMPLE_TYPES for a, b in zip(mine, theirs)) and any(a != b for a, b in zip(mine, theirs))):
                bad = False
        if bad:
            fm.add(ln, 'overrides-nothing', "override fun %s(%s) has other parameter types than the supertype's %s" % (name, ', '.join(mine), ', '.join(p['type'] for p in same[0][1])))


def assign_checks(fm, project):
    toks = fm.toks
    n = len(toks)
    scope_of = {}
    for idx, sc in fm.uses:
        scope_of[idx] = sc
    for i in range(1, n - 3):
        if not (toks[i][0] == 'id' and toks[i + 1][1] == '.' and toks[i + 2][0] == 'id' and toks[i + 3][0] == 'sym' and toks[i + 3][1] in ('=', '+=', '-=', '*=', '/=', '++', '--')):
            continue
        if toks[i - 1][1] in ('.', '?.', '::') or toks[i + 1][0] != 'sym':
            continue
        T = None
        nm = toks[i][1]
        if nm[:1].isupper():
            T = nm
        else:
            sc = scope_of.get(i)
            while sc is not None:
                if nm in sc.decl:
                    T = sc.vtypes.get(nm)
                    break
                if sc.recv:
                    break
                sc = sc.parent
        if not T or T not in project['class_names'] or project['cdecls'].get(T, 1) > 1:
            continue
        cl, closed = class_closure(T, project)
        if not closed:
            continue
        m = toks[i + 2][1]
        kinds = [k for c in cl for k in project['pk'].get((c, m), [])]
        if not kinds:
            continue
        if all(k == 'val' for k in kinds):
            fm.add(toks[i + 2][2], 'val-assign', "%s.%s is a val: it cannot be assigned" % (T, m))
            continue
        for c in cl:
            if (c, m) in project['pk'] and (c, m) in project['private_set']:
                if project['private_set'][(c, m)] != fm.rel:
                    fm.add(toks[i + 2][2], 'private-set', "%s.%s has a private setter (declared in %s) and is assigned from another file" % (T, m, project['private_set'][(c, m)].split('/')[-1]))
                break


def impl_checks(fm, project):
    by_scope = defaultdict(list)
    for fd in fm.fundecls:
        if fd[3].kind == 'class':
            by_scope[id(fd[3])].append(fd)
    for scope, kind, ln in fm.class_scopes:
        if kind == 'interface' or scope.is_abstract or scope.is_enum or scope.delegated:
            continue
        sups = scope.supers
        if not sups or any(project['cdecls'].get(sp, 1) > 1 for sp in sups):
            continue
        cl, closed = closure_list(sups, project)
        if not closed or any(project['cdecls'].get(c, 1) > 1 for c in cl):
            continue
        absf = [(c, fd) for c in cl for fd in project['class_funs'].get(c, []) if fd[9]]
        absp = [(c, x) for c in cl for x in sorted(project['abs_props'].get(c, ()))]
        if not absf and not absp:
            continue
        conc = [fd for fd in by_scope[id(scope)] if not fd[9]] + [fd for c in cl for fd in project['class_funs'].get(c, []) if not fd[9]]
        label = scope.name or ('object : ' + ', '.join(sups))
        for c, fd in absf:
            if fd[0] in UNIVERSAL_MEMBERS:
                continue
            if not any(f[0] == fd[0] and (len(f[1]) == len(fd[1]) or f[5] or fd[5]) for f in conc):
                fm.add(ln, 'not-implemented', "%s does not implement abstract %s.%s(%d parameter(s))" % (label, c, fd[0], len(fd[1])))
        implp = set(scope.decl.keys())
        for c in cl:
            implp |= (project['class_members'].get(c, set()) - project['abs_props'].get(c, set()) - set(fd[0] for fd in project['class_funs'].get(c, []) if fd[9]))
        for c, x in absp:
            if x not in implp:
                fm.add(ln, 'not-implemented', "%s does not implement abstract property %s.%s" % (label, c, x))


UNIVERSAL_MEMBERS = set('values valueOf entries name ordinal copy toString hashCode equals javaClass compareTo create invoke apply also let run'.split())


def class_closure(c, project, seen=None):
    """(names of classes incl. supers, all supers are project classes)"""
    seen = seen if seen is not None else set()
    if c in seen:
        return seen, True
    seen.add(c)
    ok = True
    for sp in project['class_supers'].get(c, []):
        if sp not in project['class_names']:
            ok = False
            continue
        _, o = class_closure(sp, project, seen)
        ok = ok and o
    return seen, ok


def instance_members(fm, project):
    """(recv token, member token, Type) for `Type(...).m` and `x.m` where x has a declared simple project type"""
    toks = fm.toks
    n = len(toks)
    scope_of = {}
    for idx, sc in fm.uses:
        scope_of[idx] = sc
    narrowed = set(toks[i - 1][1] for i in range(1, n) if toks[i][1] == 'is' and toks[i - 1][0] == 'id')
    out = []
    for i in range(n - 2):
        k, t, _ = toks[i]
        if k != 'id':
            continue
        if i > 0 and toks[i - 1][1] in ('.', '?.', '::'):
            continue
        if not (toks[i + 1][1] == '.' and toks[i + 2][0] == 'id'):
            # Type(...).m
            if toks[i + 1][1] == '(' and t[:1].isupper() and t in project['ctors'] and t not in project['fun_table']:
                e = matching(toks, i + 1, '(', ')')
                if e > 0 and e + 2 < n and toks[e + 1][1] == '.' and toks[e + 2][0] == 'id' and not (e + 3 < n and False):
                    out.append((i, e + 2, t))
            continue
        if t[:1].isupper() or t in narrowed or t in ('this', 'it', 'super'):
            continue
        sc = scope_of.get(i)
        T = None
        while sc is not None:
            if t in sc.decl:
                T = sc.vtypes.get(t)
                break
            sc = sc.parent
        if T and T in project['class_names'] and project['cdecls'].get(T, 1) <= 1:
            out.append((i, i + 2, T))
    return out


def member_checks(fm, project, allow, opts):
    toks = fm.toks
    ext_imp = set((i[2] or i[1]) for i in fm.imports if not i[3] and not any(i[0].startswith(pk + '.') for pk in project['packages']))
    for ti, mi, T in instance_members(fm, project) + [(a_, b_, toks[a_][1]) for a_, b_ in fm.members]:
        if T == 'R' or T in ext_imp:
            continue
        m = toks[mi][1]
        if T not in project['class_names'] or T in fm.top_decl and T not in project['class_names']:
            continue
        if m in UNIVERSAL_MEMBERS or m.startswith('component') or m in allow['names'] or (fm.rel, m) in allow['file_names']:
            continue
        if m in project['ext_names']:
            continue
        cl, closed = class_closure(T, project)
        if not closed:
            continue
        members = set()
        for c in cl:
            members |= project['class_members'].get(c, set())
        is_call = mi + 1 < len(toks) and toks[mi + 1][1] == '('
        if m not in members:
            fm.add(toks[mi][2], 'unknown-member', "%s has no member '%s'" % (T, m))
            continue
        vl = [x for c in cl for x in project['vis'].get((c, m), [])]
        if vl and all(('private' in mods) and rel != fm.rel for mods, rel in vl):
            fm.add(toks[mi][2], 'visibility', "%s.%s is private (declared in %s) and used from another file" % (T, m, vl[0][1].split('/')[-1]))
            continue
        if is_call:
            alld = [fd for c in cl for fd in project['class_funs'].get(c, []) if fd[0] == m]
            if alld:
                named_check(fm, mi, [[p['name'] for p in fd[1]] for fd in alld], '%s.%s(...)' % (T, m))
                if len(alld) >= 2:
                    arity_any(fm, mi, '%s.%s(...)' % (T, m), [fd[1] for fd in alld])
                if all(fd[6] for fd in alld):
                    nullable_chain(fm, mi, '%s.%s' % (T, m))
        if is_call and opts.calls:
            decls = [fd for c in cl for fd in project['class_funs'].get(c, []) if fd[0] == m]
            if len(decls) == 1 and not decls[0][5]:
                props = [1 for c in cl if m in project['class_props'].get(c, ())]
                if not props:
                    arg_check(fm, mi, '%s.%s' % (T, m), decls[0][1], decls[0][2])


# ---------------------------------------------------------------- driver
def load_allow(path):
    allow = {'names': set(), 'file_names': set()}
    if path and os.path.exists(path):
        for raw in open(path, encoding='utf-8'):
            s = raw.split('#')[0].strip()
            if not s:
                continue
            if ':' in s:
                f, nm = s.rsplit(':', 1)
                allow['file_names'].add((f.strip(), nm.strip()))
            else:
                allow['names'].add(s)
    return allow


def main(argv):
    ap = argparse.ArgumentParser()
    here = os.path.dirname(os.path.abspath(__file__))
    ap.add_argument('--root', default=os.path.dirname(here))
    ap.add_argument('--src', action='append')
    ap.add_argument('--allow', default=os.path.join(here, 'static-kotlin-check.allow'))
    ap.add_argument('--summary', action='store_true')
    ap.add_argument('--no-calls', dest='calls', action='store_false')
    ap.add_argument('--unused', action='store_true', help='also report imports whose simple name never appears in the file (warnings only)')
    ap.add_argument('--only', action='append', help='report only findings of these files (the project is still indexed)')
    ap.add_argument('--report', action='append', help='report only findings of files whose path starts with this prefix (the whole --src set is still indexed)')
    opts = ap.parse_args(argv)
    srcs = opts.src or [x for x in ('app/src/main/java', 'app/src/test/java') if os.path.isdir(os.path.join(opts.root, x))] or ['app/src/main/java']
    files = []
    for s in srcs:
        base = os.path.join(opts.root, s)
        for dp, dn, fn in os.walk(base):
            for f in sorted(fn):
                if f.endswith('.kt'):
                    files.append(os.path.join(dp, f))
    files.sort()
    allow = load_allow(opts.allow)
    models = []
    for p in files:
        rel = os.path.relpath(p, opts.root).replace(os.sep, '/')
        try:
            text = open(p, encoding='utf-8').read()
        except Exception as e:
            print('%s:1: [read] %s' % (rel, e))
            continue
        models.append(FileModel(p, rel, text))
    project = {'packages': set(), 'pkg_names': defaultdict(set), 'pkg_names_by_name': {}, 'nested_names': set(), 'class_members': defaultdict(set),
               'class_supers': {}, 'fun_table': defaultdict(list), 'recv_funs': set(), 'all_class_member_names': set(), 'member_names_any': set(), 'rel_pkg': {}, 'fun_all': defaultdict(list), 'pk': defaultdict(list), 'private_set': {}, 'abs_props': defaultdict(set), 'cdecls': defaultdict(int), 'enum_defs': defaultdict(list), 'vis': defaultdict(list), 'ctors': defaultdict(list), 'enum_entries': defaultdict(list), 'sealed': set(), 'subclasses': defaultdict(set), 'class_names': set(), 'class_funs': defaultdict(list), 'class_props': defaultdict(set), 'ext_names': set()}
    # pass 1: scope trees and declarations
    for fm in models:
        project['packages'].add(fm.pkg)
    first = {}
    for fm in models:
        # recv funs need the declarations of every file: collect from raw text
        for m in re.finditer(r'fun\s+(?:<[^>]*>\s*)?(\w+)\s*\(([^)]*(?:\([^)]*\)[^)]*)*)\)', fm.text):
            if re.search(r'\.\(\s*\)\s*->|Scope\.\(', m.group(2)):
                project['recv_funs'].add(m.group(1))
    for fm in models:
        build(fm, project)
        for nm in fm.top_decl:
            project['pkg_names'][fm.pkg].add(nm)
        for c, mem in fm.class_members.items():
            project['class_members'][c] |= mem
            project['all_class_member_names'] |= mem
        project['class_supers'].update(fm.class_supers)
        project['class_names'] |= fm.class_names
        project['sealed'] |= fm.sealed
        for k_, v_ in fm.pk.items():
            project['pk'][k_].extend(v_)
        for k_ in fm.private_set:
            project['private_set'][k_] = fm.rel
        for k_, v_ in fm.abs_props.items():
            project['abs_props'][k_] |= v_
        for sc_, kd_, _l in fm.class_scopes:
            if sc_.name:
                project['cdecls'][sc_.name] += 1
        for k_, v_ in fm.vis.items():
            for m_ in v_:
                project['vis'][k_].append((m_, fm.rel))
        for k_, v_ in fm.ctors.items():
            project['ctors'][k_].extend(v_)
        for k_, v_ in fm.enum_entries.items():
            if v_:
                project['enum_defs'][k_].append(tuple(v_))
            for e_ in v_:
                if e_ not in project['enum_entries'][k_]:
                    project['enum_entries'][k_].append(e_)
        for c_, sp_ in fm.class_supers.items():
            for x_ in sp_:
                project['subclasses'][x_].add(c_)
        for fd in fm.fundecls:
            if fd[4]:
                project['ext_names'].add(fd[0])
            elif fd[3].kind == 'class' and fd[3].name:
                project['class_funs'][fd[3].name].append(fd)
        for c, mem in fm.class_members.items():
            fnames = set(fd[0] for fd in fm.fundecls if fd[3].kind == 'class' and fd[3].name == c)
            project['class_props'][c] |= (mem - fnames)
        project['nested_names'] |= fm.nested_decl
        for fd in fm.fundecls:
            project['fun_table'][fd[0]].append((fd,))
        for fr_ in fun_ranges(fm):
            project['fun_all'][fr_['name']].append(annotated(fm.toks, fr_['fi'], 'Composable'))
        for fi_ in range(len(fm.toks) - 1):
            if fm.toks[fi_][1] == 'fun' and fm.toks[fi_][0] == 'id' and fm.toks[fi_ + 1][0] == 'id' and fm.toks[fi_ + 2][1] != '(' and False:
                pass
    for fm in models:
        project['rel_pkg'][fm.rel] = fm.pkg
        for nm in fm.top_decl:
            project['pkg_names_by_name'].setdefault(nm, set()).add(fm.pkg)
    # nested-class member names also count (a class declared anywhere in the project)
    project['composables'] = set(nm for nm, l in project['fun_all'].items() if l and all(l) and len(project['fun_table'].get(nm, [])) == len(l) and nm not in project['class_names'] and nm not in project['ext_names'])
    for fm in models:
        check_file(fm, project, allow, opts)
    out = []
    for fm in models:
        if opts.only and fm.rel not in opts.only:
            continue
        if opts.report and not any(fm.rel.startswith(x) for x in opts.report):
            continue
        out.extend(fm.findings)
    out = sorted(set(out), key=lambda x: (x[0], x[1], x[2], x[3]))
    ac = set((o[0], o[1], o[3].rsplit(' named ', 1)[-1].split(' ')[0]) for o in out if o[2] == 'arg-count' and ' has no parameter named ' in o[3])
    out = [o for o in out if not (o[2] == 'named-arg' and (o[0], o[1], o[3].rsplit(' named ', 1)[-1].strip("'")) in ac)]
    for rel, ln, cat, msg in out:
        print('%s:%d: [%s] %s' % (rel, ln, cat, msg))
    if opts.summary or True:
        by = defaultdict(int)
        for o in out:
            by[o[2]] += 1
        print('static-kotlin-check: %d files, %d findings%s' % (len(models), len(out), (' (' + ', '.join('%s %d' % kv for kv in sorted(by.items())) + ')') if by else ''))
    return 1 if out else 0


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
