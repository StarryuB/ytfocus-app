// a11y-refresh-announce: after "Try again" on the Status filter-list row, a good refresh is spoken once ("Filter list was updated") with announceForAccessibility; no row, no visible text. Not spoken when the page opens on a stale cached "bad" state, nor on a failed refresh.
const fs=require('fs'),path=require('path');const R=path.join(__dirname,'..');
const rd=f=>fs.readFileSync(path.join(R,f),'utf8');
const ui='app/src/main/java/com/ytfocus/app/ui/';
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else console.log('ok',n);};
const en=rd('app/src/main/res/values/strings.xml'),vi=rd('app/src/main/res/values-vi/strings.xml');
ck('EN string',/<string name="filters_updated">Filter list was updated<\/string>/.test(en));
ck('VI string',/<string name="filters_updated">Đã cập nhật danh sách lọc<\/string>/.test(vi));
const hs=rd(ui+'HomeScreen.kt');
const page=hs.slice(hs.indexOf('fun StatusPage('),hs.indexOf('/** One row of the Home Attention card'));
const row=hs.slice(hs.indexOf('Attn.FILTERS_FAILED ->'),hs.indexOf('Attn.ECH ->'));
ck('the row reports the tap (onRetryFilters) before refreshing',/onRetryFilters\(\)[\s\S]{0,40}Filters\.refresh\(force = true\)/.test(row)&&/R\.string\.attn_filters_failed/.test(row));
ck('AttentionRow has onRetryFilters with a default, after openStatus',/private fun AttentionRow\([^\n]*openStatus: \(\) -> Unit, onRetryFilters: \(\) -> Unit = \{\}, rowMod: Modifier = Modifier\)/.test(hs));
ck('StatusPage sets a retried flag from the tap',/var retried by rememberSaveable \{ mutableStateOf\(false\) \}/.test(page)&&/onRetryFilters = \{ retried = true \}/.test(page));
ck('announces once on a good result after a tap',/LaunchedEffect\(filtersBad\)[\s\S]{0,300}!filtersBad && retried[\s\S]{0,120}announceForAccessibility\(/.test(page)||/LaunchedEffect\(filtersBad, retried\)[\s\S]{0,300}!filtersBad && retried[\s\S]{0,120}announceForAccessibility\(/.test(page));
ck('the flag is cleared after announcing',/retried = false[\s\S]{0,80}announceForAccessibility|announceForAccessibility[\s\S]{0,80}retried = false/.test(page));
ck('uses the new string, no visible Label for it',/R\.string\.filters_updated/.test(page)&&!/Label\(stringResource\(R\.string\.filters_updated/.test(hs));
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
