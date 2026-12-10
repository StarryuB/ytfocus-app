# TcpBridge half-close and teardown edge model

Model: `tcp-bridge-model.mjs` (run: `node tcp-bridge-model.mjs`, exit 0).

Question: the userspace TCP endpoint behind tun0 against a client that
half-closes, resets, closes at the same time as the origin, or reads slowly,
and against many parallel flows to one origin - does every teardown close the
right fd, free both flow threads, and never hang?

## Bounds taken from the code

- linger after the bridge's FIN: 2 s, and `pumpUp.join(2_000)` counts inside it
- the upload pump exits within one 500 ms poll once the flow is dead
- a shut client window: reset at the 300 s zero-window limit (not a hang)
- silent both ways: reset at 300 s (YouTube) / 30 min (other names)
- a write to an origin that stopped reading: 300 s stall guard closes the socket
- first-flight collection: 10 s deadline
- the queue toward the origin is covered by the advertised window: at most
  64 KiB per flow (16 KiB minimum on a small heap); bytes past the window are
  dropped with a dup ack, never queued

## Results

| edge | outcome |
|---|---|
| client FIN while the origin still sends | FIN acked; the upload pump gets EOF and half-closes the origin (`shutdownOutput`); the download half keeps relaying every byte |
| origin EOF after the half-close | FIN to the client; linger ends on the FIN ack; socket closed, flow removed |
| data from the client after its FIN | RST + kill (protocol violation) |
| the FIN again (our ack may be lost) | acknowledged again, never kills |
| in-window RST mid-transfer | dead, removed, own socket closed, pump woken; nothing sent after the kill |
| late RST from an older connection on the same ports (out of window) | ignored |
| client FIN + origin EOF at once | one FIN; the linger waits only for the FIN ack, 2 s at most, then closes anyway |
| client never acks the FIN | linger gives up at 2 s; a later packet on the dead tuple gets an RST from the unknown-flow branch |
| sliver window (under half a segment) | nothing sent (no 1-byte flood); an ACK with a new window wakes the wait |
| zero window that never reopens | reset at 300 s, not a hang |
| client sends past the advertised window | segment dropped with a dup ack; the queue stays window-bounded |
| parallel flows to one origin | killing one closes only its own socket and its own table entry (`remove(k, f)` is value-checked) |
| a new ISN on a live 4-tuple | the old flow is killed and closed; the new one is a separate entry; a late worker of the old flow cannot unlink it |

## Conclusion

Every teardown path closes the right fd and frees both flow threads inside a
coded bound; the slowest release is the 300 s zero-window/idle reset. No
defect found, no code change.
