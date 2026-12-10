
import subprocess as sp, time, socket, base64, os, json, struct, urllib.request

def cdp(pid, method, params=None, mid=1, port=9333):
    s = socket.create_connection(("127.0.0.1", port), timeout=20)
    k = base64.b64encode(os.urandom(16)).decode()
    s.sendall((f"GET /devtools/page/{pid} HTTP/1.1\r\nHost: 127.0.0.1:{port}\r\nUpgrade: websocket\r\n"
           f"Connection: Upgrade\r\nSec-WebSocket-Key: {k}\r\nSec-WebSocket-Version: 13\r\n\r\n").encode())
    resp = b""
    while b"\r\n\r\n" not in resp: resp += s.recv(4096)
    def send(payload):
        data = payload.encode(); mask = os.urandom(4)
        header = bytearray([0x81]); n = len(data)
        if n < 126: header.append(0x80 | n)
        elif n < 65536: header.append(0x80 | 126); header += struct.pack(">H", n)
        else: header.append(0x80 | 127); header += struct.pack(">Q", n)
        s.sendall(bytes(header) + mask + bytes(b ^ mask[i % 4] for i, b in enumerate(data)))
    def recv_msg():
        hdr = b""
        while len(hdr) < 2: hdr += s.recv(65536)
        ln = hdr[1] & 0x7f; idx = 2
        more = hdr[idx:]
        if ln == 126:
            while len(more) < 2: more += s.recv(65536)
            ln = struct.unpack(">H", more[:2])[0]; more = more[2:]
        elif ln == 127:
            while len(more) < 8: more += s.recv(65536)
            ln = struct.unpack(">Q", more[:8])[0]; more = more[8:]
        while len(more) < ln: more += s.recv(65536)
        return more[:ln]
    send(json.dumps({"id":mid,"method":method,"params":params or {}}))
    while True:
        d = json.loads(recv_msg())
        if d.get("id") == mid:
            s.close(); return d
