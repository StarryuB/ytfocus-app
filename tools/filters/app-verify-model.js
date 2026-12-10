#!/usr/bin/env node
// Node model of the app's FilterVerifier.verify (FilterList.kt): would an installed app accept this json + signature?
// Usage: node tools/filters/app-verify-model.js FILTERS_JSON SIG_FILE PUBKEY_PEM   Exit 0 = accepted, 1 = rejected (reason on stdout).
// Same rules as the app: the .sig is trimmed, at most 200 characters, plain base64 (Java basic decoder: no whitespace, no other characters); the signed bytes are the UTF-8 text
// of the file, and the file must be strictly valid UTF-8 (the app's decodeStrict), so the bytes verified are exactly the bytes downloaded. SHA256withECDSA, DER signature.
const fs = require('fs'), crypto = require('crypto');
const [, , jf, sf, pf] = process.argv;
const no = m => { console.log('REJECT: ' + m); process.exit(1); };
if (!jf || !sf || !pf) { console.log('usage: app-verify-model.js FILTERS_JSON SIG_FILE PUBKEY_PEM'); process.exit(2); }
let data, sigText, key;
try { data = fs.readFileSync(jf); sigText = fs.readFileSync(sf, 'utf8'); } catch (e) { no('cannot read input: ' + e.message); }
try { key = crypto.createPublicKey(fs.readFileSync(pf)); } catch (e) { no('unreadable public key'); }
if (key.asymmetricKeyType !== 'ec' || key.asymmetricKeyDetails.namedCurve !== 'prime256v1') no('key is not P-256');
try { const t = new TextDecoder('utf-8', { fatal: true, ignoreBOM: true }).decode(data); if (!Buffer.from(t, 'utf8').equals(data)) no('text does not re-encode to the same bytes'); } catch (e) { no('not strictly valid UTF-8'); }
const sb = sigText.trim();
if (!sb || sb.length > 200) no('signature empty or longer than 200 characters');
if (!/^[A-Za-z0-9+/]+={0,2}$/.test(sb) || sb.length % 4 === 1) no('signature is not plain one-line base64');
const der = Buffer.from(sb, 'base64');
let ok = false; try { ok = crypto.verify('sha256', data, key, der); } catch (e) { ok = false; }
if (!ok) no('signature does not verify');
console.log('ACCEPT: signature verifies (' + data.length + ' bytes)'); process.exit(0);
