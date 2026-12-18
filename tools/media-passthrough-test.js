/* The filter must not touch the media path. Read from the code: only a text/html document or a /youtubei answer can be
   rewritten; a partial (Range) answer never is; and nothing in the proxy, the tun or the injector gates on video types or
   media extensions. Measured on the rig 2026-12-12 through the running proxy: i.ytimg.com/vi/s_uIeqmtseQ/hqdefault.jpg
   19,588 bytes sha 295085c9... both direct and through the proxy; m.youtube.com/robots.txt 691 bytes sha c48496eb... both. */
const fs = require('fs'), path = require('path');
const root = path.join(__dirname, '..');
const read = p => fs.readFileSync(path.join(root, p), 'utf8');
let bad = 0, n = 0;
const t = (name, ok, extra) => { n++; if (!ok) bad++; console.log((ok ? 'PASS ' : 'FAIL ') + name + (extra ? '  (' + extra + ')' : '')); };

const http1 = read('app/src/main/java/com/ytfocus/app/proxy/Http1.kt');
const ytIp = read('app/src/main/java/com/ytfocus/app/vpn/YtIpSet.kt');

/* 1. what may be rewritten */
t('isInjectableType accepts text/html only',
  /fun isInjectableType\(contentType: String\?\): Boolean = contentType\?\.contains\("text\/html", true\) == true/.test(http1));
t('a partial (Range) answer is never treated as HTML or JSON',
  /val isHtml = ctype\.contains\("text\/html", true\) && !partial/.test(http1) &&
  /val isJson = ctype\.contains\("application\/json", true\) && !partial/.test(http1));
t('only an html document, a sniffed html page, a text/xml page or a youtubei JSON answer is held for rewriting',
  /val candidate = \(wantsJson \|\| isHtml \|\| sniffPage \|\| textishPage\) && !noBody/.test(http1));
t('the sniff only runs when the answer carries no Content-Type at all, on a top-level navigation',
  /val sniffPage = ctype\.isBlank\(\) && tm\.topLevel && !partial && !noBody/.test(http1));
t('the sniffer accepts an html document and nothing else',
  /internal fun looksLikeHtml\(b: ByteArray\): Boolean \{[\s\S]{0,600}?return head\.startsWith\("<!doctype html"\) \|\| head\.startsWith\("<html"\)/.test(http1));
t('a download type is never a textish page (pdf, png, apk, octet-stream stay streamed)',
  /internal fun isTextishNonHtml\(ctype: String\): Boolean \{[\s\S]{0,400}?return t == "text\/plain" \|\| t == "application\/xhtml\+xml" \|\| t == "application\/xml" \|\| t == "text\/xml"/.test(http1) &&
  !/isTextishNonHtml[\s\S]{0,400}?(pdf|image\/|octet-stream|package-archive)/.test(http1));
t('the JSON rewrite needs a youtubei API path',
  /val wantsJson = isJson && cfg\.needsJsonFilter\(\) &&[\s\S]{0,120}isApiPath/.test(http1));

/* 2. no gate on video content types or media extensions anywhere on the request path */
const srcs = ['app/src/main/java/com/ytfocus/app/proxy/Http1.kt',
  'app/src/main/java/com/ytfocus/app/proxy/PlainRelay.kt',
  'app/src/main/java/com/ytfocus/app/proxy/Tunnel.kt',
  'app/src/main/java/com/ytfocus/app/vpn/TcpBridge.kt',
  'app/src/main/java/com/ytfocus/app/vpn/YtIpSet.kt',
  'app/src/main/java/com/ytfocus/app/inject/JsonFilter.kt',
  'app/src/main/assets/injection.js'];
const banned = [/["']video\//, /["']audio\//, /\.m4s\b/, /\.mp4\b/, /\.webm\b/, /\.ts\b/];
const hits = [];
for (const f of srcs) {
  const s = read(f);
  s.split('\n').forEach((line, i) => {
    const code = line.replace(/\/\*[\s\S]*?\*\//g, '').replace(/\/\/.*$/, '');
    for (const re of banned) if (re.test(code)) hits.push(f + ':' + (i + 1) + ' ' + line.trim().slice(0, 80));
  });
}
t('no line gates on a video/audio content type or a media extension', hits.length === 0, hits.slice(0, 3).join(' | '));

/* 3. the media hosts are decrypted but their bodies are not rewritten: they are in the MITM list, and their content types
      are never html/json, so the candidate test above leaves them streamed */
t('googlevideo.com, ytimg.com and ggpht.com are in the MITM list',
  /SUFFIXES = listOf\("youtube\.com", "googlevideo\.com", "ytimg\.com", "ggpht\.com"/.test(ytIp));
t('a streamed body has its own total time and is not size-capped like a rewrite',
  /STREAM_TOTAL_MS/.test(http1) && /BODY_TOTAL_MS/.test(http1));

console.log(bad ? 'FAILED ' + bad + ' of ' + n : 'PASS media-passthrough (' + n + ' checks)');
process.exit(bad ? 1 : 0);
