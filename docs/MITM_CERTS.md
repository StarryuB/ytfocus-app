# MITM leaf certificates: cache, lifetime, rotation and failure (audit 2026-12-08, no defect)

The proxy side of the MITM CA: how per-host leaf certificates are forged, cached, expired and
what the browser sees when forging is impossible. CA storage/loading lives in Certs.kt too; the
install wizard side is UI and out of scope here.

## Cache

- host -> SSLContext, access-ordered LinkedHashMap, LRU (`Certs.kt:185`), bounded by
  MAX_LEAF_CONTEXTS = 64 (`Certs.kt:38`, constructor default). Eviction removes the eldest entry
  after each insert (`Certs.kt:223`); an evicted context stays usable by the session that already
  holds it (CertCacheTest.kt:33). Pinned: bound and LRU order (CertCacheTest.kt:21, :27), host key
  normalized for case and trailing dot (CertCacheTest.kt:39, SAN pinned :43).
- (MAX_CONTEXTS = 256 at `Certs.kt:172` is a leftover constant; nothing reads it.)

## Stampede

serverContext builds the leaf inside synchronized(lock) (`Certs.kt:215-225`), so two concurrent
first visits of one host forge once; the second caller waits and is served from the cache
(CertsConcTest.kt:18). The price is that one slow forge pauses lookups for other hosts - a few ms
for an RSA sign, never a correctness issue. One EC P-256 leaf key pair per install is reused for
every host (`Certs.kt:189-190` comment); each host still gets its own cert, serial and CA
signature.

## Lifetime and clock skew

- Leaf: 90 days (LEAF_VALIDITY_MS, `Certs.kt:36`), notBefore backdated one day
  (`Certs.kt:33-34`) so a phone clock running behind does not see "not yet valid"
  (CertsClockTest.kt:16, CertsSkewTest.kt:27).
- A leaf never outlives the CA: notAfter = min(90d, CA end) (`Certs.kt:282`). A leaf capped by a
  short CA is not re-forged on every call (CertCacheTest.kt:64); an expired cached leaf is never
  served (CertsExpiryTest.kt:13, CertsSkewTest.kt:67).
- Refresh: a leaf with under 7 days left is re-forged, unless the CA's own end is the cap
  (`Certs.kt:210-213`, CertCacheTest.kt:55).
- Clock jumps: a cached leaf whose notBefore is suddenly in the future (clock went back past the
  1-day backdate) is re-forged (`Certs.kt:213`, CertsClockTest.kt:34, CertsSkewTest.kt:47);
  forward jumps and year-2038 are covered by CertsSkewTest.kt:57 and
  CertsLifetimeModelTest.kt:79.

## CA rotation clears the cache

Every serverContext call first runs syncCa (`Certs.kt:193-201`): when the CA material on disk has
changed (new CA generated after expiry or damage), caCert/caKey swap and every cached context is
dropped - they were signed by the old key and would fail validation. The seeded clock+rotation
model proves an invalid leaf is never served across rotations (CertsLifetimeModelTest.kt:38).
Damaged, mismatched or incomplete CA files are replaced on load and the setup wizard reopens
(CertsLifetimeModelTest.kt:115, CaReplacedSetupTest.kt).

## SAN shape, long hosts, IDN, wildcards

- Every leaf carries exactly one SAN dNSName, the host (`Certs.kt:284-285`), basicConstraints
  CA:false, digitalSignature, serverAuth EKU and an AKI (`Certs.kt:287-291`).
- Host over the 64-char CN limit: CN=YTFocus, SAN keeps the full host - the SAN is what the
  browser matches (`Certs.kt:283`, pinned by CertCacheTest.aLongHostGetsTheGenericCnAndTheFullSan).
- IDN: Chrome sends the A-label (punycode, pure ASCII) in CONNECT; it forges like any ASCII host
  (xn--80ak6aa92e.youtube.com in CertsLifetimeModelTest.kt:45). A raw U-label never reaches the
  forger: FilterConfig.isTarget refuses any non-ASCII name and any name outside its host alphabet
  (FilterConfig.kt:153-154; pinned IsTargetNonAsciiTest.kt:10, ConfigTest.kt:36), so such a
  connection is tunnelled, untouched.
- Wildcards: none. A leaf names exactly one host; CONNECT never carries "*.…", so no wildcard leaf
  is ever forged.

## Forge failure: what the client sees

The leaf keystore is in-memory (load(null), `Certs.kt:234-237`), so "keystore full/corrupt on
disk" does not exist for leaves; the CA's own disk failures are handled at load (above). A forge
can still throw (CA expired mid-session, `Certs.kt:278`; crypto provider fault). Then:

1. build throws before anything is cached (`Certs.kt:221` comment); the next request tries again
   (CertCacheTest.kt:70). prewarm isolates one bad host from the rest (CertCacheTest.kt:75).
2. mitmServe wraps it in ForgeFailed before a byte of the ClientHello is read
   (MitmSession.kt:18, :27).
3. The dispatcher catches ForgeFailed and tunnels the connection blind
   (ProxyServer.kt:208-212): the browser completes TLS with the real YouTube and keeps working,
   simply unfiltered for that connection; the event is counted via
   InjectEvidence.tracker.blindFallback. No silent connection drop.

A CA expiry mid-session therefore degrades to unfiltered-but-working YouTube per connection, not
to hangs or resets. The separate MitmHandshakeFailed path (browser rejects our cert) pauses MITM
for the host for 5 minutes after repeated failures (ProxyServer.kt:213-218) - also a deliberate
fallback, not a silent loss.
