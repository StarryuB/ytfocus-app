#!/usr/bin/env node
/* Test for tools/settings-toggles-persist.js: builds synthetic sources and checks that its comparison
   really fails when the two lists drift, so T2 cannot pass by comparing nothing. Prints "ran N cases"
   and FAIL lines, like tools/check-src-pins-test.py. */
const path = require('path');
const { analyse, flatText, OFF_HOME_PAGE } = require('./settings-toggles-persist.js');

const FIELDS = ['alpha', 'beta', 'whitelistOn'];
const OFF = FIELDS[FIELDS.length - 1];
if (!OFF_HOME_PAGE.includes(OFF)) throw new Error('fixture expects ' + OFF + ' to be the off-home field, the gate lists ' + OFF_HOME_PAGE.join(','));

const rawFc = (fields = FIELDS, defaults = fields) => `package x

data class Config(
    ${defaults.map((f, i) => 'val ' + f + ': Boolean = ' + (i % 2 === 0)).join(',\n    ')}
) {
    fun unused() = Unit
}

object Config {
    fun valueOf(c: Config, field: String): Boolean = when (field) {
        ${fields.map(f => '"' + f + '" -> c.' + f).join('\n        ')}
        else -> false
    }
    fun with(c: Config, field: String, v: Boolean): Config = when (field) {
        ${fields.map(f => '"' + f + '" -> c.copy(' + f + ' = v)').join('\n        ')}
        else -> c
    }
    val TOGGLE_FIELDS = listOf(${fields.map(f => '"' + f + '"').join(', ')})
    fun isIgnored(c: Config, field: String): Boolean = field == "hideSubscriptions" && c.redirectHomeToSubs
    fun update(c: Config) {
        current = c
        versionCounter.incrementAndGet()
    }
}
`;

const rawHome = (opts = {}) => {
  const onHome = opts.onHome || FIELDS.filter(f => f !== OFF);
  return `package x

private val TOGGLE_LABELS = listOf(
    ${onHome.map(f => '"' + f + '" to R.string.label_' + f).join(',\n    ')}
)
private val TOGGLE_GROUPS = listOf(
    R.string.group_a to listOf(${onHome.map(f => '"' + f + '"').join(', ')})
)
private fun enabledToggleCount() = 0

@Composable
fun BlocksPage() {
    val config by remember(ctx) { Settings.configFlow(ctx) }.collectAsState(initial = Config())
    Toggle(title, note, Config.valueOf(config, field) && !ignored, enabled = true,
        disabledReason = stringResource(R.string.t_ignored_reason), label = title + stringResource(R.string.t_redirectNote)) { v ->
        scope.launch { if (!Settings.setToggle(ctx, field, v)) toggleFailed = true }
    }
}

@Composable
fun WhitelistPage() {
    ${opts.noOffHomeRow ? '' : 'Toggle(on) { v -> scope.launch { if (!Settings.setToggle(ctx, "' + OFF + '", v)) toggleFailed = true } }'}
}
`;
};

const settings = (opts = {}) => `package x
object SettingsStore {
    suspend fun setToggle(ds: DataStore<Preferences>, field: String, value: Boolean) {
        ${opts.noGuard ? '' : 'if (field !in Config.TOGGLE_FIELDS) return false'}
        return guardedOr("edit") { ds.edit { it[booleanPreferencesKey(field)] = value } }
    }
    fun configFlow(ds: DataStore<Preferences>): Flow<Config> = ds.data.map { p -> Config().let { c -> Config.TOGGLE_FIELDS.fold(c) { acc, f -> Config.with(acc, f, p.bool(f) ?: Config.valueOf(Config(), f)) } } }
    fun follow(sc: CoroutineScope, flow: Flow<Config>) = sc.launch { try { flow.collect { pause = 250L; apply(it) } } catch (_: Throwable) { } }
}
`;

const vpn = `class YtVpnService {
    fun start() { val c = Settings.configFlowStrict(this@YtVpnService).first(); SettingsStore.followConfig(sc, Settings.configFlowStrict(this@YtVpnService)) }
}
`;

function sources(opts = {}) {
  const h = rawHome(opts.home || {}), f = rawFc(opts.fields || FIELDS, opts.defaults || opts.fields || FIELDS), s = settings(opts.settings || {});
  return { home: flatText(h), settings: flatText(s), vpn: flatText(vpn), fc: flatText(f), rawHome: h, rawFc: f };
}

let ran = 0; const fails = [];
function check(name, ok, detail) { ran++; if (!ok) { fails.push(name); console.log('FAIL ' + name + (detail ? ' ' + detail : '')); } }
const row = (res, id) => (res.rows.find(r => r[1] === id) || ['?', id, ''])[0];

/* 1. the fixture itself is consistent: every row green, so a RED below means the case caused it */
{
  const res = analyse(sources());
  check('consistent sources are all green', res.fails === 0 && res.rows.every(r => r[0] === 'GREEN'), JSON.stringify(res.rows.filter(r => r[0] === 'RED')));
  check('the off-home field is named in the T2 line', row(res, 'T2') === 'GREEN' && res.rows.find(r => r[1] === 'T2')[2].includes(OFF));
}

/* 2. a field stored but with no group and no label is RED */
{
  const res = analyse(sources({ fields: FIELDS.concat(['delta']) }));
  check('stored but unlabelled field is RED', row(res, 'T2') === 'RED');
}

/* 3. the off-home exemption must be a real field */
{
  const res = analyse(sources({ fields: FIELDS.filter(f => f !== OFF) }));
  check('off-home field missing from the store is RED', row(res, 'T2') === 'RED');
}

/* 4. the off-home exemption must have its own row on its own page */
{
  const res = analyse(sources({ home: { noOffHomeRow: true } }));
  check('off-home field with no row on its page is RED', row(res, 'T2') === 'RED');
}

/* 5. a field dropped from the store but left in the page lists is RED (the removed field cannot stay wired) */
{
  const res = analyse(sources({ fields: FIELDS.filter(f => f !== 'beta') }));
  check('field dropped from TOGGLE_FIELDS but still on the page is RED', row(res, 'T2') === 'RED');
}

/* 6. a removed field is not written: without the junk-key guard the store accepts it, so T3 is RED */
{
  const res = analyse(sources({ settings: { noGuard: true } }));
  check('no junk-key guard is RED', row(res, 'T3') === 'RED');
}

/* 7. one default missing is RED (T5) */
{
  const res = analyse(sources({ fields: FIELDS.concat(['epsilon']), defaults: FIELDS }));
  check('a field with no default is RED', row(res, 'T5') === 'RED');
}

/* 8. the T2 line counts the toggles from Config.TOGGLE_FIELDS, not from the Home page's rows: the off-home
   field is in the store and in the labels' set but not in TOGGLE_GROUPS, so a count taken from the groups
   understates the set (it read 29 while Config held 30). */
{
  const res = analyse(sources());
  const t2 = (res.rows.find(r => r[1] === 'T2') || ['?', 'T2', ''])[2];
  check('the T2 line counts the store fields, not the Home rows', t2.startsWith(FIELDS.length + ' toggles, one set everywhere') && !t2.startsWith((FIELDS.length - 1) + ' toggles'), t2.slice(0, 40));
}

console.log('ran ' + ran + ' cases');
console.log(fails.length ? fails.length + ' FAIL' : 'ALL GREEN');
process.exit(fails.length ? 1 : 0);
