#!/usr/bin/env node
// Test for tools/filters/app-verify-model.js: node port of FilterVerifier.verify (strict base64, <= 200 chars, SHA256withECDSA over the UTF-8 text of strictly decoded bytes).
// Usage: node tools/filters/app-verify-model-test.js   Prints "ran N cases" and FAIL lines.
const { spawnSync } = require('child_process'), crypto = require('crypto'), fs = require('fs'), os = require('os'), path = require('path');
const CLI = path.join(__dirname, 'app-verify-model.js');
const d = fs.mkdtempSync(path.join(os.tmpdir(), 'avm-'));
const gen = () => crypto.generateKeyPairSync('ec', { namedCurve: 'P-256' });
const kp = gen(), other = gen();
const pemOf = k => k.publicKey.export({ type: 'spki', format: 'pem' });
const sigOf = (data, k = kp) => crypto.sign('sha256', data, k.privateKey).toString('base64');
let ran = 0, fails = 0;
function run(data, sig, pem, name, want) {
  const f = path.join(d, 'f.json'), s = path.join(d, 'f.sig'), p = path.join(d, 'p.pem');
  fs.writeFileSync(f, data); fs.writeFileSync(s, sig); fs.writeFileSync(p, pem);
  const r = spawnSync('node', [CLI, f, s, p], { encoding: 'utf8' }); ran++;
  const got = r.status === 0 ? 'accept' : 'reject';
  if (got !== want) { fails++; console.log('FAIL', name, 'got', got, 'want', want, (r.stdout + r.stderr).trim().slice(0, 160)); }
}
const body = Buffer.from('{\n "schema": 1,\n "version": 14\n}\n');
const pem = pemOf(kp);
run(body, sigOf(body), pem, 'good one-line signature', 'accept');
run(body, sigOf(body) + '\n', pem, 'trailing newline after the signature (the app trims)', 'accept');
run(Buffer.concat([body, Buffer.from(' ')]), sigOf(body), pem, 'one extra byte', 'reject');
run(body, sigOf(body, other), pem, 'signature by another key', 'reject');
const w = sigOf(body).replace(/(.{40})/g, '$1\n');
run(body, w, pem, 'wrapped signature (openssl base64 -d would still verify it)', 'reject');
run(body, sigOf(body).slice(0, 4) + ' ' + sigOf(body).slice(4), pem, 'space inside the signature', 'reject');
run(body, 'A'.repeat(201), pem, 'signature over 200 characters', 'reject');
run(body, '', pem, 'empty signature', 'reject');
run(body, 'not base64!!', pem, 'not base64', 'reject');
const bom = Buffer.concat([Buffer.from([0xef, 0xbb, 0xbf]), body]);
run(bom, sigOf(bom), pem, 'a BOM is part of the signed bytes (parse strips it later)', 'accept');
const crlf = Buffer.from(body.toString().replace(/\n/g, '\r\n'));
run(crlf, sigOf(body), pem, 'CRLF file against a signature of the LF file', 'reject');
run(crlf, sigOf(crlf), pem, 'CRLF file signed as is verifies (precheck refuses it separately)', 'accept');
const bad8 = Buffer.concat([body, Buffer.from([0xc3, 0x28])]);
run(bad8, sigOf(bad8), pem, 'malformed UTF-8 is refused before the signature is looked at', 'reject');
run(body, sigOf(body), 'not a pem', 'unreadable public key', 'reject');
console.log('ran ' + ran + ' cases'); process.exit(fails ? 1 : 0);
