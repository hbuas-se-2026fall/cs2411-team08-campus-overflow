import http.client, threading, time, json, statistics, sys, os

HOST, PORT = "127.0.0.1", 8080
PATH = "/api/v1/questions?courseId=1&page=1&size=20"
COOKIE = os.environ.get("COOKIE", "")
if not COOKIE:/n    raise SystemExit("Set COOKIE to the Cookie header of a logged-in session")
CONCURRENCY = 50
WARMUP_SEC = 5
DURATION_SEC = 60

def worker(out, errors, stop, warm):
    lat = []
    conn = None
    def connect():
        c = http.client.HTTPConnection(HOST, PORT, timeout=10)
        c.connect()
        return c
    try:
        while not stop.is_set():
            t0 = time.perf_counter()
            try:
                if conn is None:
                    conn = connect()
                conn.request("GET", PATH, headers={
                    "Cookie": COOKIE,
                    "Connection": "keep-alive",
                    "Accept": "application/json",
                    "User-Agent": "co-loadtest/1.0",
                })
                resp = conn.getresponse()
                body = resp.read()
                ms = (time.perf_counter() - t0) * 1000.0
                if resp.status != 200:
                    errors.append(f"HTTP {resp.status} {body[:120]!r}")
                if resp.will_close:
                    conn.close(); conn = None
                if not warm:
                    lat.append(ms)
            except Exception as e:
                errors.append(repr(e))
                try:
                    if conn: conn.close()
                except Exception: pass
                conn = None
                time.sleep(0.01)
    finally:
        if conn:
            try: conn.close()
            except Exception: pass
        out.extend(lat)

def run(seconds, warm=False):
    out, errors, stop = [], [], threading.Event()
    threads = [threading.Thread(target=worker, args=(out, errors, stop, warm)) for _ in range(CONCURRENCY)]
    for t in threads: t.start()
    time.sleep(seconds)
    stop.set()
    for t in threads: t.join(timeout=15)
    return out, errors

print("warmup", WARMUP_SEC, "s ...", flush=True)
w_out, w_err = run(WARMUP_SEC, warm=True)
print("warmup requests", len(w_out), "errors", len(w_err), flush=True)
print("measured run", DURATION_SEC, "s ...", flush=True)
t_start = time.perf_counter()
lat, errs = run(DURATION_SEC)
elapsed = time.perf_counter() - t_start

lat_sorted = sorted(lat)
def pct(p):
    if not lat_sorted: return None
    k = (len(lat_sorted)-1) * p / 100.0
    f = int(k); c = min(f+1, len(lat_sorted)-1)
    return lat_sorted[f] + (lat_sorted[c]-lat_sorted[f])*(k-f)

summary = {
    "endpoint": PATH,
    "concurrency": CONCURRENCY,
    "duration_seconds": round(elapsed, 2),
    "warmup_seconds": WARMUP_SEC,
    "requests": len(lat),
    "errors": len(errs),
    "error_samples": errs[:5],
    "rps": round(len(lat)/elapsed, 1),
    "min_ms": round(min(lat), 2) if lat else None,
    "mean_ms": round(statistics.fmean(lat), 2) if lat else None,
    "p50_ms": round(pct(50), 2) if lat else None,
    "p90_ms": round(pct(90), 2) if lat else None,
    "p95_ms": round(pct(95), 2) if lat else None,
    "p99_ms": round(pct(99), 2) if lat else None,
    "max_ms": round(max(lat), 2) if lat else None,
}
print(json.dumps(summary, ensure_ascii=False, indent=2))
with open("performance-raw.json", "w") as f:
    json.dump({"summary": summary, "latencies_ms": [round(x,3) for x in lat]}, f)
